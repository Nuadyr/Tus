namespace Tus.Core;

/// <summary>A full copy of the diary (entries and daily check-ins) as one JSON document.</summary>
public sealed record DiaryBackup
{
    public const string FormatName = "tus-backup";
    public const int CurrentVersion = 1;

    // No defaults on purpose: a file is only a backup if it says so itself. Some System.Text.Json versions fill
    // a missing field from the default, which would make any JSON document with a "{" at the front look like one.
    public string? Format { get; init; }

    public int Version { get; init; }

    /// <summary>When the backup was made, milliseconds since the Unix epoch (UTC).</summary>
    public long ExportedAt { get; init; }

    public List<DiaryEntry> Entries { get; init; } = [];

    public List<MoodEntry> CheckIns { get; init; } = [];
}

/// <summary>How an import went. <see cref="Result"/> is one of the <c>ImportSummary.*</c> constants.</summary>
public sealed record ImportSummary
{
    public const string Ok = "ok";
    public const string Unrecognised = "unrecognised";
    public const string WriteFailed = "write-failed";

    public string Result { get; init; } = Ok;

    public int EntriesAdded { get; init; }

    /// <summary>Entries already in the diary, so left alone.</summary>
    public int EntriesSkipped { get; init; }

    public int CheckInsAdded { get; init; }

    /// <summary>Days that already had a check-in, so left alone.</summary>
    public int CheckInsSkipped { get; init; }

    /// <summary>Rows or records in the file that could not be read.</summary>
    public int Unreadable { get; init; }
}
