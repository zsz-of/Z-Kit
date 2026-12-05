using System.Diagnostics;

namespace ZKit.Demo.Core;

/// <summary>
/// Windows 安装桥：仅执行已通过 SHA-256 校验且参数来自 Release 元数据的安装包。
/// </summary>
public static class Installer
{
    public static async Task<string> InstallAsync(ZKitRepository.Downloaded downloaded)
    {
        if (!File.Exists(downloaded.Path))
            throw new FileNotFoundException("安装包不存在", downloaded.Path);

        var startInfo = new ProcessStartInfo(downloaded.Path)
        {
            UseShellExecute = true,
            Verb = "runas", // UAC 提权，用户确认一次
            Arguments = string.Join(" ", downloaded.SilentArgs.Select(Quote)),
        };

        using var process = Process.Start(startInfo)
            ?? throw new InvalidOperationException("无法启动安装程序");
        await process.WaitForExitAsync();
        if (process.ExitCode != 0)
            throw new InvalidOperationException($"安装程序退出码：{process.ExitCode}");

        if (!string.IsNullOrWhiteSpace(downloaded.RestartExecutable))
        {
            Restart(downloaded.RestartExecutable);
            return "安装完成，已重启应用";
        }
        return "安装完成";
    }

    private static void Restart(string executable)
    {
        var name = Path.GetFileNameWithoutExtension(executable);
        foreach (var running in Process.GetProcessesByName(name))
        {
            running.Kill(entireProcessTree: true);
        }
        Process.Start(new ProcessStartInfo(executable) { UseShellExecute = true });
    }

    /// <summary>参数来自已验证的 Release 元数据，但仍需正确加引号避免空格拆分。</summary>
    private static string Quote(string argument)
    {
        if (string.IsNullOrEmpty(argument)) return "\"\"";
        if (argument.All(c => char.IsLetterOrDigit(c) || c is '-' or '_' or '/' or '.')) return argument;
        return "\"" + argument.Replace("\"", "\\\"") + "\"";
    }

    public static void OpenUrl(string url)
    {
        Process.Start(new ProcessStartInfo(url) { UseShellExecute = true });
    }
}
