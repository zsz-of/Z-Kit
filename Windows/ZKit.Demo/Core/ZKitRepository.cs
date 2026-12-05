using System.Text.Json.Nodes;

namespace ZKit.Demo.Core;

/// <summary>业务门面：把 rust 核心的 JSON 协议包装成 C# 模型。</summary>
public sealed class ZKitRepository
{
    private readonly TokenStore _store = new();

    /// 内置官方 Client ID，用户无需输入；安全存储中的值仅作为高级覆盖。
    public const string DefaultClientId = "Ov23liRk2fK9gEwUwVwW";
    public string ClientId => string.IsNullOrWhiteSpace(_store.ClientId) ? DefaultClientId : _store.ClientId!;
    public bool HasClientId => !string.IsNullOrWhiteSpace(ClientId);
    public void SetClientId(string clientId) => _store.SetClientId(clientId);
    public const string AppId = "zkit-demo";
    public const string UpdateOwner = "zsz-of";
    public const string UpdateRepo = "ZKit";

    public sealed record User(string Login, string? Name, string AvatarUrl);
    public sealed record DeviceAuth(string DeviceCode, string UserCode, string Uri, long Interval, long ExpiresIn);
    public enum AuthState { Pending, Authorized, Expired, Denied, Failed }
    public sealed record AuthResult(AuthState State, string? Token);

    public sealed record Backup(
        string Id, string FileName, long Size, string CreatedAt, string Note, string Format);

    public sealed record InstallInfo(IReadOnlyList<string> SilentArgs, string? RestartExecutable);

    public sealed record Update(
        string Version, string Notes, string ReleaseUrl, string DownloadUrl,
        string? LanzouUrl, string? LanzouPassword, string? Digest, string InstallerKind = "exe",
        InstallInfo? Install = null);

    public sealed record Downloaded(string Path, string Sha256, IReadOnlyList<string> SilentArgs, string? RestartExecutable);

    public sealed record QrMatrix(int Width, IReadOnlyList<int> Modules);

    /// <summary>由宿主传入的链接生成二维码矩阵；不内置任何收款地址。</summary>
    public QrMatrix QrGenerate(string content)
    {
        var result = ZKitBridge.Call("qr_generate", new JsonObject { ["content"] = content });
        var width = result["width"]!.GetValue<int>();
        var modules = result["modules"]!.AsArray()
            .Select(node => node!.GetValue<int>())
            .ToList();
        return new QrMatrix(width, modules);
    }

    public bool IsLoggedIn => _store.IsLoggedIn;
    public User? CurrentUser()
    {
        var account = _store.Account;
        return string.IsNullOrWhiteSpace(account) ? null : new User(account, null, _store.Avatar ?? "");
    }

    public void Logout() => _store.Clear();

    public DeviceAuth StartLogin()
    {
        var result = ZKitBridge.Call("login_start", new JsonObject { ["client_id"] = ClientId });
        return new DeviceAuth(
            result["device_code"]!.GetValue<string>(),
            result["user_code"]!.GetValue<string>(),
            result["verification_uri"]!.GetValue<string>(),
            result["interval"]?.GetValue<long>() ?? 5,
            result["expires_in"]?.GetValue<long>() ?? 900);
    }

    public AuthResult PollLogin(string deviceCode, long interval)
    {
        var result = ZKitBridge.Call("login_poll", new JsonObject
        {
            ["client_id"] = ClientId,
            ["device_code"] = deviceCode,
            ["interval"] = interval,
        });
        var state = result["state"]?.GetValue<string>() switch
        {
            "Authorized" => AuthState.Authorized,
            "Expired" => AuthState.Expired,
            "Denied" => AuthState.Denied,
            "Pending" or "SlowDown" => AuthState.Pending,
            _ => AuthState.Failed,
        };
        var token = state == AuthState.Authorized
            ? result["token"]?.GetValue<string>()
            : null;
        if (!string.IsNullOrWhiteSpace(token)) _store.SetToken(token);
        return new AuthResult(state, token);
    }

    public User FetchUser()
    {
        var result = ZKitBridge.Call("user", new JsonObject { ["token"] = _store.Token ?? "" });
        var user = new User(
            result["login"]!.GetValue<string>(),
            result["name"]?.GetValue<string>(),
            result["avatar_url"]?.GetValue<string>() ?? "");
        return user;
    }

    public void SaveToken(string token) => _store.SetToken(token);
    public void SaveSession(string token, User user) => _store.Set(token, user.Login, user.AvatarUrl);
    public void RefreshProfile(User user) => _store.SetAccount(user.Login, user.AvatarUrl);

    private string Owner => _store.Account ?? throw new ZKitException("请先登录 GitHub");
    private string Repo => $"zkit-backup-{Owner}";

    private JsonObject BasePayload() => new()
    {
        ["token"] = _store.Token ?? "",
        ["owner"] = Owner,
        ["repo"] = Repo,
        ["app_id"] = AppId,
    };

    public sealed record UploadStatus(bool Running, bool Done, int Percent, string Stage, string Error, string FileName);

    /// 启动后台上传，立即返回；UI 通过 QueryUploadStatus 轮询进度。
    public void StartUpload(string path, string note)
    {
        var payload = BasePayload();
        payload["path"] = path;
        payload["note"] = note;
        ZKitBridge.Call("backup_upload_start", payload);
    }

    public UploadStatus QueryUploadStatus()
    {
        var result = ZKitBridge.Call("backup_upload_status");
        return new UploadStatus(
            result["running"]?.GetValue<bool>() ?? false,
            result["done"]?.GetValue<bool>() ?? false,
            result["percent"]?.GetValue<int>() ?? 0,
            result["stage"]?.GetValue<string>() ?? "",
            result["error"]?.GetValue<string>() ?? "",
            result["file_name"]?.GetValue<string>() ?? "");
    }

    public Backup UploadBackup(string path, string note)
    {
        var payload = BasePayload();
        payload["path"] = path;
        payload["note"] = note;
        return ToBackup(ZKitBridge.Call("backup_upload", payload));
    }

    public IReadOnlyList<Backup> ListBackups()
    {
        var result = ZKitBridge.Call("backup_list", BasePayload());
        var array = result["backups"] as JsonArray ?? new JsonArray();
        return array.Select(item => ToBackup(item!.AsObject())).ToList();
    }

    public void SetNote(string id, string note)
    {
        var payload = BasePayload();
        payload["id"] = id;
        payload["note"] = note;
        ZKitBridge.Call("backup_note", payload);
    }

    public Backup DownloadBackup(string id, string destination)
    {
        var payload = BasePayload();
        payload["id"] = id;
        payload["destination"] = destination;
        return ToBackup(ZKitBridge.Call("backup_download", payload));
    }

    public void DeleteBackup(string id)
    {
        var payload = BasePayload();
        payload["id"] = id;
        ZKitBridge.Call("backup_delete", payload);
    }

    public void RestoreZip(string archive, string target, long maxBytes = 512L * 1024 * 1024)
    {
        ZKitBridge.Call("restore_zip", new JsonObject
        {
            ["archive"] = archive,
            ["target"] = target,
            ["max_bytes"] = maxBytes,
        });
    }

    public Update? CheckUpdate(UpdateSource source, string platform = "windows-x64", string currentVersion = "0.1.0")
    {
        var result = ZKitBridge.Call("update_check", new JsonObject
        {
            ["owner"] = source.Owner,
            ["repo"] = source.Repo,
            ["platform"] = platform,
            ["version"] = currentVersion,
        });
        if (!result.ContainsKey("version")) return null;
        var asset = result["asset"] as JsonObject;
        return new Update(
            result["version"]!.GetValue<string>(),
            result["notes"]?.GetValue<string>() ?? "",
            result["release_url"]?.GetValue<string>() ?? "",
            asset?["browser_download_url"]?.GetValue<string>() ?? "",
            result["lanzou_url"]?.GetValue<string>(),
            result["lanzou_password"]?.GetValue<string>(),
            asset?["digest"]?.GetValue<string>(),
            result["installer_kind"]?.GetValue<string>() ?? "exe",
            ParseInstall(result["install"] as JsonObject));
    }

    private static InstallInfo? ParseInstall(JsonObject? install)
    {
        if (install is null) return null;
        var args = install["silent_args"] as JsonArray ?? new JsonArray();
        return new InstallInfo(
            args.Select(a => a!.GetValue<string>()).ToList(),
            install["restart_executable"]?.GetValue<string>());
    }

    public Downloaded DownloadUpdate(Update update, UpdateSource source, string destination, bool preferLanzou = false)
    {
        var updateJson = new JsonObject
        {
            ["version"] = update.Version,
            ["notes"] = update.Notes,
            ["release_url"] = update.ReleaseUrl,
            ["asset"] = new JsonObject
            {
                ["browser_download_url"] = update.DownloadUrl,
                ["digest"] = update.Digest,
            },
            ["install"] = update.Install is null
                ? new JsonObject()
                : new JsonObject
                {
                    ["silent_args"] = new JsonArray(update.Install.SilentArgs.Select(a => (JsonNode)JsonValue.Create(a)!).ToArray()),
                    ["restart_executable"] = update.Install.RestartExecutable,
                },
        };
        if (!string.IsNullOrWhiteSpace(update.LanzouUrl)) updateJson["lanzou_url"] = update.LanzouUrl;
        if (!string.IsNullOrWhiteSpace(update.LanzouPassword)) updateJson["lanzou_password"] = update.LanzouPassword;

        var result = ZKitBridge.Call("update_download", new JsonObject
        {
            ["owner"] = source.Owner,
            ["repo"] = source.Repo,
            ["platform"] = "windows-x64",
            ["destination"] = destination,
            ["prefer_lanzou"] = preferLanzou,
            ["update"] = updateJson,
        });
        var install = result["install"] as JsonObject ?? new JsonObject();
        var args = install["silent_args"] as JsonArray ?? new JsonArray();
        return new Downloaded(
            result["path"]?.GetValue<string>() ?? destination,
            result["sha256"]?.GetValue<string>() ?? "",
            args.Select(a => a!.GetValue<string>()).ToList(),
            install["restart_executable"]?.GetValue<string>());
    }

    private static Backup ToBackup(JsonObject json) => new(
        json["id"]?.GetValue<string>() ?? "",
        json["file_name"]?.GetValue<string>() ?? "",
        json["size"]?.GetValue<long>() ?? 0,
        json["created_at"]?.GetValue<string>() ?? "",
        json["note"]?.GetValue<string>() ?? "",
        json["format"]?.GetValue<string>() ?? "");

    public static string CacheDir
    {
        get
        {
            var dir = Path.Combine(Path.GetTempPath(), "ZKit", "downloads");
            Directory.CreateDirectory(dir);
            return dir;
        }
    }
}
