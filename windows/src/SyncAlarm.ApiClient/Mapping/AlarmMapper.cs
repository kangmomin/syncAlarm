using System.Text.Json;
using SyncAlarm.ApiClient.Contracts;
using SyncAlarm.ApiClient.Json;
using SyncAlarm.Core.Models;

namespace SyncAlarm.ApiClient.Mapping;

/// <summary>서버 DTO ↔ Core 도메인 변환. 미션 JSON 스키마(클라 소유)를 여기서 해석한다.</summary>
public static class AlarmMapper
{
    public static Alarm ToDomain(AlarmDto d) => new()
    {
        Id = d.Id,
        TimeOfDay = d.TimeOfDay,
        RepeatDays = d.RepeatDays,
        Label = d.Label,
        Enabled = d.Enabled,
        Missions = d.Missions.Select(ToDomainMission).ToList(),
        Snooze = d.Snooze is null
            ? new SnoozeConfig()
            : new SnoozeConfig { Enabled = d.Snooze.Enabled, IntervalMin = d.Snooze.IntervalMin, MaxCount = d.Snooze.MaxCount },
        MaxDurationMin = d.MaxDurationMin,
        UpdatedAt = d.UpdatedAt,
        DeletedAt = d.DeletedAt,
    };

    /// <param name="expectedUpdatedAt">PUT(LWW) 시 보유 updatedAt을 넣는다. null이면 알람의 UpdatedAt 사용.</param>
    public static AlarmDto ToDto(Alarm a, string? expectedUpdatedAt = null) => new()
    {
        Id = a.Id,
        TimeOfDay = a.TimeOfDay,
        RepeatDays = a.RepeatDays.ToList(),
        Label = a.Label,
        Enabled = a.Enabled,
        Missions = a.Missions.Select(ToDtoMission).ToList(),
        Snooze = new SnoozeDto { Enabled = a.Snooze.Enabled, IntervalMin = a.Snooze.IntervalMin, MaxCount = a.Snooze.MaxCount },
        MaxDurationMin = a.MaxDurationMin,
        UpdatedAt = expectedUpdatedAt ?? a.UpdatedAt,
    };

    private static Mission ToDomainMission(MissionDto m)
    {
        var type = string.Equals(m.Type, "photo", StringComparison.OrdinalIgnoreCase)
            ? MissionType.Photo : MissionType.Math;

        MathConfig? math = null;
        PhotoConfig? photo = null;
        if (m.Config.ValueKind == JsonValueKind.Object)
        {
            if (type == MissionType.Math)
            {
                var w = m.Config.Deserialize<MathConfigWire>(SyncJson.Options);
                if (w is not null)
                    math = new MathConfig { Count = w.Count, Difficulty = ParseDifficulty(w.Difficulty) };
            }
            else
            {
                var w = m.Config.Deserialize<PhotoConfigWire>(SyncJson.Options);
                if (w is not null)
                    photo = new PhotoConfig { BaselineRef = w.BaselineRef, Threshold = w.Threshold, MaxFailToFallback = w.MaxFailToFallback };
            }
        }
        math ??= type == MissionType.Math ? new MathConfig() : null;
        photo ??= type == MissionType.Photo ? new PhotoConfig() : null;

        return new Mission
        {
            Type = type,
            Math = math,
            Photo = photo,
            Fallback = m.Fallback is null ? null : ToDomainMission(m.Fallback),
        };
    }

    private static MissionDto ToDtoMission(Mission m)
    {
        JsonElement config;
        if (m.Type == MissionType.Math)
        {
            var mc = m.Math ?? new MathConfig();
            config = JsonSerializer.SerializeToElement(
                new MathConfigWire { Count = mc.Count, Difficulty = DifficultyWire(mc.Difficulty) }, SyncJson.Options);
        }
        else
        {
            var pc = m.Photo ?? new PhotoConfig();
            config = JsonSerializer.SerializeToElement(
                new PhotoConfigWire { BaselineRef = pc.BaselineRef, Threshold = pc.Threshold, MaxFailToFallback = pc.MaxFailToFallback }, SyncJson.Options);
        }
        return new MissionDto
        {
            Type = m.Type == MissionType.Photo ? "photo" : "math",
            Config = config,
            Fallback = m.Fallback is null ? null : ToDtoMission(m.Fallback),
        };
    }

    private static Difficulty ParseDifficulty(string? s) => s?.ToLowerInvariant() switch
    {
        "easy" => Difficulty.Easy,
        "hard" => Difficulty.Hard,
        _ => Difficulty.Normal,
    };

    private static string DifficultyWire(Difficulty d) => d switch
    {
        Difficulty.Easy => "easy",
        Difficulty.Hard => "hard",
        _ => "normal",
    };

    private sealed class MathConfigWire
    {
        public int Count { get; set; } = 3;
        public string Difficulty { get; set; } = "normal";
    }

    private sealed class PhotoConfigWire
    {
        public string? BaselineRef { get; set; }
        public double Threshold { get; set; } = 0.8;
        public int MaxFailToFallback { get; set; } = 5;
    }
}
