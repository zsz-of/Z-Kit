using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>更新页：检查 Release、SHA-256 校验、静默安装并重启应用。</summary>
public sealed partial class UpdatePage : Page
{
    private readonly ZKitRepository _repository = new();
    private readonly StackPanel _root = new();
    private readonly TextBlock _message = new();
    private ZKitRepository.Update? _update;

    public UpdatePage()
    {
        InitializeComponent();
        Padding = new Thickness(32);
        Content = new ScrollViewer { Content = _root };
        _root.Spacing = 12;

        _root.Children.Add(new TextBlock
        {
            Text = "应用更新",
            FontSize = 28,
            FontWeight = Microsoft.UI.Text.FontWeights.SemiBold,
        });
        _root.Children.Add(new TextBlock
        {
            Text = "从 GitHub Release 获取匹配当前平台的安装包",
            Opacity = 0.7,
        });

        var check = new Button { Content = "检查更新" };
        check.Click += async (_, _) => await CheckAsync();
        _root.Children.Add(check);

        var details = new StackPanel { Spacing = 8 };
        _root.Children.Add(details);
        _root.Children.Add(_message);
        _details = details;
    }

    private readonly StackPanel _details;

    private async Task CheckAsync()
    {
        _message.Text = "正在检查更新…";
        try
        {
            _update = await Task.Run(() => _repository.CheckUpdate());
            _message.Text = _update is null ? "当前已是最新版本" : $"发现新版本 {_update.Version}";
            _details.Children.Clear();
            if (_update is not null)
            {
                _details.Children.Add(new TextBlock
                {
                    Text = $"版本 {_update.Version}",
                    FontSize = 20,
                    FontWeight = Microsoft.UI.Text.FontWeights.SemiBold,
                });
                _details.Children.Add(new TextBlock { Text = _update.Notes, TextWrapping = TextWrapping.Wrap });

                var github = new Button { Content = "从 GitHub 下载并安装" };
                github.Click += async (_, _) => await DownloadAndInstallAsync(false);
                _details.Children.Add(github);

                if (!string.IsNullOrWhiteSpace(_update.LanzouUrl))
                {
                    var lanzou = new Button { Content = "从蓝奏云下载并安装（加速）" };
                    lanzou.Click += async (_, _) => await DownloadAndInstallAsync(true);
                    _details.Children.Add(lanzou);
                }
            }
        }
        catch (Exception ex) { _message.Text = ex.Message; }
    }

    private async Task DownloadAndInstallAsync(bool preferLanzou)
    {
        if (_update is null) return;
        _message.Text = "正在下载并校验 SHA-256…";
        try
        {
            var destination = Path.Combine(ZKitRepository.CacheDir, $"update_{_update.Version}.exe");
            var downloaded = await Task.Run(() => _repository.DownloadUpdate(_update, destination, preferLanzou));
            _message.Text = "已通过完整性校验，正在请求安装…";
            var result = await Installer.InstallAsync(downloaded);
            _message.Text = result;
        }
        catch (Exception ex) { _message.Text = ex.Message; }
    }
}
