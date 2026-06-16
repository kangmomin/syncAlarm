using System.Net;
using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;
using SyncAlarm.ApiClient.Auth;
using SyncAlarm.ApiClient.Contracts;
using SyncAlarm.ApiClient.Json;
using SyncAlarm.ApiClient.Mapping;
using SyncAlarm.Core.Models;

namespace SyncAlarm.ApiClient.Rest;

/// <summary>백엔드 REST 클라이언트. HttpClient는 BaseAddress·resilience(Polly)가 구성된 채 주입된다.</summary>
public sealed class SyncApiClient : ISyncApi
{
    private readonly HttpClient _http;
    private readonly IAuthTokenProvider _tokens;

    public SyncApiClient(HttpClient http, IAuthTokenProvider tokens)
    {
        _http = http;
        _tokens = tokens;
    }

    public async Task<LoginResponse> LoginGoogleAsync(string idToken, string deviceName, CancellationToken ct = default)
    {
        var body = new GoogleLoginRequest { IdToken = idToken, DeviceType = "windows", DeviceName = deviceName };
        using var req = new HttpRequestMessage(HttpMethod.Post, "/v1/auth/google") { Content = JsonBody(body) };
        using var resp = await _http.SendAsync(req, ct);
        resp.EnsureSuccessStatusCode();
        return await ReadJson<LoginResponse>(resp, ct);
    }

    public async Task<IReadOnlyList<Alarm>> GetAlarmsAsync(string? since = null, CancellationToken ct = default)
    {
        var url = "/v1/alarms" + (string.IsNullOrEmpty(since) ? "" : $"?since={Uri.EscapeDataString(since)}");
        using var resp = await _http.SendAsync(Authed(HttpMethod.Get, url), ct);
        resp.EnsureSuccessStatusCode();
        var env = await ReadJson<AlarmsEnvelope>(resp, ct);
        return env.Alarms.Select(AlarmMapper.ToDomain).ToList();
    }

    public async Task<Alarm> CreateAlarmAsync(Alarm alarm, CancellationToken ct = default)
    {
        var req = Authed(HttpMethod.Post, "/v1/alarms");
        req.Content = JsonBody(AlarmMapper.ToDto(alarm));
        using var resp = await _http.SendAsync(req, ct);
        resp.EnsureSuccessStatusCode();
        return AlarmMapper.ToDomain(await ReadJson<AlarmDto>(resp, ct));
    }

    public async Task<UpdateResult> UpdateAlarmAsync(Alarm alarm, string expectedUpdatedAt, CancellationToken ct = default)
    {
        var req = Authed(HttpMethod.Put, $"/v1/alarms/{alarm.Id}");
        req.Content = JsonBody(AlarmMapper.ToDto(alarm, expectedUpdatedAt));
        using var resp = await _http.SendAsync(req, ct);
        if (resp.StatusCode == HttpStatusCode.Conflict)
        {
            // LWW 충돌: 서버 최신본을 돌려받아 채택한다.
            var server = await ReadJson<AlarmDto>(resp, ct);
            return new UpdateResult(UpdateOutcome.Conflict, AlarmMapper.ToDomain(server));
        }
        resp.EnsureSuccessStatusCode();
        return new UpdateResult(UpdateOutcome.Updated, AlarmMapper.ToDomain(await ReadJson<AlarmDto>(resp, ct)));
    }

    public async Task DeleteAlarmAsync(string id, CancellationToken ct = default)
    {
        using var resp = await _http.SendAsync(Authed(HttpMethod.Delete, $"/v1/alarms/{id}"), ct);
        resp.EnsureSuccessStatusCode();
    }

    public async Task DismissAsync(string alarmId, string firedAt, CancellationToken ct = default)
    {
        var req = Authed(HttpMethod.Post, $"/v1/alarms/{alarmId}/dismiss");
        req.Content = JsonBody(new DismissBody { FiredAt = firedAt });
        using var resp = await _http.SendAsync(req, ct);
        resp.EnsureSuccessStatusCode();
    }

    public async Task<IReadOnlyList<DeviceDto>> GetDevicesAsync(CancellationToken ct = default)
    {
        using var resp = await _http.SendAsync(Authed(HttpMethod.Get, "/v1/devices"), ct);
        resp.EnsureSuccessStatusCode();
        return (await ReadJson<DevicesEnvelope>(resp, ct)).Devices;
    }

    private HttpRequestMessage Authed(HttpMethod method, string url)
    {
        var req = new HttpRequestMessage(method, url);
        if (_tokens.Token is { Length: > 0 } token)
            req.Headers.Authorization = new AuthenticationHeaderValue("Bearer", token);
        return req;
    }

    private static StringContent JsonBody<T>(T value)
        => new(JsonSerializer.Serialize(value, SyncJson.Options), Encoding.UTF8, "application/json");

    private static async Task<T> ReadJson<T>(HttpResponseMessage resp, CancellationToken ct)
    {
        var s = await resp.Content.ReadAsStringAsync(ct);
        return JsonSerializer.Deserialize<T>(s, SyncJson.Options)
            ?? throw new InvalidOperationException("empty or invalid response body");
    }

    private sealed class DismissBody
    {
        public string FiredAt { get; set; } = "";
    }
}
