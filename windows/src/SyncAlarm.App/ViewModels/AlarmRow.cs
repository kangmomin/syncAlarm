namespace SyncAlarm.App.ViewModels;

/// <summary>알람 목록 표시용 행.</summary>
public sealed record AlarmRow(string Id, string TimeOfDay, string Label, bool Enabled, string Repeat);
