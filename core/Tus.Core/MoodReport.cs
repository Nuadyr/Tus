namespace Tus.Core;

/// <summary>One day of the weekly report. <see cref="Emotion"/> is null when there was no check-in that day.</summary>
public sealed record WeekDay
{
    public string Date { get; init; } = "";

    public string? Emotion { get; init; }

    public int Level { get; init; }
}

/// <summary>The last seven days up to and including today, oldest first, with a short summary.</summary>
public sealed record WeekReport
{
    public List<WeekDay> Days { get; init; } = [];

    /// <summary>How many of the seven days have a check-in.</summary>
    public int CheckedIn { get; init; }

    /// <summary>The emotion chosen on most days; ties go to the one chosen most recently.</summary>
    public string? TopEmotion { get; init; }

    public int TopEmotionDays { get; init; }

    /// <summary>Mean strength (1 to 3) over the checked-in days, to one decimal place; null if there are none.</summary>
    public double? AverageLevel { get; init; }
}

public static class MoodReport
{
    public const int WeekLength = 7;

    public static WeekReport Build(IEnumerable<MoodEntry> moods, DateOnly today)
    {
        var byDate = new Dictionary<string, MoodEntry>(StringComparer.Ordinal);
        foreach (var mood in moods)
        {
            byDate[mood.Date] = mood;
        }

        var days = new List<WeekDay>(WeekLength);
        for (var offset = 1 - WeekLength; offset <= 0; offset++)
        {
            var date = MoodRules.FormatDate(today.AddDays(offset));
            days.Add(byDate.TryGetValue(date, out var mood)
                ? new WeekDay { Date = date, Emotion = mood.Emotion, Level = mood.Level }
                : new WeekDay { Date = date });
        }

        var logged = days.Where(d => d.Emotion is not null).ToList();
        var top = logged
            .GroupBy(d => d.Emotion!)
            .OrderByDescending(g => g.Count())
            .ThenByDescending(g => g.Max(d => d.Date), StringComparer.Ordinal)
            .ThenBy(g => g.Key, StringComparer.Ordinal)
            .FirstOrDefault();

        return new WeekReport
        {
            Days = days,
            CheckedIn = logged.Count,
            TopEmotion = top?.Key,
            TopEmotionDays = top?.Count() ?? 0,
            AverageLevel = logged.Count == 0 ? null : Math.Round(logged.Average(d => d.Level), 1),
        };
    }
}
