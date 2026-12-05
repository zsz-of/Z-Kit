using Microsoft.UI.Xaml.Media.Imaging;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>宿主 Demo 配置：作者、仓库、图标与更新源由软件传入，组件不内置。</summary>
public static class DemoHostConfig
{
    public const string AppName = "ZKit";
    public const string Author = "zsz";
    public const string Version = "0.1.0";
    public const string GitHubUrl = "https://github.com/zsz-of/ZKit";
    public static readonly UpdateSource UpdateSource = new("zsz-of", "ZKit");

    /// <summary>生成示例图标（宿主可替换为自己的浅色/深色图片资源）。</summary>
    public static AboutConfig CreateAboutConfig()
    {
        // 使用内嵌的 app.ico 作为两张示例图标；宿主可替换为浅色/深色专用资源。
        var light = new BitmapImage { UriSource = new Uri("ms-appx:///Assets/about_icon_light.png") };
        var dark = new BitmapImage { UriSource = new Uri("ms-appx:///Assets/about_icon_dark.png") };
        return new AboutConfig(
            AppName, Author, Version, GitHubUrl,
            "以 Rust 为核心真源的跨平台组件示例。",
            new[] { new AboutLink("Releases", $"{GitHubUrl}/releases") },
            new AboutIcon(AboutIconShape.RoundedSquare, light, dark));
    }
}
