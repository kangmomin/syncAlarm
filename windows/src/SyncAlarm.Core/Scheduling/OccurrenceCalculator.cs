namespace SyncAlarm.Core.Scheduling;

/// <summary>알람의 다음 발령(로컬) 시각을 계산한다. repeatDays가 비면 일회성(다음 1회).</summary>
public sealed class OccurrenceCalculator
{
    /// <param name="repeatDays">0=일..6=토</param>
    /// <param name="afterLocal">이 시각 이후의 발령을 찾는다</param>
    public DateTime? NextOccurrence(string timeOfDay, IReadOnlyList<int> repeatDays, DateTime afterLocal)
    {
        if (!TryParseHourMin(timeOfDay, out int h, out int m))
            return null;

        for (int i = 0; i <= 7; i++)
        {
            var d = afterLocal.Date.AddDays(i);
            var cand = new DateTime(d.Year, d.Month, d.Day, h, m, 0, DateTimeKind.Local);
            if (cand <= afterLocal)
                continue;
            int dow = (int)cand.DayOfWeek; // Sunday=0 .. Saturday=6
            if (repeatDays.Count == 0 || repeatDays.Contains(dow))
                return cand;
        }
        return null;
    }

    /// <summary>beforeLocal 이전(또는 같은)의 가장 최근 발령 시각. 크래시/재부팅 복구용(PRD E9).</summary>
    public DateTime? PreviousOccurrence(string timeOfDay, IReadOnlyList<int> repeatDays, DateTime beforeLocal)
    {
        if (!TryParseHourMin(timeOfDay, out int h, out int m))
            return null;

        for (int i = 0; i <= 7; i++)
        {
            var d = beforeLocal.Date.AddDays(-i);
            var cand = new DateTime(d.Year, d.Month, d.Day, h, m, 0, DateTimeKind.Local);
            if (cand > beforeLocal)
                continue;
            int dow = (int)cand.DayOfWeek;
            if (repeatDays.Count == 0 || repeatDays.Contains(dow))
                return cand;
        }
        return null;
    }

    public static bool TryParseHourMin(string timeOfDay, out int hour, out int minute)
    {
        hour = minute = 0;
        var parts = (timeOfDay ?? "").Split(':');
        if (parts.Length != 2)
            return false;
        if (!int.TryParse(parts[0], out hour) || !int.TryParse(parts[1], out minute))
            return false;
        return hour is >= 0 and <= 23 && minute is >= 0 and <= 59;
    }
}
