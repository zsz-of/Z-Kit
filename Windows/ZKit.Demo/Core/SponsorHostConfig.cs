namespace ZKit.Demo.Core;

/// <summary>
/// 宿主 Demo 的赞助配置：链接由软件传入，组件本身不内置任何收款信息。
/// </summary>
public static class SponsorHostConfig
{
    /// <summary>每 N 次冷启动弹一次赞助提醒（宿主可通过 SponsorState.Configure 修改）。</summary>
    public const int RemindEveryNLaunches = 5;

    public const string Disclaimer =
        "感谢你的支持。\n\n" +
        "1. 赞助完全自愿，属于对开发者的无偿支持，不构成商品、服务或会员购买。\n" +
        "2. 赞助款项一经支付不予退还。\n" +
        "3. 不得以软件后续出现问题、功能缺失或兼容性变化为由要求退款。\n" +
        "4. 本软件按「现状」提供，不提供任何明示或默示担保。\n\n" +
        "继续即表示你已理解并同意以上内容。";

    public static SponsorConfig CreateSponsorConfig() => new(
        new[]
        {
            new SponsorMethod("微信",
                "wxp://f2f0jxTxKPAA_gbxBfWEiVO5BkK-275g2hUBU4cdDJNiwrZ5EIsM0hhZ2SA5GK2RXYn7",
                Hint: "微信扫一扫，或长按识别二维码"),
            new SponsorMethod("支付宝",
                "https://qr.alipay.com/fkx11041w0pjbbnivcyli91",
                Hint: "支付宝扫一扫"),
        },
        Disclaimer);

    /// <summary>启动提醒文案。</summary>
    public const string ReminderMessage =
        "ZKit 是免费开源项目。若它对你有帮助，是否愿意赞助支持开发者？";
}
