using ZKit.Demo.Core;

namespace ZKit.Demo.Views;

/// <summary>备份页 ListView 的展示模型，供 x:Bind 绑定。</summary>
public sealed class BackupItem
{
    public string Id { get; init; } = "";
    public string FileName { get; init; } = "";
    public string Meta { get; init; } = "";
    public string NoteText { get; init; } = "";
    public ZKitRepository.Backup Backup { get; init; } = default!;
}
