using SyncAlarm.ApiClient.Rest;
using SyncAlarm.Core.Models;
using SyncAlarm.Core.Storage;
using SyncAlarm.Core.Sync;

namespace SyncAlarm.ApiClient.Sync;

/// <summary>서버 ↔ 로컬 저장소 동기화. 전체/델타 pull(LWW)과 로컬 변경 push를 담당한다.</summary>
public sealed class SyncEngine
{
    private readonly ISyncApi _api;
    private readonly IAlarmStore _store;

    public SyncEngine(ISyncApi api, IAlarmStore store)
    {
        _api = api;
        _store = store;
    }

    /// <summary>커서가 있으면 델타(since), 없으면 전체 동기화. 삭제(deletedAt) 포함 반영.</summary>
    public async Task SyncAsync(CancellationToken ct = default)
    {
        var cursor = _store.GetSyncCursor();
        var alarms = await _api.GetAlarmsAsync(cursor, ct);

        var maxCursor = cursor;
        foreach (var server in alarms)
        {
            var local = _store.Get(server.Id);
            var winner = local is null ? server : LwwMerger.PickLatest(local, server);
            _store.Upsert(winner);

            if (string.IsNullOrEmpty(maxCursor) || LwwMerger.CompareUpdatedAt(server.UpdatedAt, maxCursor) > 0)
                maxCursor = server.UpdatedAt;
        }
        if (!string.IsNullOrEmpty(maxCursor))
            _store.SetSyncCursor(maxCursor);
    }

    public async Task<Alarm> CreateAsync(Alarm alarm, CancellationToken ct = default)
    {
        var created = await _api.CreateAlarmAsync(alarm, ct);
        _store.Upsert(created);
        return created;
    }

    /// <summary>LWW 수정. 409면 서버본을 채택해 로컬에 반영한다.</summary>
    public async Task<UpdateResult> UpdateAsync(Alarm alarm, CancellationToken ct = default)
    {
        var result = await _api.UpdateAlarmAsync(alarm, alarm.UpdatedAt, ct);
        _store.Upsert(result.Alarm);
        return result;
    }

    public async Task DeleteAsync(string id, CancellationToken ct = default)
    {
        await _api.DeleteAlarmAsync(id, ct);
        _store.Delete(id);
    }
}
