using Microsoft.Win32;

namespace SyncAlarm.Infrastructure.Platform;

/// <summary>HKCU Run 레지스트리로 로그온 시 자동 실행을 등록/해제한다(관리자 권한 불필요).</summary>
public sealed class AutostartManager
{
    private const string RunKeyPath = @"Software\Microsoft\Windows\CurrentVersion\Run";
    private const string ValueName = "SyncAlarm";

    private readonly string _exePath;

    public AutostartManager(string? exePath = null)
        => _exePath = exePath ?? Environment.ProcessPath ?? "";

    public bool IsEnabled()
    {
        using var key = Registry.CurrentUser.OpenSubKey(RunKeyPath);
        return key?.GetValue(ValueName) is string;
    }

    public void Enable()
    {
        if (string.IsNullOrEmpty(_exePath))
            return;
        using var key = Registry.CurrentUser.CreateSubKey(RunKeyPath);
        key.SetValue(ValueName, $"\"{_exePath}\" --minimized");
    }

    public void Disable()
    {
        using var key = Registry.CurrentUser.OpenSubKey(RunKeyPath, writable: true);
        key?.DeleteValue(ValueName, throwOnMissingValue: false);
    }
}
