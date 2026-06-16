using System.Windows;
using SyncAlarm.ApiClient.Auth;
using SyncAlarm.ApiClient.Rest;
using SyncAlarm.ApiClient.Sync;
using SyncAlarm.ApiClient.Ws;
using SyncAlarm.Core.Audio;
using SyncAlarm.Core.Models;
using SyncAlarm.Core.Scheduling;
using SyncAlarm.Core.Storage;
using SyncAlarm.Core.Time;

namespace SyncAlarm.App.Services;

/// <summary>
/// 발령·해제 오케스트레이션. 스케줄 발령 → 창+소리, 미션 완료 → 기록+dismiss 전파,
/// 타 기기 dismiss 수신 → 정지/스킵(F5), 자동종료(missed, F9.2), 재기동 시 놓친 회차 복구(E9),
/// 시작/재연결 시 초기 동기화(F2/F7).
/// </summary>
public sealed class AlarmCoordinator
{
    private readonly IAlarmScheduler _scheduler;
    private readonly IAlarmPlayer _player;
    private readonly SyncSocket _socket;
    private readonly IAlarmStore _store;
    private readonly SessionProvider _session;
    private readonly ISyncApi _api;
    private readonly SyncEngine _sync;
    private readonly OccurrenceCalculator _calc;
    private readonly IClock _clock;

    private RingingWindow? _active;
    private string? _activeAlarmId;
    private string? _activeFiredAt;
    private System.Threading.Timer? _autoStop;

    public AlarmCoordinator(
        IAlarmScheduler scheduler, IAlarmPlayer player, SyncSocket socket, IAlarmStore store,
        SessionProvider session, ISyncApi api, SyncEngine sync, OccurrenceCalculator calc, IClock clock)
    {
        _scheduler = scheduler;
        _player = player;
        _socket = socket;
        _store = store;
        _session = session;
        _api = api;
        _sync = sync;
        _calc = calc;
        _clock = clock;
    }

    private string MyDeviceId => _session.Current?.DeviceId ?? "";

    public void Start()
    {
        _scheduler.Fired += OnFired;
        _socket.DismissReceived += OnRemoteDismiss;
        _socket.AlarmUpdated += OnAlarmUpdated;
        _socket.ConnectionChanged += OnConnectionChanged;

        RecoverMissedFiring();        // 크래시/재부팅 후 방금 놓친 회차 복구(E9)
        _scheduler.Start();

        if (_session.IsAuthenticated)
        {
            _ = SyncSafelyAsync();    // 시작 시 초기 동기화(F2/F7)
            _socket.Start();
        }
    }

    /// <summary>재연결 시 끊겨 있던 동안의 알람 설정 변경을 다시 당겨온다(F2).</summary>
    private void OnConnectionChanged(bool connected)
    {
        if (connected)
            _ = SyncSafelyAsync();
    }

    private async Task SyncSafelyAsync()
    {
        try
        {
            await _sync.SyncAsync();
            _scheduler.Reschedule();
        }
        catch
        {
            // best-effort: 오프라인이면 로컬 스케줄로 계속 동작
        }
    }

    private void RecoverMissedFiring()
    {
        var now = _clock.LocalNow;
        foreach (var a in _store.GetActive())
        {
            var prev = _calc.PreviousOccurrence(a.TimeOfDay, a.RepeatDays, now);
            if (prev is null)
                continue;
            var firedAt = FiredAtKey.From(prev.Value);
            var maxDuration = TimeSpan.FromMinutes(Math.Max(1, a.MaxDurationMin));
            if (now - prev.Value <= maxDuration && !_store.IsDismissed(a.Id, firedAt))
            {
                OnFired(this, new AlarmFiredEventArgs(a, prev.Value, firedAt));
                return; // 한 번에 하나만 복구
            }
        }
    }

    private void OnFired(object? sender, AlarmFiredEventArgs e)
    {
        if (_store.IsDismissed(e.Alarm.Id, e.FiredAt))
        {
            _scheduler.Reschedule();
            return;
        }

        Application.Current.Dispatcher.Invoke(() =>
        {
            // 발령 직전 재확인: 원격 dismiss와의 TOCTOU 레이스 축소(F5)
            if (_active is not null || _store.IsDismissed(e.Alarm.Id, e.FiredAt))
                return;

            _player.Play();
            var window = new RingingWindow(e.Alarm, e.FiredAt);
            _active = window;
            _activeAlarmId = e.Alarm.Id;
            _activeFiredAt = e.FiredAt;
            window.Dismissed += (_, _) => _ = OnLocalDismissAsync(e.Alarm.Id, e.FiredAt);
            window.Closed += (_, _) => { if (ReferenceEquals(_active, window)) ClearActive(); };
            window.Show();

            _autoStop?.Dispose();
            _autoStop = new System.Threading.Timer(
                _ => AutoStop(e.Alarm.Id, e.FiredAt),
                null,
                TimeSpan.FromMinutes(Math.Max(1, e.Alarm.MaxDurationMin)),
                Timeout.InfiniteTimeSpan);
        });
    }

    private void AutoStop(string alarmId, string firedAt)
    {
        Application.Current.Dispatcher.Invoke(() =>
        {
            if (_activeAlarmId == alarmId && _activeFiredAt == firedAt)
            {
                StopAndClose();
                _scheduler.Reschedule(); // missed → 다음 occurrence부터
            }
        });
    }

    private async Task OnLocalDismissAsync(string alarmId, string firedAt)
    {
        // async void 이벤트 람다에서 호출되므로 전체를 보호한다(미처리 예외 = UI 스레드 크래시).
        try
        {
            _store.MarkDismissed(alarmId, firedAt, MyDeviceId);
            StopAndClose();
            _scheduler.Reschedule();

            try
            {
                await _socket.SendDismissAsync(alarmId, firedAt);
            }
            catch
            {
                try { await _api.DismissAsync(alarmId, firedAt); }
                catch { /* best-effort: 다음 동기화에 의존 */ }
            }
        }
        catch
        {
            // 핸들러 크래시 방지
        }
    }

    private void OnRemoteDismiss(DismissMessage d)
    {
        if (d.ByDeviceId == MyDeviceId)
            return;

        _store.MarkDismissed(d.AlarmId, d.FiredAt, d.ByDeviceId);
        Application.Current.Dispatcher.Invoke(() =>
        {
            if (_activeAlarmId == d.AlarmId && _activeFiredAt == d.FiredAt)
            {
                StopAndClose();
                _scheduler.Reschedule();
            }
        });
    }

    private void OnAlarmUpdated(Alarm alarm)
    {
        _store.Upsert(alarm);
        Application.Current.Dispatcher.Invoke(() => _scheduler.Reschedule());
    }

    private void StopAndClose()
    {
        _autoStop?.Dispose();
        _autoStop = null;
        _player.Stop();
        if (_active is not null)
        {
            _active.AllowClose(); // 닫기 차단(미션 우회 방지) 해제 후 닫는다
            _active.Close();
        }
        ClearActive();
    }

    private void ClearActive()
    {
        _active = null;
        _activeAlarmId = null;
        _activeFiredAt = null;
    }
}
