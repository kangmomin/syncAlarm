using System.Text.Json;

namespace SyncAlarm.ApiClient.Contracts;

/// <summary>서버 alarmDTO(camelCase). missions/location/sound/snooze는 서버에서 opaque JSON이며 스키마는 클라가 소유.</summary>
public sealed class AlarmDto
{
    public string Id { get; set; } = "";
    public string TimeOfDay { get; set; } = "";
    public List<int> RepeatDays { get; set; } = new();
    public string Label { get; set; } = "";
    public bool Enabled { get; set; }
    public List<MissionDto> Missions { get; set; } = new();
    public JsonElement? Location { get; set; }   // Windows 미사용(모바일 전용)
    public SoundDto? Sound { get; set; }
    public int MaxDurationMin { get; set; }
    public SnoozeDto? Snooze { get; set; }
    public string UpdatedAt { get; set; } = "";  // PUT 시 LWW expected로 재전송
    public string? DeletedAt { get; set; }
}

public sealed class MissionDto
{
    public string Type { get; set; } = "";       // "math" | "photo"
    public JsonElement Config { get; set; }       // type별 구조(MathConfig/PhotoConfig)
    public MissionDto? Fallback { get; set; }
}

public sealed class SnoozeDto
{
    public bool Enabled { get; set; }
    public int IntervalMin { get; set; } = 5;
    public int MaxCount { get; set; } = 3;
}

/// <summary>사운드 메타(출력은 로컬). MVP는 비어 있음.</summary>
public sealed class SoundDto
{
}
