using System.Globalization;
using SyncAlarm.Core.Models;

namespace SyncAlarm.Core.Sync;

/// <summary>Last-Write-Wins 머지. UpdatedAt(RFC3339Nano) 원문을 파싱해 최신을 채택한다.</summary>
public static class LwwMerger
{
    /// <returns>a가 b보다 최신이면 &gt;0, 동률 0, 더 오래되면 &lt;0. 파싱 불가는 가장 오래된 것으로 취급.</returns>
    public static int CompareUpdatedAt(string a, string b)
    {
        var pa = TryParse(a);
        var pb = TryParse(b);
        if (pa is null && pb is null) return 0;
        if (pa is null) return -1;
        if (pb is null) return 1;
        return DateTimeOffset.Compare(pa.Value, pb.Value);
    }

    /// <summary>동률 포함 서버본 우선 채택(서버가 권위).</summary>
    public static Alarm PickLatest(Alarm local, Alarm server)
        => CompareUpdatedAt(server.UpdatedAt, local.UpdatedAt) >= 0 ? server : local;

    private static DateTimeOffset? TryParse(string s)
        => DateTimeOffset.TryParse(s, CultureInfo.InvariantCulture,
            DateTimeStyles.RoundtripKind, out var v) ? v : null;
}
