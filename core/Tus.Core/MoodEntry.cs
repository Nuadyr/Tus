namespace Tus.Core;

/// <summary>The eight emotion families on the check-in wheel, in wheel order (clockwise from the right).</summary>
public static class Emotions
{
    public static readonly string[] Ids =
        ["anger", "anticipation", "joy", "trust", "fear", "surprise", "sadness", "disgust"];

    public static bool IsKnown(string id) => Array.IndexOf(Ids, id) >= 0;
}

/// <summary>How strongly the emotion is felt: 1 = mild (outer ring), 2 = moderate, 3 = intense (centre).</summary>
public static class MoodScale
{
    public const int Min = 1;
    public const int Default = 2;
    public const int Max = 3;
}

/// <summary>One daily check-in: the emotion felt most that day and how strongly. One per calendar day.</summary>
public sealed record MoodEntry
{
    /// <summary>The writer's local calendar day, as yyyy-MM-dd.</summary>
    public string Date { get; init; } = "";

    /// <summary>One of <see cref="Emotions.Ids"/>.</summary>
    public string Emotion { get; init; } = "";

    public int Level { get; init; } = MoodScale.Default;

    /// <summary>When the check-in was saved, milliseconds since the Unix epoch (UTC).</summary>
    public long SavedAt { get; init; }
}
