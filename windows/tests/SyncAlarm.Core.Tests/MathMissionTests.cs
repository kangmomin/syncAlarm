using System.Linq;
using SyncAlarm.Core.Missions;
using SyncAlarm.Core.Models;
using Xunit;

namespace SyncAlarm.Core.Tests;

public class MathMissionTests
{
    [Theory]
    [InlineData(Difficulty.Easy)]
    [InlineData(Difficulty.Normal)]
    [InlineData(Difficulty.Hard)]
    public void Generate_AnswersAreCorrect(Difficulty d)
    {
        var problems = new MathMissionGenerator(seed: 42).Generate(20, d);
        Assert.Equal(20, problems.Count);
        foreach (var p in problems)
            Assert.Equal(Evaluate(p.Question), p.Answer);
    }

    [Fact]
    public void Generate_IsDeterministicWithSameSeed()
    {
        var a = new MathMissionGenerator(7).Generate(10, Difficulty.Normal);
        var b = new MathMissionGenerator(7).Generate(10, Difficulty.Normal);
        Assert.Equal(a.Select(x => x.Question), b.Select(x => x.Question));
    }

    [Fact]
    public void Generate_CoercesCountToAtLeastOne()
    {
        Assert.Single(new MathMissionGenerator(1).Generate(0, Difficulty.Easy));
    }

    private static long Evaluate(string q)
    {
        var parts = q.Split(' ');
        long a = long.Parse(parts[0]);
        long b = long.Parse(parts[2]);
        return parts[1] switch
        {
            "+" => a + b,
            "-" => a - b,
            "*" => a * b,
            _ => throw new InvalidOperationException($"unexpected op {parts[1]}"),
        };
    }
}
