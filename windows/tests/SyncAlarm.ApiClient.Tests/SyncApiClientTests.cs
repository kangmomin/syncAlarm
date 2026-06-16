using System.Net;
using System.Text;
using SyncAlarm.ApiClient.Auth;
using SyncAlarm.ApiClient.Rest;
using SyncAlarm.Core.Models;
using Xunit;

namespace SyncAlarm.ApiClient.Tests;

public class SyncApiClientTests
{
    [Fact]
    public async Task GetAlarms_ParsesEnvelopeMissionsAndPreservesUpdatedAt()
    {
        const string json = """
        {"alarms":[{"id":"a1","timeOfDay":"07:00","repeatDays":[1,2],"label":"x","enabled":true,
          "missions":[{"type":"math","config":{"count":3,"difficulty":"hard"}}],
          "sound":{},"maxDurationMin":15,
          "snooze":{"enabled":false,"intervalMin":5,"maxCount":3},
          "updatedAt":"2026-06-16T07:00:00.123456Z"}]}
        """;
        var api = Make(_ => Json(HttpStatusCode.OK, json), out _);

        var alarms = await api.GetAlarmsAsync();

        Assert.Single(alarms);
        Assert.Equal("a1", alarms[0].Id);
        Assert.Equal(MissionType.Math, alarms[0].Missions[0].Type);
        Assert.Equal(Difficulty.Hard, alarms[0].Missions[0].Math!.Difficulty);
        Assert.Equal("2026-06-16T07:00:00.123456Z", alarms[0].UpdatedAt); // RFC3339Nano 원문 보존
    }

    [Fact]
    public async Task GetAlarms_SendsBearerAndSince()
    {
        var api = Make(_ => Json(HttpStatusCode.OK, """{"alarms":[]}"""), out var h);

        await api.GetAlarmsAsync("2026-06-16T00:00:00Z");

        Assert.Equal("Bearer", h.LastRequest!.Headers.Authorization!.Scheme);
        Assert.Contains("since=", h.LastRequest!.RequestUri!.Query);
    }

    [Fact]
    public async Task UpdateAlarm_409_ReturnsConflictWithServerCopy()
    {
        const string server = """
        {"id":"a1","timeOfDay":"08:00","repeatDays":[],"label":"server","enabled":true,
          "missions":[],"sound":{},"maxDurationMin":15,
          "snooze":{"enabled":false,"intervalMin":5,"maxCount":3},
          "updatedAt":"2026-06-16T09:00:00Z"}
        """;
        var api = Make(_ => Json(HttpStatusCode.Conflict, server), out _);
        var alarm = new Alarm { Id = "a1", TimeOfDay = "07:00", UpdatedAt = "2026-06-16T07:00:00Z" };

        var result = await api.UpdateAlarmAsync(alarm, alarm.UpdatedAt);

        Assert.Equal(UpdateOutcome.Conflict, result.Outcome);
        Assert.Equal("server", result.Alarm.Label);
        Assert.Equal("08:00", result.Alarm.TimeOfDay);
    }

    [Fact]
    public async Task Dismiss_PostsFiredAtToCorrectPath()
    {
        var api = Make(_ => new HttpResponseMessage(HttpStatusCode.NoContent), out var h);

        await api.DismissAsync("a1", "2026-06-16T22:00:00Z");

        Assert.Contains("/v1/alarms/a1/dismiss", h.LastRequest!.RequestUri!.ToString());
        var body = await h.LastRequest!.Content!.ReadAsStringAsync();
        Assert.Contains("firedAt", body);
        Assert.Contains("2026-06-16T22:00:00Z", body);
    }

    private static SyncApiClient Make(Func<HttpRequestMessage, HttpResponseMessage> responder, out StubHandler handler)
    {
        handler = new StubHandler(responder);
        var http = new HttpClient(handler) { BaseAddress = new Uri("http://localhost:8080") };
        return new SyncApiClient(http, new StubTokens());
    }

    private static HttpResponseMessage Json(HttpStatusCode code, string body)
        => new(code) { Content = new StringContent(body, Encoding.UTF8, "application/json") };

    private sealed class StubHandler : HttpMessageHandler
    {
        private readonly Func<HttpRequestMessage, HttpResponseMessage> _responder;
        public HttpRequestMessage? LastRequest { get; private set; }

        public StubHandler(Func<HttpRequestMessage, HttpResponseMessage> responder) => _responder = responder;

        protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken cancellationToken)
        {
            LastRequest = request;
            return Task.FromResult(_responder(request));
        }
    }

    private sealed class StubTokens : IAuthTokenProvider
    {
        public string? Token => "test-jwt";
    }
}
