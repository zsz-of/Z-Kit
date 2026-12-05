using System.Security.Cryptography;
using System.Text;
using System.Text.Json;

namespace ZKit.Demo.Core;

/// <summary>访问令牌使用 DPAPI 按当前用户加密，绝不写入明文配置。</summary>
public sealed class TokenStore
{
    private readonly string _path;

    public TokenStore()
    {
        // 凭据存于用户目录的 .zAPP，不随软件安装目录分发/复制而泄露。
        var dir = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.UserProfile),
            ".zAPP");
        Directory.CreateDirectory(dir);
        _path = Path.Combine(dir, "zkit_secure.dat");
    }

    private sealed class Payload
    {
        public string? Token { get; set; }
        public string? Account { get; set; }
        public string? Avatar { get; set; }
        public string? ClientId { get; set; }
    }

    private Payload Load()
    {
        if (!File.Exists(_path)) return new Payload();
        try
        {
            var bytes = ProtectedData.Unprotect(
                File.ReadAllBytes(_path), null, DataProtectionScope.CurrentUser);
            return JsonSerializer.Deserialize<Payload>(bytes) ?? new Payload();
        }
        catch (CryptographicException)
        {
            return new Payload();
        }
    }

    private void Save(Payload payload)
    {
        var bytes = JsonSerializer.SerializeToUtf8Bytes(payload);
        var protectedBytes = ProtectedData.Protect(
            bytes, null, DataProtectionScope.CurrentUser);
        File.WriteAllBytes(_path, protectedBytes);
    }

    public string? Token => Load().Token;
    public string? Account => Load().Account;
    public string? Avatar => Load().Avatar;
    public string? ClientId => Load().ClientId;
    public bool IsLoggedIn => !string.IsNullOrWhiteSpace(Token);

    public void SetClientId(string clientId)
    {
        var payload = Load();
        payload.ClientId = clientId.Trim();
        Save(payload);
    }

    /// <summary>保存登录会话，保留用户已配置的 Client ID。</summary>
    public void Set(string token, string account, string avatar)
    {
        var payload = Load();
        payload.Token = token;
        payload.Account = account;
        payload.Avatar = avatar;
        Save(payload);
    }

    /// <summary>先保存令牌再获取用户信息，避免 FetchUser 因无令牌失败。</summary>
    public void SetToken(string token)
    {
        var payload = Load();
        payload.Token = token;
        Save(payload);
    }

    public void SetAccount(string account, string avatar)
    {
        var payload = Load();
        payload.Account = account;
        payload.Avatar = avatar;
        Save(payload);
    }

    public void Clear()
    {
        var payload = Load();
        payload.Token = null;
        payload.Account = null;
        payload.Avatar = null;
        Save(payload);
    }
}
