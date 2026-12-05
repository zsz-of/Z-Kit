using System.Text.Json;

namespace ZKit.Demo.Core;

/// <summary>
/// 赞助本地状态：冷启动计数、提醒间隔、不再提示、协议是否已接受。
/// 数据存于 LocalApplicationData 下的 JSON（与 TokenStore 一致，适用于未打包的 WinUI 3 应用）。
/// 不能用 ApplicationData.Current.LocalSettings：未打包应用缺少包标识会抛异常。
/// </summary>
public static class SponsorState
{
    private sealed class Data
    {
        public int Launches { get; set; }
        public int LastReminder { get; set; }
        public bool Suppressed { get; set; }
        public bool Agreed { get; set; }
    }

    private static readonly string Path = System.IO.Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
        "Z-Kit", "sponsor.json");

    private static Data _cache = Load();

    private static Data Load()
    {
        try
        {
            if (!File.Exists(Path)) return new Data();
            return JsonSerializer.Deserialize<Data>(File.ReadAllText(Path)) ?? new Data();
        }
        catch { return new Data(); }
    }

    private static void Save()
    {
        try
        {
            System.IO.Directory.CreateDirectory(System.IO.Path.GetDirectoryName(Path)!);
            File.WriteAllText(Path, JsonSerializer.Serialize(_cache));
        }
        catch { }
    }

    public static int RemindEvery { get; private set; } = 0;

    /// <summary>宿主配置：每 N 次冷启动提醒一次（0 表示关闭提醒）。</summary>
    public static void Configure(int remindEvery) => RemindEvery = Math.Max(0, remindEvery);

    public static void OnLaunch()
    {
        _cache.Launches++;
        Save();
    }

    public static void Suppress()
    {
        _cache.Suppressed = true;
        Save();
    }

    /// <summary>本次启动是否该弹提醒（第 1 次不弹；每 N 次弹一次；记录上次提醒计数避免重复）。</summary>
    public static bool ConsumePending()
    {
        if (RemindEvery <= 0 || _cache.Suppressed) return false;
        var n = _cache.Launches;
        if (n <= 1 || n % RemindEvery != 0 || _cache.LastReminder == n) return false;
        _cache.LastReminder = n;
        Save();
        return true;
    }

    public static bool AgreementAccepted => _cache.Agreed;

    public static void AcceptAgreement()
    {
        _cache.Agreed = true;
        Save();
    }
}
