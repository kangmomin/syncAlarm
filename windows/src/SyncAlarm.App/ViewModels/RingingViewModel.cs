using CommunityToolkit.Mvvm.ComponentModel;
using CommunityToolkit.Mvvm.Input;
using SyncAlarm.Core.Missions;
using SyncAlarm.Core.Models;

namespace SyncAlarm.App.ViewModels;

/// <summary>발령 화면 VM. 수학 미션을 순차 채점하고, 모두 통과하면 Completed를 발생시킨다.</summary>
public partial class RingingViewModel : ObservableObject
{
    private readonly MissionSession _session;
    private readonly MathMissionGenerator _gen = new(Environment.TickCount);
    private IReadOnlyList<MathProblem> _problems = Array.Empty<MathProblem>();
    private int _problemIndex;

    [ObservableProperty] private string _clockText;
    [ObservableProperty] private string _label;
    [ObservableProperty] private string _question = "";
    [ObservableProperty] private string _answer = "";
    [ObservableProperty] private string _progressText = "";
    [ObservableProperty] private bool _hasMission;

    public bool HasNoMission => _session.Total == 0;
    public event EventHandler? Completed;

    public RingingViewModel(Alarm alarm)
    {
        _clockText = alarm.TimeOfDay;
        _label = string.IsNullOrWhiteSpace(alarm.Label) ? "알람" : alarm.Label;
        var resolved = MissionResolver.ResolveForWindows(alarm.Missions);
        _session = new MissionSession(resolved);
        if (!_session.IsComplete)
            LoadCurrent();
    }

    private void LoadCurrent()
    {
        if (_session.IsComplete)
        {
            HasMission = false;
            Completed?.Invoke(this, EventArgs.Empty);
            return;
        }

        var m = _session.Current!;
        if (m.Type == MissionType.Math)
        {
            HasMission = true;
            var cfg = m.Math ?? new MathConfig();
            _problems = _gen.Generate(cfg.Count, cfg.Difficulty);
            _problemIndex = 0;
            ShowProblem();
        }
        else
        {
            // ResolveForWindows로 photo는 제거되지만, 방어적으로 스킵.
            _session.CompleteCurrent();
            LoadCurrent();
        }
    }

    private void ShowProblem()
    {
        Question = $"{_problems[_problemIndex].Question} = ?";
        Answer = "";
        ProgressText = $"미션 {_session.CurrentIndex + 1}/{_session.Total} · 문제 {_problemIndex + 1}/{_problems.Count}";
    }

    [RelayCommand]
    private void Submit()
    {
        if (!long.TryParse(Answer?.Trim(), out var value) || value != _problems[_problemIndex].Answer)
        {
            Answer = ""; // 오답/형식 오류 → 재입력
            return;
        }
        _problemIndex++;
        if (_problemIndex >= _problems.Count)
        {
            _session.CompleteCurrent();
            LoadCurrent();
        }
        else
        {
            ShowProblem();
        }
    }

    /// <summary>미션이 없는 알람의 수동 해제.</summary>
    [RelayCommand]
    private void Stop() => Completed?.Invoke(this, EventArgs.Empty);
}
