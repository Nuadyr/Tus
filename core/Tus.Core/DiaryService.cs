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

    /// <summary>
    /// Adds entries that are not already in the diary, leaving every existing entry as it is. Returns null if the
    /// result could not be written to disk. An entry counts as already there when it has the same minute, ratings
    /// and text, which is all a CSV file can carry.
    /// </summary>
    public MergeCount? Merge(IEnumerable<DiaryEntry> incoming)
    {
        lock (gate)
        {
            var seen = entries.Select(Fingerprint).ToHashSet(StringComparer.Ordinal);
            var usedIds = entries.Select(e => e.Id).ToHashSet();
            var next = new List<DiaryEntry>(entries);
            var added = 0;
            var skipped = 0;
            foreach (var entry in incoming)
            {
                if (!seen.Add(Fingerprint(entry)))
                {
                    skipped++;
                    continue;
                }

                var id = entry.Id > 0 ? entry.Id : entry.CreatedAt;
                while (!usedIds.Add(id))
                {
                    id++;
                }

                next.Add(entry with { Id = id });
                added++;
            }

            if (added == 0)
            {
                return new MergeCount(0, skipped);
            }

            return Persist([.. next.OrderByDescending(e => e.CreatedAt)]) ? new MergeCount(added, skipped) : null;
        }
    }

    public bool Delete(long id)
    {
        lock (gate)
        {
            return Persist([.. entries.Where(e => e.Id != id)]);
        }
    }

    private const long MillisPerMinute = 60_000;
    private const char FieldSeparator = '\u001F';

    // The brain areas, physical reactions and before-trigger text are left out on purpose: an older backup of an entry
    // that has since been given those fields must still count as "already here", not be added a second time.
    private static string Fingerprint(DiaryEntry e) =>
        string.Join(
            FieldSeparator,
            e.CreatedAt / MillisPerMinute,
            e.BeliefPct,
            e.IntensityPct,
            Unix(e.Situation),
            Unix(e.Thoughts),
            Unix(e.Feelings),
            Unix(e.Response));

    private static string Unix(string s) => s.Replace("\r\n", "\n", StringComparison.Ordinal);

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
