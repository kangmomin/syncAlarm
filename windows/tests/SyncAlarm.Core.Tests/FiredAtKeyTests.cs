using System.Globalization;
using SyncAlarm.Core.Scheduling;
using Xunit;

namespace SyncAlarm.Core.Tests;

public class FiredAtKeyTests
{
    [Fact]
    public void From_IsDeterministic()
    {
        var t = new DateTime(2026, 6, 16, 7, 0, 0, DateTimeKind.Local);
        Assert.Equal(FiredAtKey.From(t), FiredAtKey.From(t));
    }

    [Fact]
    public void From_HasSecondPrecisionUtcZ_NoFraction()
    {
        var local = new DateTime(2026, 6, 16, 7, 0, 0, DateTimeKind.Local);
        var key = FiredAtKey.From(local);
        Assert.EndsWith("Z", key);
        Assert.DoesNotContain(".", key);      // 소수초 없음
        Assert.Equal(20, key.Length);          // yyyy-MM-ddTHH:mm:ssZ
    }

    [Fact]
    public void From_MatchesUtcConversion()
    {
        var local = new DateTime(2026, 6, 16, 7, 0, 0, DateTimeKind.Local);
        var expected = local.ToUniversalTime()
            .ToString("yyyy-MM-ddTHH:mm:ss'Z'", CultureInfo.InvariantCulture);
        Assert.Equal(expected, FiredAtKey.From(local));
    }
}
