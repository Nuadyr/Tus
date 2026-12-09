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
        return entry is not null && Service().Upsert(entry);
    }

    public bool Delete(long id) => Service().Delete(id);

    public string ExportCsv(int fallbackOffsetMinutes) =>
        DiaryExporter.ToCsv(Service().Snapshot(), fallbackOffsetMinutes);

    public string ExportText(int fallbackOffsetMinutes) =>
        DiaryExporter.ToPlainText(Service().Snapshot(), fallbackOffsetMinutes);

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

    private DiaryService Service() =>
        service ?? throw new InvalidOperationException("Diary not opened.");

    private MoodService Moods() =>
        moods ?? throw new InvalidOperationException("Diary not opened.");
}
