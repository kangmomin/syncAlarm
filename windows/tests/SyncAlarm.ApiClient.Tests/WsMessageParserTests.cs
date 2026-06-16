using System.Text.Json;
using SyncAlarm.ApiClient.Json;
using SyncAlarm.ApiClient.Ws;
using SyncAlarm.Core.Models;
using Xunit;

namespace SyncAlarm.ApiClient.Tests;

public class WsMessageParserTests
{
    private static WsEnvelope Env(string json) =>
        JsonSerializer.Deserialize<WsEnvelope>(json, SyncJson.Options)!;

    [Fact]
    public void AsDismiss_ParsesFields()
    {
        var env = Env("""{"type":"dismiss","payload":{"alarmId":"a1","firedAt":"2026-06-16T22:00:00Z","byDeviceId":"dev2"}}""");
        var d = WsMessageParser.AsDismiss(env);
        Assert.NotNull(d);
        Assert.Equal("a1", d!.AlarmId);
        Assert.Equal("2026-06-16T22:00:00Z", d.FiredAt);
        Assert.Equal("dev2", d.ByDeviceId);
    }

    [Fact]
    public void AsSnooze_ParsesSnoozeUntilAndCount()
    {
        var env = Env("""{"type":"snooze","payload":{"alarmId":"a1","firedAt":"2026-06-16T22:00:00Z","byDeviceId":"dev2","snoozeUntil":"2026-06-16T22:05:00Z","snoozeCount":2}}""");
        var s = WsMessageParser.AsSnooze(env);
        Assert.NotNull(s);
        Assert.Equal("2026-06-16T22:05:00Z", s!.SnoozeUntil);
        Assert.Equal(2, s.SnoozeCount);
    }

    [Fact]
    public void AsAlarmUpdated_ParsesNestedAlarm()
    {
        var env = Env("""
        {"type":"alarm.updated","payload":{"alarm":{"id":"a1","timeOfDay":"07:00","repeatDays":[1],"label":"x","enabled":true,
          "missions":[{"type":"math","config":{"count":3,"difficulty":"normal"}}],"sound":{},"maxDurationMin":15,
          "snooze":{"enabled":false,"intervalMin":5,"maxCount":3},"updatedAt":"2026-06-16T07:00:00Z"}}}
        """);
        var alarm = WsMessageParser.AsAlarmUpdated(env);
        Assert.NotNull(alarm);
        Assert.Equal("a1", alarm!.Id);
        Assert.Equal(MissionType.Math, alarm.Missions[0].Type);
    }

    [Fact]
    public void AsDismiss_MissingByDeviceId_DefaultsEmpty()
    {
        var env = Env("""{"type":"dismiss","payload":{"alarmId":"a1","firedAt":"2026-06-16T22:00:00Z"}}""");
        Assert.Equal("", WsMessageParser.AsDismiss(env)!.ByDeviceId);
    }
}
