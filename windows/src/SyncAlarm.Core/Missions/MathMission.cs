using SyncAlarm.Core.Models;

namespace SyncAlarm.Core.Missions;

public sealed record MathProblem(string Question, long Answer);

/// <summary>난이도별 사칙연산 문제를 생성한다. Random을 주입받아 테스트에서 결정적이게 한다.</summary>
public sealed class MathMissionGenerator
{
    private readonly Random _rng;

    public MathMissionGenerator(Random rng) => _rng = rng;
    public MathMissionGenerator(int seed) : this(new Random(seed)) { }

    public IReadOnlyList<MathProblem> Generate(int count, Difficulty difficulty)
    {
        int n = Math.Max(1, count);
        var list = new List<MathProblem>(n);
        for (int i = 0; i < n; i++)
            list.Add(Next(difficulty));
        return list;
    }

    private MathProblem Next(Difficulty d)
    {
        var (min, max, ops) = d switch
        {
            Difficulty.Easy => (1, 9, new[] { '+', '-' }),
            Difficulty.Hard => (10, 99, new[] { '+', '-', '*' }),
            _ => (1, 20, new[] { '+', '-', '*' }),
        };
        char op = ops[_rng.Next(ops.Length)];
        long a = _rng.Next(min, max + 1);
        long b = _rng.Next(min, max + 1);
        if (op == '-' && b > a)
            (a, b) = (b, a); // 음수 답 회피
        long ans = op switch
        {
            '+' => a + b,
            '-' => a - b,
            '*' => a * b,
            _ => a + b,
        };
        return new MathProblem($"{a} {op} {b}", ans);
    }
}
