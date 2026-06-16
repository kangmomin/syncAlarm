using System.Text.Json;
using System.Text.Json.Serialization;
using Microsoft.Data.Sqlite;
using SyncAlarm.Core.Models;
using SyncAlarm.Core.Storage;

namespace SyncAlarm.Infrastructure.Storage;

/// <summary>SQLite 로컬 저장소. 알람은 JSON으로, updated_at/deleted_at은 별도 컬럼으로 둔다.</summary>
public sealed class SqliteAlarmStore : IAlarmStore, IDisposable
{
    private static readonly JsonSerializerOptions Json = new()
    {
        PropertyNamingPolicy = JsonNamingPolicy.CamelCase,
        DefaultIgnoreCondition = JsonIgnoreCondition.WhenWritingNull,
        Converters = { new JsonStringEnumConverter(JsonNamingPolicy.CamelCase) },
    };

    private readonly SqliteConnection _conn;

    public SqliteAlarmStore(string? dbPath = null)
    {
        dbPath ??= Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "SyncAlarm", "local.db");
        Directory.CreateDirectory(Path.GetDirectoryName(dbPath)!);
        _conn = new SqliteConnection($"Data Source={dbPath}");
        _conn.Open();
        Exec("""
            CREATE TABLE IF NOT EXISTS alarms (id TEXT PRIMARY KEY, json TEXT NOT NULL, updated_at TEXT NOT NULL, deleted_at TEXT);
            CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);
            CREATE TABLE IF NOT EXISTS dismissed (alarm_id TEXT NOT NULL, fired_at TEXT NOT NULL, by_device_id TEXT, created_at TEXT NOT NULL, PRIMARY KEY (alarm_id, fired_at));
            """);
    }

    public void Upsert(Alarm a)
    {
        using var cmd = _conn.CreateCommand();
        cmd.CommandText = "INSERT INTO alarms(id,json,updated_at,deleted_at) VALUES($id,$json,$u,$d) " +
                          "ON CONFLICT(id) DO UPDATE SET json=$json, updated_at=$u, deleted_at=$d";
        cmd.Parameters.AddWithValue("$id", a.Id);
        cmd.Parameters.AddWithValue("$json", JsonSerializer.Serialize(a, Json));
        cmd.Parameters.AddWithValue("$u", a.UpdatedAt);
        cmd.Parameters.AddWithValue("$d", (object?)a.DeletedAt ?? DBNull.Value);
        cmd.ExecuteNonQuery();
    }

    public void Delete(string id)
    {
        using var cmd = _conn.CreateCommand();
        cmd.CommandText = "DELETE FROM alarms WHERE id=$id";
        cmd.Parameters.AddWithValue("$id", id);
        cmd.ExecuteNonQuery();
    }

    public IReadOnlyList<Alarm> GetActive()
    {
        var list = new List<Alarm>();
        using var cmd = _conn.CreateCommand();
        cmd.CommandText = "SELECT json FROM alarms WHERE deleted_at IS NULL";
        using var r = cmd.ExecuteReader();
        while (r.Read())
        {
            var a = JsonSerializer.Deserialize<Alarm>(r.GetString(0), Json);
            if (a is not null)
                list.Add(a);
        }
        return list;
    }

    public Alarm? Get(string id)
    {
        using var cmd = _conn.CreateCommand();
        cmd.CommandText = "SELECT json FROM alarms WHERE id=$id";
        cmd.Parameters.AddWithValue("$id", id);
        return cmd.ExecuteScalar() is string s ? JsonSerializer.Deserialize<Alarm>(s, Json) : null;
    }

    public string? GetSyncCursor() => GetMeta("sync_cursor");
    public void SetSyncCursor(string updatedAt) => SetMeta("sync_cursor", updatedAt);

    public void MarkDismissed(string alarmId, string firedAt, string? byDeviceId)
    {
        using var cmd = _conn.CreateCommand();
        cmd.CommandText = "INSERT OR IGNORE INTO dismissed(alarm_id,fired_at,by_device_id,created_at) VALUES($a,$f,$d,$c)";
        cmd.Parameters.AddWithValue("$a", alarmId);
        cmd.Parameters.AddWithValue("$f", firedAt);
        cmd.Parameters.AddWithValue("$d", (object?)byDeviceId ?? DBNull.Value);
        cmd.Parameters.AddWithValue("$c", DateTimeOffset.UtcNow.ToString("o"));
        cmd.ExecuteNonQuery();
    }

    public bool IsDismissed(string alarmId, string firedAt)
    {
        using var cmd = _conn.CreateCommand();
        cmd.CommandText = "SELECT 1 FROM dismissed WHERE alarm_id=$a AND fired_at=$f";
        cmd.Parameters.AddWithValue("$a", alarmId);
        cmd.Parameters.AddWithValue("$f", firedAt);
        return cmd.ExecuteScalar() is not null;
    }

    private string? GetMeta(string key)
    {
        using var cmd = _conn.CreateCommand();
        cmd.CommandText = "SELECT value FROM meta WHERE key=$k";
        cmd.Parameters.AddWithValue("$k", key);
        return cmd.ExecuteScalar() as string;
    }

    private void SetMeta(string key, string value)
    {
        using var cmd = _conn.CreateCommand();
        cmd.CommandText = "INSERT INTO meta(key,value) VALUES($k,$v) ON CONFLICT(key) DO UPDATE SET value=$v";
        cmd.Parameters.AddWithValue("$k", key);
        cmd.Parameters.AddWithValue("$v", value);
        cmd.ExecuteNonQuery();
    }

    private void Exec(string sql)
    {
        using var cmd = _conn.CreateCommand();
        cmd.CommandText = sql;
        cmd.ExecuteNonQuery();
    }

    public void Dispose() => _conn.Dispose();
}
