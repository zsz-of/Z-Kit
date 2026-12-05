using Microsoft.UI;
using Microsoft.UI.Windowing;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using System.Runtime.InteropServices;
using Windows.Graphics;
using WinRT.Interop;
using ZKit.Demo.Core;
using ZKit.Demo.Views;

namespace ZKit.Demo;

public sealed partial class MainWindow : Window
{
    // 设计尺寸（有效像素 epx）：容纳返回 + 侧栏开关 + 图标 + 标题 + 拖拽区 + 三个系统按钮。
    private const double MinWidthEpx = 480;
    private const double MinHeightEpx = 320;
    private const double BaseDpi = 96.0;
    private const uint WM_GETMINMAXINFO = 0x0024;
    private const uint WM_DPICHANGED = 0x02E0;

    [StructLayout(LayoutKind.Sequential)]
    private struct POINT { public int X; public int Y; }

    [StructLayout(LayoutKind.Sequential)]
    private struct MINMAXINFO
    {
        public POINT ptReserved;
        public POINT ptMaxSize;
        public POINT ptMaxPosition;
        public POINT ptMinTrackSize;
        public POINT ptMaxTrackSize;
    }

    private delegate int SubclassProc(IntPtr hWnd, uint msg, IntPtr wParam,
        IntPtr lParam, IntPtr uIdSubclass, IntPtr dwRefData);

    // 必须是存活的实例字段，防止被 GC 回收后触发访问违例。
    private SubclassProc _subclassProc = null!;
    private int _minWidthPx, _minHeightPx;

    [DllImport("user32.dll")]
    private static extern uint GetDpiForWindow(IntPtr hWnd);

    [DllImport("comctl32.dll", SetLastError = true)]
    private static extern bool SetWindowSubclass(IntPtr hWnd, SubclassProc proc,
        IntPtr uIdSubclass, IntPtr dwRefData);

    [DllImport("comctl32.dll")]
    private static extern int DefSubclassProc(IntPtr hWnd, uint msg,
        IntPtr wParam, IntPtr lParam);

    public MainWindow()
    {
        InitializeComponent();
        // 标题栏一体化：隐藏系统灰条，TitleBar 控件成为拖拽区。
        ExtendsContentIntoTitleBar = true;
        SetTitleBar(AppTitleBar);
        // 任务栏 / Alt-Tab 图标（与标题栏图标分开设置）。
        AppWindow.SetIcon("Assets/app.ico");
        SizeWindow();

        // DPI 感知的最小窗口尺寸：拦截 WM_GETMINMAXINFO，跨屏 DPI 变化时重算。
        IntPtr hwnd = WindowNative.GetWindowHandle(this);
        RecomputeMinSize(hwnd);
        _subclassProc = OnSubclass;
        SetWindowSubclass(hwnd, _subclassProc, IntPtr.Zero, IntPtr.Zero);

        // 控件树尚未完成时设置 SelectedItem 会触发原生层导航崩溃，推迟到窗口激活之后。
        Activated += MainWindow_Activated;

        // 赞助提醒：宿主配置间隔，冷启动计数，达到间隔时弹窗询问。
        SponsorState.Configure(SponsorHostConfig.RemindEveryNLaunches);
        SponsorState.OnLaunch();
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

    private void RecomputeMinSize(IntPtr hwnd)
    {
        double scale = GetDpiForWindow(hwnd) / BaseDpi;
        if (scale <= 0) scale = 1;
        _minWidthPx = (int)Math.Ceiling(MinWidthEpx * scale);
        _minHeightPx = (int)Math.Ceiling(MinHeightEpx * scale);
    }

    private int OnSubclass(IntPtr hWnd, uint msg, IntPtr wParam, IntPtr lParam,
                           IntPtr uIdSubclass, IntPtr dwRefData)
    {
        if (msg == WM_DPICHANGED)
        {
            RecomputeMinSize(hWnd);
        }
        else if (msg == WM_GETMINMAXINFO)
        {
            var mmi = Marshal.PtrToStructure<MINMAXINFO>(lParam);
            mmi.ptMinTrackSize = new POINT { X = _minWidthPx, Y = _minHeightPx };
            Marshal.StructureToPtr(mmi, lParam, false);
            return 0;
        }
        return DefSubclassProc(hWnd, msg, wParam, lParam);
    }

    private void MainWindow_Activated(object sender, WindowActivatedEventArgs e)
    {
        Activated -= MainWindow_Activated;
        NavView.SelectedItem = NavView.MenuItems[0];

        // 启动提醒延迟到 UI 空闲后展示，异常统一捕获，避免 stowed exception 杀进程。
        if (SponsorState.ConsumePending())
            DispatcherQueue.TryEnqueue(() => _ = SafeShowSponsorReminderAsync());
    }

    private async Task SafeShowSponsorReminderAsync()
    {
        try
        {
            // 等窗口激活与首帧布局完成后再弹，避免在 Activated 回调里触发 XAML 焦点重入。
            await Task.Delay(700);
            var root = RootGrid.XamlRoot;
            if (root is null) return;
            var go = await SponsorReminder.ShowAsync(root);
            if (go) SelectMenuItem("sponsor");
        }
        catch (Exception)
        {
            // 提醒失败不影响主流程。
        }
    }

    private void NavView_DisplayModeChanged(NavigationView sender,
        NavigationViewDisplayModeChangedEventArgs args)
    {
        // Top 模式没有可切换的左侧窗格，自动隐藏窗格开关。
        AppTitleBar.IsPaneToggleButtonVisible =
            sender.PaneDisplayMode != NavigationViewPaneDisplayMode.Top;
    }

    /// <summary>供 App/页面按标签选择导航项。</summary>
    public void SelectMenuItem(string tag)
    {
        var item = NavView.MenuItems
            .OfType<NavigationViewItem>()
            .FirstOrDefault(i => i.Tag?.ToString() == tag);
        if (item is not null) NavView.SelectedItem = item;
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
            "sponsor" => typeof(SponsorPage),
            _ => typeof(LoginPage),
        };
        if (ContentFrame.CurrentSourcePageType == pageType) return;
        ContentFrame.Navigate(pageType);
    }
}
