using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using WinRT.Interop;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>备份页：选择 ZIP/JSON、上传、列表、备注、恢复与删除。</summary>
public sealed partial class BackupPage : Page
{
    private readonly ZKitRepository _repository = new();
    private readonly StackPanel _root = new();
    private readonly StackPanel _list = new();
    private readonly TextBox _note = new() { PlaceholderText = "备注（可选）" };
    private readonly TextBlock _message = new();
    private readonly TextBlock _listCount = new() { Opacity = 0.7 };
    private readonly TextBlock _selected = new() { Text = "未选择文件" };
    private string? _selectedPath;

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
        _root.Children.Add(new TextBlock { Text = "备份上传到当前账户的私有仓库", Opacity = 0.7 });

        var pick = new Button { Content = "选择 .zip 或 .json 文件" };
        pick.Click += async (_, _) => await PickFileAsync();
        _root.Children.Add(pick);
        _root.Children.Add(_selected);
        _root.Children.Add(_note);

        var upload = new Button { Content = "上传备份" };
        upload.Click += async (_, _) => await UploadAsync();
        _root.Children.Add(upload);

        var refresh = new Button { Content = "刷新列表" };
        refresh.Click += async (_, _) => await RefreshAsync();
        _root.Children.Add(refresh);

        // 消息必须放在列表之前，否则空列表会把状态文字推到可视区域外。
        _root.Children.Add(_message);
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
        _selected.Text = $"已选择：{file.Name}";
    }

    private async Task UploadAsync()
    {
        if (_selectedPath is null)
        {
            _message.Text = "请先选择文件";
            return;
        }
        _message.Text = "正在上传…";
        try
        {
            var backup = await Task.Run(() => _repository.UploadBackup(_selectedPath, _note.Text));
            _message.Text = $"上传成功：{backup.FileName}";
            _selectedPath = null;
            _selected.Text = "未选择文件";
            _note.Text = "";
            await RefreshAsync();
        }
        catch (Exception ex) { _message.Text = ex.Message; }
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
        catch (Exception ex) { _message.Text = ex.Message; }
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
            Text = $"{backup.Format.ToUpperInvariant()} · {backup.Size} 字节 · {backup.CreatedAt}",
            Opacity = 0.7,
        });
        panel.Children.Add(new TextBlock
        {
            Text = $"备注：{(string.IsNullOrWhiteSpace(backup.Note) ? "无" : backup.Note)}",
            Opacity = 0.7,
        });

        var actions = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
        var note = new Button { Content = "改备注", Tag = backup.Id };
        note.Click += (_, _) => OnNoteClick(backup.Id);
        var restore = new Button { Content = "恢复", Tag = backup.Id };
        restore.Click += async (_, _) => await OnRestoreClick(backup);
        var delete = new Button { Content = "删除", Tag = backup.Id };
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
            catch (Exception ex) { _message.Text = ex.Message; }
        };
        _ = dialog.ShowAsync();
    }

    private async Task OnRestoreClick(ZKitRepository.Backup backup)
    {
        _message.Text = "正在下载并校验…";
        try
        {
            var destination = Path.Combine(ZKitRepository.CacheDir, $"{backup.Id}_{backup.FileName}");
            await Task.Run(() => _repository.DownloadBackup(backup.Id, destination));
            if (backup.Format.Equals("zip", StringComparison.OrdinalIgnoreCase))
            {
                var target = Path.Combine(ZKitRepository.CacheDir, $"restored_{backup.Id}");
                await Task.Run(() => _repository.RestoreZip(destination, target));
                _message.Text = $"已恢复到 {target}";
            }
            else
            {
                _message.Text = $"已下载到 {destination}";
            }
        }
        catch (Exception ex) { _message.Text = ex.Message; }
    }

    private async Task OnDeleteClick(string id)
    {
        try
        {
            await Task.Run(() => _repository.DeleteBackup(id));
            await RefreshAsync();
        }
        catch (Exception ex) { _message.Text = ex.Message; }
    }
}
