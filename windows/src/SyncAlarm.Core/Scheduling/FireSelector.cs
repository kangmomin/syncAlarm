using SyncAlarm.Core.Models;

namespace SyncAlarm.Core.Scheduling;

public sealed record ScheduledFire(Alarm Alarm, DateTime OccurrenceLocal);

/// <summary>활성 알람 중 가장 이른 다음 발령을 고른다(순수 로직, 테스트 대상).</summary>
public static class FireSelector
{
    public static ScheduledFire? Next(IEnumerable<Alarm> alarms, DateTime afterLocal, OccurrenceCalculator calc)
    {
        ScheduledFire? earliest = null;
        foreach (var a in alarms)
        {
            if (!a.Enabled || a.IsDeleted)
                continue;
            var occ = calc.NextOccurrence(a.TimeOfDay, a.RepeatDays, afterLocal);
            if (occ is null)
                continue;
            if (earliest is null || occ.Value < earliest.OccurrenceLocal)
                earliest = new ScheduledFire(a, occ.Value);
        }
        return earliest;
    }
}
