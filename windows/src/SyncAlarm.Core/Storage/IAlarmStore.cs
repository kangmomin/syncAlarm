using SyncAlarm.Core.Models;

namespace SyncAlarm.Core.Storage;

/// <summary>알람·동기화 커서·해제 회차의 로컬 영속 저장소(오프라인 발령의 진실 원천).</summary>
public interface IAlarmStore
{
    void Upsert(Alarm alarm);                 // deletedAt 포함 저장(삭제 동기화 반영)
    void Delete(string id);                    // 로컬 완전 제거
    IReadOnlyList<Alarm> GetActive();          // deletedAt 없는 알람만
    Alarm? Get(string id);

    string? GetSyncCursor();
    void SetSyncCursor(string updatedAt);

    void MarkDismissed(string alarmId, string firedAt, string? byDeviceId);
    bool IsDismissed(string alarmId, string firedAt);
}
