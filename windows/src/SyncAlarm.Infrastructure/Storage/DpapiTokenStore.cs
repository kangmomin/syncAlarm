using System.Security.Cryptography;
using System.Text.Json;
using SyncAlarm.ApiClient.Auth;
using SyncAlarm.ApiClient.Json;

namespace SyncAlarm.Infrastructure.Storage;

/// <summary>세션을 DPAPI(CurrentUser)로 암호화해 %LOCALAPPDATA%\SyncAlarm에 저장한다.</summary>
public sealed class DpapiTokenStore : ITokenStore
{
    private readonly string _path;

    public DpapiTokenStore(string? directory = null)
    {
        directory ??= Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "SyncAlarm");
        Directory.CreateDirectory(directory);
        _path = Path.Combine(directory, "session.bin");
    }

    public void Save(StoredSession session)
    {
        var json = JsonSerializer.SerializeToUtf8Bytes(session, SyncJson.Options);
        var encrypted = ProtectedData.Protect(json, optionalEntropy: null, DataProtectionScope.CurrentUser);
        // 원자적 교체: 쓰기 도중 크래시로 인한 session.bin 손상 방지
        var tmp = _path + ".tmp";
        File.WriteAllBytes(tmp, encrypted);
        File.Move(tmp, _path, overwrite: true);
    }

    public StoredSession? Load()
    {
        if (!File.Exists(_path))
            return null;
        try
        {
            var encrypted = File.ReadAllBytes(_path);
            var json = ProtectedData.Unprotect(encrypted, optionalEntropy: null, DataProtectionScope.CurrentUser);
            return JsonSerializer.Deserialize<StoredSession>(json, SyncJson.Options);
        }
        catch
        {
            return null; // 손상/다른 사용자 컨텍스트 → 재로그인 유도
        }
    }

    public void Clear()
    {
        if (File.Exists(_path))
            File.Delete(_path);
    }
}
