using System.Text.Json;

namespace Tus.Core;

/// <summary>String-in/string-out facade over the diary; this is the whole surface the Kotlin UI sees.</summary>
public sealed class DiaryApi
{
    private DiaryService? service;

    public bool Open(string directory)
    {
        service = new DiaryService(new DiaryStore(directory));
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

    private DiaryService Service() =>
        service ?? throw new InvalidOperationException("Diary not opened.");
}
