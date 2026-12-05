using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media.Imaging;
using Windows.ApplicationModel.DataTransfer;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>账户页：Device Flow 登录、头像展示、退出登录（XAML + Fluent）。</summary>
public sealed partial class LoginPage : Page
{
    private readonly ZKitRepository _repository = new();
    private ZKitRepository.DeviceAuth? _auth;
    private CancellationTokenSource? _pollingCts;

    public LoginPage()
    {
        InitializeComponent();
        ClientIdBox.Text = _repository.ClientId == ZKitRepository.DefaultClientId
            ? "" : _repository.ClientId;

        LogoutButton.Click += (_, _) =>
        {
            _repository.Logout();
            Render();
        };
        LoginButton.Click += async (_, _) => await SafeAsync(BeginLoginAsync);
        SaveClientIdButton.Click += (_, _) =>
        {
            _repository.SetClientId(ClientIdBox.Text);
            SetStatus(string.IsNullOrWhiteSpace(ClientIdBox.Text)
                ? "已恢复使用内置 Client ID" : "已保存自定义 Client ID", false);
        };
        OpenBrowserButton.Click += (_, _) =>
        {
            if (_auth is not null) Installer.OpenUrl(_auth.Uri);
        };
        SponsorButton.Click += (_, _) => App.NavigateTo("sponsor");
        Unloaded += (_, _) => _pollingCts?.Cancel();
        // 进入账户页时同步 UI：若令牌已被备份页判失效并清除，这里会显示为未登录。
        Render();
    }

    private void Render()
    {
        var user = _repository.CurrentUser();
        var loggedIn = user is not null;
        UserCard.Visibility = loggedIn ? Visibility.Visible : Visibility.Collapsed;
        LoginCard.Visibility = loggedIn ? Visibility.Collapsed : Visibility.Visible;
        DeviceCard.Visibility = _auth is not null ? Visibility.Visible : Visibility.Collapsed;

        if (user is not null)
        {
            if (!string.IsNullOrWhiteSpace(user.AvatarUrl))
                Avatar.ProfilePicture = new BitmapImage(new Uri(user.AvatarUrl));
            DisplayName.Text = user.Name ?? user.Login;
            LoginName.Text = $"@{user.Login}";
        }
        if (_auth is not null)
        {
            UserCode.Text = _auth.UserCode;
        }
    }

    private void SetStatus(string message, bool isError)
    {
        if (string.IsNullOrWhiteSpace(message))
        {
            Status.IsOpen = false;
            return;
        }
        Status.Severity = isError ? InfoBarSeverity.Error : InfoBarSeverity.Success;
        Status.Message = message;
        Status.IsOpen = true;
    }

    private async Task SafeAsync(Func<Task> action)
    {
        try { await action(); }
        catch (Exception ex)
        {
            SetStatus($"{ex.GetType().Name}：{ex.Message}", true);
        }
    }

    private async Task BeginLoginAsync()
    {
        SetStatus("正在请求设备码…", false);
        try
        {
            var auth = await Task.Run(() => _repository.StartLogin());
            _auth = auth;

            try
            {
                var package = new DataPackage();
                package.SetText(auth.UserCode);
                Clipboard.SetContent(package);
                SetStatus("设备码已复制，请在浏览器粘贴并授权", false);
            }
            catch
            {
                SetStatus("请在浏览器输入设备码完成授权", false);
            }

            Installer.OpenUrl(auth.Uri);
            Render();

            _pollingCts?.Cancel();
            _pollingCts = new CancellationTokenSource();
            _ = PollLoopAsync(auth, _pollingCts.Token);
        }
        catch (Exception ex)
        {
            SetStatus(ex.Message, true);
        }
    }

    private async Task PollLoopAsync(ZKitRepository.DeviceAuth auth, CancellationToken token)
    {
        try
        {
            var interval = TimeSpan.FromSeconds(auth.Interval);
            var deadline = DateTimeOffset.UtcNow.AddSeconds(auth.ExpiresIn > 0 ? auth.ExpiresIn : 900);
            while (!token.IsCancellationRequested && DateTimeOffset.UtcNow < deadline)
            {
                await Task.Delay(interval, token);
                var result = await Task.Run(() => _repository.PollLogin(auth.DeviceCode, auth.Interval), token);
                if (result.State == ZKitRepository.AuthState.Authorized && result.Token is not null)
                {
                    var user = await Task.Run(
                        () => { try { return _repository.FetchUser(); } catch { return _repository.CurrentUser(); } },
                        token);
                    if (user is not null) _repository.SaveSession(result.Token, user);
                    RunOnUi(() =>
                    {
                        _auth = null;
                        Render();
                        SetStatus("登录成功", false);
                    });
                    return;
                }
                if (result.State is ZKitRepository.AuthState.Expired
                    or ZKitRepository.AuthState.Denied
                    or ZKitRepository.AuthState.Failed)
                {
                    RunOnUi(() => { _auth = null; Render(); SetStatus($"授权失败：{result.State}", true); });
                    return;
                }
            }
            if (!token.IsCancellationRequested)
                RunOnUi(() => { _auth = null; Render(); SetStatus("授权超时，请重试", true); });
        }
        catch (OperationCanceledException) { }
        catch (Exception ex)
        {
            RunOnUi(() => SetStatus(ex.Message, true));
        }
    }

    private void RunOnUi(Action action) => DispatcherQueue.TryEnqueue(() => action());
}
