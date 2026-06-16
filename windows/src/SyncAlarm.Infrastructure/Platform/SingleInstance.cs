namespace SyncAlarm.Infrastructure.Platform;

/// <summary>네임드 뮤텍스로 단일 인스턴스를 보장한다. IsPrimary가 false면 이미 실행 중.</summary>
public sealed class SingleInstance : IDisposable
{
    private readonly Mutex _mutex;

    public bool IsPrimary { get; }

    public SingleInstance(string name)
    {
        _mutex = new Mutex(initiallyOwned: true, name, out bool createdNew);
        IsPrimary = createdNew;
    }

    public void Dispose() => _mutex.Dispose();
}
