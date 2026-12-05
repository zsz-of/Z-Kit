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
/// 赞助弹窗（原生 WinUI ContentDialog）：声明 + 方式二维码并排展示。
/// 链接与说明由宿主传入的 [config] 提供，组件不内置收款信息。
/// 保存必须先在文件选择器确定位置；取消则不保存，成功后显示对勾动画。
/// </summary>
public sealed partial class SponsorDialog : ContentDialog
{
    private readonly ZKitRepository _repository = new();
    private readonly IReadOnlyList<SponsorMethod> _methods;
    private readonly Dictionary<int, WriteableBitmap> _qrImages = new();

    public SponsorDialog(SponsorConfig config)
    {
        _methods = config.Methods;
        InitializeComponent();
        DisclaimerText.Text = config.Disclaimer;
        BuildQrCards();
    }

    private void Dialog_Loaded(object sender, RoutedEventArgs e)
    {
        var width = XamlRoot?.Size.Width ?? 0;
        QrPanel.Orientation = width >= 760 ? Orientation.Horizontal : Orientation.Vertical;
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

        // 必须先选择保存位置；用户取消则直接返回，不保存。
        var picker = new FileSavePicker
        {
            SuggestedStartLocation = PickerLocationId.PicturesLibrary,
            SuggestedFileName = $"ZKit_{method.Label}",
        };
        picker.FileTypeChoices.Add("PNG 图片", new List<string> { ".png" });
        if (App.CurrentWindow is not null)
        {
            var hwnd = WindowNative.GetWindowHandle(App.CurrentWindow);
            InitializeWithWindow.Initialize(picker, hwnd);
        }
        var file = await picker.PickSaveFileAsync();
        if (file is null) return;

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

    /// <summary>成功后按钮短暂显示对勾动画，再恢复原文字。</summary>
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
