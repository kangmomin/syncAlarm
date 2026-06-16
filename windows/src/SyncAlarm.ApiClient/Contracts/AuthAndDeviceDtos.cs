namespace SyncAlarm.ApiClient.Contracts;

public sealed class GoogleLoginRequest
{
    public string IdToken { get; set; } = "";
    public string DeviceType { get; set; } = "windows";
    public string DeviceName { get; set; } = "";
    public string? FcmToken { get; set; }
}

public sealed class LoginResponse
{
    public string Token { get; set; } = "";
    public int ExpiresInSec { get; set; }
    public UserDto User { get; set; } = new();
    public DeviceDto Device { get; set; } = new();
}

public sealed class UserDto
{
    public string Id { get; set; } = "";
    public string Email { get; set; } = "";
}

public sealed class DeviceDto
{
    public string Id { get; set; } = "";
    public string Type { get; set; } = "";
    public string Name { get; set; } = "";
    public bool Online { get; set; }
    public string LastSeenAt { get; set; } = "";
}

/// <summary>GET /v1/devices 응답 래퍼.</summary>
public sealed class DevicesEnvelope
{
    public List<DeviceDto> Devices { get; set; } = new();
}

/// <summary>GET /v1/alarms 응답 래퍼.</summary>
public sealed class AlarmsEnvelope
{
    public List<AlarmDto> Alarms { get; set; } = new();
}
