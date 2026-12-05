using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>
/// 关于页：顶部图标（形状/深浅色由宿主配置）、作者/GitHub/自定义内容，
/// 并内置检查更新与 GitHub / 蓝奏云双渠道下载安装。
/// </summary>
public sealed partial class AboutPage : Page
{
    private readonly ZKitRepository _repository = new();
    private readonly AboutConfig _config = DemoHostConfig.CreateAboutConfig();
    private ZKitRepository.Update? _update;

    public AboutPage()
    {
        InitializeComponent();
        RenderAbout();
        CheckButton.Click += async (_, _) => await SafeAsync(CheckAsync);
        GithubButton.Click += async (_, _) => await SafeAsync(() => DownloadAndInstallAsync(false));
        LanzouButton.Click += async (_, _) => await SafeAsync(() => DownloadAndInstallAsync(true));
        GitHubLink.Click += (_, _) => Installer.OpenUrl(_config.GitHubUrl);

        // 自动检查更新：进入关于页即检查一次。
        _ = SafeAsync(CheckAsync);
    }

    private void RenderAbout()
    {
        AppNameText.Text = _config.AppName;
        VersionText.Text = $"版本 {_config.Version}";
        AuthorText.Text = $"开发者：{_config.Author}";
        DescriptionText.Text = _config.Description;
        GitHubLink.Content = _config.GitHubUrl;

        foreach (var link in _config.Links)
        {
            var button = new HyperlinkButton { Content = link.Label, Tag = link.Url };
            button.Click += (s, args) =>
            {
                if (s is HyperlinkButton b && b.Tag is string url) Installer.OpenUrl(url);
            };
            LinksPanel.Children.Add(button);
        }

        var icon = _config.Icon;
        if (icon is null) return;
        var dark = Application.Current.RequestedTheme == ApplicationTheme.Dark;
        AppIcon.Source = dark ? icon.Dark : icon.Light;
        IconHost.Visibility = Visibility.Visible;
        IconHost.CornerRadius = icon.Shape switch
        {
            AboutIconShape.Circle => new CornerRadius(44),
            AboutIconShape.RoundedSquare => new CornerRadius(16),
            _ => new CornerRadius(0),
        };
        IconHost.Background = icon.Shape == AboutIconShape.None
            ? null
            : new SolidColorBrush(Microsoft.UI.Colors.Transparent);
        AppIcon.Visibility = Visibility.Visible;
    }

    private void SetStatus(string message, bool isError)
    {
        if (string.IsNullOrWhiteSpace(message)) { Status.IsOpen = false; return; }
        Status.Severity = isError ? InfoBarSeverity.Error : InfoBarSeverity.Success;
        Status.Message = message;
        Status.IsOpen = true;
    }

    private void SetBusy(bool busy) => BusyBar.Visibility = busy ? Visibility.Visible : Visibility.Collapsed;

    private async Task SafeAsync(Func<Task> action)
    {
        try { await action(); }
        catch (Exception ex)
        {
            SetBusy(false);
            SetStatus($"{ex.GetType().Name}：{ex.Message}", true);
        }
    }

    private async Task CheckAsync()
    {
        SetBusy(true);
        SetStatus("正在检查更新…", false);
        try
        {
            _update = await Task.Run(() => _repository.CheckUpdate(
                DemoHostConfig.UpdateSource, currentVersion: _config.Version));
            if (_update is null)
            {
                UpdateCard.Visibility = Visibility.Collapsed;
                SetStatus("当前已是最新版本", false);
                return;
            }
            UpdateCard.Visibility = Visibility.Visible;
            UpdateVersion.Text = $"版本 {_update.Version}（{_update.InstallerKind}）";
            UpdateNotes.Text = string.IsNullOrWhiteSpace(_update.Notes) ? "暂无更新说明" : _update.Notes;
            LanzouButton.Visibility = string.IsNullOrWhiteSpace(_update.LanzouUrl)
                ? Visibility.Collapsed : Visibility.Visible;
            SetStatus($"发现新版本 {_update.Version}", false);
        }
        finally { SetBusy(false); }
    }

    private async Task DownloadAndInstallAsync(bool preferLanzou)
    {
        if (_update is null) return;
        SetBusy(true);
        SetStatus("正在下载并校验 SHA-256…", false);
        try
        {
            var ext = _update.InstallerKind == "msi" ? "msi" : "exe";
            var destination = Path.Combine(ZKitRepository.CacheDir, $"update_{_update.Version}.{ext}");
            var downloaded = await Task.Run(() => _repository.DownloadUpdate(
                _update, DemoHostConfig.UpdateSource, destination, preferLanzou));
            SetStatus("已通过完整性校验，正在请求安装…", false);
            var result = await Installer.InstallAsync(downloaded);
            SetStatus(result, false);
        }
        catch (Exception ex)
        {
            SetStatus($"安装失败：{ex.Message}", true);
        }
        finally { SetBusy(false); }
    }
}
