using System.Text.Json;
using System.Text.Json.Serialization;

namespace SyncAlarm.ApiClient.Json;

/// <summary>서버와 동일한 직렬화 규약(camelCase, null 생략).</summary>
public static class SyncJson
{
    public static readonly JsonSerializerOptions Options = new()
    {
        PropertyNamingPolicy = JsonNamingPolicy.CamelCase,
        DefaultIgnoreCondition = JsonIgnoreCondition.WhenWritingNull,
    };
}
