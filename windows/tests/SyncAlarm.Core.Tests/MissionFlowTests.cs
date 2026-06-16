using SyncAlarm.Core.Missions;
using SyncAlarm.Core.Models;
using Xunit;

namespace SyncAlarm.Core.Tests;

public class MissionFlowTests
{
    [Fact]
    public void Resolve_PhotoWithFallback_BecomesFallback()
    {
        var missions = new[]
        {
            new Mission { Type = MissionType.Photo, Fallback = new Mission { Type = MissionType.Math, Math = new MathConfig { Count = 2 } } },
        };
        var resolved = MissionResolver.ResolveForWindows(missions);
        Assert.Equal(MissionType.Math, resolved[0].Type);
        Assert.Equal(2, resolved[0].Math!.Count);
    }

    [Fact]
    public void Resolve_PhotoWithoutFallback_BecomesDefaultMath()
    {
        var missions = new[] { new Mission { Type = MissionType.Photo } };
        var resolved = MissionResolver.ResolveForWindows(missions);
        Assert.Equal(MissionType.Math, resolved[0].Type);
        Assert.NotNull(resolved[0].Math);
    }

    [Fact]
    public void Resolve_MathMission_Unchanged()
    {
        var missions = new[] { new Mission { Type = MissionType.Math, Math = new MathConfig { Count = 5 } } };
        var resolved = MissionResolver.ResolveForWindows(missions);
        Assert.Equal(5, resolved[0].Math!.Count);
    }

    [Fact]
    public void Session_AdvancesUntilComplete()
    {
        var session = new MissionSession(new[]
        {
            new Mission { Type = MissionType.Math },
            new Mission { Type = MissionType.Math },
        });
        Assert.False(session.IsComplete);
        Assert.Equal(0, session.CurrentIndex);
        session.CompleteCurrent();
        Assert.Equal(1, session.CurrentIndex);
        session.CompleteCurrent();
        Assert.True(session.IsComplete);
        Assert.Null(session.Current);
    }

    [Fact]
    public void Session_EmptyIsImmediatelyComplete()
    {
        Assert.True(new MissionSession(Array.Empty<Mission>()).IsComplete);
    }
}
