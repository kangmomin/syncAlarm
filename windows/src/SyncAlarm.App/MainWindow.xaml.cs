using System.ComponentModel;
using System.Windows;
using Application = System.Windows.Application; // WinForms와 모호성 해소
using SyncAlarm.App.ViewModels;

namespace SyncAlarm.App;

public partial class MainWindow : Window
{
    public MainWindow(MainViewModel vm)
    {
        InitializeComponent();
        DataContext = vm;
    }

    protected override void OnClosing(CancelEventArgs e)
    {
        // 트레이 상주: 닫기는 숨김으로 처리한다. 실제 종료는 트레이 "종료"(App.ExitApp)에서만.
        if (Application.Current is App { ForceExit: false })
        {
            e.Cancel = true;
            Hide();
        }
        base.OnClosing(e);
    }
}
