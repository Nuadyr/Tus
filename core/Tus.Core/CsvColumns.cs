namespace Tus.Core;

/// <summary>Column names and formats shared by the CSV export and the CSV import.</summary>
internal static class CsvColumns
{
    public const string Date = "Date";
    public const string Situation = "Situation / Trigger";
    public const string Thoughts = "Automatic thought(s)";
    public const string Belief = "Belief in thoughts (%)";
    public const string Feelings = "Feelings";
    public const string Intensity = "Feeling intensity (%)";
    public const string Response = "Response";
    public const string BrainActivity = "Brain activity";
    public const string PhysicalReactions = "Physical reactions";
    public const string PhysicalOther = "Other physical reactions";
    public const string BeforeTrigger = "Before the trigger (previous 30 minutes)";

    /// <summary>Exact creation time, so an export can be imported again without losing seconds or the time zone.</summary>
    public const string Created = "Created (UTC)";

    public const string LocalFormat = "yyyy-MM-dd HH:mm";
    public const string CreatedFormat = "yyyy-MM-dd'T'HH:mm:ss.fff'Z'";

    public static readonly string[] All =
    [
        Date, Situation, Thoughts, Belief, Feelings, Intensity, Response,
        BrainActivity, PhysicalReactions, PhysicalOther, BeforeTrigger, Created,
    ];
}
