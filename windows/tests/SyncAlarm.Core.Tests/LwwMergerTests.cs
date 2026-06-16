using SyncAlarm.Core.Models;
using SyncAlarm.Core.Sync;
using Xunit;

namespace SyncAlarm.Core.Tests;

public class LwwMergerTests
{
    [Fact]
    public void Compare_NewerIsGreater()
        => Assert.True(LwwMerger.CompareUpdatedAt("2026-06-16T07:00:01Z", "2026-06-16T07:00:00Z") > 0);

    [Fact]
    public void Compare_SubSecondPrecisionMatters()
        => Assert.True(LwwMerger.CompareUpdatedAt("2026-06-16T07:00:00.123456Z", "2026-06-16T07:00:00Z") > 0);

    [Fact]
    public void Compare_EqualIsZero()
        => Assert.Equal(0, LwwMerger.CompareUpdatedAt("2026-06-16T07:00:00Z", "2026-06-16T07:00:00Z"));

    [Fact]
    public void PickLatest_PrefersServerOnTie()
    {
        var local = new Alarm { Id = "a", TimeOfDay = "07:00", UpdatedAt = "2026-06-16T07:00:00Z" };
        var server = local with { Label = "server" };
        Assert.Equal("server", LwwMerger.PickLatest(local, server).Label);
    }

    [Fact]
    public void PickLatest_KeepsLocalWhenStrictlyNewer()
    {
        var server = new Alarm { Id = "a", TimeOfDay = "07:00", UpdatedAt = "2026-06-16T07:00:00Z" };
        var local = server with { Label = "local", UpdatedAt = "2026-06-16T07:00:05Z" };
        Assert.Equal("local", LwwMerger.PickLatest(local, server).Label);
    }
}
