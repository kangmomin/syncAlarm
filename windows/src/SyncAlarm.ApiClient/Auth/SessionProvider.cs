namespace SyncAlarm.ApiClient.Auth;

/// <summary>현재 세션을 메모리에 보유하고 ITokenStore로 영속한다. 여러 스레드(UI·WS·HTTP)가
/// 읽으므로 접근을 lock으로 보호한다.</summary>
public sealed class SessionProvider : IAuthTokenProvider
{
    private readonly ITokenStore _store;
    private readonly object _gate = new();
    private StoredSession? _current;

    public SessionProvider(ITokenStore store)
    {
        _store = store;
        _current = store.Load(); // 재기동 시 복원
    }

    public string? Token
    {
        get { lock (_gate) return _current?.Token; }
    }

    public StoredSession? Current
    {
        get { lock (_gate) return _current; }
    }

    public bool IsAuthenticated
    {
        get { lock (_gate) return _current is not null; }
    }

    public void Set(StoredSession session)
    {
        lock (_gate)
        {
            _current = session;
            _store.Save(session);
        }
    }

    public void Clear()
    {
        lock (_gate)
        {
            _current = null;
            _store.Clear();
        }
    }
}
