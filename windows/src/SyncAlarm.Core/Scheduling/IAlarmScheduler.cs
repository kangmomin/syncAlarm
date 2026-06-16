using SyncAlarm.Core.Models;

namespace SyncAlarm.Core.Scheduling;

public sealed class AlarmFiredEventArgs(Alarm alarm, DateTime occurrenceLocal, string firedAt) : EventArgs
{
    public Alarm Alarm { get; } = alarm;
    public DateTime OccurrenceLocal { get; } = occurrenceLocal;
    public string FiredAt { get; } = firedAt; // 결정론적 회차 키(UTC)
}

public interface IAlarmScheduler
{
    event EventHandler<AlarmFiredEventArgs>? Fired;
    void Start();
    void Stop();
    void Reschedule(); // 알람 변경/동기화 후 재계산
}
