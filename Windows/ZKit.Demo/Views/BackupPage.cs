using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using WinRT.Interop;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>备份页：选择 ZIP/JSON、上传（带进度）、列表、备注、恢复与删除。</summary>
public sealed partial class BackupPage : Page
{
    private readonly ZKitRepository _repository = new();
    private readonly StackPanel _root = new();
    private readonly StackPanel _list = new();
    private readonly TextBox _note = new() { PlaceholderText = "为本次备份写个备注，方便日后识别" };
    private readonly TextBlock _listCount = new() { Opacity = 0.7 };
    private readonly TextBlock _selected = new() { Text = "未选择文件" };
    private string? _selectedPath;

    // 上传对话框控件
    private readonly ProgressBar _uploadBar = new() { Minimum = 0, Maximum = 100, Width = 360 };
    private readonly TextBlock _uploadStage = new() { TextWrapping = TextWrapping.Wrap };
    private ContentDialog? _activeDialog;

    public BackupPage()
    {
        InitializeComponent();
        Padding = new Thickness(32);
        Content = new ScrollViewer { Content = _root };
        _root.Spacing = 12;

        _root.Children.Add(new TextBlock
        {
            Text = "数据备份",
            FontSize = 28,
            FontWeight = Microsoft.UI.Text.FontWeights.SemiBold,
        });
        _root.Children.Add(new TextBlock
        {
            Text = "备份上传到当前账户的私有仓库，可随时恢复",
            Opacity = 0.7,
        });

        var pick = new Button { Content = "选择 .zip 或 .json 文件" };
        pick.Click += async (_, _) => await RunSafeAsync(PickFileAsync);
        _root.Children.Add(pick);
        _root.Children.Add(_selected);
        _root.Children.Add(_note);

        var upload = new Button { Content = "上传备份" };
        upload.Click += async (_, _) => await RunSafeAsync(ShowUploadDialogAsync);
        _root.Children.Add(upload);

        var refresh = new Button { Content = "刷新列表" };
        refresh.Click += async (_, _) => await RunSafeAsync(RefreshAsync);
        _root.Children.Add(refresh);

        _root.Children.Add(_listCount);
        _root.Children.Add(_list);

        _ = RunSafeAsync(RefreshAsync);
    }

    /// <summary>
    /// async void 事件处理器中任何逃逸异常都会变成 WinUI stowed exception 并导致进程崩溃，
    /// 因此所有处理器统一经此包装，确保异常被捕获并可见。
    /// </summary>
    private async Task RunSafeAsync(Func<Task> action)
    {
        try
        {
            await action();
        }
        catch (Exception ex)
        {
            try { await ShowInfoAsync("操作失败", $"{ex.GetType().Name}：{ex.Message}"); }
            catch { /* 对话框也无法显示时不二次抛出 */ }
        }
    }

    private void Ui(Action action) => DispatcherQueue.TryEnqueue(() => action());

    /// <summary>同一时刻只允许一个 ContentDialog，显示新的之前先关闭旧的。</summary>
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
        _selected.Text = $"已选择：{file.Name}（{FormatSize(new FileInfo(file.Path).Length)}）";
    }

    /// <summary>上传对话框：实时显示百分比、阶段文字，结束后显示结果。</summary>
    private async Task ShowUploadDialogAsync()
    {
        if (_selectedPath is null || !File.Exists(_selectedPath))
        {
            await ShowInfoAsync("请先选择备份文件", "请选择要上传的 .zip 或 .json 文件。");
            return;
        }

        DismissActiveDialog();

        Ui(() =>
        {
            _uploadBar.Value = 0;
            _uploadStage.Text = "准备上传…";
        });

        var panel = new StackPanel { Spacing = 12, Width = 380 };
        panel.Children.Add(new TextBlock
        {
            Text = $"上传：{Path.GetFileName(_selectedPath)}",
            FontWeight = Microsoft.UI.Text.FontWeights.SemiBold,
            TextWrapping = TextWrapping.Wrap,
        });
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
        var note = _note.Text;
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
            try
            {
                status = await Task.Run(() => _repository.QueryUploadStatus());
            }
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
            Ui(() =>
            {
                _uploadBar.Value = percent;
                _uploadStage.Text = $"{percent}%  {stage}";
            });
            if (status.Done)
            {
                succeeded = true;
                break;
            }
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

        // 等待用户确认结果；CloseButton 点击后 ShowAsync 完成。
        try { await showOperation; }
        catch (Exception) { /* dialog 被 Hide 或重入时异常不应崩溃 */ }
        finally { if (_activeDialog == dialog) _activeDialog = null; }

        if (succeeded)
        {
            Ui(() =>
            {
                _selectedPath = null;
                _selected.Text = "未选择文件";
                _note.Text = "";
            });
        }
        await RefreshAsync();
    }

    private async Task ShowInfoAsync(string title, string message)
    {
        DismissActiveDialog();
        var dialog = new ContentDialog
        {
            Title = title,
            Content = new TextBlock { Text = message, TextWrapping = TextWrapping.Wrap },
            CloseButtonText = "确定",
            XamlRoot = XamlRoot,
        };
        _activeDialog = dialog;
        try { await dialog.ShowAsync(); }
        finally { if (_activeDialog == dialog) _activeDialog = null; }
    }

    private async Task RefreshAsync()
    {
        try
        {
            var backups = await Task.Run(() => _repository.ListBackups());
            Ui(() =>
            {
                _list.Children.Clear();
                foreach (var backup in backups)
                {
                    _list.Children.Add(BuildItem(backup));
                }
                _listCount.Text = backups.Count == 0 ? "暂无备份" : $"共 {backups.Count} 个备份";
            });
        }
        catch (Exception ex)
        {
            Ui(() => _listCount.Text = $"加载失败：{ex.Message}");
        }
    }

    private FrameworkElement BuildItem(ZKitRepository.Backup backup)
    {
        var card = new Border
        {
            Background = (Microsoft.UI.Xaml.Media.Brush)Application.Current.Resources["CardStrokeColorDefaultBrush"],
            CornerRadius = new CornerRadius(8),
            Padding = new Thickness(16),
            Margin = new Thickness(0, 4, 0, 4),
        };
        var panel = new StackPanel { Spacing = 4 };
        panel.Children.Add(new TextBlock
        {
            Text = backup.FileName,
            FontWeight = Microsoft.UI.Text.FontWeights.SemiBold,
        });
        panel.Children.Add(new TextBlock
        {
            Text = $"{backup.Format.ToUpperInvariant()} · {FormatSize(backup.Size)} · {backup.CreatedAt}",
            Opacity = 0.7,
        });
        panel.Children.Add(new TextBlock
        {
            Text = $"备注：{(string.IsNullOrWhiteSpace(backup.Note) ? "无" : backup.Note)}",
            Opacity = 0.7,
        });

        var actions = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
        var note = new Button { Content = "改备注" };
        note.Click += async (_, _) => await RunSafeAsync(() => OnNoteClick(backup.Id));
        var restore = new Button { Content = "恢复" };
        restore.Click += async (_, _) => await RunSafeAsync(() => OnRestoreClick(backup));
        var delete = new Button { Content = "删除" };
        delete.Click += async (_, _) => await RunSafeAsync(() => OnDeleteClick(backup.Id));
        actions.Children.Add(note);
        actions.Children.Add(restore);
        actions.Children.Add(delete);
        panel.Children.Add(actions);

        card.Child = panel;
        return card;
    }

    private async Task OnNoteClick(string id)
    {
        DismissActiveDialog();
        var dialog = new ContentDialog
        {
            Title = "修改备注",
            PrimaryButtonText = "保存",
            CloseButtonText = "取消",
            XamlRoot = XamlRoot,
        };
        var box = new TextBox { PlaceholderText = "备注" };
        dialog.Content = box;
        var result = await dialog.ShowAsync();
        if (result != ContentDialogResult.Primary) return;
        await Task.Run(() => _repository.SetNote(id, box.Text));
        await RefreshAsync();
    }

    private async Task OnRestoreClick(ZKitRepository.Backup backup)
    {
        DismissActiveDialog();
        var message = new TextBlock
        {
            Text = "正在下载并校验完整性，请稍候…",
            TextWrapping = TextWrapping.Wrap,
        };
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
            var destination = Path.Combine(ZKitRepository.CacheDir, $"{backup.Id}_{backup.FileName}");
            await Task.Run(() => _repository.DownloadBackup(backup.Id, destination));
            if (backup.Format.Equals("zip", StringComparison.OrdinalIgnoreCase))
            {
                var target = Path.Combine(ZKitRepository.CacheDir, $"restored_{backup.Id}");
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
        try { await showOperation; }
        catch (Exception) { }
        finally { if (_activeDialog == dialog) _activeDialog = null; }
    }

    private async Task OnDeleteClick(string id)
    {
        await Task.Run(() => _repository.DeleteBackup(id));
        await RefreshAsync();
    }

    private static string FormatSize(long bytes)
    {
        if (bytes < 1024) return $"{bytes} B";
        if (bytes < 1024 * 1024) return $"{bytes / 1024.0:F1} KB";
        return $"{bytes / (1024.0 * 1024):F1} MB";
    }
}
