using SyncAlarm.ApiClient.Mapping;
using SyncAlarm.Core.Models;
using Xunit;

namespace SyncAlarm.ApiClient.Tests;

public class AlarmMapperTests
{
    [Fact]
    public void RoundTrip_MathMission()
    {
        var alarm = new Alarm
        {
            Id = "a1",
            TimeOfDay = "07:00",
            RepeatDays = new[] { 1, 2, 3 },
            Missions = new[]
            {
                new Mission { Type = MissionType.Math, Math = new MathConfig { Count = 4, Difficulty = Difficulty.Hard } },
            },
            UpdatedAt = "2026-06-16T07:00:00Z",
        };

        var back = AlarmMapper.ToDomain(AlarmMapper.ToDto(alarm));

        Assert.Equal(MissionType.Math, back.Missions[0].Type);
        Assert.Equal(4, back.Missions[0].Math!.Count);
        Assert.Equal(Difficulty.Hard, back.Missions[0].Math!.Difficulty);
        Assert.Equal(new[] { 1, 2, 3 }, back.RepeatDays);
    }

    [Fact]
    public void RoundTrip_PhotoWithFallback()
    {
        var alarm = new Alarm
        {
            Id = "a1",
            TimeOfDay = "07:00",
            Missions = new[]
            {
                new Mission
                {
                    Type = MissionType.Photo,
                    Photo = new PhotoConfig { Threshold = 0.7, MaxFailToFallback = 4 },
                    Fallback = new Mission { Type = MissionType.Math, Math = new MathConfig { Count = 2 } },
                },
            },
        };

        var m = AlarmMapper.ToDomain(AlarmMapper.ToDto(alarm)).Missions[0];

        Assert.Equal(MissionType.Photo, m.Type);
        Assert.Equal(0.7, m.Photo!.Threshold, 3);
        Assert.Equal(4, m.Photo!.MaxFailToFallback);
        Assert.NotNull(m.Fallback);
        Assert.Equal(MissionType.Math, m.Fallback!.Type);
        Assert.Equal(2, m.Fallback.Math!.Count);
    }
}
