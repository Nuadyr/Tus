using System.Text;
using System.Text.Json;

namespace Tus.Core;

/// <summary>Stores all daily check-ins as one JSON file, written atomically via a temp file.</summary>
public sealed class MoodStore
{
    private const string FileName = "tus_moods.json";
    private const string TempSuffix = ".tmp";
    private const string CorruptPrefix = "tus_moods.corrupt-";
    private const string CorruptSuffix = ".json";

    private static readonly UTF8Encoding Utf8NoBom = new(encoderShouldEmitUTF8Identifier: false);

    private readonly string directory;
    private readonly string path;
    private readonly string tempPath;

    public MoodStore(string directory)
    {
        this.directory = directory;
        path = Path.Combine(directory, FileName);
        tempPath = path + TempSuffix;
    }

    public List<MoodEntry> Load()
    {
        if (!File.Exists(path))
        {
            return [];
        }

        try
        {
            var json = File.ReadAllText(path, Utf8NoBom);
            var moods = JsonSerializer.Deserialize(json, DiaryJson.Default.ListMoodEntry)
                ?? throw new JsonException("Mood file held a null document.");
            return [.. moods.Select(MoodRules.Normalise).OfType<MoodEntry>()];
        }
        catch (Exception ex) when (ex is JsonException or IOException or UnauthorizedAccessException)
        {
            Quarantine();
            return [];
        }
    }

    public void Save(List<MoodEntry> moods)
    {
        var json = JsonSerializer.Serialize(moods, DiaryJson.Default.ListMoodEntry);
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
