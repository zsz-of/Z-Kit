using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>
/// 赞助配置由宿主 host-config.json 提供（不入库），组件不内置任何收款信息。
/// </summary>
public static class SponsorHostConfig
{
    public const int RemindEveryNLaunches = 5;

    public const string Disclaimer =
        "感谢你的支持。\n\n" +
        "1. 赞助完全自愿，属于对开发者的无偿支持，不构成商品、服务或会员购买。\n" +
        "2. 赞助款项一经支付不予退还。\n" +
        "3. 不得以软件后续出现问题、功能缺失或兼容性变化为由要求退款。\n" +
        "4. 本软件按「现状」提供，不提供任何明示或默示担保。\n\n" +
        "继续即表示你已理解并同意以上内容。";

    public static SponsorConfig CreateSponsorConfig()
    {
        var cfg = HostConfig.Current;
        var methods = new List<SponsorMethod>();
        if (!string.IsNullOrWhiteSpace(cfg.WechatLink))
            methods.Add(new SponsorMethod("微信", cfg.WechatLink, Hint: "微信扫一扫"));
        if (!string.IsNullOrWhiteSpace(cfg.AlipayLink))
            methods.Add(new SponsorMethod("支付宝", cfg.AlipayLink, Hint: "支付宝扫一扫"));
        if (methods.Count == 0)
            methods.Add(new SponsorMethod("赞助", "", Hint: "请在 host-config.json 中配置收款链接"));
        return new SponsorConfig(methods, Disclaimer);
    }

    public const string ReminderMessage =
        "Z-Kit 是免费开源项目。若它对你有帮助，是否愿意赞助支持开发者？";
}
