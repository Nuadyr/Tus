namespace Tus.Core;

/// <summary>Percentage scale shared by the belief and intensity ratings.</summary>
public static class DiaryScale
{
    public const int Default = 50;
    public const int Max = 100;
}

/// <summary>One row of the thought diary: the four worksheet columns plus a timestamp.</summary>
public sealed record DiaryEntry
{
    public long Id { get; init; }

    /// <summary>Creation time, milliseconds since the Unix epoch (UTC).</summary>
    public long CreatedAt { get; init; }

    public string Situation { get; init; } = "";

    public string Thoughts { get; init; } = "";

    public int BeliefPct { get; init; } = DiaryScale.Default;

    public string Feelings { get; init; } = "";

    public int IntensityPct { get; init; } = DiaryScale.Default;

    public string Response { get; init; } = "";

    /// <summary>Device UTC offset when the entry was written; null for entries saved before this field existed.</summary>
    public int? UtcOffsetMinutes { get; init; }
}
