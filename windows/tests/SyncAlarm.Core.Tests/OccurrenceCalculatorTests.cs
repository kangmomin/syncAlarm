using SyncAlarm.Core.Scheduling;
using Xunit;

namespace SyncAlarm.Core.Tests;

public class OccurrenceCalculatorTests
{
    private readonly OccurrenceCalculator _calc = new();

    [Fact]
    public void OneShot_TodayIfNotPassed()
    {
        var after = new DateTime(2026, 6, 16, 6, 0, 0, DateTimeKind.Local);
        var next = _calc.NextOccurrence("07:00", Array.Empty<int>(), after);
        Assert.Equal(new DateTime(2026, 6, 16, 7, 0, 0, DateTimeKind.Local), next);
    }

    [Fact]
    public void OneShot_TomorrowIfPassed()
    {
        var after = new DateTime(2026, 6, 16, 8, 0, 0, DateTimeKind.Local);
        var next = _calc.NextOccurrence("07:00", Array.Empty<int>(), after);
        Assert.Equal(new DateTime(2026, 6, 17, 7, 0, 0, DateTimeKind.Local), next);
    }

    [Fact]
    public void Repeat_LandsOnRequestedWeekday()
    {
        var after = new DateTime(2026, 6, 16, 8, 0, 0, DateTimeKind.Local);
        int targetDow = ((int)after.DayOfWeek + 2) % 7; // 이틀 뒤 요일(요일 무관 검증)
        var next = _calc.NextOccurrence("07:00", new[] { targetDow }, after);
        Assert.NotNull(next);
        Assert.Equal(targetDow, (int)next!.Value.DayOfWeek);
        Assert.True(next > after);
    }

    [Theory]
    [InlineData("25:00")]
    [InlineData("07:60")]
    [InlineData("noon")]
    public void InvalidTime_ReturnsNull(string bad)
    {
        Assert.Null(_calc.NextOccurrence(bad, Array.Empty<int>(), new DateTime(2026, 6, 16, 6, 0, 0, DateTimeKind.Local)));
    }

    [Fact]
    public void Previous_TodayIfAlreadyPassed()
    {
        var before = new DateTime(2026, 6, 16, 8, 0, 0, DateTimeKind.Local);
        var prev = _calc.PreviousOccurrence("07:00", Array.Empty<int>(), before);
        Assert.Equal(new DateTime(2026, 6, 16, 7, 0, 0, DateTimeKind.Local), prev);
    }

    [Fact]
    public void Previous_YesterdayIfNotYetToday()
    {
        var before = new DateTime(2026, 6, 16, 6, 0, 0, DateTimeKind.Local);
        var prev = _calc.PreviousOccurrence("07:00", Array.Empty<int>(), before);
        Assert.Equal(new DateTime(2026, 6, 15, 7, 0, 0, DateTimeKind.Local), prev);
    }
}
