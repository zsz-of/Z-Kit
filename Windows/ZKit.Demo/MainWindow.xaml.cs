using Microsoft.UI;
using Microsoft.UI.Windowing;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using System.Runtime.InteropServices;
using Windows.Graphics;
using ZKit.Demo.Views;

namespace ZKit.Demo;

public sealed partial class MainWindow : Window
{
    [DllImport("user32.dll")]
    private static extern uint GetDpiForWindow(IntPtr hWnd);

    public MainWindow()
    {
        InitializeComponent();
        SystemBackdrop = new MicaBackdrop();
        // 标题栏一体化：隐藏系统灰条，用 TitleBar 控件作为拖拽区。
        ExtendsContentIntoTitleBar = true;
        SetTitleBar(AppTitleBar);
        SizeWindow();
        // 控件树尚未完成时设置 SelectedItem 会触发原生层导航崩溃，
        // 因此推迟到窗口激活之后再初始化选中项。
        Activated += MainWindow_Activated;
    }

    /// <summary>按 Fluent 窗口尺寸规则设置初始大小，并换算物理像素以适配 DPI。</summary>
    private void SizeWindow()
    {
        const double widthDip = 1100;
        const double heightDip = 760;
        var hwnd = Win32Interop.GetWindowFromWindowId(AppWindow.Id);
        var scale = GetDpiForWindow(hwnd) / 96.0;
        if (scale <= 0) scale = 1;
        AppWindow.Resize(new SizeInt32((int)(widthDip * scale), (int)(heightDip * scale)));
    }

    private void MainWindow_Activated(object sender, WindowActivatedEventArgs e)
    {
        Activated -= MainWindow_Activated;
        NavView.SelectedItem = NavView.MenuItems[0];
    }

    private void AppTitleBar_BackRequested(TitleBar sender, object args)
    {
        if (ContentFrame.CanGoBack) ContentFrame.GoBack();
    }

    private void AppTitleBar_PaneToggleRequested(TitleBar sender, object args)
    {
        NavView.IsPaneOpen = !NavView.IsPaneOpen;
    }

    private void NavView_SelectionChanged(NavigationView sender, NavigationViewSelectionChangedEventArgs args)
    {
        if (args.SelectedItem is not NavigationViewItem item) return;
        var tag = item.Tag?.ToString();
        var pageType = tag switch
        {
            "backup" => typeof(BackupPage),
            "update" => typeof(UpdatePage),
            _ => typeof(LoginPage),
        };
        if (ContentFrame.CurrentSourcePageType == pageType) return;
        ContentFrame.Navigate(pageType);
    }
}
