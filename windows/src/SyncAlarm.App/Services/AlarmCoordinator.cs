using System.Windows;
using SyncAlarm.ApiClient.Auth;
using SyncAlarm.ApiClient.Rest;
using SyncAlarm.ApiClient.Ws;
using SyncAlarm.Core.Audio;
using SyncAlarm.Core.Models;
using SyncAlarm.Core.Scheduling;
using SyncAlarm.Core.Storage;
using SyncAlarm.Core.Time;

namespace SyncAlarm.App.Services;

/// <summary>
/// 발령·해제 오케스트레이션. 스케줄 발령 → 창+소리, 미션 완료 → 기록+dismiss 전파,
/// 타 기기 dismiss 수신 → 정지/스킵(F5), 자동종료(missed, F9.2), 재기동 시 놓친 회차 복구(E9).
/// </summary>
public sealed class AlarmCoordinator
{
    private readonly IAlarmScheduler _scheduler;
    private readonly IAlarmPlayer _player;
    private readonly SyncSocket _socket;
    private readonly IAlarmStore _store;
    private readonly SessionProvider _session;
    private readonly ISyncApi _api;
    private readonly OccurrenceCalculator _calc;
    private readonly IClock _clock;

    private RingingWindow? _active;
    private string? _activeAlarmId;
    private string? _activeFiredAt;
    private System.Threading.Timer? _autoStop;

    public AlarmCoordinator(
        IAlarmScheduler scheduler, IAlarmPlayer player, SyncSocket socket, IAlarmStore store,
        SessionProvider session, ISyncApi api, OccurrenceCalculator calc, IClock clock)
    {
        _scheduler = scheduler;
        _player = player;
        _socket = socket;
        _store = store;
        _session = session;
        _api = api;
        _calc = calc;
        _clock = clock;
    }

    private string MyDeviceId => _session.Current?.DeviceId ?? "";

    public void Start()
    {
        _scheduler.Fired += OnFired;
        _socket.DismissReceived += OnRemoteDismiss;
        _socket.AlarmUpdated += OnAlarmUpdated;

        RecoverMissedFiring();        // 크래시/재부팅 후 방금 놓친 회차 복구(E9)
        _scheduler.Start();
        if (_session.IsAuthenticated)
            _socket.Start();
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
        // 이미 해제된 회차(타 기기 해제 또는 복귀)면 발령 스킵 (F5.3)
        if (_store.IsDismissed(e.Alarm.Id, e.FiredAt))
        {
            _scheduler.Reschedule();
            return;
        }

        Application.Current.Dispatcher.Invoke(() =>
        {
            if (_active is not null)
                return; // 이미 발령 중이면 새 발령 무시(멀티 알람 큐잉은 후속)

            _player.Play();
            var window = new RingingWindow(e.Alarm, e.FiredAt);
            _active = window;
            _activeAlarmId = e.Alarm.Id;
            _activeFiredAt = e.FiredAt;
            window.Dismissed += async (_, _) => await OnLocalDismissAsync(e.Alarm.Id, e.FiredAt);
            window.Closed += (_, _) => { if (ReferenceEquals(_active, window)) ClearActive(); };
            window.Show();

            // 자동 종료(F9.2): maxDuration 경과 시 미해제면 중단(missed)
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
            catch { /* best-effort */ }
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
        _scheduler.Reschedule();
    }

    private void StopAndClose()
    {
        _autoStop?.Dispose();
        _autoStop = null;
        _player.Stop();
        _active?.Close();
        ClearActive();
    }

    private void ClearActive()
    {
        _active = null;
        _activeAlarmId = null;
        _activeFiredAt = null;
    }
}
