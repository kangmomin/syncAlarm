using SyncAlarm.Core.Models;

namespace SyncAlarm.Core.Missions;

/// <summary>여러 미션을 순차로 진행한다. 모두 완료해야 알람이 해제된다(PRD F4.1).</summary>
public sealed class MissionSession
{
    private readonly IReadOnlyList<Mission> _missions;
    private int _index;

    public MissionSession(IReadOnlyList<Mission> missions) => _missions = missions;

    public int Total => _missions.Count;
    public int CurrentIndex => _index;
    public bool IsComplete => _index >= _missions.Count;
    public Mission? Current => IsComplete ? null : _missions[_index];

    public void CompleteCurrent()
    {
        if (!IsComplete)
            _index++;
    }
}
