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

    protected override void OnLaunched(LaunchActivatedEventArgs args)
    {
        _window = new MainWindow();
        CurrentWindow = _window;
        _window.Activate();
    }
}
