namespace SyncAlarm.App;

/// <summary>런타임 설정. dev는 로컬 백엔드, 배포 시 환경변수로 주입.</summary>
public static class AppConfig
{
    public static string ServerBaseUrl =>
        Environment.GetEnvironmentVariable("SYNCALARM_SERVER") ?? "http://localhost:8080";

    public static string GoogleClientId =>
        Environment.GetEnvironmentVariable("SYNCALARM_GOOGLE_CLIENT_ID") ?? "";
}
