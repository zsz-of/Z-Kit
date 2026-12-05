using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media.Imaging;
using Windows.ApplicationModel.DataTransfer;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>账户页：Device Flow 登录、头像展示、退出登录。</summary>
public sealed partial class LoginPage : Page
{
    private readonly ZKitRepository _repository = new();
    private readonly StackPanel _root = new();
    private readonly TextBlock _message = new();
    private ZKitRepository.DeviceAuth? _auth;
    private string _storeClientIdOverride = "";
    private CancellationTokenSource? _pollingCts;

    public LoginPage()
    {
        InitializeComponent();
        _storeClientIdOverride = _repository.ClientId == ZKitRepository.DefaultClientId
            ? ""
            : _repository.ClientId;
        Padding = new Thickness(32);
        var scroll = new ScrollViewer { Content = _root };
        Content = scroll;
        _root.Spacing = 12;
        Unloaded += (_, _) => _pollingCts?.Cancel();
        Render();
    }

    private void Render()
    {
        _root.Children.Clear();
        _root.Children.Add(new TextBlock
        {
            Text = "GitHub 账户",
            FontSize = 28,
            FontWeight = Microsoft.UI.Text.FontWeights.SemiBold,
        });

        var user = _repository.CurrentUser();
        if (user is not null)
        {
            var card = new Border
            {
                Background = (Microsoft.UI.Xaml.Media.Brush)Application.Current.Resources["CardStrokeColorDefaultBrush"],
                CornerRadius = new CornerRadius(12),
                Padding = new Thickness(20),
            };
            var inner = new StackPanel { Spacing = 8 };
            if (!string.IsNullOrWhiteSpace(user.AvatarUrl))
            {
                inner.Children.Add(new PersonPicture
                {
                    ProfilePicture = new BitmapImage(new Uri(user.AvatarUrl)),
                    Width = 72,
                    Height = 72,
                });
            }
            inner.Children.Add(new TextBlock { Text = user.Name ?? user.Login, FontSize = 20 });
            inner.Children.Add(new TextBlock { Text = $"@{user.Login}", Opacity = 0.7 });
            card.Child = inner;
            _root.Children.Add(card);

            var logout = new Button { Content = "退出登录" };
            logout.Click += (_, _) =>
            {
                _repository.Logout();
                Render();
            };
            _root.Children.Add(logout);
        }
        else
        {
            var advanced = new Expander { Header = "高级：自定义 OAuth Client ID（可选）" };
            var clientIdBox = new TextBox
            {
                Header = "留空即使用内置的 ZKit 官方 Client ID",
                Text = _storeClientIdOverride,
            };
            var saveClientId = new Button { Content = "保存自定义 Client ID" };
            saveClientId.Click += (_, _) =>
            {
                _repository.SetClientId(clientIdBox.Text);
                _storeClientIdOverride = clientIdBox.Text;
                _message.Text = string.IsNullOrWhiteSpace(clientIdBox.Text)
                    ? "已恢复使用内置 Client ID"
                    : "已保存自定义 Client ID";
            };
            var advancedPanel = new StackPanel { Spacing = 8, Padding = new Thickness(0, 8, 0, 0) };
            advancedPanel.Children.Add(clientIdBox);
            advancedPanel.Children.Add(saveClientId);
            advanced.Content = advancedPanel;
            _root.Children.Add(advanced);

            var login = new Button { Content = "使用 GitHub 登录" };
            login.Click += async (_, _) => await BeginLoginAsync();
            _root.Children.Add(login);
        }

        if (_auth is not null)
        {
            _root.Children.Add(new TextBlock { Text = "设备码", Opacity = 0.7 });
            _root.Children.Add(new TextBlock
            {
                Text = _auth.UserCode,
                FontSize = 32,
                FontWeight = Microsoft.UI.Text.FontWeights.Bold,
            });
            _root.Children.Add(new TextBlock
            {
                Text = "设备码已自动复制，正在等待授权…",
                Opacity = 0.7,
            });
            var open = new Button { Content = "重新打开验证页" };
            open.Click += (_, _) => Installer.OpenUrl(_auth.Uri);
            _root.Children.Add(open);
        }

        _root.Children.Add(_message);
    }

    private async Task BeginLoginAsync()
    {
        _message.Text = "正在请求设备码…";
        try
        {
            var auth = await Task.Run(() => _repository.StartLogin());
            _auth = auth;

            // 自动复制设备码到剪贴板；复制失败不影响打开浏览器。
            try
            {
                var package = new DataPackage();
                package.SetText(auth.UserCode);
                Clipboard.SetContent(package);
                _message.Text = "设备码已复制，请在浏览器粘贴并授权";
            }
            catch
            {
                _message.Text = "请在浏览器输入设备码完成授权";
            }

            Installer.OpenUrl(auth.Uri);
            Render();

            // 自动持续轮询，无需用户手动点击确认。
            _pollingCts?.Cancel();
            _pollingCts = new CancellationTokenSource();
            _ = PollLoopAsync(auth, _pollingCts.Token);
        }
        catch (Exception ex)
        {
            _message.Text = ex.Message;
        }
    }

    private async Task PollLoopAsync(ZKitRepository.DeviceAuth auth, CancellationToken token)
    {
        try
        {
            // GitHub 要求两次轮询之间至少等待 interval 秒。
            var interval = TimeSpan.FromSeconds(auth.Interval);
            var deadline = DateTimeOffset.UtcNow.AddSeconds(auth.ExpiresIn > 0 ? auth.ExpiresIn : 900);
            while (!token.IsCancellationRequested && DateTimeOffset.UtcNow < deadline)
            {
                await Task.Delay(interval, token);
                var result = await Task.Run(() => _repository.PollLogin(auth.DeviceCode, auth.Interval), token);
                if (result.State == ZKitRepository.AuthState.Authorized && result.Token is not null)
                {
                    // PollLogin 已保存 token；FetchUser 失败时回退到本地账户，不阻断登录。
                    var user = await Task.Run(
                        () => { try { return _repository.FetchUser(); } catch { return _repository.CurrentUser(); } },
                        token);
                    if (user is not null) _repository.SaveSession(result.Token, user);
                    RunOnUi(() =>
                    {
                        _auth = null;
                        _message.Text = "登录成功";
                        Render();
                    });
                    return;
                }
                if (result.State is ZKitRepository.AuthState.Expired
                    or ZKitRepository.AuthState.Denied
                    or ZKitRepository.AuthState.Failed)
                {
                    RunOnUi(() => { _message.Text = $"授权失败：{result.State}"; });
                    return;
                }
            }
            if (!token.IsCancellationRequested)
            {
                RunOnUi(() => { _message.Text = "授权超时，请重试"; });
            }
        }
        catch (OperationCanceledException) { }
        catch (Exception ex)
        {
            RunOnUi(() => { _message.Text = ex.Message; });
        }
    }

    /// <summary>切回 UI 线程更新控件。</summary>
    private void RunOnUi(Action action)
    {
        DispatcherQueue.TryEnqueue(() => action());
    }
}
