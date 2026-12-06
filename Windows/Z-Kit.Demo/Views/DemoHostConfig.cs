using Microsoft.UI.Xaml.Media.Imaging;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>宿主 Demo 配置：来自 host-config.json（不入库），组件不内置任何账户信息。</summary>
public static class DemoHostConfig
{
    private static HostConfig Cfg => HostConfig.Current;

    public static string AppName => "Z-Kit";
    public static string Author => string.IsNullOrWhiteSpace(Cfg.Author) ? "YOUR_NAME" : Cfg.Author;
    public static string Version => "0.2.3";
    public static string GitHubUrl => string.IsNullOrWhiteSpace(Cfg.GitHubUrl)
        ? "https://github.com/YOUR_OWNER/YOUR_REPO" : Cfg.GitHubUrl;

    public static UpdateSource UpdateSource => new(Cfg.UpdateOwner, Cfg.UpdateRepo);

    public static AboutConfig CreateAboutConfig()
    {
        var light = new BitmapImage { UriSource = new Uri("ms-appx:///Assets/about_icon_light.png") };
        var dark = new BitmapImage { UriSource = new Uri("ms-appx:///Assets/about_icon_dark.png") };
        return new AboutConfig(
            AppName, Author, Version, GitHubUrl,
            "以 Rust 为核心真源的跨平台组件示例。",
            new[] { new AboutLink("Releases", $"{GitHubUrl}/releases") },
            new AboutIcon(AboutIconShape.RoundedSquare, light, dark));
    }
}
