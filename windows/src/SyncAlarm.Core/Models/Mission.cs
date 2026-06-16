namespace SyncAlarm.Core.Models;

public enum MissionType { Math, Photo }

public enum Difficulty { Easy, Normal, Hard }

/// <summary>
/// 미션. 서버는 missions를 opaque JSON으로 다루므로 스키마는 클라이언트가 소유한다.
/// Windows에는 카메라가 없어 Photo 미션은 Fallback(수학)으로 대체된다(PRD F4.3.3-b).
/// </summary>
public sealed record Mission
{
    public required MissionType Type { get; init; }
    public MathConfig? Math { get; init; }
    public PhotoConfig? Photo { get; init; }
    public Mission? Fallback { get; init; }
}

public sealed record MathConfig
{
    public int Count { get; init; } = 3;
    public Difficulty Difficulty { get; init; } = Difficulty.Normal;
}

public sealed record PhotoConfig
{
    public string? BaselineRef { get; init; }
    public double Threshold { get; init; } = 0.8;
    public int MaxFailToFallback { get; init; } = 5;
}
