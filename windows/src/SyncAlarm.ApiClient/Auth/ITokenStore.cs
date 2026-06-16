namespace SyncAlarm.ApiClient.Auth;

/// <summary>세션 영속 저장소. 구현은 Infrastructure(DPAPI).</summary>
public interface ITokenStore
{
    void Save(StoredSession session);
    StoredSession? Load();
    void Clear();
}
