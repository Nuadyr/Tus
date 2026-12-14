using System.Text.Json;

namespace Tus.Core;

/// <summary>String-in/string-out facade over the diary; this is the whole surface the Kotlin UI sees.</summary>
public sealed class DiaryApi
{
    private DiaryService? service;
    private MoodService? moods;

    public bool Open(string directory)
    {
        service = new DiaryService(new DiaryStore(directory));
        moods = new MoodService(new MoodStore(directory));
        return true;
    }

    public string ListJson() =>
        JsonSerializer.Serialize(Service().Snapshot(), DiaryJson.Default.ListDiaryEntry);

    public bool UpsertJson(string entryJson)
    {
        var entry = JsonSerializer.Deserialize(entryJson, DiaryJson.Default.DiaryEntry);
        return entry is not null && Service().Upsert(EntryRules.CleanExtras(entry));
    }

    public bool Delete(long id) => Service().Delete(id);

    public string ExportCsv(int fallbackOffsetMinutes) =>
        DiaryExporter.ToCsv(Service().Snapshot(), fallbackOffsetMinutes);

    public string ExportText(int fallbackOffsetMinutes) =>
        DiaryExporter.ToPlainText(Service().Snapshot(), fallbackOffsetMinutes);

    /// <summary>Entries and check-ins as one JSON backup that <see cref="ImportText"/> can read back.</summary>
    public string ExportBackupJson() =>
        JsonSerializer.Serialize(
            new DiaryBackup
            {
                Format = DiaryBackup.FormatName,
                Version = DiaryBackup.CurrentVersion,
                ExportedAt = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds(),
                Entries = Service().Snapshot(),
                CheckIns = Moods().Snapshot(),
            },
            DiaryJson.Default.DiaryBackup);

    /// <summary>The Word file as base64, because the bridge to Kotlin carries strings.</summary>
    public string ExportDocxBase64(int fallbackOffsetMinutes) =>
        Convert.ToBase64String(
            DiaryDocx.Build(Service().Snapshot(), fallbackOffsetMinutes, DateTimeOffset.UtcNow));

    /// <summary>
    /// Merges a JSON backup or CSV into the diary without overwriting anything already there. Returns an
    /// <see cref="ImportSummary"/> as JSON; its Result says whether the text was recognised and saved.
    /// </summary>
    public string ImportText(string text, int fallbackOffsetMinutes)
    {
        var batch = DiaryImporter.Parse(text, fallbackOffsetMinutes);
        if (batch is null)
        {
            return Summary(new ImportSummary { Result = ImportSummary.Unrecognised });
        }

        var entries = Service().Merge(batch.Entries);
        var checkIns = Moods().Merge(batch.CheckIns);
        if (entries is null || checkIns is null)
        {
            return Summary(new ImportSummary { Result = ImportSummary.WriteFailed });
        }

        return Summary(
            new ImportSummary
            {
                EntriesAdded = entries.Value.Added,
                EntriesSkipped = entries.Value.Skipped,
                CheckInsAdded = checkIns.Value.Added,
                CheckInsSkipped = checkIns.Value.Skipped,
                Unreadable = batch.Unreadable,
            });
    }

    public bool SaveMoodJson(string moodJson)
    {
        var mood = JsonSerializer.Deserialize(moodJson, DiaryJson.Default.MoodEntry);
        return mood is not null && Moods().Save(mood);
    }

    /// <summary>The seven days ending on <paramref name="today"/> (yyyy-MM-dd, the device's local date).</summary>
    public string WeekReportJson(string today) =>
        JsonSerializer.Serialize(
            MoodReport.Build(Moods().Snapshot(), MoodRules.ParseDate(today)),
            DiaryJson.Default.WeekReport);

    private static string Summary(ImportSummary summary) =>
        JsonSerializer.Serialize(summary, DiaryJson.Default.ImportSummary);

    private DiaryService Service() =>
        service ?? throw new InvalidOperationException("Diary not opened.");

    private MoodService Moods() =>
        moods ?? throw new InvalidOperationException("Diary not opened.");
}
