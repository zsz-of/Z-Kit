using Microsoft.UI.Xaml.Media.Imaging;

namespace ZKit.Demo.Core;

public enum AboutIconShape { Circle, RoundedSquare, None }

/// <summary>关于页图标：深浅色各一张，形状由宿主配置。</summary>
public sealed record AboutIcon(
    AboutIconShape Shape,
    BitmapImage Light,
    BitmapImage Dark);

public sealed record AboutLink(string Label, string Url);

/// <summary>关于页配置，全部由宿主传入，组件不内置任何作者或仓库信息。</summary>
public sealed record AboutConfig(
    string AppName,
    string Author,
    string Version,
    string GitHubUrl,
    string Description,
    IReadOnlyList<AboutLink> Links,
    AboutIcon? Icon);

/// <summary>更新源：owner/repo 由软件决定，不在组件里硬编码。</summary>
public sealed record UpdateSource(string Owner, string Repo);
