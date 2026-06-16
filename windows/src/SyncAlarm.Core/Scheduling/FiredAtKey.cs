using System.Globalization;

namespace SyncAlarm.Core.Scheduling;

/// <summary>
/// firedAt = 양 기기가 공유하는 발령 회차 식별자(결정론적). 실제 발령 순간이 아니라
/// "스케줄된 발령 시각"을 UTC 초 단위 'Z' 포맷으로 직렬화한다.
/// 안드로이드와 반드시 동일한 규칙을 써야 해제 동기화가 성립한다(서버는 opaque라 무검증).
/// 규칙: 초 단위, 소수초 없음, 항상 UTC 'Z'. 스누즈 재발령도 원 회차 키를 유지한다.
/// </summary>
public static class FiredAtKey
{
    private const string Format = "yyyy-MM-ddTHH:mm:ss'Z'";

    /// <param name="localFireTime">스케줄된 로컬 발령 시각(Local로 간주)</param>
    public static string From(DateTime localFireTime)
    {
        var local = DateTime.SpecifyKind(localFireTime, DateTimeKind.Local);
        return local.ToUniversalTime().ToString(Format, CultureInfo.InvariantCulture);
    }
}
