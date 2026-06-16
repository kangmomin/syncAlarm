using SyncAlarm.Core.Scheduling;
using SyncAlarm.Core.Storage;
using SyncAlarm.Core.Time;

namespace SyncAlarm.Infrastructure.Scheduling;

/// <summary>
/// 단일 next-fire 타이머로 가장 이른 알람을 발령한다. 타이머는 최대 60초 "휠"로 걸고
/// 만료 시 실제 시각(IClock)을 재확인한다 → 절전 복귀·시스템 시계 점프에 안전(놓친 회차 catch-up).
/// </summary>
public sealed class TimerAlarmScheduler : IAlarmScheduler, IDisposable
{
    private static readonly TimeSpan MaxWheel = TimeSpan.FromSeconds(60);

    private readonly IAlarmStore _store;
    private readonly OccurrenceCalculator _calc;
    private readonly IClock _clock;
    private readonly object _lock = new();
    private Timer? _timer;
    private ScheduledFire? _pending;

    public event EventHandler<AlarmFiredEventArgs>? Fired;

    public TimerAlarmScheduler(IAlarmStore store, OccurrenceCalculator calc, IClock clock)
    {
        _store = store;
        _calc = calc;
        _clock = clock;
    }

    public void Start() => ScheduleNext();
    public void Reschedule() => ScheduleNext();

    public void Stop()
    {
        lock (_lock)
        {
            _timer?.Dispose();
            _timer = null;
            _pending = null;
        }
    }

    private void ScheduleNext()
    {
        lock (_lock)
        {
            _timer?.Dispose();
            var now = _clock.LocalNow;
            _pending = FireSelector.Next(_store.GetActive(), now, _calc);
            if (_pending is null)
            {
                _timer = null;
                return;
            }
            ArmTimer(now);
        }
    }

    private void ArmTimer(DateTime now)
    {
        var delay = _pending!.OccurrenceLocal - now;
        var wheel = delay <= TimeSpan.Zero ? TimeSpan.Zero : (delay > MaxWheel ? MaxWheel : delay);
        _timer = new Timer(_ => OnTick(), null, wheel, Timeout.InfiniteTimeSpan);
    }

    private void OnTick()
    {
        AlarmFiredEventArgs? toFire = null;
        lock (_lock)
        {
            if (_pending is null)
                return;
            var now = _clock.LocalNow;
            if (now >= _pending.OccurrenceLocal)
            {
                var fire = _pending;
                _pending = null;
                toFire = new AlarmFiredEventArgs(fire.Alarm, fire.OccurrenceLocal, FiredAtKey.From(fire.OccurrenceLocal));
            }
            else
            {
                ArmTimer(now); // 아직 도래 전(휠 중간) → 다음 휠
                return;
            }
        }

        // 핸들러는 lock 밖에서 호출(UI 작업 중 스케줄러 잠금 방지)
        Fired?.Invoke(this, toFire);
        ScheduleNext();
    }

    public void Dispose() => Stop();
}
