using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>更新页：XAML + Fluent，Release 校验、下载安装。</summary>
public sealed partial class UpdatePage : Page
{
    private readonly ZKitRepository _repository = new();
    private ZKitRepository.Update? _update;

    public UpdatePage()
    {
        InitializeComponent();
        CheckButton.Click += async (_, _) => await SafeAsync(CheckAsync);
        GithubButton.Click += async (_, _) => await SafeAsync(() => DownloadAndInstallAsync(false));
        LanzouButton.Click += async (_, _) => await SafeAsync(() => DownloadAndInstallAsync(true));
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
            _update = await Task.Run(() => _repository.CheckUpdate());
            if (_update is null)
            {
                UpdateCard.Visibility = Visibility.Collapsed;
                SetStatus("当前已是最新版本", false);
                return;
            }

            UpdateCard.Visibility = Visibility.Visible;
            VersionText.Text = $"版本 {_update.Version}";
            NotesText.Text = string.IsNullOrWhiteSpace(_update.Notes) ? "暂无更新说明" : _update.Notes;
            LanzouButton.Visibility = string.IsNullOrWhiteSpace(_update.LanzouUrl)
                ? Visibility.Collapsed : Visibility.Visible;
            SetStatus($"发现新版本 {_update.Version}", false);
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
        SetStatus("正在下载并校验 SHA-256…", false);
        try
        {
            var destination = Path.Combine(ZKitRepository.CacheDir, $"update_{_update.Version}.exe");
            var downloaded = await Task.Run(() => _repository.DownloadUpdate(_update, destination, preferLanzou));
            SetStatus("已通过完整性校验，正在请求安装…", false);
            var result = await Installer.InstallAsync(downloaded);
            SetStatus(result, false);
        }
        catch (Exception ex)
        {
            SetStatus($"安装失败：{ex.Message}", true);
        }
        finally
        {
            SetBusy(false);
        }
    }
}
