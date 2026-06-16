namespace SyncAlarm.Core.Models;

public sealed record SnoozeConfig
{
    public bool Enabled { get; init; }
    public int IntervalMin { get; init; } = 5;
    public int MaxCount { get; init; } = 3;
}
