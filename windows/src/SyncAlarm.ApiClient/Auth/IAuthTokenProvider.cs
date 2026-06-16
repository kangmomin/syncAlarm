namespace SyncAlarm.ApiClient.Auth;

/// <summary>현재 JWT를 제공한다. 구현(DPAPI 저장 등)은 Infrastructure에서.</summary>
public interface IAuthTokenProvider
{
    string? Token { get; }
}
