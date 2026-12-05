using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media.Imaging;
using Windows.ApplicationModel.DataTransfer;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>账户页：Device Flow 登录、头像展示、退出登录（Fluent Design）。</summary>
public sealed partial class LoginPage : Page
{
    private readonly ZKitRepository _repository = new();
    private readonly StackPanel _root = new();
    private readonly TextBlock _message = FluentUi.Caption("");
    private readonly InfoBar _status = FluentUi.StatusBar();
    private ZKitRepository.DeviceAuth? _auth;
    private string _storeClientIdOverride = "";
    private CancellationTokenSource? _pollingCts;

    public LoginPage()
    {
        InitializeComponent();
        _storeClientIdOverride = _repository.ClientId == ZKitRepository.DefaultClientId
            ? ""
            : _repository.ClientId;
        Padding = new Thickness(36);
        Content = new ScrollViewer
        {
            Content = _root,
            HorizontalScrollMode = ScrollMode.Disabled,
            VerticalScrollBarVisibility = ScrollBarVisibility.Auto,
        };
        _root.Spacing = FluentUi.SpaceLg;
        Unloaded += (_, _) => _pollingCts?.Cancel();
        Render();
    }

    private void Render()
    {
        _root.Children.Clear();
        _root.Children.Add(FluentUi.Title("GitHub 账户"));
        _root.Children.Add(FluentUi.Subtitle("登录后可将设置与数据备份到你的私有仓库"));
        _root.Children.Add(_status);

        var user = _repository.CurrentUser();
        if (user is not null)
        {
            var inner = new StackPanel { Spacing = FluentUi.SpaceMd };
            if (!string.IsNullOrWhiteSpace(user.AvatarUrl))
            {
                inner.Children.Add(new PersonPicture
                {
                    ProfilePicture = new BitmapImage(new Uri(user.AvatarUrl)),
                    Width = 88,
                    Height = 88,
                });
            }
            inner.Children.Add(FluentUi.Body(user.Name ?? user.Login));
            inner.Children.Add(FluentUi.Caption($"@{user.Login}"));
            inner.Children.Add(FluentUi.Caption("登录状态：已授权"));
            _root.Children.Add(FluentUi.Card(inner));

            var logout = new Button { Content = "退出登录" };
            logout.Click += (_, _) => { _repository.Logout(); Render(); };
            _root.Children.Add(logout);
        }
        else
        {
            var inner = new StackPanel { Spacing = FluentUi.SpaceMd };
            inner.Children.Add(FluentUi.Subtitle("连接 GitHub"));
            inner.Children.Add(FluentUi.Caption(
                "使用设备码授权，组件将自动创建名为 zkit-backup-<用户名> 的私有仓库"));
            var login = FluentUi.AccentButton("使用 GitHub 登录");
            login.Click += async (_, _) => await SafeAsync(BeginLoginAsync);
            inner.Children.Add(login);

            var advanced = new Expander { Header = "高级：自定义 OAuth Client ID（可选）" };
            var clientIdBox = new TextBox
            {
                Header = "留空即使用内置的 ZKit 官方 Client ID",
                Text = _storeClientIdOverride,
            };
            var saveClientId = new Button { Content = "保存" };
            saveClientId.Click += (_, _) =>
            {
                _repository.SetClientId(clientIdBox.Text);
                _storeClientIdOverride = clientIdBox.Text;
                FluentUi.ShowStatus(_status,
                    string.IsNullOrWhiteSpace(clientIdBox.Text)
                        ? "已恢复使用内置 Client ID"
                        : "已保存自定义 Client ID", false);
            };
            var advancedPanel = new StackPanel { Spacing = FluentUi.SpaceSm, Padding = new Thickness(0, 8, 0, 0) };
            advancedPanel.Children.Add(clientIdBox);
            advancedPanel.Children.Add(saveClientId);
            advanced.Content = advancedPanel;
            inner.Children.Add(advanced);
            _root.Children.Add(FluentUi.Card(inner));
        }

        if (_auth is not null)
        {
            var inner = new StackPanel { Spacing = FluentUi.SpaceMd };
            inner.Children.Add(FluentUi.Caption("设备码"));
            inner.Children.Add(new TextBlock
            {
                Text = _auth.UserCode,
                FontSize = 34,
                FontWeight = Microsoft.UI.Text.FontWeights.Bold,
                Foreground = FluentUi.Brush("AccentFillColorDefaultBrush"),
            });
            inner.Children.Add(FluentUi.Caption("设备码已自动复制，正在等待授权…"));
            var open = new Button { Content = "重新打开验证页" };
            open.Click += (_, _) => Installer.OpenUrl(_auth.Uri);
            inner.Children.Add(open);
            _root.Children.Add(FluentUi.Card(inner));
        }

        _root.Children.Add(_message);
    }

    private async Task SafeAsync(Func<Task> action)
    {
        try { await action(); }
        catch (Exception ex)
        {
            FluentUi.ShowStatus(_status, $"{ex.GetType().Name}：{ex.Message}", true);
        }
    }

    private async Task BeginLoginAsync()
    {
        FluentUi.ShowStatus(_status, "正在请求设备码…", false);
        try
        {
            var auth = await Task.Run(() => _repository.StartLogin());
            _auth = auth;

            try
            {
                var package = new DataPackage();
                package.SetText(auth.UserCode);
                Clipboard.SetContent(package);
                FluentUi.ShowStatus(_status, "设备码已复制，请在浏览器粘贴并授权", false);
            }
            catch
            {
                FluentUi.ShowStatus(_status, "请在浏览器输入设备码完成授权", false);
            }

            Installer.OpenUrl(auth.Uri);
            Render();

            _pollingCts?.Cancel();
            _pollingCts = new CancellationTokenSource();
            _ = PollLoopAsync(auth, _pollingCts.Token);
        }
        catch (Exception ex)
        {
            FluentUi.ShowStatus(_status, ex.Message, true);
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
                        FluentUi.ShowStatus(_status, "登录成功", false);
                    });
                    return;
                }
                if (result.State is ZKitRepository.AuthState.Expired
                    or ZKitRepository.AuthState.Denied
                    or ZKitRepository.AuthState.Failed)
                {
                    RunOnUi(() => FluentUi.ShowStatus(_status, $"授权失败：{result.State}", true));
                    return;
                }
            }
            if (!token.IsCancellationRequested)
                RunOnUi(() => FluentUi.ShowStatus(_status, "授权超时，请重试", true));
        }
        catch (OperationCanceledException) { }
        catch (Exception ex)
        {
            RunOnUi(() => FluentUi.ShowStatus(_status, ex.Message, true));
        }
    }

    private void RunOnUi(Action action) => DispatcherQueue.TryEnqueue(() => action());
}
