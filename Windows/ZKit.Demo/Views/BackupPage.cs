using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using WinRT.Interop;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>备份页：选择 ZIP/JSON、上传（带进度）、列表、备注、恢复与删除（Fluent Design）。</summary>
public sealed partial class BackupPage : Page
{
    private readonly ZKitRepository _repository = new();
    private readonly StackPanel _root = new();
    private readonly TextBlock _listCount = FluentUi.Caption("暂无备份");
    private readonly TextBlock _selected = FluentUi.Caption("未选择文件");
    private readonly TextBox _note = new() { PlaceholderText = "为本次备份写个备注，方便日后识别", Header = "备注（可选）" };
    private readonly InfoBar _status = FluentUi.StatusBar();
    private string? _selectedPath;

    private readonly ProgressBar _uploadBar = new() { Minimum = 0, Maximum = 100, Width = 360 };
    private readonly TextBlock _uploadStage = FluentUi.Body("准备上传…");
    private ContentDialog? _activeDialog;

    public BackupPage()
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

        _root.Children.Add(FluentUi.Title("数据备份"));
        _root.Children.Add(FluentUi.Subtitle("备份上传到当前账户的私有仓库，可随时恢复"));
        _root.Children.Add(_status);

        var pickPanel = new StackPanel { Spacing = FluentUi.SpaceSm };
        var pick = new Button { Content = "选择 .zip 或 .json 文件" };
        pick.Click += async (_, _) => await RunSafeAsync(PickFileAsync);
        pickPanel.Children.Add(pick);
        pickPanel.Children.Add(_selected);
        pickPanel.Children.Add(_note);
        var upload = FluentUi.AccentButton("上传备份");
        upload.Click += async (_, _) => await RunSafeAsync(ShowUploadDialogAsync);
        pickPanel.Children.Add(upload);
        _root.Children.Add(FluentUi.Card(pickPanel));

        var refresh = new Button { Content = "刷新列表" };
        refresh.Click += async (_, _) => await RunSafeAsync(RefreshAsync);
        _root.Children.Add(refresh);

        _root.Children.Add(_listCount);
        _root.Children.Add(_list);

        _ = RunSafeAsync(RefreshAsync);
    }

    private readonly StackPanel _list = new() { Spacing = FluentUi.SpaceSm };

    private async Task RunSafeAsync(Func<Task> action)
    {
        try
        {
            await action();
        }
        catch (Exception ex)
        {
            var detail = $"（0x{ex.HResult:X8}）";
            FluentUi.ShowStatus(_status, $"{ex.GetType().Name}{detail} {ex.Message}", true);
        }
    }

    private void Ui(Action action) => DispatcherQueue.TryEnqueue(() => action());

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

    private async Task ShowUploadDialogAsync()
    {
        if (_selectedPath is null || !File.Exists(_selectedPath))
        {
            FluentUi.ShowStatus(_status, "请先选择要上传的 .zip 或 .json 文件", true);
            return;
        }

        DismissActiveDialog();
        Ui(() => { _uploadBar.Value = 0; _uploadStage.Text = "准备上传…"; });

        var panel = new StackPanel { Spacing = FluentUi.SpaceMd, Width = 380 };
        panel.Children.Add(FluentUi.Subtitle($"上传：{Path.GetFileName(_selectedPath)}"));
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
            FluentUi.ShowStatus(_status, "上传启动失败", true);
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

        try { await showOperation; }
        catch (Exception) { }
        finally { if (_activeDialog == dialog) _activeDialog = null; }

        FluentUi.ShowStatus(_status,
            succeeded ? "备份已上传到私有仓库" : $"上传失败：{failure}", !succeeded);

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

    private async Task RefreshAsync()
    {
        try
        {
            var backups = await Task.Run(() => _repository.ListBackups());
            Ui(() =>
            {
                _list.Children.Clear();
                foreach (var backup in backups)
                    _list.Children.Add(BuildItem(backup));
                _listCount.Text = backups.Count == 0 ? "暂无备份" : $"共 {backups.Count} 个备份";
            });
        }
        catch (Exception ex)
        {
            Ui(() => FluentUi.ShowStatus(_status, $"加载失败：{ex.Message}", true));
        }
    }

    private FrameworkElement BuildItem(ZKitRepository.Backup backup)
    {
        var panel = new StackPanel { Spacing = FluentUi.SpaceXs };
        panel.Children.Add(FluentUi.Body(backup.FileName));
        panel.Children.Add(FluentUi.Caption(
            $"{backup.Format.ToUpperInvariant()} · {FormatSize(backup.Size)} · {backup.CreatedAt}"));
        panel.Children.Add(FluentUi.Caption(
            $"备注：{(string.IsNullOrWhiteSpace(backup.Note) ? "无" : backup.Note)}"));

        var actions = new StackPanel { Orientation = Orientation.Horizontal, Spacing = FluentUi.SpaceSm };
        var note = new Button { Content = "改备注" };
        note.Click += async (_, _) => await RunSafeAsync(() => OnNoteClick(backup.Id, backup.Note));
        var restore = new Button { Content = "恢复" };
        restore.Click += async (_, _) => await RunSafeAsync(() => OnRestoreClick(backup));
        var delete = new Button { Content = "删除" };
        delete.Click += async (_, _) => await RunSafeAsync(() => OnDeleteClick(backup));
        actions.Children.Add(note);
        actions.Children.Add(restore);
        actions.Children.Add(delete);
        panel.Children.Add(actions);

        return FluentUi.Card(panel, FluentUi.SpaceMd);
    }

    private async Task OnNoteClick(string id, string currentNote)
    {
        DismissActiveDialog();
        var box = new TextBox { Header = "备注", Text = currentNote, PlaceholderText = "为备份写个备注" };
        var capturedText = currentNote;
        var dialog = new ContentDialog
        {
            Title = "修改备注",
            PrimaryButtonText = "保存",
            CloseButtonText = "取消",
            XamlRoot = XamlRoot,
        };
        // dialog 关闭后访问其 Content 会抛 COMException，因此在按钮点击时读取。
        dialog.PrimaryButtonClick += (_, _) => capturedText = box.Text;
        dialog.Content = box;
        var result = await dialog.ShowAsync();
        if (result != ContentDialogResult.Primary) return;
        await Task.Run(() => _repository.SetNote(id, capturedText));
        FluentUi.ShowStatus(_status, "备注已更新", false);
        await RefreshAsync();
    }

    private async Task OnRestoreClick(ZKitRepository.Backup backup)
    {
        DismissActiveDialog();
        var message = FluentUi.Body("正在下载并校验完整性，请稍候…");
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

    private async Task OnDeleteClick(ZKitRepository.Backup backup)
    {
        DismissActiveDialog();
        var dialog = new ContentDialog
        {
            Title = "删除备份",
            Content = FluentUi.Body($"确定要删除“{backup.FileName}”吗？此操作不可撤销。"),
            PrimaryButtonText = "删除",
            CloseButtonText = "取消",
            DefaultButton = ContentDialogButton.Close,
            XamlRoot = XamlRoot,
        };
        var result = await dialog.ShowAsync();
        if (result != ContentDialogResult.Primary) return;
        await Task.Run(() => _repository.DeleteBackup(backup.Id));
        FluentUi.ShowStatus(_status, "备份已删除", false);
        await RefreshAsync();
    }

    private static string FormatSize(long bytes)
    {
        if (bytes < 1024) return $"{bytes} B";
        if (bytes < 1024 * 1024) return $"{bytes / 1024.0:F1} KB";
        return $"{bytes / (1024.0 * 1024):F1} MB";
    }
}
