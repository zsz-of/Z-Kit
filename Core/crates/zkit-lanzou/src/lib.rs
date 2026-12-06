use regex::Regex;
use reqwest::cookie::Jar;
use serde_json::Value;
use std::collections::HashMap;
use std::{sync::Arc, time::Duration};
use url::Url;
use zkit_core::{Error, Result};

const HOSTS: [&str; 6] = [
    "lanzout", "lanzouw", "lanzoui", "lanzoux", "lanzouv", "lanzoul",
];
const USER_AGENT: &str = concat!("Z-Kit/", env!("CARGO_PKG_VERSION"));

pub fn resolve(share_url: &str, password: Option<&str>) -> Result<(String, Option<String>)> {
    let runtime = tokio::runtime::Handle::try_current()
        .map_err(|_| Error::Lanzou("蓝奏云解析需要 Tokio 异步运行时".into()))?;
    // 本模块使用独立短生命周期阻塞桥，C ABI 调用方可直接同步使用。
    let _ = runtime;
    std::thread::scope(|scope| {
        scope
            .spawn(|| block_on_resolve(share_url, password))
            .join()
            .unwrap_or_else(|_| Err(Error::Lanzou("解析线程异常".into())))
    })
}

fn block_on_resolve(share_url: &str, password: Option<&str>) -> Result<(String, Option<String>)> {
    let runtime = tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()?;
    runtime.block_on(async_resolve(share_url, password))
}

async fn async_resolve(
    share_url: &str,
    password: Option<&str>,
) -> Result<(String, Option<String>)> {
    let mut url = Url::parse(share_url).map_err(|_| Error::Lanzou("蓝奏云链接无效".into()))?;
    if !matches!(url.scheme(), "http" | "https")
        || !url.host_str().is_some_and(|host| {
            HOSTS
                .iter()
                .any(|alias| host == *alias || host.ends_with(&format!(".{alias}.com")))
        })
    {
        return Err(Error::Lanzou("仅支持蓝奏云官方分享域名".into()));
    }
    if url.scheme() == "http" {
        url.set_scheme("https")
            .map_err(|_| Error::Lanzou("无法切换 HTTPS".into()))?;
    }
    let cookies = Arc::new(Jar::default());
    let client = reqwest::Client::builder()
        .cookie_provider(cookies.clone())
        .user_agent(USER_AGENT)
        .timeout(Duration::from_secs(30))
        .redirect(reqwest::redirect::Policy::limited(5))
        .build()?;
    let mut last_error = None;
    for share in share_hosts(url.as_str()) {
        match resolve_on_host(&client, &share, password).await {
            Ok(result) => return Ok(result),
            Err(error) => {
                if matches!(error, Error::Lanzou(ref message) if message.contains("分享已被取消"))
                {
                    return Err(error);
                }
                last_error = Some(error);
            }
        }
    }
    Err(last_error.unwrap_or_else(|| Error::Lanzou("所有蓝奏云入口均不可用".into())))
}

async fn resolve_on_host(
    client: &reqwest::Client,
    share: &str,
    password: Option<&str>,
) -> Result<(String, Option<String>)> {
    let origin = format!(
        "{}://{}",
        Url::parse(share)
            .map_err(|_| Error::Lanzou("链接无效".into()))?
            .scheme(),
        Url::parse(share).unwrap().host_str().unwrap()
    );
    let mut html = get(client, share, &format!("{origin}/")).await?;
    if let Some(arg) = acw_arg1(&html) {
        client
            .post(share)
            .header("Referer", &origin)
            .form(&[("acw_sc__v2", acw_cookie(&arg))])
            .send()
            .await?
            .error_for_status_ref()?;
        html = get(client, share, &format!("{origin}/")).await?;
    }
    if html.contains("文件取消分享") || html.contains("文件不存在") || html.contains("分享已取消")
    {
        return Err(Error::Lanzou("分享已被取消，请使用 GitHub 下载".into()));
    }
    if is_password_share(&html) {
        let pwd = password.ok_or_else(|| Error::Lanzou("该蓝奏云分享需要提取码".into()))?;
        let sign =
            last_nonempty(&html, "isngis").ok_or_else(|| Error::Lanzou("页面缺少签名".into()))?;
        let file_id = file_id(&html).ok_or_else(|| Error::Lanzou("页面缺少文件 ID".into()))?;
        let endpoint = share_api(&html, &file_id)
            .unwrap_or_else(|| format!("https://apifile.woozooo.com/ajaxfile.php?file={file_id}"));
        let form = password_form(&file_id, &sign, pwd);
        let value = post_json(client, &endpoint, &form, share).await?;
        if value.get("zt").and_then(Value::as_i64) != Some(1) {
            return Err(Error::Lanzou(
                value
                    .get("inf")
                    .and_then(Value::as_str)
                    .unwrap_or("提取码错误或接口拒绝")
                    .into(),
            ));
        }
        return follow_redirect(client, &redirect_url(&value)?, share).await;
    }
    let frame = Regex::new(r#"(?is)<iframe[^>]+src=["']([^"']+)["']"#)
        .unwrap()
        .captures(&html)
        .and_then(|c| c.get(1))
        .map(|m| m.as_str().to_string())
        .ok_or_else(|| Error::Lanzou("分享页没有下载帧".into()))?;
    let frame_url = absolute(share, &frame)?;
    let frame_html = get(client, &frame_url, share).await?;
    let file_id = file_id(&frame_html).ok_or_else(|| Error::Lanzou("下载帧缺少文件 ID".into()))?;
    let ajaxdata = last_nonempty(&frame_html, "ajaxdata")
        .ok_or_else(|| Error::Lanzou("下载帧缺少 ajaxdata".into()))?;
    let sign = last_nonempty(&frame_html, "wp_sign")
        .ok_or_else(|| Error::Lanzou("下载帧缺少签名".into()))?;
    let kd = Regex::new(r#"(?s)var\s+kdns\s*=\s*['"]?(\d+)"#)
        .unwrap()
        .captures(&frame_html)
        .and_then(|c| c.get(1))
        .map(|m| m.as_str().to_string())
        .unwrap_or_else(|| "1".into());
    let form: HashMap<&str, &str> = [
        ("action", "downprocess"),
        ("websignkey", ajaxdata.as_str()),
        ("signs", ajaxdata.as_str()),
        ("sign", sign.as_str()),
        ("websign", ""),
        ("kd", kd.as_str()),
        ("ves", "1"),
    ]
    .into_iter()
    .collect();
    for endpoint in ajax_endpoints(&frame_html, &file_id, share) {
        let value = match post_json(client, &endpoint, &form, &frame_url).await {
            Ok(v) => v,
            Err(_) => continue,
        };
        if value.get("zt").and_then(Value::as_i64) != Some(1) {
            continue;
        }
        let Ok(redirect) = redirect_url(&value) else {
            continue;
        };
        if let Ok(result) = follow_redirect(client, &redirect, &frame_url).await {
            return Ok(result);
        }
    }
    Err(Error::Lanzou("蓝奏云接口未返回有效下载链接".into()))
}

async fn follow_redirect(
    client: &reqwest::Client,
    redirect: &str,
    referer: &str,
) -> Result<(String, Option<String>)> {
    let mut current = redirect.to_string();
    for _ in 0..4 {
        let mut response = client
            .get(&current)
            .header("Referer", referer)
            .send()
            .await?;
        let final_url = response.url().to_string();
        if response.status().is_redirection() {
            current = final_url;
            continue;
        }
        if !response.status().is_success() {
            return Err(Error::Lanzou(format!(
                "下载重定向失败: HTTP {}",
                response.status()
            )));
        }
        // 只读文件头判断是否为验证页；签名直链 /file/<token> 没有扩展名，
        // 不能因路径不以 .exe/.apk 结尾就把真实文件误判为验证页。
        let mut preview = Vec::new();
        while preview.len() < 1024 {
            let Some(chunk) = response.chunk().await? else {
                break;
            };
            preview.extend_from_slice(&chunk);
        }
        let text = String::from_utf8_lossy(&preview);
        if let Some(arg) = acw_arg1(&text) {
            client
                .get(&current)
                .header("Referer", referer)
                .query(&[("acw_sc__v2", acw_cookie(&arg))])
                .send()
                .await?
                .error_for_status_ref()?;
            current = final_url;
            continue;
        }
        if is_download_url(&current) || is_signed_download_url(&current) {
            return Ok((current, Some(referer.to_string())));
        }
        return Err(Error::Lanzou("蓝奏云返回验证页, 无法自动获取直链".into()));
    }
    Err(Error::Lanzou("蓝奏云重定向次数过多".into()))
}

async fn get(client: &reqwest::Client, url: &str, referer: &str) -> Result<String> {
    let response = client.get(url).header("Referer", referer).send().await?;
    if !response.status().is_success() {
        return Err(Error::Lanzou(format!(
            "页面请求失败: HTTP {}",
            response.status()
        )));
    }
    Ok(response.text().await?)
}

async fn post_json(
    client: &reqwest::Client,
    endpoint: &str,
    form: &HashMap<&str, &str>,
    referer: &str,
) -> Result<Value> {
    let response = client
        .post(endpoint)
        .header("Referer", referer)
        .form(form)
        .send()
        .await?;
    if !response.status().is_success() {
        return Err(Error::Lanzou(format!(
            "蓝奏云接口返回 HTTP {}",
            response.status()
        )));
    }
    Ok(response.json().await?)
}

fn share_hosts(input: &str) -> Vec<String> {
    let Ok(url) = Url::parse(input) else {
        return vec![input.to_string()];
    };
    let Some(host) = url.host_str() else {
        return vec![input.to_string()];
    };
    // www 主机只加固定兜底，不臆造其它子域前缀。
    let mut output = vec![input.to_string()];
    if host.starts_with("www.") {
        let mut fallback = url.clone();
        fallback.set_host(Some("www.lanzoui.com")).ok();
        if fallback.as_str() != input {
            output.push(fallback.to_string());
        }
        return output;
    }
    // 形如 <前缀>.lanzouX.com：<前缀> 原样保留，域名部分在各官方别名间轮换，
    // 末位加 www.lanzoui.com 兜底（与 ZLC 实测一致）。
    let parts: Vec<_> = host.split('.').collect();
    if parts.len() >= 3 && HOSTS.contains(&parts[parts.len() - 2]) {
        let prefix = parts[..parts.len() - 2].join(".");
        for alias in HOSTS {
            let mut candidate = url.clone();
            candidate
                .set_host(Some(&format!("{prefix}.{alias}.com")))
                .ok();
            let candidate = candidate.to_string();
            if candidate != input && !output.contains(&candidate) {
                output.push(candidate);
            }
        }
        let mut fallback = url.clone();
        fallback.set_host(Some("www.lanzoui.com")).ok();
        let fallback = fallback.to_string();
        if !output.contains(&fallback) {
            output.push(fallback);
        }
    }
    output
}

fn absolute(base: &str, value: &str) -> Result<String> {
    Ok(Url::parse(base)
        .map_err(|_| Error::Lanzou("链接无效".into()))?
        .join(value)
        .map_err(|_| Error::Lanzou("下载帧地址无效".into()))?
        .to_string())
}

fn ajax_endpoints(html: &str, id: &str, share: &str) -> Vec<String> {
    let mut output = Vec::new();
    let re = Regex::new(r#"(?is)var\s+domain[12]\s*=\s*['"]([^'"]+ajaxfile\.php\?file=\d+)['"]"#)
        .unwrap();
    for capture in re.captures_iter(html) {
        let endpoint = capture.get(1).unwrap().as_str();
        if !output.contains(&endpoint.to_string()) {
            output.push(endpoint.to_string());
        }
    }
    let legacy = format!(
        "https://{}/ajaxfile.php?file={id}",
        Url::parse(share).unwrap().host_str().unwrap()
    );
    output.push(legacy);
    output
}

fn password_form<'a>(id: &'a str, sign: &'a str, password: &'a str) -> HashMap<&'a str, &'a str> {
    [
        ("action", "downprocess"),
        ("file_id", id),
        ("p", password),
        ("sign", sign),
        ("websignkey", sign),
        ("websign", ""),
        ("kd", "1"),
        ("ves", "1"),
    ]
    .into_iter()
    .collect()
}

fn file_id(html: &str) -> Option<String> {
    Regex::new(r"ajaxfile\.php\?file=(\d+)")
        .unwrap()
        .captures(html)?
        .get(1)
        .map(|m| m.as_str().to_string())
}
fn last_nonempty(html: &str, name: &str) -> Option<String> {
    Regex::new(&format!(r#"(?s)var\s+{name}\s*=\s*['"]([^'"]*)['"]"#))
        .ok()?
        .captures_iter(html)
        .filter_map(|c| c.get(1))
        .map(|m| m.as_str().to_string())
        .find(|v| !v.is_empty())
}
fn is_password_share(html: &str) -> bool {
    (html.contains("passwddiv")
        || html.contains("passwdinput")
        || html.contains("id='pwd'")
        || html.contains("id=\"pwd\""))
        && !Regex::new(r#"(?is)<iframe[^>]+src=["'][^"']*/fn"#)
            .unwrap()
            .is_match(html)
}
fn share_api(html: &str, id: &str) -> Option<String> {
    Regex::new(r#"(?is)url\s*:\s*['"]([^'"]+ajaxfile\.php\?file=\d+)['"]"#)
        .unwrap()
        .captures(html)
        .and_then(|c| c.get(1))
        .map(|m| m.as_str().to_string())
        .or_else(|| {
            Some(format!(
                "https://apifile.woozooo.com/ajaxfile.php?file={id}"
            ))
        })
}
fn redirect_url(value: &Value) -> Result<String> {
    let dom = value
        .get("dom")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| Error::Lanzou("接口缺少下载域名".into()))?;
    let token = value
        .get("url")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| Error::Lanzou("接口缺少下载令牌".into()))?;
    Ok(format!(
        "{}/file/{}",
        dom.trim_end_matches('/'),
        token.trim_start_matches('/')
    ))
}
fn is_download_url(url: &str) -> bool {
    let path = Url::parse(url)
        .ok()
        .map(|u| u.path().to_string())
        .unwrap_or_default();
    [".apk", ".exe", ".zip", ".msi", ".7z"]
        .iter()
        .any(|extension| path.to_ascii_lowercase().ends_with(extension))
}
fn is_signed_download_url(url: &str) -> bool {
    Url::parse(url)
        .map(|url| url.path().starts_with("/file/") && url.query().is_some())
        .unwrap_or(false)
}

fn acw_arg1(html: &str) -> Option<String> {
    Regex::new(r#"(?s)var\s+arg1\s*=\s*['"]([^'"]+)['"]"#)
        .ok()?
        .captures(html)?
        .get(1)
        .map(|m| m.as_str().to_string())
}
/// 蓝奏 acw_sc__v2 质询的标准解法：先按固定置换表打乱 arg1（unsbox），
/// 再按 16 进制逐字节与掩码异或（hexXor）。输入是 40 位十六进制串。
fn acw_cookie(arg1: &str) -> String {
    const POS: [usize; 40] = [
        15, 35, 29, 24, 33, 16, 1, 38, 10, 9, 19, 31, 40, 27, 22, 23, 25, 13, 6, 11, 39, 18, 20, 8,
        14, 21, 32, 26, 2, 30, 7, 4, 17, 5, 3, 28, 34, 37, 12, 36,
    ];
    const MASK: &str = "3000176000856006061501533003690027800375";
    let chars: Vec<char> = arg1.chars().collect();
    if chars.len() < POS.len() {
        return String::new();
    }
    let mut boxed = ['0'; 40];
    for (i, &position) in POS.iter().enumerate() {
        boxed[position - 1] = chars[i];
    }
    let unboxed: String = boxed.into_iter().collect();
    let mut result = String::with_capacity(40);
    let mut index = 0;
    while index + 1 < unboxed.len() && index + 1 < MASK.len() {
        let a = u8::from_str_radix(&unboxed[index..index + 2], 16).unwrap_or(0);
        let b = u8::from_str_radix(&MASK[index..index + 2], 16).unwrap_or(0);
        result.push_str(&format!("{:02x}", a ^ b));
        index += 2;
    }
    result
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn signed_file_url_without_extension_is_a_download() {
        assert!(is_signed_download_url(
            "https://developer4.lanrar.com/file/?signed-token"
        ));
        assert!(!is_signed_download_url(
            "https://developer4.lanrar.com/file/"
        ));
        assert!(!is_signed_download_url("https://example.com/page?token=1"));
    }

    #[test]
    fn aliases_preserve_original_first() {
        let hosts = share_hosts("https://wwapb.lanzout.com/iABC123");
        assert_eq!(hosts[0], "https://wwapb.lanzout.com/iABC123");
        assert!(hosts.contains(&"https://wwapb.lanzoui.com/iABC123".into()));
        assert_eq!(
            hosts.len(),
            hosts.iter().collect::<std::collections::HashSet<_>>().len()
        );
    }
    #[test]
    fn www_host_is_not_given_invented_subdomain() {
        assert_eq!(share_hosts("https://www.lanzout.com/iABC").len(), 2);
    }
    #[test]
    fn signature_uses_last_nonempty_declaration() {
        assert_eq!(
            last_nonempty("var isngis=''; var isngis='REAL';", "isngis").as_deref(),
            Some("REAL")
        );
    }
    #[test]
    fn declared_api_hosts_precede_legacy() {
        let html = "var domain1='https://apifile.woozooo.com/ajaxfile.php?file=42'; var domain2='https://apifile.lanzouw.com/ajaxfile.php?file=42';";
        let endpoints = ajax_endpoints(html, "42", "https://wwapb.lanzout.com/x");
        assert_eq!(
            endpoints[0],
            "https://apifile.woozooo.com/ajaxfile.php?file=42"
        );
        assert_eq!(
            endpoints[2],
            "https://wwapb.lanzout.com/ajaxfile.php?file=42"
        );
    }
    #[test]
    fn acw_cookie_matches_known_algorithm() {
        // 全 0 输入经 unsbox 仍为全 0，hexXor 后应等于掩码本身。
        assert_eq!(
            acw_cookie(&"0".repeat(40)),
            "3000176000856006061501533003690027800375"
        );
        // 过短输入直接拒绝，避免服务端签发无效 cookie。
        assert_eq!(acw_cookie("A"), "");
    }
    #[test]
    fn rejects_non_lanzou_host() {
        assert!(block_on_resolve("https://example.com/x", None).is_err());
    }
}
