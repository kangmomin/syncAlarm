using System.ComponentModel;
using System.Windows;
using SyncAlarm.App.ViewModels;
using SyncAlarm.Core.Models;

namespace SyncAlarm.App;

public partial class RingingWindow : Window
{
    public event EventHandler? Dismissed;

    private bool _canClose;

    public Alarm Alarm { get; }
    public string FiredAt { get; }

    public RingingWindow(Alarm alarm, string firedAt)
    {
        InitializeComponent();
        Alarm = alarm;
        FiredAt = firedAt;

        var vm = new RingingViewModel(alarm);
        vm.Completed += (_, _) => Dismissed?.Invoke(this, EventArgs.Empty);
        DataContext = vm;
    }

    /// <summary>해제·자동종료·원격해제 등 정상 경로에서만 호출해 창을 닫을 수 있게 한다.</summary>
    public void AllowClose() => _canClose = true;

    protected override void OnClosing(CancelEventArgs e)
    {
        // 미션 완료(또는 해제) 전 Alt+F4/닫기로 우회하는 것을 차단한다(PRD F4.4).
        if (!_canClose)
            e.Cancel = true;
        base.OnClosing(e);
    }
}
