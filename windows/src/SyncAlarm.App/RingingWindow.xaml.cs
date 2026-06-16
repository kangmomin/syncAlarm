using System.Windows;
using SyncAlarm.App.ViewModels;
using SyncAlarm.Core.Models;

namespace SyncAlarm.App;

public partial class RingingWindow : Window
{
    public event EventHandler? Dismissed;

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
}
