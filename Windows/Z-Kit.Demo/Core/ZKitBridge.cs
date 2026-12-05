using System.Runtime.InteropServices;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace ZKit.Demo.Core;

/// <summary>
/// rust 核心的 C ABI 入口。业务规则不复制到 C#，此处只做类型转换。
/// </summary>
public static class ZKitBridge
{
    [DllImport("zkit_ffi", CallingConvention = CallingConvention.Cdecl)]
    private static extern IntPtr zkit_call(
        [MarshalAs(UnmanagedType.LPUTF8Str)] string operation,
        [MarshalAs(UnmanagedType.LPUTF8Str)] string payload);

    [DllImport("zkit_ffi", CallingConvention = CallingConvention.Cdecl)]
    private static extern void zkit_free(IntPtr pointer);

    public static JsonObject Call(string operation, JsonObject? payload = null)
    {
        payload ??= new JsonObject();
        var pointer = zkit_call(operation, payload.ToJsonString());
        try
        {
            var raw = Marshal.PtrToStringUTF8(pointer) ?? "{}";
            var json = JsonNode.Parse(raw) as JsonObject ?? new JsonObject();
            if (json.TryGetPropertyValue("error", out var error) && error is not null)
            {
                var message = error.GetValue<string>();
                // 状态查询等接口会恒定返回 error 字段（无错误时为空串），不能当作异常。
                if (!string.IsNullOrEmpty(message))
                {
                    // 令牌失效：抛出专用异常，由页面清除凭据并提示重新登录。
                    if (message.Contains("401", StringComparison.Ordinal)
                        || message.Contains("Bad credentials", StringComparison.OrdinalIgnoreCase))
                        throw new ZKitAuthException(message);
                    throw new ZKitException(message);
                }
            }
            return json;
        }
        finally
        {
            zkit_free(pointer);
        }
    }
}

public sealed class ZKitException : Exception
{
    public ZKitException(string message) : base(message) { }
}

/// <summary>GitHub 返回 401：已保存的令牌失效，需要重新登录。</summary>
public sealed class ZKitAuthException : Exception
{
    public ZKitAuthException(string message) : base(message) { }
}
