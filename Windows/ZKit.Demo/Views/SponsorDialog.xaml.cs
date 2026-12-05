using System.Runtime.InteropServices.WindowsRuntime;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media.Imaging;
using Windows.Graphics.Imaging;
using Windows.Storage;
using Windows.System;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>
/// 赞助弹窗（WinUI ContentDialog）：声明 → 方式选择 → 二维码 → 保存 / 直达。
/// 链接、说明、直达地址全部来自宿主传入的 [config]，组件不内置任何收款信息。
/// </summary>
public sealed partial class SponsorDialog : ContentDialog
{
    private readonly ZKitRepository _repository = new();
    private readonly IReadOnlyList<SponsorMethod> _methods;
    private SponsorMethod? _current;
    private WriteableBitmap? _qr;
    private bool _methodStage;

    public SponsorDialog(SponsorConfig config)
    {
        _methods = config.Methods;
        InitializeComponent();
        DisclaimerText.Text = config.Disclaimer;
        MethodSelector.ItemsSource = _methods.Select(m => m.Label).ToList();
        MethodSelector.SelectedIndex = 0;
    }

    private void Dialog_PrimaryButtonClick(ContentDialog sender, ContentDialogButtonClickEventArgs args)
    {
        if (_methodStage) return;
        args.Cancel = true; // 留在弹窗内，切换到方式选择阶段
        _methodStage = true;
        DisclaimerText.Visibility = Visibility.Collapsed;
        MethodPanel.Visibility = Visibility.Visible;
        PrimaryButtonText = null;
        CloseButtonText = "关闭";
        _current = _methods[0];
        UpdateDirectVisibility();
        _ = LoadQrAsync(_current);
    }

    private void MethodSelector_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (!_methodStage || MethodSelector.SelectedIndex < 0) return;
        _current = _methods[MethodSelector.SelectedIndex];
        UpdateDirectVisibility();
        _ = LoadQrAsync(_current);
    }

    private void UpdateDirectVisibility()
    {
        OpenButton.Visibility = string.IsNullOrWhiteSpace(_current?.DirectUrl)
            ? Visibility.Collapsed : Visibility.Visible;
    }

    private async Task LoadQrAsync(SponsorMethod method)
    {
        try
        {
            StatusText.Text = "正在生成二维码…";
            QrCard.Visibility = Visibility.Collapsed;
            var matrix = await Task.Run(() => _repository.QrGenerate(method.Link));
            _qr = QrRender.FromMatrix(matrix);
            QrImage.Source = _qr;
            QrCard.Visibility = Visibility.Visible;
            QrHint.Text = method.Hint;
            StatusText.Text = "";
        }
        catch (Exception ex)
        {
            StatusText.Text = $"二维码生成失败：{ex.Message}";
        }
    }

    private async void SaveButton_Click(object sender, RoutedEventArgs e)
    {
        if (_qr is null || _current is null)
        {
            StatusText.Text = "二维码尚未生成";
            return;
        }
        try
        {
            var folder = await KnownFolders.PicturesLibrary
                .CreateFolderAsync("ZKit赞助二维码", CreationCollisionOption.OpenIfExists);
            var file = await folder.CreateFileAsync($"{_current.Label}.png", CreationCollisionOption.ReplaceExisting);
            using var stream = await file.OpenAsync(FileAccessMode.ReadWrite);
            var encoder = await BitmapEncoder.CreateAsync(BitmapEncoder.PngEncoderId, stream);
            using var pixelStream = _qr.PixelBuffer.AsStream();
            var bytes = new byte[pixelStream.Length];
            await pixelStream.ReadExactlyAsync(bytes);
            encoder.SetPixelData(
                BitmapPixelFormat.Bgra8, BitmapAlphaMode.Straight,
                (uint)_qr.PixelWidth, (uint)_qr.PixelHeight, 96, 96, bytes);
            await encoder.FlushAsync();
            StatusText.Text = "二维码已保存到图片库";
        }
        catch (Exception ex)
        {
            StatusText.Text = $"保存失败：{ex.Message}";
        }
    }

    private async void OpenButton_Click(object sender, RoutedEventArgs e)
    {
        var url = _current?.DirectUrl;
        if (string.IsNullOrWhiteSpace(url)) return;
        try
        {
            var ok = await Launcher.LaunchUriAsync(new Uri(url));
            if (!ok) StatusText.Text = "无法打开，请检查是否已安装对应应用";
        }
        catch (Exception ex)
        {
            StatusText.Text = $"无法打开：{ex.Message}";
        }
    }
}
