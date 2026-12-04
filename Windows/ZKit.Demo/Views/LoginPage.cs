using Microsoft.UI.Dispatching;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media.Imaging;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>账户页：Device Flow 登录、头像展示、退出登录。</summary>
public sealed partial class LoginPage : Page
{
    private readonly ZKitRepository _repository = new();
    private readonly StackPanel _root = new();
    private readonly TextBlock _message = new();
    private ZKitRepository.DeviceAuth? _auth;

    public LoginPage()
    {
        InitializeComponent();
        Padding = new Thickness(32);
        var scroll = new ScrollViewer { Content = _root };
        Content = scroll;
        _root.Spacing = 12;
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
            var clientIdBox = new TextBox
            {
                Header = "GitHub OAuth Client ID",
                PlaceholderText = "在 GitHub 设置 → 开发者设置 → OAuth Apps 中创建并填入 Client ID",
                Text = _repository.ClientId,
            };
            _root.Children.Add(clientIdBox);
            _root.Children.Add(new TextBlock
            {
                Text = "无需 Secret，回调地址选择 Device Flow（urn:ietf:wg:oauth:2.0:oob）。填写后会自动保存在本机。",
                Opacity = 0.7,
                TextWrapping = TextWrapping.Wrap,
            });

            var login = new Button { Content = "使用 GitHub 登录" };
            login.Click += async (_, _) =>
            {
                if (string.IsNullOrWhiteSpace(clientIdBox.Text))
                {
                    _message.Text = "请先填写 GitHub OAuth Client ID";
                    return;
                }
                _repository.SetClientId(clientIdBox.Text);
                await BeginLoginAsync();
            };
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
            var open = new Button { Content = "打开验证页" };
            open.Click += (_, _) => Installer.OpenUrl(_auth.Uri);
            _root.Children.Add(open);

            var confirm = new Button { Content = "我已授权，继续" };
            confirm.Click += async (_, _) => await PollAsync();
            _root.Children.Add(confirm);
        }

        _root.Children.Add(_message);
    }

    private async Task BeginLoginAsync()
    {
        _message.Text = "正在请求设备码…";
        try
        {
            _auth = await Task.Run(() => _repository.StartLogin());
            _message.Text = "请在浏览器输入设备码完成授权";
            Installer.OpenUrl(_auth.Uri);
            Render();
        }
        catch (Exception ex)
        {
            _message.Text = ex.Message;
        }
    }

    private async Task PollAsync()
    {
        if (_auth is null) return;
        _message.Text = "正在确认授权…";
        try
        {
            for (var attempt = 0; attempt < 30; attempt++)
            {
                var result = await Task.Run(() => _repository.PollLogin(_auth.DeviceCode, _auth.Interval));
                if (result.State == ZKitRepository.AuthState.Authorized && result.Token is not null)
                {
                    var user = await Task.Run(() => _repository.FetchUser());
                    _repository.SaveSession(result.Token, user);
                    _auth = null;
                    _message.Text = "登录成功";
                    Render();
                    return;
                }
                if (result.State is ZKitRepository.AuthState.Expired
                    or ZKitRepository.AuthState.Denied
                    or ZKitRepository.AuthState.Failed)
                {
                    _message.Text = $"授权失败：{result.State}";
                    return;
                }
                await Task.Delay(TimeSpan.FromSeconds(_auth.Interval));
            }
            _message.Text = "授权超时，请重试";
        }
        catch (Exception ex)
        {
            _message.Text = ex.Message;
        }
    }
}
