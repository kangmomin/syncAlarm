using System.Windows;
using SyncAlarm.Core.Audio;
using SyncAlarm.Core.Scheduling;

namespace SyncAlarm.App.Services;

/// <summary>스케줄러 발령을 받아 알람 창을 띄우고 소리를 재생한다(앱 수명 동안 상주).</summary>
public sealed class AlarmCoordinator
{
    private readonly IAlarmScheduler _scheduler;
    private readonly IAlarmPlayer _player;

    public AlarmCoordinator(IAlarmScheduler scheduler, IAlarmPlayer player)
    {
        _scheduler = scheduler;
        _player = player;
    }

    public void Start()
    {
        _scheduler.Fired += OnFired;
        _scheduler.Start();
    }

    private void OnFired(object? sender, AlarmFiredEventArgs e)
    {
        // 스케줄러는 ThreadPool 스레드에서 발령 → UI 스레드로 마샬
        Application.Current.Dispatcher.Invoke(() =>
        {
            _player.Play();
            var window = new RingingWindow(e.Alarm, e.FiredAt);
            window.Dismissed += (_, _) =>
            {
                _player.Stop();
                window.Close();
                _scheduler.Reschedule();
                // TODO(7단계): 미션 완료 시에만 해제, (8단계) WS dismiss 전송
            };
            window.Show();
        });
    }
}
