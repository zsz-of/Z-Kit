using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>
/// 启动提醒弹窗：询问是否赞助，含「不再提示」。
/// 直接用原生 ContentDialog 实例（非派生），因此自动获得 WinUI 3 默认样式。
/// </summary>
public static class SponsorReminder
{
    /// <summary>可能被页面导航消费：返回用户是否选择前往赞助页。</summary>
    public static async Task<bool> ShowAsync(XamlRoot root)
    {
        var dialog = new ContentDialog
        {
            XamlRoot = root,
            Title = "赞助支持",
            Content = SponsorHostConfig.ReminderMessage,
            PrimaryButtonText = "前往赞助",
            SecondaryButtonText = "以后再说",
            CloseButtonText = "不再提示",
            DefaultButton = ContentDialogButton.Primary,
        };

        var result = await dialog.ShowAsync();
        if (result == ContentDialogResult.None)
        {
            SponsorState.Suppress();
            return false;
        }
        return result == ContentDialogResult.Primary;
    }
}
