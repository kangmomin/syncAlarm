using SyncAlarm.ApiClient.Contracts;
using SyncAlarm.ApiClient.Rest;
using SyncAlarm.ApiClient.Sync;
using SyncAlarm.Core.Models;
using SyncAlarm.Core.Storage;
using SyncAlarm.Core.Sync;
using Xunit;

namespace SyncAlarm.ApiClient.Tests;

public class SyncEngineTests
{
    [Fact]
    public async Task Sync_FullPull_PopulatesStoreAndCursor()
    {
        var api = new FakeApi();
        api.Server.Add(Alarm("a1", "2026-06-16T07:00:00Z"));
        api.Server.Add(Alarm("a2", "2026-06-16T08:00:00Z"));
        var store = new InMemoryStore();
        var engine = new SyncEngine(api, store);

        await engine.SyncAsync();

        Assert.Equal(2, store.GetActive().Count);
        Assert.Equal("2026-06-16T08:00:00Z", store.GetSyncCursor());
    }

    [Fact]
    public async Task Sync_Delta_OnlyReceivesNewerThanCursor()
    {
        var api = new FakeApi();
        api.Server.Add(Alarm("a1", "2026-06-16T07:00:00Z"));
        api.Server.Add(Alarm("a2", "2026-06-16T09:00:00Z"));
        var store = new InMemoryStore();
        store.SetSyncCursor("2026-06-16T08:00:00Z");
        var engine = new SyncEngine(api, store);

        await engine.SyncAsync();

        Assert.NotNull(api.LastSince);                  // 델타 호출
        Assert.Equal("a2", Assert.Single(store.GetActive()).Id);
    }

    [Fact]
    public async Task Sync_SoftDeleted_ExcludedFromActive()
    {
        var api = new FakeApi();
        api.Server.Add(Alarm("a1", "2026-06-16T07:00:00Z") with { DeletedAt = "2026-06-16T07:30:00Z", UpdatedAt = "2026-06-16T07:30:00Z" });
        var store = new InMemoryStore();
        var engine = new SyncEngine(api, store);

        await engine.SyncAsync();

        Assert.Empty(store.GetActive());
    }

    [Fact]
    public async Task Update_409_AdoptsServerCopyLocally()
    {
        var api = new FakeApi { UpdateOverride = a =>
            new UpdateResult(UpdateOutcome.Conflict, a with { Label = "server", UpdatedAt = "2026-06-16T10:00:00Z" }) };
        var store = new InMemoryStore();
        var engine = new SyncEngine(api, store);

        var result = await engine.UpdateAsync(Alarm("a1", "2026-06-16T07:00:00Z"));

        Assert.Equal(UpdateOutcome.Conflict, result.Outcome);
        Assert.Equal("server", store.Get("a1")!.Label);
    }

    private static Alarm Alarm(string id, string updatedAt)
        => new() { Id = id, TimeOfDay = "07:00", UpdatedAt = updatedAt };

    private sealed class InMemoryStore : IAlarmStore
    {
        private readonly Dictionary<string, Alarm> _alarms = new();
        private string? _cursor;
        private readonly HashSet<string> _dismissed = new();

        public void Upsert(Alarm a) => _alarms[a.Id] = a;
        public void Delete(string id) => _alarms.Remove(id);
        public IReadOnlyList<Alarm> GetActive() => _alarms.Values.Where(a => !a.IsDeleted).ToList();
        public Alarm? Get(string id) => _alarms.GetValueOrDefault(id);
        public string? GetSyncCursor() => _cursor;
        public void SetSyncCursor(string updatedAt) => _cursor = updatedAt;
        public void MarkDismissed(string a, string f, string? d) => _dismissed.Add($"{a}|{f}");
        public bool IsDismissed(string a, string f) => _dismissed.Contains($"{a}|{f}");
    }

    private sealed class FakeApi : ISyncApi
    {
        public List<Alarm> Server { get; } = new();
        public string? LastSince { get; private set; }
        public Func<Alarm, UpdateResult>? UpdateOverride { get; set; }

        public Task<IReadOnlyList<Alarm>> GetAlarmsAsync(string? since = null, CancellationToken ct = default)
        {
            LastSince = since;
            IReadOnlyList<Alarm> result = since is null
                ? Server.ToList()
                : Server.Where(a => LwwMerger.CompareUpdatedAt(a.UpdatedAt, since) > 0).ToList();
            return Task.FromResult(result);
        }

        public Task<Alarm> CreateAlarmAsync(Alarm alarm, CancellationToken ct = default) => Task.FromResult(alarm);
        public Task<UpdateResult> UpdateAlarmAsync(Alarm alarm, string expectedUpdatedAt, CancellationToken ct = default)
            => Task.FromResult(UpdateOverride?.Invoke(alarm) ?? new UpdateResult(UpdateOutcome.Updated, alarm));
        public Task DeleteAlarmAsync(string id, CancellationToken ct = default) => Task.CompletedTask;
        public Task DismissAsync(string alarmId, string firedAt, CancellationToken ct = default) => Task.CompletedTask;
        public Task<LoginResponse> LoginGoogleAsync(string idToken, string deviceName, CancellationToken ct = default) => throw new NotSupportedException();
        public Task<IReadOnlyList<DeviceDto>> GetDevicesAsync(CancellationToken ct = default) => throw new NotSupportedException();
    }
}
