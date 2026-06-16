using System.Windows;
using SyncAlarm.ApiClient.Auth;
using SyncAlarm.ApiClient.Rest;
using SyncAlarm.ApiClient.Ws;
using SyncAlarm.Core.Audio;
using SyncAlarm.Core.Models;
using SyncAlarm.Core.Scheduling;
using SyncAlarm.Core.Storage;

namespace SyncAlarm.App.Services;

/// <summary>
/// 발령·해제 오케스트레이션. 스케줄러 발령 → 창+소리, 미션 완료 → 로컬 기록+dismiss 전파,
/// 타 기기 dismiss 수신 → 현재 발령 정지/미발령 회차 스킵(PRD F5).
/// </summary>
public sealed class AlarmCoordinator
{
    private readonly IAlarmScheduler _scheduler;
    private readonly IAlarmPlayer _player;
    private readonly SyncSocket _socket;
    private readonly IAlarmStore _store;
    private readonly SessionProvider _session;
    private readonly ISyncApi _api;

    private RingingWindow? _active;
    private string? _activeAlarmId;
    private string? _activeFiredAt;

    public AlarmCoordinator(
        IAlarmScheduler scheduler, IAlarmPlayer player, SyncSocket socket,
        IAlarmStore store, SessionProvider session, ISyncApi api)
    {
        _scheduler = scheduler;
        _player = player;
        _socket = socket;
        _store = store;
        _session = session;
        _api = api;
    }

    private string MyDeviceId => _session.Current?.DeviceId ?? "";

    public void Start()
    {
        _scheduler.Fired += OnFired;
        _socket.DismissReceived += OnRemoteDismiss;
        _socket.AlarmUpdated += OnAlarmUpdated;
        _scheduler.Start();
        if (_session.IsAuthenticated)
            _socket.Start();
    }

    private void OnFired(object? sender, AlarmFiredEventArgs e)
    {
        // 이미 해제된 회차(타 기기 해제 또는 복귀)면 발령을 건너뛴다 (F5.3)
        if (_store.IsDismissed(e.Alarm.Id, e.FiredAt))
        {
            _scheduler.Reschedule();
            return;
        }

        Application.Current.Dispatcher.Invoke(() =>
        {
            _player.Play();
            var window = new RingingWindow(e.Alarm, e.FiredAt);
            _active = window;
            _activeAlarmId = e.Alarm.Id;
            _activeFiredAt = e.FiredAt;
            window.Dismissed += async (_, _) => await OnLocalDismissAsync(e.Alarm.Id, e.FiredAt);
            window.Closed += (_, _) => { if (ReferenceEquals(_active, window)) ClearActive(); };
            window.Show();
        });
    }

    private async Task OnLocalDismissAsync(string alarmId, string firedAt)
    {
        _store.MarkDismissed(alarmId, firedAt, MyDeviceId);
        StopAndClose();
        _scheduler.Reschedule();

        // 타 기기로 전파: WS 우선, 실패 시 REST 백업(서버 멱등). 둘 다 실패 시 다음 동기화에 의존.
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
            return; // 자기발신 echo 방어(서버가 발신자를 제외하지만 이중 안전)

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
