using System.Net.Http;
using System.Windows;
using Application = System.Windows.Application; // WinForms와 모호성 해소
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Hosting;
using SyncAlarm.ApiClient.Auth;
using SyncAlarm.ApiClient.Rest;
using SyncAlarm.ApiClient.Sync;
using SyncAlarm.ApiClient.Ws;
using SyncAlarm.App.Services;
using SyncAlarm.App.ViewModels;
using SyncAlarm.Core.Audio;
using SyncAlarm.Core.Scheduling;
using SyncAlarm.Core.Storage;
using SyncAlarm.Core.Time;
using SyncAlarm.Infrastructure.Audio;
using SyncAlarm.Infrastructure.Platform;
using SyncAlarm.Infrastructure.Scheduling;
using SyncAlarm.Infrastructure.Storage;

namespace SyncAlarm.App;

public partial class App : Application
{
    private IHost? _host;
    private SingleInstance? _single;
    private TrayController? _tray;
    private bool _forceExit;

    /// <summary>트레이 "종료"에서만 true가 되어 실제 프로세스 종료를 허용한다.</summary>
    internal bool ForceExit => _forceExit;

    public void ExitApp()
    {
        _forceExit = true;
        Shutdown();
    }

    protected override async void OnStartup(StartupEventArgs e)
    {
        base.OnStartup(e);

        _single = new SingleInstance("SyncAlarm.SingleInstance.v1");
        if (!_single.IsPrimary)
        {
            Shutdown();
            return;
        }

        ShutdownMode = ShutdownMode.OnExplicitShutdown; // 트레이 상주: 창 닫혀도 프로세스 유지

        var builder = Host.CreateApplicationBuilder();
        ConfigureServices(builder.Services);
        _host = builder.Build();
        await _host.StartAsync();

        _host.Services.GetRequiredService<AlarmCoordinator>().Start();

        var main = _host.Services.GetRequiredService<MainWindow>();
        _tray = new TrayController(_host.Services.GetRequiredService<AutostartManager>(), main);

        if (!e.Args.Contains("--minimized"))
            main.Show();
    }

    private static void ConfigureServices(IServiceCollection s)
    {
        s.AddSingleton<IClock, SystemClock>();
        s.AddSingleton<OccurrenceCalculator>();
        s.AddSingleton<IAlarmStore>(_ => new SqliteAlarmStore());
        s.AddSingleton<ITokenStore>(_ => new DpapiTokenStore());
        s.AddSingleton<SessionProvider>();
        s.AddSingleton<IAuthTokenProvider>(sp => sp.GetRequiredService<SessionProvider>());
        s.AddSingleton<AutostartManager>(_ => new AutostartManager());

        s.AddHttpClient<ISyncApi, SyncApiClient>(c => c.BaseAddress = new Uri(AppConfig.ServerBaseUrl))
            .AddStandardResilienceHandler();

        s.AddSingleton<SyncEngine>();
        s.AddSingleton<SyncSocket>(sp => new SyncSocket(AppConfig.ServerBaseUrl, sp.GetRequiredService<IAuthTokenProvider>()));
        s.AddSingleton<IAlarmScheduler>(sp => new TimerAlarmScheduler(
            sp.GetRequiredService<IAlarmStore>(),
            sp.GetRequiredService<OccurrenceCalculator>(),
            sp.GetRequiredService<IClock>()));
        s.AddSingleton<IAlarmPlayer, AlarmPlayer>();
        s.AddSingleton<GoogleLoopbackAuth>(_ => new GoogleLoopbackAuth(AppConfig.GoogleClientId, new HttpClient()));
        s.AddSingleton<AlarmCoordinator>();
        s.AddSingleton<MainViewModel>();
        s.AddSingleton<MainWindow>();
    }

    protected override async void OnExit(ExitEventArgs e)
    {
        _tray?.Dispose();
        if (_host is not null)
        {
            await _host.StopAsync();
            _host.Dispose();
        }
        _single?.Dispose();
        base.OnExit(e);
    }
}
