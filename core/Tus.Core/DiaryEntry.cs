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

    /// <summary>Where in the head the writer felt the most physical activity: ids from <see cref="BrainAreaCatalogue"/>.</summary>
    public List<string> BrainAreas { get; init; } = [];

    /// <summary>Bodily reactions at the time: ids from <see cref="PhysicalReactionCatalogue"/>.</summary>
    public List<string> PhysicalReactions { get; init; } = [];

    /// <summary>Any other physical reaction, in the writer's own words.</summary>
    public string PhysicalOther { get; init; } = "";

    /// <summary>The half hour before the trigger: feelings, actions and events, in the writer's own words.</summary>
    public string BeforeTrigger { get; init; } = "";

    // A record compares lists by reference, so two entries read from the same file would never be equal.
    // Compare the lists by their contents instead.
    public bool Equals(DiaryEntry? other) =>
        other is not null
        && Id == other.Id
        && CreatedAt == other.CreatedAt
        && Situation == other.Situation
        && Thoughts == other.Thoughts
        && BeliefPct == other.BeliefPct
        && Feelings == other.Feelings
        && IntensityPct == other.IntensityPct
        && Response == other.Response
        && UtcOffsetMinutes == other.UtcOffsetMinutes
        && PhysicalOther == other.PhysicalOther
        && BeforeTrigger == other.BeforeTrigger
        && SameItems(BrainAreas, other.BrainAreas)
        && SameItems(PhysicalReactions, other.PhysicalReactions);

    public override int GetHashCode()
    {
        var hash = new HashCode();
        hash.Add(Id);
        hash.Add(CreatedAt);
        hash.Add(Situation);
        hash.Add(Thoughts);
        hash.Add(BeliefPct);
        hash.Add(Feelings);
        hash.Add(IntensityPct);
        hash.Add(Response);
        hash.Add(UtcOffsetMinutes);
        hash.Add(PhysicalOther);
        hash.Add(BeforeTrigger);
        foreach (var id in BrainAreas ?? [])
        {
            hash.Add(id);
        }

        foreach (var id in PhysicalReactions ?? [])
        {
            hash.Add(id);
        }

        return hash.ToHashCode();
    }

    private static bool SameItems(List<string>? a, List<string>? b) =>
        (a ?? []).SequenceEqual(b ?? []);
}
