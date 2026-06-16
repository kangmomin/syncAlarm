using System.Net.WebSockets;
using System.Text;
using System.Text.Json;
using SyncAlarm.ApiClient.Auth;
using SyncAlarm.ApiClient.Json;
using SyncAlarm.Core.Models;

namespace SyncAlarm.ApiClient.Ws;

/// <summary>
/// 백엔드 WebSocket 클라이언트. 자동 재연결(지수 백오프)·주기 ping(30초)·재연결 시 resync를 수행하고,
/// dismiss/snooze/alarm.updated 수신을 이벤트로 노출한다. 송신은 SemaphoreSlim으로 직렬화.
/// </summary>
public sealed class SyncSocket : IAsyncDisposable, IDisposable
{
    private readonly Uri _uri;
    private readonly IAuthTokenProvider _tokens;
    private readonly SemaphoreSlim _sendLock = new(1, 1);

    private CancellationTokenSource? _cts;
    private Task? _loop;
    private ClientWebSocket? _current;

    public event Action<DismissMessage>? DismissReceived;
    public event Action<SnoozeMessage>? SnoozeReceived;
    public event Action<Alarm>? AlarmUpdated;
    public event Action<bool>? ConnectionChanged;

    public SyncSocket(string baseUrl, IAuthTokenProvider tokens)
    {
        var b = baseUrl.TrimEnd('/');
        b = b.StartsWith("https://") ? "wss://" + b["https://".Length..]
            : b.StartsWith("http://") ? "ws://" + b["http://".Length..]
            : b;
        _uri = new Uri(b + "/v1/ws");
        _tokens = tokens;
    }

    public void Start()
    {
        if (_loop is not null)
            return;
        _cts = new CancellationTokenSource();
        _loop = Task.Run(() => RunAsync(_cts.Token));
    }

    private async Task RunAsync(CancellationToken ct)
    {
        var backoff = TimeSpan.FromSeconds(1);
        while (!ct.IsCancellationRequested)
        {
            try
            {
                await ConnectAndListenAsync(ct);
                backoff = TimeSpan.FromSeconds(1);
            }
            catch (OperationCanceledException)
            {
                break;
            }
            catch
            {
                ConnectionChanged?.Invoke(false);
            }
            try { await Task.Delay(backoff, ct); }
            catch { break; }
            backoff = TimeSpan.FromSeconds(Math.Min(30, backoff.TotalSeconds * 2));
        }
    }

    private async Task ConnectAndListenAsync(CancellationToken ct)
    {
        using var ws = new ClientWebSocket();
        if (_tokens.Token is { Length: > 0 } token)
            ws.Options.SetRequestHeader("Authorization", "Bearer " + token);

        await ws.ConnectAsync(_uri, ct);
        _current = ws;
        ConnectionChanged?.Invoke(true);

        // 재연결 시 누락 이벤트 복구
        await SendRawAsync(ws, """{"type":"resync"}""", ct);

        using var ping = new Timer(_ => _ = PingAsync(ws), null, TimeSpan.FromSeconds(30), TimeSpan.FromSeconds(30));
        await ReceiveLoopAsync(ws, ct);
    }

    private async Task ReceiveLoopAsync(ClientWebSocket ws, CancellationToken ct)
    {
        var buffer = new byte[8192];
        var sb = new StringBuilder();
        while (ws.State == WebSocketState.Open && !ct.IsCancellationRequested)
        {
            sb.Clear();
            WebSocketReceiveResult result;
            do
            {
                result = await ws.ReceiveAsync(buffer, ct);
                if (result.MessageType == WebSocketMessageType.Close)
                {
                    await ws.CloseAsync(WebSocketCloseStatus.NormalClosure, "", ct);
                    return;
                }
                sb.Append(Encoding.UTF8.GetString(buffer, 0, result.Count));
            } while (!result.EndOfMessage);

            Dispatch(sb.ToString());
        }
    }

    private void Dispatch(string json)
    {
        // 파싱·이벤트 핸들러 예외가 수신 루프(및 재연결)를 깨뜨리지 않게 전부 격리한다.
        try
        {
            var env = JsonSerializer.Deserialize<WsEnvelope>(json, SyncJson.Options);
            if (env is null)
                return;

            switch (env.Type)
            {
                case "dismiss":
                    if (WsMessageParser.AsDismiss(env) is { } d) DismissReceived?.Invoke(d);
                    break;
                case "snooze":
                    if (WsMessageParser.AsSnooze(env) is { } s) SnoozeReceived?.Invoke(s);
                    break;
                case "alarm.updated":
                    if (WsMessageParser.AsAlarmUpdated(env) is { } a) AlarmUpdated?.Invoke(a);
                    break;
                // hello / pong / error 무시
            }
        }
        catch
        {
            // 개별 메시지 처리 실패는 무시(다음 메시지 계속 수신)
        }
    }

    public Task SendDismissAsync(string alarmId, string firedAt, CancellationToken ct = default)
        => SendJsonAsync(new { type = "dismiss", payload = new { alarmId, firedAt } }, ct);

    public Task SendSnoozeAsync(string alarmId, string firedAt, string snoozeUntil, int snoozeCount, CancellationToken ct = default)
        => SendJsonAsync(new { type = "snooze", payload = new { alarmId, firedAt, snoozeUntil, snoozeCount } }, ct);

    private Task PingAsync(ClientWebSocket ws) => SendRawAsync(ws, """{"type":"ping"}""", CancellationToken.None);

    private async Task SendJsonAsync(object message, CancellationToken ct)
    {
        var ws = _current;
        if (ws is null || ws.State != WebSocketState.Open)
            throw new InvalidOperationException("WebSocket not connected");
        await SendRawAsync(ws, JsonSerializer.Serialize(message, SyncJson.Options), ct);
    }

    private async Task SendRawAsync(ClientWebSocket ws, string json, CancellationToken ct)
    {
        await _sendLock.WaitAsync(ct);
        try
        {
            await ws.SendAsync(Encoding.UTF8.GetBytes(json), WebSocketMessageType.Text, endOfMessage: true, ct);
        }
        finally
        {
            _sendLock.Release();
        }
    }

    public async ValueTask DisposeAsync()
    {
        _cts?.Cancel();
        if (_loop is not null)
        {
            try { await _loop; } catch { /* ignore */ }
        }
        _current?.Dispose();
        _sendLock.Dispose();
    }

    // DI 컨테이너(Host)가 동기 Dispose 경로로 정리할 때를 위해 IDisposable도 구현한다.
    // (IAsyncDisposable만 구현하면 ServiceProvider.Dispose()가 예외를 던진다.)
    public void Dispose()
    {
        _cts?.Cancel();
        _current?.Dispose();
        _sendLock.Dispose();
    }
}
