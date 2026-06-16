namespace SyncAlarm.ApiClient.Auth;

/// <summary>현재 세션을 메모리에 보유하고 ITokenStore로 영속한다. JWT를 SyncApiClient에 공급.</summary>
public sealed class SessionProvider : IAuthTokenProvider
{
    private readonly ITokenStore _store;
    private StoredSession? _current;

    public SessionProvider(ITokenStore store)
    {
        _store = store;
        _current = store.Load(); // 재기동 시 복원
    }

    public string? Token => _current?.Token;
    public StoredSession? Current => _current;
    public bool IsAuthenticated => _current is not null;

    public void Set(StoredSession session)
    {
        _current = session;
        _store.Save(session);
    }

    public void Clear()
    {
        _current = null;
        _store.Clear();
    }
}
