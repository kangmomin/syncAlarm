namespace SyncAlarm.ApiClient.Auth;

/// <summary>로그인 세션(DPAPI로 암호화 저장). JWT와 식별 정보를 담는다.</summary>
public sealed record StoredSession
{
    public required string Token { get; init; }
    public DateTimeOffset ExpiresAtUtc { get; init; }
    public string UserId { get; init; } = "";
    public string DeviceId { get; init; } = "";   // JWT did, firedAt 자기발신 비교용
    public string Email { get; init; } = "";

    public bool IsExpired(DateTimeOffset now) => now >= ExpiresAtUtc;
    public bool IsExpiringSoon(DateTimeOffset now, TimeSpan margin) => now >= ExpiresAtUtc - margin;
}
