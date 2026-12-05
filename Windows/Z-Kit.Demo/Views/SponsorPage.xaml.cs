using System.Runtime.InteropServices.WindowsRuntime;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Automation;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Microsoft.UI.Xaml.Media.Imaging;
using Windows.Graphics.Imaging;
using Windows.Storage;
using Windows.Storage.Pickers;
using WinRT.Interop;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>
/// 赞助页面：必须先接受协议才展示二维码。链接与说明由宿主配置传入，组件不内置收款信息。
/// </summary>
public sealed partial class SponsorPage : Page
{
    private readonly ZKitRepository _repository = new();
    private readonly IReadOnlyList<SponsorMethod> _methods;
    private readonly Dictionary<int, WriteableBitmap> _qrImages = new();

    public SponsorPage()
    {
        _methods = SponsorHostConfig.CreateSponsorConfig().Methods;
        InitializeComponent();
        AgreementText.Text = SponsorHostConfig.Disclaimer;
        AcceptButton.Click += AcceptButton_Click;
        DeclineButton.Click += (_, _) => Frame?.GoBack();
        RenderGate();
    }

    private void RenderGate()
    {
        var accepted = SponsorState.AgreementAccepted;
        AgreementCard.Visibility = accepted ? Visibility.Collapsed : Visibility.Visible;
        QrSection.Visibility = accepted ? Visibility.Visible : Visibility.Collapsed;
        if (accepted && QrPanel.Children.Count == 0) BuildQrCards();
    }

    private void AcceptButton_Click(object sender, RoutedEventArgs e)
    {
        SponsorState.AcceptAgreement();
        RenderGate();
    }

    private void BuildQrCards()
    {
        for (int i = 0; i < _methods.Count; i++)
        {
            var method = _methods[i];
            var card = new Border
            {
                Style = Application.Current.Resources["ZKitCard"] as Style,
                MinWidth = 280,
                MaxWidth = 320,
            };
            var panel = new StackPanel { Spacing = 12, HorizontalAlignment = HorizontalAlignment.Center };

            panel.Children.Add(new TextBlock
            {
                Text = method.Label,
                Style = Application.Current.Resources["ZKitCardTitle"] as Style,
                HorizontalAlignment = HorizontalAlignment.Center,
            });

            var qrBorder = new Border
            {
                Width = 216,
                Height = 216,
                Padding = new Thickness(8),
                Background = new SolidColorBrush(Microsoft.UI.Colors.White),
                CornerRadius = new CornerRadius(8),
                HorizontalAlignment = HorizontalAlignment.Center,
            };
            var image = new Image { Width = 200, Height = 200 };
            AutomationProperties.SetName(image, $"{method.Label}赞助二维码");
            qrBorder.Child = image;
            panel.Children.Add(qrBorder);

            if (!string.IsNullOrWhiteSpace(method.Hint))
            {
                panel.Children.Add(new TextBlock
                {
                    Text = method.Hint,
                    Style = Application.Current.Resources["ZKitCaption"] as Style,
                    TextAlignment = TextAlignment.Center,
                    TextWrapping = TextWrapping.Wrap,
                });
            }

            var saveButton = new Button
            {
                Content = "保存二维码",
                Style = Application.Current.Resources["ZKitButton"] as Style,
                HorizontalAlignment = HorizontalAlignment.Center,
                Tag = i,
            };
            saveButton.Click += SaveButton_Click;
            panel.Children.Add(saveButton);

            card.Child = panel;
            QrPanel.Children.Add(card);
            _ = LoadQrAsync(i, method, image);
        }
    }

    private async Task LoadQrAsync(int index, SponsorMethod method, Image image)
    {
        try
        {
            var matrix = await Task.Run(() => _repository.QrGenerate(method.Link));
            var bitmap = QrRender.FromMatrix(matrix);
            _qrImages[index] = bitmap;
            image.Source = bitmap;
        }
        catch (Exception ex)
        {
            StatusText.Text = $"{method.Label}二维码生成失败：{ex.Message}";
        }
    }

    private async void SaveButton_Click(object sender, RoutedEventArgs e)
    {
        if (sender is not Button button || button.Tag is not int index) return;
        if (!_qrImages.TryGetValue(index, out var bitmap))
        {
            StatusText.Text = "二维码尚未生成";
            return;
        }
        var method = _methods[index];

        var picker = new FileSavePicker
        {
            SuggestedStartLocation = PickerLocationId.PicturesLibrary,
            SuggestedFileName = $"Z-Kit_{method.Label}",
        };
        picker.FileTypeChoices.Add("PNG 图片", new List<string> { ".png" });
        if (App.CurrentWindow is not null)
        {
            var hwnd = WindowNative.GetWindowHandle(App.CurrentWindow);
            InitializeWithWindow.Initialize(picker, hwnd);
        }
        var file = await picker.PickSaveFileAsync();
        if (file is null) return; // 取消则不保存

        try
        {
            using var stream = await file.OpenAsync(FileAccessMode.ReadWrite);
            var encoder = await BitmapEncoder.CreateAsync(BitmapEncoder.PngEncoderId, stream);
            using var pixelStream = bitmap.PixelBuffer.AsStream();
            var bytes = new byte[pixelStream.Length];
            await pixelStream.ReadExactlyAsync(bytes);
            encoder.SetPixelData(
                BitmapPixelFormat.Bgra8, BitmapAlphaMode.Straight,
                (uint)bitmap.PixelWidth, (uint)bitmap.PixelHeight, 96, 96, bytes);
            await encoder.FlushAsync();
            await ShowSavedCheckAsync(button);
        }
        catch (Exception ex)
        {
            StatusText.Text = $"保存失败：{ex.Message}";
        }
    }

    private async Task ShowSavedCheckAsync(Button button)
    {
        var original = button.Content;
        var check = new TextBlock
        {
            Text = "✓",
            FontSize = 18,
            Foreground = new SolidColorBrush(Microsoft.UI.Colors.Green),
            HorizontalAlignment = HorizontalAlignment.Center,
        };
        check.Opacity = 0;
        button.Content = check;

        var storyboard = new Microsoft.UI.Xaml.Media.Animation.Storyboard();
        var fade = new Microsoft.UI.Xaml.Media.Animation.DoubleAnimation
        {
            From = 0, To = 1, Duration = TimeSpan.FromMilliseconds(220),
        };
        Microsoft.UI.Xaml.Media.Animation.Storyboard.SetTarget(fade, check);
        Microsoft.UI.Xaml.Media.Animation.Storyboard.SetTargetProperty(fade, "Opacity");
        storyboard.Children.Add(fade);
        storyboard.Begin();

        await Task.Delay(1500);
        button.Content = original;
        StatusText.Text = "二维码已保存";
    }
}
