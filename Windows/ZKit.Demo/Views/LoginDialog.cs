using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>
/// 登录弹窗：显示设备码与验证地址，水平进度条表示正在等待授权，
/// 后台自动轮询直到授权成功 / 失败 / 超时，全程无需在主页跳转。
/// </summary>
public sealed class LoginDialog : ContentDialog
{
    private readonly ZKitRepository _repository = new();
    private CancellationTokenSource? _cts;
    private readonly TextBlock _codeText;
    private readonly TextBlock _hintText;
    private readonly ProgressBar _progress;
    private readonly Button _openBrowser;

    public event EventHandler? LoggedIn;

    public LoginDialog()
    {
        // 派生自 ContentDialog 必须显式套用默认样式，否则外边框退回 Windows 10 老 UI。
        Style = Application.Current.Resources["DefaultContentDialogStyle"] as Style;
        Title = "登录 GitHub";
        PrimaryButtonText = "取消";
        DefaultButton = ContentDialogButton.Primary;
        IsPrimaryButtonEnabled = true;

        var panel = new StackPanel { Spacing = 16, Width = 420 };
        _codeText = new TextBlock
        {
            FontSize = 34, FontWeight = Microsoft.UI.Text.FontWeights.Bold,
            HorizontalAlignment = HorizontalAlignment.Center,
            Foreground = Application.Current.Resources["AccentTextFillColorPrimaryBrush"] as Brush,
        };
        _hintText = new TextBlock
        {
            Text = "正在请求设备码…", TextWrapping = TextWrapping.Wrap,
            Style = Application.Current.Resources["ZKitCaption"] as Style,
        };
        _progress = new ProgressBar { IsIndeterminate = true, Height = 4 };
        _openBrowser = new Button
        {
            Content = "重新打开验证页", HorizontalAlignment = HorizontalAlignment.Center,
            Style = Application.Current.Resources["ZKitButton"] as Style,
        };
        _openBrowser.Click += (_, _) => { if (_auth is not null) Installer.OpenUrl(_auth.Uri); };

        panel.Children.Add(new TextBlock
        {
            Text = "设备码", Style = Application.Current.Resources["ZKitCaption"] as Style,
            HorizontalAlignment = HorizontalAlignment.Center,
        });
        panel.Children.Add(_codeText);
        panel.Children.Add(_progress);
        panel.Children.Add(_hintText);
        panel.Children.Add(_openBrowser);
        Content = panel;
    }

    private ZKitRepository.DeviceAuth? _auth;

    public async Task ShowAsync(XamlRoot root)
    {
        XamlRoot = root;
        _ = StartAsync();
        await base.ShowAsync();
        _cts?.Cancel();
    }

    private async Task StartAsync()
    {
        try
        {
            _auth = await Task.Run(() => _repository.StartLogin());
            _codeText.Text = _auth.UserCode;
            _hintText.Text = "设备码已复制，请在浏览器粘贴并授权；正在等待授权…";
            try
            {
                var pkg = new Windows.ApplicationModel.DataTransfer.DataPackage();
                pkg.SetText(_auth.UserCode);
                Windows.ApplicationModel.DataTransfer.Clipboard.SetContent(pkg);
            }
            catch { }
            Installer.OpenUrl(_auth.Uri);

            _cts = new CancellationTokenSource();
            await PollAsync(_auth, _cts.Token);
        }
        catch (OperationCanceledException) { }
        catch (Exception ex)
        {
            _hintText.Text = $"登录失败：{ex.Message}";
            _progress.IsIndeterminate = false;
        }
    }

    private async Task PollAsync(ZKitRepository.DeviceAuth auth, CancellationToken token)
    {
        var deadline = DateTimeOffset.UtcNow.AddSeconds(auth.ExpiresIn > 0 ? auth.ExpiresIn : 900);
        var interval = TimeSpan.FromSeconds(Math.Max(1, auth.Interval));
        while (!token.IsCancellationRequested && DateTimeOffset.UtcNow < deadline)
        {
            await Task.Delay(interval, token);
            var result = await Task.Run(() => _repository.PollLogin(auth.DeviceCode, auth.Interval), token);
            if (result.State == ZKitRepository.AuthState.Authorized && result.Token is not null)
            {
                var user = await Task.Run(
                    () => { try { return _repository.FetchUser(); } catch { return _repository.CurrentUser(); } }, token);
                if (user is not null) _repository.SaveSession(result.Token, user);
                DispatcherQueue.TryEnqueue(() =>
                {
                    _hintText.Text = "登录成功";
                    _progress.IsIndeterminate = false;
                    _progress.Value = 100;
                    LoggedIn?.Invoke(this, EventArgs.Empty);
                    Hide();
                });
                return;
            }
            if (result.State is ZKitRepository.AuthState.Expired
                or ZKitRepository.AuthState.Denied
                or ZKitRepository.AuthState.Failed)
            {
                DispatcherQueue.TryEnqueue(() =>
                {
                    _hintText.Text = $"授权失败：{result.State}";
                    _progress.IsIndeterminate = false;
                });
                return;
            }
        }
        if (!token.IsCancellationRequested)
            DispatcherQueue.TryEnqueue(() =>
            {
                _hintText.Text = "授权超时，请重试";
                _progress.IsIndeterminate = false;
            });
    }
}
