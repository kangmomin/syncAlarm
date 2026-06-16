using System.Windows;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Hosting;
using SyncAlarm.ApiClient.Auth;
using SyncAlarm.ApiClient.Rest;
using SyncAlarm.ApiClient.Sync;
using SyncAlarm.ApiClient.Ws;
using SyncAlarm.App.Services;
using SyncAlarm.Core.Audio;
using SyncAlarm.Core.Scheduling;
using SyncAlarm.Core.Storage;
using SyncAlarm.Core.Time;
using SyncAlarm.Infrastructure.Audio;
using SyncAlarm.Infrastructure.Scheduling;
using SyncAlarm.Infrastructure.Storage;

namespace SyncAlarm.App;

public partial class App : Application
{
    private IHost? _host;

    protected override async void OnStartup(StartupEventArgs e)
    {
        base.OnStartup(e);
        var builder = Host.CreateApplicationBuilder();
        ConfigureServices(builder.Services);
        _host = builder.Build();
        await _host.StartAsync();

        _host.Services.GetRequiredService<AlarmCoordinator>().Start();
        _host.Services.GetRequiredService<MainWindow>().Show();
    }

    private static void ConfigureServices(IServiceCollection s)
    {
        s.AddSingleton<IClock, SystemClock>();
        s.AddSingleton<OccurrenceCalculator>();
        s.AddSingleton<IAlarmStore>(_ => new SqliteAlarmStore());
        s.AddSingleton<ITokenStore>(_ => new DpapiTokenStore());
        s.AddSingleton<SessionProvider>();
        s.AddSingleton<IAuthTokenProvider>(sp => sp.GetRequiredService<SessionProvider>());

        s.AddHttpClient<ISyncApi, SyncApiClient>(c => c.BaseAddress = new Uri(AppConfig.ServerBaseUrl))
            .AddStandardResilienceHandler();

        s.AddSingleton<SyncEngine>();
        s.AddSingleton<SyncSocket>(sp => new SyncSocket(AppConfig.ServerBaseUrl, sp.GetRequiredService<IAuthTokenProvider>()));
        s.AddSingleton<IAlarmScheduler>(sp => new TimerAlarmScheduler(
            sp.GetRequiredService<IAlarmStore>(),
            sp.GetRequiredService<OccurrenceCalculator>(),
            sp.GetRequiredService<IClock>()));
        s.AddSingleton<IAlarmPlayer, AlarmPlayer>();
        s.AddSingleton<AlarmCoordinator>();
        s.AddSingleton<MainWindow>();
    }

    protected override async void OnExit(ExitEventArgs e)
    {
        if (_host is not null)
        {
            await _host.StopAsync();
            _host.Dispose();
        }
        base.OnExit(e);
    }
}
