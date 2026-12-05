using Microsoft.UI;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;

namespace ZKit.Demo.Views;

/// <summary>
/// Fluent Design 共享构件：主题画刷、卡片、标题、状态条。
/// 所有颜色取自系统 ThemeResource 画刷，遵循深浅色与高对比度。
/// </summary>
internal static class FluentUi
{
    public const double SpaceXs = 8;
    public const double SpaceSm = 16;
    public const double SpaceMd = 24;
    public const double SpaceLg = 32;
    public const double SpaceXl = 48;

    /// <summary>按语义键取系统主题画刷，缺失时回退到透明而非硬编码颜色。</summary>
    public static Brush Brush(string key) =>
        Application.Current.Resources.TryGetValue(key, out var value) && value is Brush brush
            ? brush
            : new SolidColorBrush(Colors.Transparent);

    public static TextBlock Title(string text) => new()
    {
        Text = text,
        FontSize = 28,
        FontWeight = Microsoft.UI.Text.FontWeights.SemiBold,
        Foreground = Brush("TextFillColorPrimaryBrush"),
    };

    public static TextBlock Subtitle(string text) => new()
    {
        Text = text,
        FontSize = 14,
        TextWrapping = TextWrapping.Wrap,
        Foreground = Brush("TextFillColorSecondaryBrush"),
    };

    public static TextBlock Body(string text) => new()
    {
        Text = text,
        FontSize = 14,
        TextWrapping = TextWrapping.Wrap,
        Foreground = Brush("TextFillColorPrimaryBrush"),
    };

    public static TextBlock Caption(string text) => new()
    {
        Text = text,
        FontSize = 12,
        TextWrapping = TextWrapping.Wrap,
        Foreground = Brush("TextFillColorSecondaryBrush"),
    };

    /// <summary>SDF 卡片：tonal 背景 + 描边 + 8 圆角，作为区块容器。</summary>
    public static Border Card(UIElement content, double padding = SpaceLg) => new()
    {
        Background = Brush("CardBackgroundFillColorDefaultBrush"),
        BorderBrush = Brush("CardStrokeColorDefaultBrush"),
        BorderThickness = new Thickness(1),
        CornerRadius = new CornerRadius(8),
        Padding = new Thickness(padding),
        Child = content,
    };

    /// <summary>主操作按钮（强调色填充）。</summary>
    public static Button AccentButton(string content)
    {
        var button = new Button { Content = content };
        button.Background = Brush("AccentFillColorDefaultBrush");
        button.Foreground = Brush("TextOnAccentFillColorPrimaryBrush");
        return button;
    }

    /// <summary>内联状态条：用 InfoBar 承载成功/错误提示，替代阻塞式弹窗。</summary>
    public static InfoBar StatusBar() => new()
    {
        IsOpen = false,
        Severity = InfoBarSeverity.Informational,
        IsClosable = true,
    };

    public static void ShowStatus(InfoBar bar, string message, bool isError)
    {
        if (string.IsNullOrWhiteSpace(message))
        {
            bar.IsOpen = false;
            return;
        }
        bar.Severity = isError ? InfoBarSeverity.Error : InfoBarSeverity.Success;
        bar.Message = message;
        bar.IsOpen = true;
    }
}
