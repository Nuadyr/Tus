namespace Tus.Core;

/// <summary>In-memory check-in list kept in step with the store. One check-in per day. Thread-safe.</summary>
public sealed class MoodService
{
    private readonly Lock gate = new();
    private readonly MoodStore store;
    private List<MoodEntry> moods;

    public MoodService(MoodStore store)
    {
        this.store = store;
        moods = store.Load();
    }

    public List<MoodEntry> Snapshot()
    {
        lock (gate)
        {
            return [.. moods];
        }
    }

    /// <summary>
    /// Saves the check-in for its day, replacing any earlier one for that day.
    /// Returns false if the mood is not valid or could not be written to disk.
    /// </summary>
    public bool Save(MoodEntry mood)
    {
        var clean = MoodRules.Normalise(mood);
        if (clean is null)
        {
            return false;
        }

        lock (gate)
        {
            var next = moods.Where(m => m.Date != clean.Date).Append(clean);
            return Persist([.. next.OrderBy(m => m.Date, StringComparer.Ordinal)]);
        }
    }

    private bool Persist(List<MoodEntry> next)
    {
        try
        {
            store.Save(next);
            moods = next;
            return true;
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException)
        {
            return false;
        }
    }
}
