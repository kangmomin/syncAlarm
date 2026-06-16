using System.Diagnostics;
using System.Net;
using System.Net.Sockets;
using System.Text;
using System.Text.Json;

namespace SyncAlarm.ApiClient.Auth;

/// <summary>
/// Google OAuth 데스크톱 흐름(loopback redirect + PKCE)으로 id_token을 얻는다.
/// 시스템 브라우저를 열어 동의를 받고, 127.0.0.1 임의 포트로 code를 수신해 토큰을 교환한다.
/// </summary>
public sealed class GoogleLoopbackAuth
{
    private const string AuthEndpoint = "https://accounts.google.com/o/oauth2/v2/auth";
    private const string TokenEndpoint = "https://oauth2.googleapis.com/token";

    private readonly string _clientId;
    private readonly HttpClient _http;

    public GoogleLoopbackAuth(string clientId, HttpClient http)
    {
        _clientId = clientId;
        _http = http;
    }

    public async Task<string> GetIdTokenAsync(CancellationToken ct = default)
    {
        var (verifier, challenge) = Pkce.Create();
        var state = Pkce.Base64Url(System.Security.Cryptography.RandomNumberGenerator.GetBytes(16));

        int port = GetFreePort();
        var redirect = $"http://127.0.0.1:{port}/";

        using var listener = new HttpListener();
        listener.Prefixes.Add(redirect);
        listener.Start();

        var authUrl = $"{AuthEndpoint}?client_id={Uri.EscapeDataString(_clientId)}" +
                      $"&redirect_uri={Uri.EscapeDataString(redirect)}" +
                      "&response_type=code&scope=openid%20email%20profile" +
                      $"&code_challenge={challenge}&code_challenge_method=S256&state={state}";

        OpenBrowser(authUrl);

        var code = await WaitForCodeAsync(listener, state, ct);
        return await ExchangeCodeAsync(code, verifier, redirect, ct);
    }

    private static async Task<string> WaitForCodeAsync(HttpListener listener, string expectedState, CancellationToken ct)
    {
        var ctx = await listener.GetContextAsync().WaitAsync(ct);
        var query = ctx.Request.QueryString;
        var code = query["code"];
        var state = query["state"];
        var error = query["error"]; // 사용자가 동의 거부 시 채워짐

        var ok = string.IsNullOrEmpty(error) && !string.IsNullOrEmpty(code) && state == expectedState;
        var html = ok
            ? "<html><body style='font-family:sans-serif'>로그인이 완료되었습니다. 앱으로 돌아가세요.</body></html>"
            : "<html><body style='font-family:sans-serif'>로그인이 취소되었거나 실패했습니다. 앱으로 돌아가세요.</body></html>";
        var buf = Encoding.UTF8.GetBytes(html);
        ctx.Response.ContentType = "text/html; charset=utf-8";
        await ctx.Response.OutputStream.WriteAsync(buf, ct);
        ctx.Response.Close();

        if (!ok)
            throw new InvalidOperationException($"OAuth failed: {error ?? "missing code or state mismatch"}");
        return code!;
    }

    private async Task<string> ExchangeCodeAsync(string code, string verifier, string redirect, CancellationToken ct)
    {
        using var form = new FormUrlEncodedContent(new Dictionary<string, string>
        {
            ["code"] = code,
            ["client_id"] = _clientId,
            ["code_verifier"] = verifier,
            ["redirect_uri"] = redirect,
            ["grant_type"] = "authorization_code",
        });
        using var resp = await _http.PostAsync(TokenEndpoint, form, ct);
        resp.EnsureSuccessStatusCode();
        var json = await resp.Content.ReadAsStringAsync(ct);
        using var doc = JsonDocument.Parse(json);
        return doc.RootElement.GetProperty("id_token").GetString()
            ?? throw new InvalidOperationException("token response has no id_token");
    }

    private static int GetFreePort()
    {
        var l = new TcpListener(IPAddress.Loopback, 0);
        l.Start();
        int port = ((IPEndPoint)l.LocalEndpoint).Port;
        l.Stop();
        return port;
    }

    private static void OpenBrowser(string url)
        => Process.Start(new ProcessStartInfo { FileName = url, UseShellExecute = true });
}
