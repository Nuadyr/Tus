using System.Text;
using System.Text.Json;

namespace Tus.Core;

/// <summary>Stores all entries as one JSON file, written atomically via a temp file.</summary>
public sealed class DiaryStore
{
    private const string FileName = "cbt_diary.json";
    private const string TempSuffix = ".tmp";
    private const string CorruptPrefix = "cbt_diary.corrupt-";
    private const string CorruptSuffix = ".json";

    private static readonly UTF8Encoding Utf8NoBom = new(encoderShouldEmitUTF8Identifier: false);

    private readonly string directory;
    private readonly string path;
    private readonly string tempPath;

    public DiaryStore(string directory)
    {
        this.directory = directory;
        path = Path.Combine(directory, FileName);
        tempPath = path + TempSuffix;
    }

    public List<DiaryEntry> Load()
    {
        if (!File.Exists(path))
        {
            return [];
        }

        try
        {
            var json = File.ReadAllText(path, Utf8NoBom);
            var entries = JsonSerializer.Deserialize(json, DiaryJson.Default.ListDiaryEntry)
                ?? throw new JsonException("Diary file held a null document.");
            return [.. entries.Select(EntryRules.CleanExtras).OrderByDescending(e => e.CreatedAt)];
        }
        catch (Exception ex) when (ex is JsonException or IOException or UnauthorizedAccessException)
        {
            Quarantine();
            return [];
        }
    }

    public void Save(List<DiaryEntry> entries)
    {
        var json = JsonSerializer.Serialize(entries, DiaryJson.Default.ListDiaryEntry);
        File.WriteAllText(tempPath, json, Utf8NoBom);
        File.Move(tempPath, path, overwrite: true);
    }

    /// <summary>Keeps the unreadable file instead of letting the next save overwrite it.</summary>
    private void Quarantine()
    {
        var stamp = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
        var target = Path.Combine(directory, $"{CorruptPrefix}{stamp}{CorruptSuffix}");
        try
        {
            File.Move(path, target);
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException)
        {
            // Nothing more can be done; the next save will replace the file.
        }
    }
}
