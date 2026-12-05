using System.Text.Json;

namespace ZKit.Demo.Core;

/// <summary>
/// 宿主私有配置：Client ID / 更新仓库 / 作者 / 收款链接。
/// 从程序目录的 host-config.json 读取（该文件不入库），example 模板随源码提供。
/// </summary>
public sealed class HostConfig
{
    public string ClientId { get; set; } = "";
    public string UpdateOwner { get; set; } = "";
    public string UpdateRepo { get; set; } = "";
    public string Author { get; set; } = "";
    public string GitHubUrl { get; set; } = "";
    public string WechatLink { get; set; } = "";
    public string AlipayLink { get; set; } = "";

    private static HostConfig? _current;

    public static HostConfig Current => _current ??= Load();

    private static HostConfig Load()
    {
        try
        {
            var path = Path.Combine(AppContext.BaseDirectory, "host-config.json");
            if (File.Exists(path))
                return JsonSerializer.Deserialize<HostConfig>(File.ReadAllText(path)) ?? new HostConfig();
        }
        catch { }
        return new HostConfig();
    }
}
