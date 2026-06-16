using SyncAlarm.Core.Models;

namespace SyncAlarm.Core.Missions;

public static class MissionResolver
{
    /// <summary>
    /// Windows용 미션 해석. 카메라가 없어 Photo 미션은 Fallback(없으면 기본 수학)으로 대체한다(PRD F4.3.3-b).
    /// </summary>
    public static IReadOnlyList<Mission> ResolveForWindows(IReadOnlyList<Mission> missions)
        => missions
            .Select(m => m.Type == MissionType.Photo ? (m.Fallback ?? DefaultMath()) : m)
            .ToList();

    private static Mission DefaultMath() => new() { Type = MissionType.Math, Math = new MathConfig() };
}
