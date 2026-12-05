using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>更新页：检查 Release、SHA-256 校验、静默安装并重启应用（Fluent Design）。</summary>
public sealed partial class UpdatePage : Page
{
    private readonly ZKitRepository _repository = new();
    private readonly StackPanel _root = new();
    private readonly StackPanel _details = new() { Spacing = FluentUi.SpaceMd };
    private readonly InfoBar _status = FluentUi.StatusBar();
    private readonly ProgressBar _busyBar = new() { IsIndeterminate = true, Visibility = Visibility.Collapsed };
    private ZKitRepository.Update? _update;

    public UpdatePage()
    {
        InitializeComponent();
        Padding = new Thickness(36);
        Content = new ScrollViewer
        {
            Content = _root,
            HorizontalScrollMode = ScrollMode.Disabled,
            VerticalScrollBarVisibility = ScrollBarVisibility.Auto,
        };
        _root.Spacing = FluentUi.SpaceLg;

        _root.Children.Add(FluentUi.Title("应用更新"));
        _root.Children.Add(FluentUi.Subtitle("从 GitHub Release 获取匹配当前平台的安装包，校验 SHA-256 后安装"));
        _root.Children.Add(_status);
        _root.Children.Add(_busyBar);

        var check = FluentUi.AccentButton("检查更新");
        check.Click += async (_, _) => await SafeAsync(CheckAsync);
        _root.Children.Add(check);
        _root.Children.Add(_details);
    }

    private async Task SafeAsync(Func<Task> action)
    {
        try { await action(); }
        catch (Exception ex)
        {
            FluentUi.ShowStatus(_status, $"{ex.GetType().Name}：{ex.Message}", true);
            _busyBar.Visibility = Visibility.Collapsed;
        }
    }

    private void SetBusy(bool busy) => _busyBar.Visibility = busy ? Visibility.Visible : Visibility.Collapsed;

    private async Task CheckAsync()
    {
        SetBusy(true);
        FluentUi.ShowStatus(_status, "正在检查更新…", false);
        try
        {
            _update = await Task.Run(() => _repository.CheckUpdate());
            _details.Children.Clear();
            if (_update is null)
            {
                FluentUi.ShowStatus(_status, "当前已是最新版本", false);
                return;
            }

            FluentUi.ShowStatus(_status, $"发现新版本 {_update.Version}", false);
            var panel = new StackPanel { Spacing = FluentUi.SpaceMd };
            panel.Children.Add(FluentUi.Body($"版本 {_update.Version}"));
            panel.Children.Add(FluentUi.Caption("更新说明"));
            panel.Children.Add(FluentUi.Body(string.IsNullOrWhiteSpace(_update.Notes) ? "暂无更新说明" : _update.Notes));

            var github = FluentUi.AccentButton("从 GitHub 下载并安装");
            github.Click += async (_, _) => await SafeAsync(() => DownloadAndInstallAsync(false));
            panel.Children.Add(github);

            if (!string.IsNullOrWhiteSpace(_update.LanzouUrl))
            {
                var lanzou = new Button { Content = "从蓝奏云下载并安装（加速）" };
                lanzou.Click += async (_, _) => await SafeAsync(() => DownloadAndInstallAsync(true));
                panel.Children.Add(lanzou);
            }
            _details.Children.Add(FluentUi.Card(panel));
        }
        finally
        {
            SetBusy(false);
        }
    }

    private async Task DownloadAndInstallAsync(bool preferLanzou)
    {
        if (_update is null) return;
        SetBusy(true);
        FluentUi.ShowStatus(_status, "正在下载并校验 SHA-256…", false);
        try
        {
            var destination = Path.Combine(ZKitRepository.CacheDir, $"update_{_update.Version}.exe");
            var downloaded = await Task.Run(() => _repository.DownloadUpdate(_update, destination, preferLanzou));
            FluentUi.ShowStatus(_status, "已通过完整性校验，正在请求安装…", false);
            var result = await Installer.InstallAsync(downloaded);
            FluentUi.ShowStatus(_status, result, false);
        }
        catch (Exception ex)
        {
            FluentUi.ShowStatus(_status, $"安装失败：{ex.Message}", true);
        }
        finally
        {
            SetBusy(false);
        }
    }
}
