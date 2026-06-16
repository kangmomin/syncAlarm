using SyncAlarm.Core.Models;
using SyncAlarm.Core.Scheduling;
using Xunit;

namespace SyncAlarm.Core.Tests;

public class FireSelectorTests
{
    private readonly OccurrenceCalculator _calc = new();
    private static readonly DateTime After = new(2026, 6, 16, 6, 0, 0, DateTimeKind.Local);

    [Fact]
    public void Next_PicksEarliestEnabledAlarm()
    {
        var alarms = new[]
        {
            new Alarm { Id = "a", TimeOfDay = "08:00" },
            new Alarm { Id = "b", TimeOfDay = "07:00" },
        };
        Assert.Equal("b", FireSelector.Next(alarms, After, _calc)!.Alarm.Id);
    }

    [Fact]
    public void Next_SkipsDisabledAndDeleted()
    {
        var alarms = new[]
        {
            new Alarm { Id = "a", TimeOfDay = "07:00", Enabled = false },
            new Alarm { Id = "b", TimeOfDay = "08:00", DeletedAt = "2026-06-16T00:00:00Z" },
            new Alarm { Id = "c", TimeOfDay = "09:00" },
        };
        Assert.Equal("c", FireSelector.Next(alarms, After, _calc)!.Alarm.Id);
    }

    [Fact]
    public void Next_NullWhenNoneSchedulable()
    {
        var alarms = new[] { new Alarm { Id = "a", TimeOfDay = "07:00", Enabled = false } };
        Assert.Null(FireSelector.Next(alarms, After, _calc));
    }
}
