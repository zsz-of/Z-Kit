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
    private ContentDialog? _uploadDialog;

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
        pick.Click += async (_, _) => await PickFileAsync();
        _root.Children.Add(pick);
        _root.Children.Add(_selected);
        _root.Children.Add(_note);

        var upload = new Button { Content = "上传备份" };
        upload.Click += async (_, _) => await ShowUploadDialogAsync();
        _root.Children.Add(upload);

        var refresh = new Button { Content = "刷新列表" };
        refresh.Click += async (_, _) => await RefreshAsync();
        _root.Children.Add(refresh);

        _root.Children.Add(_listCount);
        _root.Children.Add(_list);

        _ = RefreshAsync();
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

        _uploadBar.Value = 0;
        _uploadStage.Text = "准备上传…";

        var panel = new StackPanel { Spacing = 12, Width = 380 };
        panel.Children.Add(new TextBlock
        {
            Text = $"上传：{Path.GetFileName(_selectedPath)}",
            FontWeight = Microsoft.UI.Text.FontWeights.SemiBold,
            TextWrapping = TextWrapping.Wrap,
        });
        panel.Children.Add(_uploadBar);
        panel.Children.Add(_uploadStage);

        _uploadDialog = new ContentDialog
        {
            Title = "正在上传备份",
            Content = panel,
            CloseButtonText = "关闭",
            XamlRoot = XamlRoot,
        };
        // 上传期间禁止关闭，强制用户看到结果
        _uploadDialog.IsPrimaryButtonEnabled = false;

        _ = _uploadDialog.ShowAsync();

        // 启动后台上传
        try
        {
            _repository.StartUpload(_selectedPath, _note.Text);
        }
        catch (Exception ex)
        {
            _uploadStage.Text = $"启动失败：{ex.GetType().Name} {ex.Message}";
            return;
        }

        // 轮询状态
        var maxWait = DateTimeOffset.UtcNow.AddMinutes(2);
        ZKitRepository.UploadStatus status;
        var succeeded = false;
        var failure = "";
        while (DateTimeOffset.UtcNow < maxWait)
        {
            await Task.Delay(300);
            try
            {
                status = _repository.QueryUploadStatus();
            }
            catch (Exception ex)
            {
                _uploadStage.Text = $"查询状态失败：{ex.GetType().Name} {ex.Message}";
                return;
            }
            _uploadBar.Value = status.Percent;
            if (!string.IsNullOrWhiteSpace(status.Error))
            {
                failure = status.Error;
                _uploadStage.Text = $"失败：{status.Error}";
                break;
            }
            _uploadStage.Text = $"{status.Percent}%  {status.Stage}";
            if (status.Done)
            {
                succeeded = true;
                break;
            }
        }
        if (!succeeded && string.IsNullOrWhiteSpace(failure))
            failure = "上传超时，请检查网络后重试";

        // 结果反馈
        if (_uploadDialog is not null)
        {
            _uploadDialog.Title = succeeded ? "上传完成" : "上传失败";
            _uploadDialog.CloseButtonText = "确定";
            if (!succeeded) _uploadStage.Text = failure;
        }
        if (succeeded)
        {
            _selectedPath = null;
            _selected.Text = "未选择文件";
            _note.Text = "";
        }
        await RefreshAsync();
    }

    private async Task ShowInfoAsync(string title, string message)
    {
        var dialog = new ContentDialog
        {
            Title = title,
            Content = new TextBlock { Text = message, TextWrapping = TextWrapping.Wrap },
            CloseButtonText = "确定",
            XamlRoot = XamlRoot,
        };
        await dialog.ShowAsync();
    }

    private async Task RefreshAsync()
    {
        try
        {
            var backups = await Task.Run(() => _repository.ListBackups());
            _list.Children.Clear();
            foreach (var backup in backups)
            {
                _list.Children.Add(BuildItem(backup));
            }
            _listCount.Text = backups.Count == 0 ? "暂无备份" : $"共 {backups.Count} 个备份";
        }
        catch (Exception ex)
        {
            _listCount.Text = $"加载失败：{ex.Message}";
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
        note.Click += (_, _) => OnNoteClick(backup.Id);
        var restore = new Button { Content = "恢复" };
        restore.Click += async (_, _) => await OnRestoreClick(backup);
        var delete = new Button { Content = "删除" };
        delete.Click += async (_, _) => await OnDeleteClick(backup.Id);
        actions.Children.Add(note);
        actions.Children.Add(restore);
        actions.Children.Add(delete);
        panel.Children.Add(actions);

        card.Child = panel;
        return card;
    }

    private void OnNoteClick(string id)
    {
        var dialog = new ContentDialog
        {
            Title = "修改备注",
            PrimaryButtonText = "保存",
            CloseButtonText = "取消",
            XamlRoot = XamlRoot,
        };
        var box = new TextBox { PlaceholderText = "备注" };
        dialog.Content = box;
        dialog.PrimaryButtonClick += async (_, _) =>
        {
            try
            {
                await Task.Run(() => _repository.SetNote(id, box.Text));
                await RefreshAsync();
            }
            catch (Exception ex) { await ShowInfoAsync("修改失败", ex.Message); }
        };
        _ = dialog.ShowAsync();
    }

    private async Task OnRestoreClick(ZKitRepository.Backup backup)
    {
        var dialog = new ContentDialog
        {
            Title = "恢复备份",
            Content = new TextBlock
            {
                Text = "正在下载并校验完整性，请稍候…",
                TextWrapping = TextWrapping.Wrap,
            },
            CloseButtonText = "确定",
            IsPrimaryButtonEnabled = false,
            XamlRoot = XamlRoot,
        };
        _ = dialog.ShowAsync();
        try
        {
            var destination = Path.Combine(ZKitRepository.CacheDir, $"{backup.Id}_{backup.FileName}");
            await Task.Run(() => _repository.DownloadBackup(backup.Id, destination));
            if (backup.Format.Equals("zip", StringComparison.OrdinalIgnoreCase))
            {
                var target = Path.Combine(ZKitRepository.CacheDir, $"restored_{backup.Id}");
                await Task.Run(() => _repository.RestoreZip(destination, target));
                dialog.Content = new TextBlock { Text = $"已安全恢复到：{target}", TextWrapping = TextWrapping.Wrap };
            }
            else
            {
                dialog.Content = new TextBlock { Text = $"已下载到：{destination}", TextWrapping = TextWrapping.Wrap };
            }
        }
        catch (Exception ex)
        {
            dialog.Content = new TextBlock { Text = $"恢复失败：{ex.Message}", TextWrapping = TextWrapping.Wrap };
        }
    }

    private async Task OnDeleteClick(string id)
    {
        try
        {
            await Task.Run(() => _repository.DeleteBackup(id));
            await RefreshAsync();
        }
        catch (Exception ex) { await ShowInfoAsync("删除失败", ex.Message); }
    }

    private static string FormatSize(long bytes)
    {
        if (bytes < 1024) return $"{bytes} B";
        if (bytes < 1024 * 1024) return $"{bytes / 1024.0:F1} KB";
        return $"{bytes / (1024.0 * 1024):F1} MB";
    }
}
