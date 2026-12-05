namespace ZKit.Demo.Core;

/// <summary>单个赞助方式。链接由宿主软件传入，组件不内置收款信息。</summary>
public sealed record SponsorMethod(
    string Label,
    string Link,
    string? DirectUrl = null,
    string Hint = "");

/// <summary>赞助配置：支持 1 个或多个方式。</summary>
public sealed class SponsorConfig
{
    public IReadOnlyList<SponsorMethod> Methods { get; }
    public string Disclaimer { get; }

    public SponsorConfig(IReadOnlyList<SponsorMethod> methods, string disclaimer)
    {
        if (methods is null || methods.Count == 0)
            throw new ArgumentException("赞助配置至少需要一个方式", nameof(methods));
        Methods = methods;
        Disclaimer = disclaimer;
    }
}

public static class SponsorLinks
{
    /// <summary>由宿主传入的支付宝收款链接构造 deep link；二维码内容仍用原始 link。</summary>
    public static string AlipayDirectUrl(string link) =>
        $"alipays://platformapi/startapp?appId=20000067&url={Uri.EscapeDataString(link)}";
}
