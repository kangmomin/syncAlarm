using System.Windows;
using SyncAlarm.Core.Models;

namespace SyncAlarm.App;

public partial class RingingWindow : Window
{
    public event EventHandler? Dismissed;

    private readonly Alarm _alarm;
    private readonly string _firedAt;

    public RingingWindow(Alarm alarm, string firedAt)
    {
        InitializeComponent();
        _alarm = alarm;
        _firedAt = firedAt;
        TimeText.Text = alarm.TimeOfDay;
        LabelText.Text = string.IsNullOrWhiteSpace(alarm.Label) ? "알람" : alarm.Label;
    }

    public Alarm Alarm => _alarm;
    public string FiredAt => _firedAt;

    private void OnStop(object sender, RoutedEventArgs e) => Dismissed?.Invoke(this, EventArgs.Empty);
}
