using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Microsoft.UI.Xaml.Navigation;
using WinRT.Interop;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>
/// 设置页：账户（头像+名称，红色退出按钮二次确认）、数据备份、关于（高分辨率图标 + 检查更新）。
/// </summary>
public sealed partial class SettingsPage : Page
{
    private readonly ZKitRepository _repository = new();
    private readonly AboutConfig _config = DemoHostConfig.CreateAboutConfig();
    private ZKitRepository.Update? _update;
    private LoginDialog? _loginDialog;
    private string? _selectedPath;
    private ContentDialog? _activeDialog;
    private bool _credentialInvalid;

    private readonly ProgressBar _uploadBar = new() { Minimum = 0, Maximum = 100, Width = 320 };
    private readonly TextBlock _uploadStage = new() { TextWrapping = TextWrapping.Wrap };

    public SettingsPage()
    {
        InitializeComponent();
        RenderAbout();
        RenderAccount();
        _ = RunSafeAsync(RefreshAsync, silentAuthFailure: true);

        AccountActionButton.Click += async (_, _) => await RunSafeAsync(OpenAccountActionAsync);
        PickButton.Click += async (_, _) => await RunSafeAsync(PickFileAsync);
        UploadButton.Click += async (_, _) => await RunSafeAsync(ShowUploadDialogAsync);
        RefreshButton.Click += async (_, _) => await RunSafeAsync(RefreshAsync);
        CheckButton.Click += async (_, _) => await RunSafeAsync(CheckAsync);
        GithubButton.Click += async (_, _) => await RunSafeAsync(() => DownloadAndInstallAsync(false));
        LanzouButton.Click += async (_, _) => await RunSafeAsync(() => DownloadAndInstallAsync(true));
        GitHubLink.Click += (_, _) => Installer.OpenUrl(_config.GitHubUrl);

        _ = RunSafeAsync(CheckAsync, silentAuthFailure: true);
    }

    /// <summary>从其它页面切回时重新读取凭据，避免导航缓存导致账号状态停留旧值。</summary>
    protected override void OnNavigatedTo(NavigationEventArgs e)
    {
        base.OnNavigatedTo(e);
        RenderAccount();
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
            button.Click += (s, _) =>
            {
                if (s is HyperlinkButton b && b.Tag is string url) Installer.OpenUrl(url);
            };
            LinksPanel.Children.Add(button);
        }

        var icon = _config.Icon;
        if (icon is null) return;
        var dark = Application.Current.RequestedTheme == ApplicationTheme.Dark;
        AboutIcon.Source = dark ? icon.Dark : icon.Light;
        AboutIconHost.CornerRadius = icon.Shape switch
        {
            AboutIconShape.Circle => new CornerRadius(48),
            AboutIconShape.RoundedSquare => new CornerRadius(20),
            _ => new CornerRadius(0),
        };
    }

    private void RenderAccount()
    {
        var user = _repository.CurrentUser();
        if (user is null || _credentialInvalid)
        {
            AccountName.Text = _credentialInvalid ? "凭据已失效" : "未登录";
            AccountSub.Text = _credentialInvalid
                ? "请点击右侧按钮重新登录"
                : "点击右侧按钮登录 GitHub 账户";
            AccountAvatar.ProfilePicture = null;
            AccountAvatar.Initials = "";
            AccountActionButton.Content = _credentialInvalid ? "重新登录" : "登录";
            AccountActionButton.Style = Application.Current.Resources["ZKitAccentButton"] as Style;
            AccountActionButton.Resources.Clear();
        }
        else
        {
            AccountName.Text = user.Name ?? user.Login;
            AccountSub.Text = $"@{user.Login}";
            AccountAvatar.Initials = user.Login.Length > 0 ? user.Login[..1].ToUpperInvariant() : "";
            if (!string.IsNullOrWhiteSpace(user.AvatarUrl))
                AccountAvatar.ProfilePicture = new Microsoft.UI.Xaml.Media.Imaging.BitmapImage(new Uri(user.AvatarUrl));
            AccountActionButton.Content = "退出登录";
            AccountActionButton.Style = Application.Current.Resources["ZKitButton"] as Style;
            ApplyDangerColors();
        }
    }

    // 「退出登录」为危险操作，保留红色；登录态使用 ZKitAccentButton 的系统强调色（蓝色）。
    private void ApplyDangerColors()
    {
        AccountActionButton.Resources["ButtonBackground"] = new SolidColorBrush(Windows.UI.Color.FromArgb(255, 196, 43, 28));
        AccountActionButton.Resources["ButtonBackgroundPointerOver"] = new SolidColorBrush(Windows.UI.Color.FromArgb(255, 227, 74, 58));
        AccountActionButton.Resources["ButtonBackgroundPressed"] = new SolidColorBrush(Windows.UI.Color.FromArgb(255, 158, 31, 20));
        AccountActionButton.Resources["ButtonForeground"] = new SolidColorBrush(Windows.UI.Color.FromArgb(255, 255, 255, 255));
        AccountActionButton.Resources["ButtonForegroundPointerOver"] = new SolidColorBrush(Windows.UI.Color.FromArgb(255, 255, 255, 255));
        AccountActionButton.Resources["ButtonForegroundPressed"] = new SolidColorBrush(Windows.UI.Color.FromArgb(255, 255, 255, 255));
    }

    private async Task OpenAccountActionAsync()
    {
        if (_credentialInvalid || !_repository.IsLoggedIn)
        {
            _loginDialog = new LoginDialog();
            _loginDialog.LoggedIn += (_, _) =>
            {
                _credentialInvalid = false;
                RenderAccount();
                _ = RunSafeAsync(RefreshAsync, silentAuthFailure: true);
                _loginDialog = null;
            };
            await _loginDialog.ShowAsync(AccountActionButton.XamlRoot);
            return;
        }

        var dialog = new ContentDialog
        {
            XamlRoot = AccountActionButton.XamlRoot,
            Title = "退出登录",
            Content = $"确定要退出 @{_repository.CurrentUser()?.Login} 吗？本地凭据将被清除。",
            PrimaryButtonText = "退出登录",
            CloseButtonText = "取消",
            DefaultButton = ContentDialogButton.Close,
        };
        var result = await dialog.ShowAsync();
        if (result == ContentDialogResult.Primary)
        {
            _repository.Logout();
            _credentialInvalid = false;
            RenderAccount();
            BackupList.ItemsSource = null;
        }
    }

    private async Task RunSafeAsync(Func<Task> action, bool silentAuthFailure = false)
    {
        try { await action(); }
        catch (ZKitAuthException ex)
        {
            // 后台刷新/更新检查的偶发 401 不弹提示（凭据并未真的失效），
            // 也不清凭据；只有用户主动触发的操作才标记为失效并提示重新登录。
            if (silentAuthFailure) return;
            _credentialInvalid = true;
            Ui(RenderAccount);
            SetStatus($"GitHub 凭据已失效，请点击「重新登录」：{ex.Message}", true);
        }
        catch (Exception ex)
        {
            SetStatus($"{ex.GetType().Name}（0x{ex.HResult:X8}）：{ex.Message}", true);
        }
    }

    private void Ui(Action action) => DispatcherQueue.TryEnqueue(() => action());

    private void SetStatus(string message, bool isError)
    {
        if (string.IsNullOrWhiteSpace(message)) { Status.IsOpen = false; return; }
        Status.Severity = isError ? InfoBarSeverity.Error : InfoBarSeverity.Success;
        Status.Message = message;
        Status.IsOpen = true;
    }

    private async Task PickFileAsync()
    {
        var picker = new Windows.Storage.Pickers.FileOpenPicker();
        picker.FileTypeFilter.Add(".zip");
        picker.FileTypeFilter.Add(".json");
        if (App.CurrentWindow is not null)
        {
            var hwnd = WindowNative.GetWindowHandle(App.CurrentWindow);
            InitializeWithWindow.Initialize(picker, hwnd);
        }
        var file = await picker.PickSingleFileAsync();
        if (file is null) return;
        _selectedPath = file.Path;
        SelectedFile.Text = $"已选择：{file.Name}（{FormatSize(new FileInfo(file.Path).Length)}）";
    }

    private async Task ShowUploadDialogAsync()
    {
        if (_selectedPath is null || !File.Exists(_selectedPath))
        {
            SetStatus("请先选择要上传的 .zip 或 .json 文件", true);
            return;
        }
        try { _activeDialog?.Hide(); } catch { }
        Ui(() => { _uploadBar.Value = 0; _uploadStage.Text = "准备上传…"; });

        var panel = new StackPanel { Spacing = 16, Width = 360 };
        panel.Children.Add(new TextBlock
        {
            Text = $"上传：{Path.GetFileName(_selectedPath)}", TextWrapping = TextWrapping.Wrap,
            Foreground = (Brush)Application.Current.Resources["TextFillColorPrimaryBrush"],
        });
        panel.Children.Add(_uploadBar);
        panel.Children.Add(_uploadStage);

        var dialog = new ContentDialog
        {
            Title = "正在上传备份", Content = panel, CloseButtonText = "关闭", XamlRoot = XamlRoot,
        };
        _activeDialog = dialog;
        var showOperation = dialog.ShowAsync();
        var path = _selectedPath;
        // WinUI 控件只能在 UI 线程访问：先在 UI 线程取备注，再进后台线程调用 FFI。
        var note = NoteBox.Text;
        Ui(() => Status.IsOpen = false);
        try { await Task.Run(() => _repository.StartUpload(path, note)); }
        catch (Exception ex)
        {
            Ui(() =>
            {
                dialog.Title = "上传失败";
                dialog.CloseButtonText = "确定";
                _uploadStage.Text = $"启动失败：{ex.GetType().Name} {ex.Message}";
            });
            try { await showOperation; } catch { }
            finally { if (_activeDialog == dialog) _activeDialog = null; }
            SetStatus($"上传失败：{ex.GetType().Name} {ex.Message}", true);
            return;
        }

        var maxWait = DateTimeOffset.UtcNow.AddMinutes(2);
        var succeeded = false;
        var failure = "";
        while (DateTimeOffset.UtcNow < maxWait)
        {
            await Task.Delay(300);
            var status = await Task.Run(() => _repository.QueryUploadStatus());
            if (!string.IsNullOrWhiteSpace(status.Error))
            {
                failure = status.Error;
                Ui(() => _uploadStage.Text = $"失败：{failure}");
                break;
            }
            var percent = status.Percent;
            var stage = status.Stage;
            Ui(() => { _uploadBar.Value = percent; _uploadStage.Text = $"{percent}%  {stage}"; });
            if (status.Done) { succeeded = true; break; }
        }
        if (!succeeded && string.IsNullOrWhiteSpace(failure)) failure = "上传超时，请检查网络后重试";
        Ui(() =>
        {
            dialog.Title = succeeded ? "上传完成" : "上传失败";
            dialog.CloseButtonText = "确定";
            _uploadStage.Text = succeeded ? "上传完成" : failure;
        });
        try { await showOperation; } catch { }
        finally { if (_activeDialog == dialog) _activeDialog = null; }
        SetStatus(succeeded ? "备份已上传到私有仓库" : $"上传失败：{failure}", !succeeded);
        if (succeeded)
        {
            Ui(() => { _selectedPath = null; SelectedFile.Text = "未选择文件"; NoteBox.Text = ""; });
        }
        await RefreshAsync();
    }

    private async Task RefreshAsync()
    {
        if (!_repository.IsLoggedIn)
        {
            Ui(() => { BackupList.ItemsSource = null; });
            return;
        }
        var backups = await Task.Run(() => _repository.ListBackups());
        var items = backups.Select(b => new BackupItem
        {
            Id = b.Id, FileName = b.FileName,
            Meta = $"{b.Format.ToUpperInvariant()} · {FormatSize(b.Size)} · {b.CreatedAt}",
            NoteText = $"备注：{(string.IsNullOrWhiteSpace(b.Note) ? "无" : b.Note)}",
            Backup = b,
        }).ToList();
        Ui(() => BackupList.ItemsSource = items);
    }

    private BackupItem? ItemFromSender(object sender) =>
        (sender as Button)?.Tag is string id
            ? (BackupList.ItemsSource as IList<BackupItem>)?.FirstOrDefault(x => x.Id == id)
            : null;

    private async void OnNoteClick(object sender, RoutedEventArgs e)
    {
        var item = ItemFromSender(sender);
        if (item is not null) await RunSafeAsync(() => OnNoteAsync(item));
    }

    private async void OnRestoreClick(object sender, RoutedEventArgs e)
    {
        var item = ItemFromSender(sender);
        if (item is not null) await RunSafeAsync(() => OnRestoreAsync(item));
    }

    private async void OnDeleteClick(object sender, RoutedEventArgs e)
    {
        var item = ItemFromSender(sender);
        if (item is not null) await RunSafeAsync(() => OnDeleteAsync(item));
    }

    private async Task OnNoteAsync(BackupItem item)
    {
        var box = new TextBox { Header = "备注", Text = item.Backup.Note, PlaceholderText = "为备份写个备注" };
        var captured = item.Backup.Note;
        var dialog = new ContentDialog
        {
            Title = "修改备注", PrimaryButtonText = "保存", CloseButtonText = "取消", XamlRoot = XamlRoot,
        };
        dialog.PrimaryButtonClick += (_, _) => captured = box.Text;
        dialog.Content = box;
        var result = await dialog.ShowAsync();
        if (result != ContentDialogResult.Primary) return;
        await Task.Run(() => _repository.SetNote(item.Id, captured));
        SetStatus("备注已更新", false);
        await RefreshAsync();
    }

    private async Task OnRestoreAsync(BackupItem item)
    {
        var message = new TextBlock { Text = "正在下载并校验完整性，请稍候…", TextWrapping = TextWrapping.Wrap };
        var dialog = new ContentDialog
        {
            Title = "恢复备份", Content = message, CloseButtonText = "确定", XamlRoot = XamlRoot,
        };
        var showOperation = dialog.ShowAsync();
        try
        {
            var destination = Path.Combine(ZKitRepository.CacheDir, $"{item.Id}_{item.Backup.FileName}");
            await Task.Run(() => _repository.DownloadBackup(item.Id, destination));
            if (item.Backup.Format.Equals("zip", StringComparison.OrdinalIgnoreCase))
            {
                var target = Path.Combine(ZKitRepository.CacheDir, $"restored_{item.Id}");
                await Task.Run(() => _repository.RestoreZip(destination, target));
                Ui(() => message.Text = $"已安全恢复到：{target}");
            }
            else Ui(() => message.Text = $"已下载到：{destination}");
        }
        catch (Exception ex) { Ui(() => message.Text = $"恢复失败：{ex.Message}"); }
        try { await showOperation; } catch { }
    }

    private async Task OnDeleteAsync(BackupItem item)
    {
        var dialog = new ContentDialog
        {
            Title = "删除备份",
            Content = new TextBlock
            {
                Text = $"确定要删除“{item.Backup.FileName}”吗？此操作不可撤销。", TextWrapping = TextWrapping.Wrap,
            },
            PrimaryButtonText = "删除", CloseButtonText = "取消",
            DefaultButton = ContentDialogButton.Close, XamlRoot = XamlRoot,
        };
        var result = await dialog.ShowAsync();
        if (result != ContentDialogResult.Primary) return;
        await Task.Run(() => _repository.DeleteBackup(item.Id));
        SetStatus("备份已删除", false);
        await RefreshAsync();
    }

    private void SetBusy(bool busy) => BusyBar.Visibility = busy ? Visibility.Visible : Visibility.Collapsed;

    private async Task CheckAsync()
    {
        SetBusy(true);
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
            SetStatus($"发现新版本 {_update.Version}", false);
            UpdateVersion.Text = $"版本 {_update.Version}（{_update.InstallerKind}）";
            UpdateNotes.Text = string.IsNullOrWhiteSpace(_update.Notes) ? "暂无更新说明" : _update.Notes;
            LanzouButton.Visibility = string.IsNullOrWhiteSpace(_update.LanzouUrl)
                ? Visibility.Collapsed : Visibility.Visible;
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
            SetStatus(await Installer.InstallAsync(downloaded), false);
        }
        catch (Exception ex) { SetStatus($"安装失败：{ex.Message}", true); }
        finally { SetBusy(false); }
    }

    private static string FormatSize(long bytes)
    {
        if (bytes < 1024) return $"{bytes} B";
        if (bytes < 1024 * 1024) return $"{bytes / 1024.0:F1} KB";
        return $"{bytes / (1024.0 * 1024):F1} MB";
    }
}
