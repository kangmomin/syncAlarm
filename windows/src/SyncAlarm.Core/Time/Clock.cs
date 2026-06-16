namespace SyncAlarm.Core.Time;

/// <summary>시간 추상화. 테스트에서 결정적 시각을 주입하기 위함.</summary>
public interface IClock
{
    DateTimeOffset UtcNow { get; }
    DateTime LocalNow { get; }
}

public sealed class SystemClock : IClock
{
    public DateTimeOffset UtcNow => DateTimeOffset.UtcNow;
    public DateTime LocalNow => DateTime.Now;
}
