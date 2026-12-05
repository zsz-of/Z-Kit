using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;

namespace ZKit.Demo;

public partial class App : Application
{
    private Window? _window;

    public App()
    {
        InitializeComponent();
    }

    public static Window? CurrentWindow { get; private set; }

    /// <summary>供页面请求导航到指定标签（如赞助页）。</summary>
    public static void NavigateTo(string tag)
    {
        if (CurrentWindow is MainWindow main) main.SelectMenuItem(tag);
    }

    protected override void OnLaunched(LaunchActivatedEventArgs args)
    {
        _window = new MainWindow();
        CurrentWindow = _window;
        _window.Activate();
    }
}
