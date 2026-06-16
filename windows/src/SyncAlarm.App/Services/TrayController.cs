using System.Drawing;
using System.Windows;
using System.Windows.Forms;
using SyncAlarm.Infrastructure.Platform;

namespace SyncAlarm.App.Services;

/// <summary>시스템 트레이 아이콘. 열기 / 부팅 자동실행 토글 / 종료 메뉴를 제공한다.</summary>
public sealed class TrayController : IDisposable
{
    private readonly NotifyIcon _icon;

    public TrayController(AutostartManager autostart, Window mainWindow)
    {
        _icon = new NotifyIcon
        {
            Icon = SystemIcons.Application,
            Text = "SyncAlarm",
            Visible = true,
        };

        var menu = new ContextMenuStrip();
        menu.Items.Add("열기", null, (_, _) => ShowMain(mainWindow));

        var autoItem = new ToolStripMenuItem("부팅 시 자동 실행")
        {
            Checked = autostart.IsEnabled(),
            CheckOnClick = true,
        };
        autoItem.Click += (_, _) =>
        {
            if (autoItem.Checked) autostart.Enable();
            else autostart.Disable();
        };
        menu.Items.Add(autoItem);

        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add("종료", null, (_, _) => ((App)System.Windows.Application.Current).ExitApp());

        _icon.ContextMenuStrip = menu;
        _icon.DoubleClick += (_, _) => ShowMain(mainWindow);
    }

    private static void ShowMain(Window w)
    {
        w.Show();
        w.WindowState = WindowState.Normal;
        w.Activate();
    }

    public void Dispose()
    {
        _icon.Visible = false;
        _icon.Dispose();
    }
}
