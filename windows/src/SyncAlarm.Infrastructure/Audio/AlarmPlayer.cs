using NAudio.Wave;
using NAudio.Wave.SampleProviders;
using SyncAlarm.Core.Audio;

namespace SyncAlarm.Infrastructure.Audio;

/// <summary>NAudio(WASAPI)로 알람음을 재생한다. MVP는 연속 톤이며, 추후 음원 파일·fade·패턴으로 확장.</summary>
public sealed class AlarmPlayer : IAlarmPlayer, IDisposable
{
    private readonly object _lock = new();
    private WaveOutEvent? _output;

    public void Play()
    {
        lock (_lock)
        {
            StopInternal();
            var tone = new SignalGenerator(44100, 1)
            {
                Gain = 0.3,
                Frequency = 880,
                Type = SignalGeneratorType.Sin,
            };
            _output = new WaveOutEvent();
            _output.Init(tone);
            _output.Play();
        }
    }

    public void Stop()
    {
        lock (_lock)
        {
            StopInternal();
        }
    }

    private void StopInternal()
    {
        _output?.Stop();
        _output?.Dispose();
        _output = null;
    }

    public void Dispose() => Stop();
}
