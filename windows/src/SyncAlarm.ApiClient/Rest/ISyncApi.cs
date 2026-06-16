using SyncAlarm.ApiClient.Contracts;
using SyncAlarm.Core.Models;

namespace SyncAlarm.ApiClient.Rest;

public enum UpdateOutcome { Updated, Conflict }

/// <summary>UpdateAlarm 결과. Conflict면 Alarm은 서버 최신본(LWW 채택 대상).</summary>
public sealed record UpdateResult(UpdateOutcome Outcome, Alarm Alarm);

public interface ISyncApi
{
    Task<LoginResponse> LoginGoogleAsync(string idToken, string deviceName, CancellationToken ct = default);
    Task<IReadOnlyList<Alarm>> GetAlarmsAsync(string? since = null, CancellationToken ct = default);
    Task<Alarm> CreateAlarmAsync(Alarm alarm, CancellationToken ct = default);
    Task<UpdateResult> UpdateAlarmAsync(Alarm alarm, string expectedUpdatedAt, CancellationToken ct = default);
    Task DeleteAlarmAsync(string id, CancellationToken ct = default);
    Task DismissAsync(string alarmId, string firedAt, CancellationToken ct = default);
    Task<IReadOnlyList<DeviceDto>> GetDevicesAsync(CancellationToken ct = default);
}
