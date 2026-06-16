namespace SyncAlarm.Core.Models;

/// <summary>동기화 대상 알람. UpdatedAt은 서버가 준 RFC3339Nano 원문을 보존한다(LWW 비교/재전송용).</summary>
public sealed record Alarm
{
    public required string Id { get; init; }
    public required string TimeOfDay { get; init; }                      // "HH:MM" (로컬 시간)
    public IReadOnlyList<int> RepeatDays { get; init; } = Array.Empty<int>(); // 0=일..6=토, 빈=일회성
    public string Label { get; init; } = "";
    public bool Enabled { get; init; } = true;
    public IReadOnlyList<Mission> Missions { get; init; } = Array.Empty<Mission>();
    public SnoozeConfig Snooze { get; init; } = new();
    public int MaxDurationMin { get; init; } = 15;
    public string UpdatedAt { get; init; } = "";                         // RFC3339Nano 원문(절삭 금지)
    public string? DeletedAt { get; init; }

    public bool IsDeleted => !string.IsNullOrEmpty(DeletedAt);
}
