using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using WinRT.Interop;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>备份页：XAML + Fluent，ListView 展示、上传进度、备注/恢复/删除。</summary>
public sealed partial class BackupPage : Page
{
    private readonly ZKitRepository _repository = new();
    private string? _selectedPath;
    private ContentDialog? _activeDialog;

    private readonly ProgressBar _uploadBar = new() { Minimum = 0, Maximum = 100, Width = 320 };
    private readonly TextBlock _uploadStage = new() { TextWrapping = TextWrapping.Wrap };

    public BackupPage()
    {
        InitializeComponent();
        PickButton.Click += async (_, _) => await RunSafeAsync(PickFileAsync);
        UploadButton.Click += async (_, _) => await RunSafeAsync(ShowUploadDialogAsync);
        RefreshButton.Click += async (_, _) => await RunSafeAsync(RefreshAsync);
        _ = RunSafeAsync(RefreshAsync);
    }

    private async Task RunSafeAsync(Func<Task> action)
    {
        try { await action(); }
        catch (ZKitAuthException)
        {
            // 令牌失效：清除本地凭据并提示重新登录，避免反复报 401。
            _repository.Logout();
            SetStatus("GitHub 登录已失效，请到「账户」页重新登录", true);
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

    private void DismissActiveDialog()
    {
        var dialog = _activeDialog;
        _activeDialog = null;
        try { dialog?.Hide(); } catch { }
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

        DismissActiveDialog();
        Ui(() => { _uploadBar.Value = 0; _uploadStage.Text = "准备上传…"; });

        var panel = new StackPanel { Spacing = 16, Width = 360 };
        panel.Children.Add(new TextBlock { Text = $"上传：{Path.GetFileName(_selectedPath)}",
            TextWrapping = TextWrapping.Wrap,
            Foreground = (Microsoft.UI.Xaml.Media.Brush)Application.Current.Resources["TextFillColorPrimaryBrush"] });
        panel.Children.Add(_uploadBar);
        panel.Children.Add(_uploadStage);

        var dialog = new ContentDialog
        {
            Title = "正在上传备份",
            Content = panel,
            CloseButtonText = "关闭",
            XamlRoot = XamlRoot,
        };
        _activeDialog = dialog;
        var showOperation = dialog.ShowAsync();

        var path = _selectedPath;
        var note = NoteBox.Text;
        try
        {
            await Task.Run(() => _repository.StartUpload(path, note));
        }
        catch (Exception ex)
        {
            Ui(() => _uploadStage.Text = $"启动失败：{ex.GetType().Name} {ex.Message}");
            return;
        }

        var maxWait = DateTimeOffset.UtcNow.AddMinutes(2);
        var succeeded = false;
        var failure = "";
        while (DateTimeOffset.UtcNow < maxWait)
        {
            await Task.Delay(300);
            ZKitRepository.UploadStatus status;
            try { status = await Task.Run(() => _repository.QueryUploadStatus()); }
            catch (Exception ex)
            {
                Ui(() => _uploadStage.Text = $"查询状态失败：{ex.GetType().Name} {ex.Message}");
                return;
            }
            if (!string.IsNullOrWhiteSpace(status.Error))
            {
                failure = status.Error;
                Ui(() => _uploadStage.Text = $"失败：{status.Error}");
                break;
            }
            var percent = status.Percent;
            var stage = status.Stage;
            Ui(() => { _uploadBar.Value = percent; _uploadStage.Text = $"{percent}%  {stage}"; });
            if (status.Done) { succeeded = true; break; }
        }
        if (!succeeded && string.IsNullOrWhiteSpace(failure))
            failure = "上传超时，请检查网络后重试";

        var resultTitle = succeeded ? "上传完成" : "上传失败";
        var resultStage = succeeded ? "上传完成" : failure;
        Ui(() =>
        {
            dialog.Title = resultTitle;
            dialog.CloseButtonText = "确定";
            _uploadStage.Text = resultStage;
        });

        try { await showOperation; } catch (Exception) { }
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
        var backups = await Task.Run(() => _repository.ListBackups());
        var items = backups.Select(b => new BackupItem
        {
            Id = b.Id,
            FileName = b.FileName,
            Meta = $"{b.Format.ToUpperInvariant()} · {FormatSize(b.Size)} · {b.CreatedAt}",
            NoteText = $"备注：{(string.IsNullOrWhiteSpace(b.Note) ? "无" : b.Note)}",
            Backup = b,
        }).ToList();
        Ui(() =>
        {
            BackupList.ItemsSource = items;
            ListCount.Text = items.Count == 0 ? "暂无备份" : $"共 {items.Count} 个备份";
        });
    }

    private BackupItem? ItemFromSender(object sender) =>
        (sender as Button)?.Tag is string id
            ? (BackupList.ItemsSource as IList<BackupItem>)?.FirstOrDefault(x => x.Id == id)
            : null;

    private async void OnNoteClick(object sender, RoutedEventArgs e)
    {
        var item = ItemFromSender(sender);
        if (item is null) return;
        await RunSafeAsync(() => OnNoteAsync(item));
    }

    private async void OnRestoreClick(object sender, RoutedEventArgs e)
    {
        var item = ItemFromSender(sender);
        if (item is null) return;
        await RunSafeAsync(() => OnRestoreAsync(item));
    }

    private async void OnDeleteClick(object sender, RoutedEventArgs e)
    {
        var item = ItemFromSender(sender);
        if (item is null) return;
        await RunSafeAsync(() => OnDeleteAsync(item));
    }

    private async Task OnNoteAsync(BackupItem item)
    {
        DismissActiveDialog();
        var box = new TextBox { Header = "备注", Text = item.Backup.Note, PlaceholderText = "为备份写个备注" };
        var captured = item.Backup.Note;
        var dialog = new ContentDialog
        {
            Title = "修改备注",
            PrimaryButtonText = "保存",
            CloseButtonText = "取消",
            XamlRoot = XamlRoot,
        };
        // 关闭后访问 Content 会抛 COMException，故在按钮点击时读取。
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
        DismissActiveDialog();
        var message = new TextBlock { Text = "正在下载并校验完整性，请稍候…", TextWrapping = TextWrapping.Wrap };
        var dialog = new ContentDialog
        {
            Title = "恢复备份",
            Content = message,
            CloseButtonText = "确定",
            IsPrimaryButtonEnabled = false,
            XamlRoot = XamlRoot,
        };
        _activeDialog = dialog;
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
            else
            {
                Ui(() => message.Text = $"已下载到：{destination}");
            }
        }
        catch (Exception ex)
        {
            Ui(() => message.Text = $"恢复失败：{ex.Message}");
        }
        try { await showOperation; } catch (Exception) { }
        finally { if (_activeDialog == dialog) _activeDialog = null; }
    }

    private async Task OnDeleteAsync(BackupItem item)
    {
        DismissActiveDialog();
        var dialog = new ContentDialog
        {
            Title = "删除备份",
            Content = new TextBlock { Text = $"确定要删除“{item.Backup.FileName}”吗？此操作不可撤销。",
                TextWrapping = TextWrapping.Wrap },
            PrimaryButtonText = "删除",
            CloseButtonText = "取消",
            DefaultButton = ContentDialogButton.Close,
            XamlRoot = XamlRoot,
        };
        var result = await dialog.ShowAsync();
        if (result != ContentDialogResult.Primary) return;
        await Task.Run(() => _repository.DeleteBackup(item.Id));
        SetStatus("备份已删除", false);
        await RefreshAsync();
    }

    private static string FormatSize(long bytes)
    {
        if (bytes < 1024) return $"{bytes} B";
        if (bytes < 1024 * 1024) return $"{bytes / 1024.0:F1} KB";
        return $"{bytes / (1024.0 * 1024):F1} MB";
    }
}
