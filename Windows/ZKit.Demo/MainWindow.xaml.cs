using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using ZKit.Demo.Views;

namespace ZKit.Demo;

public sealed partial class MainWindow : Window
{
    public MainWindow()
    {
        InitializeComponent();
        NavView.SelectedItem = NavView.MenuItems[0];
    }

    private void NavView_SelectionChanged(NavigationView sender, NavigationViewSelectionChangedEventArgs args)
    {
        if (args.SelectedItem is not NavigationViewItem item) return;
        var tag = item.Tag?.ToString();
        var pageType = tag switch
        {
            "backup" => typeof(BackupPage),
            "update" => typeof(UpdatePage),
            _ => typeof(LoginPage),
        };
        ContentFrame.Navigate(pageType);
    }
}
