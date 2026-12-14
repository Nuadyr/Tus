using System.Globalization;
using System.Text.Json;

namespace Tus.Core;

/// <summary>What was read from an import file, before it is merged into the diary.</summary>
public sealed record ImportBatch
{
    public List<DiaryEntry> Entries { get; init; } = [];

    public List<MoodEntry> CheckIns { get; init; } = [];

    public int Unreadable { get; init; }
}

/// <summary>How many records a merge added and how many it left alone because they were already there.</summary>
public readonly record struct MergeCount(int Added, int Skipped);

/// <summary>
/// Reads the three things the app can import: a Tus JSON backup, a bare JSON list of entries (the original app's
/// file), and a CSV from the export menu (or from the original app). Never throws for bad content: it returns null
/// when the text is not a recognised format and counts rows it cannot read.
/// </summary>
public static class DiaryImporter
{
    private const int MaxOffsetMinutes = 14 * 60;
    private const int MillisPerMinute = 60_000;

    private static readonly string[] LocalFormats =
    [
        "yyyy-MM-dd HH:mm",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd'T'HH:mm",
        "yyyy-MM-dd'T'HH:mm:ss",
    ];

    private static readonly string[] CreatedFormats =
    [
        CsvColumns.CreatedFormat,
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
    ];

    public static ImportBatch? Parse(string text, int fallbackOffsetMinutes)
    {
        var body = text.TrimStart('﻿').TrimStart();
        if (body.Length == 0)
        {
            return null;
        }

        try
        {
            return body[0] switch
            {
                '{' => FromBackup(body),
                '[' => FromEntryList(body),
                _ => FromCsv(body, Math.Clamp(fallbackOffsetMinutes, -MaxOffsetMinutes, MaxOffsetMinutes)),
            };
        }
        catch (JsonException)
        {
            return null;
        }
    }

    private static ImportBatch? FromBackup(string json)
    {
        var backup = JsonSerializer.Deserialize(json, DiaryJson.Default.DiaryBackup);
        if (backup is null
            || backup.Format != DiaryBackup.FormatName
            || backup.Version < 1
            || backup.Version > DiaryBackup.CurrentVersion)
        {
            return null;
        }

        var entries = (backup.Entries ?? []).Select(CleanEntry).ToList();
        var checkIns = (backup.CheckIns ?? []).Select(CleanCheckIn).ToList();
        return new ImportBatch
        {
            Entries = [.. entries.OfType<DiaryEntry>()],
            CheckIns = [.. checkIns.OfType<MoodEntry>()],
            Unreadable = entries.Count(e => e is null) + checkIns.Count(m => m is null),
        };
    }

    private static ImportBatch? FromEntryList(string json)
    {
        var list = JsonSerializer.Deserialize(json, DiaryJson.Default.ListDiaryEntry);
        if (list is null)
        {
            return null;
        }

        var entries = list.Select(CleanEntry).ToList();
        return new ImportBatch { Entries = [.. entries.OfType<DiaryEntry>()], Unreadable = entries.Count(e => e is null) };
    }

    /// <summary>Fixes what a hand-edited or older file can get wrong (nulls, ratings out of range); null if unusable.</summary>
    private static DiaryEntry? CleanEntry(DiaryEntry? entry) =>
        entry is null || entry.CreatedAt <= 0
            ? null
            : EntryRules.CleanExtras(entry) with
            {
                Situation = entry.Situation ?? "",
                Thoughts = entry.Thoughts ?? "",
                Feelings = entry.Feelings ?? "",
                Response = entry.Response ?? "",
                BeliefPct = Math.Clamp(entry.BeliefPct, 0, DiaryScale.Max),
                IntensityPct = Math.Clamp(entry.IntensityPct, 0, DiaryScale.Max),
            };

    private static MoodEntry? CleanCheckIn(MoodEntry? mood) =>
        mood?.Date is null || mood.Emotion is null ? null : MoodRules.Normalise(mood);

    private static ImportBatch? FromCsv(string text, int fallbackOffsetMinutes)
    {
        var rows = CsvReader.Parse(text, CsvReader.DetectDelimiter(text));
        if (rows.Count == 0)
        {
            return null;
        }

        var header = rows[0].Select(h => h.Trim()).ToList();
        var columns = new CsvLayout(
            Find(header, CsvColumns.Date),
            Find(header, CsvColumns.Situation),
            Find(header, CsvColumns.Thoughts),
            Find(header, CsvColumns.Belief),
            Find(header, CsvColumns.Feelings),
            Find(header, CsvColumns.Intensity),
            Find(header, CsvColumns.Response),
            Find(header, CsvColumns.Created),
            Find(header, CsvColumns.BrainActivity),
            Find(header, CsvColumns.PhysicalReactions),
            Find(header, CsvColumns.PhysicalOther),
            Find(header, CsvColumns.BeforeTrigger));
        if (columns.Date < 0 && columns.Created < 0)
        {
            return null;
        }

        if (columns.Situation < 0 && columns.Thoughts < 0 && columns.Feelings < 0 && columns.Response < 0)
        {
            return null;
        }

        var entries = new List<DiaryEntry>();
        var unreadable = 0;
        foreach (var row in rows.Skip(1))
        {
            var entry = ReadRow(row, columns, fallbackOffsetMinutes);
            if (entry is null)
            {
                unreadable++;
            }
            else
            {
                entries.Add(entry);
            }
        }

        return new ImportBatch { Entries = entries, Unreadable = unreadable };
    }

    private static DiaryEntry? ReadRow(List<string> row, CsvLayout c, int fallbackOffsetMinutes)
    {
        var haveLocal = DateTime.TryParseExact(
            Cell(row, c.Date).Trim(),
            LocalFormats,
            CultureInfo.InvariantCulture,
            DateTimeStyles.None,
            out var local);
        var haveCreated = DateTimeOffset.TryParseExact(
            Cell(row, c.Created).Trim(),
            CreatedFormats,
            CultureInfo.InvariantCulture,
            DateTimeStyles.AssumeUniversal | DateTimeStyles.AdjustToUniversal,
            out var created);

        long createdAt;
        int offset;
        if (haveCreated)
        {
            createdAt = created.ToUnixTimeMilliseconds();
            offset = haveLocal ? OffsetBetween(local, createdAt) ?? fallbackOffsetMinutes : fallbackOffsetMinutes;
        }
        else if (haveLocal)
        {
            offset = fallbackOffsetMinutes;
            createdAt = new DateTimeOffset(local, TimeSpan.FromMinutes(offset)).ToUnixTimeMilliseconds();
        }
        else
        {
            return null;
        }

        if (createdAt <= 0)
        {
            return null;
        }

        var brain = ChoiceList.FromLabels(Cell(row, c.BrainActivity), BrainAreaCatalogue.All, out _);
        var reactions = ChoiceList.FromLabels(Cell(row, c.PhysicalReactions), PhysicalReactionCatalogue.All, out var unknown);

        // Reactions in the file that are not on the list are kept as text rather than lost.
        var other = string.Join("; ", unknown.Append(Cell(row, c.PhysicalOther).Trim()).Where(t => t.Length > 0));

        return new DiaryEntry
        {
            CreatedAt = createdAt,
            Situation = Cell(row, c.Situation),
            Thoughts = Cell(row, c.Thoughts),
            BeliefPct = Pct(Cell(row, c.Belief)),
            Feelings = Cell(row, c.Feelings),
            IntensityPct = Pct(Cell(row, c.Intensity)),
            Response = Cell(row, c.Response),
            UtcOffsetMinutes = offset,
            BrainAreas = brain,
            PhysicalReactions = reactions,
            PhysicalOther = other,
            BeforeTrigger = Cell(row, c.BeforeTrigger),
        };
    }

    /// <summary>The whole-minute offset that turns the instant into the written local time, if it is a real one.</summary>
    private static int? OffsetBetween(DateTime local, long createdAtMs)
    {
        var localMinutes = (local.Ticks - DateTime.UnixEpoch.Ticks) / TimeSpan.TicksPerMinute;
        var offset = localMinutes - (createdAtMs / MillisPerMinute);
        return Math.Abs(offset) <= MaxOffsetMinutes ? (int)offset : null;
    }

    private static int Pct(string cell) =>
        int.TryParse(cell.Trim().TrimEnd('%'), NumberStyles.Integer, CultureInfo.InvariantCulture, out var value)
            ? Math.Clamp(value, 0, DiaryScale.Max)
            : DiaryScale.Default;

    private static string Cell(List<string> row, int index) =>
        index >= 0 && index < row.Count ? row[index] : "";

    private static int Find(List<string> header, string name) =>
        header.FindIndex(h => string.Equals(h, name, StringComparison.OrdinalIgnoreCase));

    private readonly record struct CsvLayout(
        int Date,
        int Situation,
        int Thoughts,
        int Belief,
        int Feelings,
        int Intensity,
        int Response,
        int Created,
        int BrainActivity,
        int PhysicalReactions,
        int PhysicalOther,
        int BeforeTrigger);
}
