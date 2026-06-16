using System.Text.Json;
using SyncAlarm.ApiClient.Contracts;
using SyncAlarm.ApiClient.Json;
using SyncAlarm.ApiClient.Mapping;
using SyncAlarm.Core.Models;

namespace SyncAlarm.ApiClient.Ws;

public sealed class WsEnvelope
{
    public string Type { get; set; } = "";
    public JsonElement? Payload { get; set; }
}

public sealed record DismissMessage(string AlarmId, string FiredAt, string ByDeviceId);
public sealed record SnoozeMessage(string AlarmId, string FiredAt, string ByDeviceId, string? SnoozeUntil, int SnoozeCount);

/// <summary>WebSocket Envelope payload를 도메인 메시지로 해석한다(테스트 대상).</summary>
public static class WsMessageParser
{
    public static DismissMessage? AsDismiss(WsEnvelope env)
    {
        if (env.Payload is not { } p)
            return null;
        return new DismissMessage(Prop(p, "alarmId"), Prop(p, "firedAt"), Prop(p, "byDeviceId"));
    }

    public static SnoozeMessage? AsSnooze(WsEnvelope env)
    {
        if (env.Payload is not { } p)
            return null;
        var snoozeUntil = p.TryGetProperty("snoozeUntil", out var su) ? su.GetString() : null;
        var count = p.TryGetProperty("snoozeCount", out var sc) && sc.TryGetInt32(out var n) ? n : 0;
        return new SnoozeMessage(Prop(p, "alarmId"), Prop(p, "firedAt"), Prop(p, "byDeviceId"), snoozeUntil, count);
    }

    public static Alarm? AsAlarmUpdated(WsEnvelope env)
    {
        if (env.Payload is not { } p || !p.TryGetProperty("alarm", out var alarmEl))
            return null;
        var dto = alarmEl.Deserialize<AlarmDto>(SyncJson.Options);
        return dto is null ? null : AlarmMapper.ToDomain(dto);
    }

    private static string Prop(JsonElement e, string name)
        => e.TryGetProperty(name, out var v) ? v.GetString() ?? "" : "";
}
