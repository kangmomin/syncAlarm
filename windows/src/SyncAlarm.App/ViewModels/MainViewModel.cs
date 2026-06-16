using System.Collections.ObjectModel;
using CommunityToolkit.Mvvm.ComponentModel;
using CommunityToolkit.Mvvm.Input;
using SyncAlarm.ApiClient.Auth;
using SyncAlarm.ApiClient.Rest;
using SyncAlarm.ApiClient.Sync;
using SyncAlarm.ApiClient.Ws;
using SyncAlarm.Core.Models;
using SyncAlarm.Core.Scheduling;
using SyncAlarm.Core.Storage;

namespace SyncAlarm.App.ViewModels;

public partial class MainViewModel : ObservableObject
{
    private readonly SessionProvider _session;
    private readonly GoogleLoopbackAuth _auth;
    private readonly ISyncApi _api;
    private readonly SyncEngine _sync;
    private readonly SyncSocket _socket;
    private readonly IAlarmStore _store;
    private readonly IAlarmScheduler _scheduler;

    [ObservableProperty] private bool _isLoggedIn;
    [ObservableProperty] private string _status = "로그인이 필요합니다";
    [ObservableProperty] private string _newTime = "07:00";
    [ObservableProperty] private string _newLabel = "";

    public ObservableCollection<AlarmRow> Alarms { get; } = new();

    public MainViewModel(
        SessionProvider session, GoogleLoopbackAuth auth, ISyncApi api, SyncEngine sync,
        SyncSocket socket, IAlarmStore store, IAlarmScheduler scheduler)
    {
        _session = session;
        _auth = auth;
        _api = api;
        _sync = sync;
        _socket = socket;
        _store = store;
        _scheduler = scheduler;

        if (_session.IsAuthenticated)
        {
            _isLoggedIn = true;
            _status = _session.Current!.Email;
            LoadAlarms();
        }
    }

    [RelayCommand]
    private async Task LoginAsync()
    {
        if (string.IsNullOrEmpty(AppConfig.GoogleClientId))
        {
            Status = "환경변수 SYNCALARM_GOOGLE_CLIENT_ID 설정이 필요합니다";
            return;
        }
        try
        {
            Status = "로그인 중...";
            var idToken = await _auth.GetIdTokenAsync();
            var resp = await _api.LoginGoogleAsync(idToken, Environment.MachineName);
            _session.Set(new StoredSession
            {
                Token = resp.Token,
                ExpiresAtUtc = DateTimeOffset.UtcNow.AddSeconds(resp.ExpiresInSec),
                UserId = resp.User.Id,
                DeviceId = resp.Device.Id,
                Email = resp.User.Email,
            });
            IsLoggedIn = true;
            Status = resp.User.Email;
            await _sync.SyncAsync();
            _socket.Start();
            _scheduler.Reschedule();
            LoadAlarms();
        }
        catch (Exception ex)
        {
            Status = "로그인 실패: " + ex.Message;
        }
    }

    [RelayCommand]
    private async Task RefreshAsync()
    {
        try
        {
            await _sync.SyncAsync();
            _scheduler.Reschedule();
            LoadAlarms();
            Status = _session.Current?.Email ?? Status;
        }
        catch (Exception ex)
        {
            Status = "동기화 실패: " + ex.Message;
        }
    }

    [RelayCommand]
    private async Task AddAsync()
    {
        if (!OccurrenceCalculator.TryParseHourMin(NewTime, out _, out _))
        {
            Status = "시각은 HH:MM 형식이어야 합니다";
            return;
        }
        var alarm = new Alarm
        {
            Id = Guid.NewGuid().ToString(), // 서버가 실제 id를 재발급함
            TimeOfDay = NewTime,
            Label = NewLabel,
            Enabled = true,
            Missions = new[] { new Mission { Type = MissionType.Math, Math = new MathConfig { Count = 3 } } },
            UpdatedAt = "",
        };
        try
        {
            await _sync.CreateAsync(alarm);
            _scheduler.Reschedule();
            NewLabel = "";
            LoadAlarms();
        }
        catch (Exception ex)
        {
            Status = "추가 실패: " + ex.Message;
        }
    }

    [RelayCommand]
    private async Task DeleteAsync(AlarmRow? row)
    {
        if (row is null) return;
        try
        {
            await _sync.DeleteAsync(row.Id);
            _scheduler.Reschedule();
            LoadAlarms();
        }
        catch (Exception ex)
        {
            Status = "삭제 실패: " + ex.Message;
        }
    }

    [RelayCommand]
    private async Task ToggleAsync(AlarmRow? row)
    {
        if (row is null) return;
        var alarm = _store.Get(row.Id);
        if (alarm is null) return;
        try
        {
            await _sync.UpdateAsync(alarm with { Enabled = !alarm.Enabled });
            _scheduler.Reschedule();
            LoadAlarms();
        }
        catch (Exception ex)
        {
            Status = "변경 실패: " + ex.Message;
        }
    }

    private void LoadAlarms()
    {
        Alarms.Clear();
        foreach (var a in _store.GetActive().OrderBy(a => a.TimeOfDay, StringComparer.Ordinal))
            Alarms.Add(new AlarmRow(a.Id, a.TimeOfDay, a.Label, a.Enabled, RepeatSummary(a.RepeatDays)));
    }

    private static string RepeatSummary(IReadOnlyList<int> days)
    {
        if (days.Count == 0) return "한 번";
        var names = new[] { "일", "월", "화", "수", "목", "금", "토" };
        return string.Join(" ", days.OrderBy(d => d).Where(d => d is >= 0 and <= 6).Select(d => names[d]));
    }
}
