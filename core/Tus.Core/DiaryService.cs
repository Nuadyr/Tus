namespace Tus.Core;

/// <summary>In-memory entry list kept in step with the store. Thread-safe.</summary>
public sealed class DiaryService
{
    private readonly Lock gate = new();
    private readonly DiaryStore store;
    private List<DiaryEntry> entries;

    public DiaryService(DiaryStore store)
    {
        this.store = store;
        entries = store.Load();
    }

    public List<DiaryEntry> Snapshot()
    {
        lock (gate)
        {
            return [.. entries];
        }
    }

    /// <summary>Adds or replaces an entry. Returns false if it could not be written to disk.</summary>
    public bool Upsert(DiaryEntry entry)
    {
        lock (gate)
        {
            var next = entries.Where(e => e.Id != entry.Id).Append(entry);
            return Persist([.. next.OrderByDescending(e => e.CreatedAt)]);
        }
    }

    public bool Delete(long id)
    {
        lock (gate)
        {
            return Persist([.. entries.Where(e => e.Id != id)]);
        }
    }

    private bool Persist(List<DiaryEntry> next)
    {
        try
        {
            store.Save(next);
            entries = next;
            return true;
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException)
        {
            return false;
        }
    }
}
