namespace Tus.Core;

/// <summary>One tickable option: the stable <see cref="Id"/> that is stored, and the <see cref="Label"/> that exports show.</summary>
public readonly record struct Choice(string Id, string Label);

/// <summary>
/// Where in the head the writer felt the most physical activity: the lobes of each half of the brain, the cerebellum
/// of each half, the brainstem and the deep centre, as picked on the 3D brain in the app. The Kotlin UI has the same
/// list with the same ids in the same order (BrainArea in Sensations.kt); keep the two in step. Left and right are
/// the writer's own left and right. The broad head areas that earlier versions offered (front, top, back, left,
/// right, base) stay at the end: they are no longer offered, but entries, backups and CSV files that use them are
/// still read, shown and exported unchanged.
/// </summary>
public static class BrainAreaCatalogue
{
    public static readonly Choice[] All =
    [
        new("frontal-left", "Left frontal lobe"),
        new("frontal-right", "Right frontal lobe"),
        new("parietal-left", "Left parietal lobe"),
        new("parietal-right", "Right parietal lobe"),
        new("temporal-left", "Left temporal lobe"),
        new("temporal-right", "Right temporal lobe"),
        new("occipital-left", "Left occipital lobe"),
        new("occipital-right", "Right occipital lobe"),
        new("cerebellum-left", "Left cerebellum"),
        new("cerebellum-right", "Right cerebellum"),
        new("brainstem", "Brainstem"),
        new("deep", "Deep inside (centre)"),
        new("front", "Front (forehead)"),
        new("top", "Top (crown)"),
        new("back", "Back of head"),
        new("left", "Left side"),
        new("right", "Right side"),
        new("base", "Base (where head meets neck)"),
        new("superior-frontal-left", "Left superior frontal gyrus"),
        new("superior-frontal-right", "Right superior frontal gyrus"),
        new("middle-frontal-left", "Left middle frontal gyrus"),
        new("middle-frontal-right", "Right middle frontal gyrus"),
        new("inferior-frontal-left", "Left inferior frontal gyrus"),
        new("inferior-frontal-right", "Right inferior frontal gyrus"),
        new("precentral-frontal-left", "Left precentral gyrus"),
        new("precentral-frontal-right", "Right precentral gyrus"),
        new("orbitofrontal-frontal-left", "Left orbitofrontal cortex"),
        new("orbitofrontal-frontal-right", "Right orbitofrontal cortex"),
        new("postcentral-parietal-left", "Left postcentral gyrus"),
        new("postcentral-parietal-right", "Right postcentral gyrus"),
        new("superior-parietal-left", "Left superior parietal lobule"),
        new("superior-parietal-right", "Right superior parietal lobule"),
        new("supramarginal-parietal-left", "Left supramarginal gyrus"),
        new("supramarginal-parietal-right", "Right supramarginal gyrus"),
        new("angular-parietal-left", "Left angular gyrus"),
        new("angular-parietal-right", "Right angular gyrus"),
        new("superior-temporal-left", "Left superior temporal gyrus"),
        new("superior-temporal-right", "Right superior temporal gyrus"),
        new("middle-temporal-left", "Left middle temporal gyrus"),
        new("middle-temporal-right", "Right middle temporal gyrus"),
        new("inferior-temporal-left", "Left inferior temporal gyrus"),
        new("inferior-temporal-right", "Right inferior temporal gyrus"),
        new("upper-occipital-left", "Left upper occipital lobe"),
        new("upper-occipital-right", "Right upper occipital lobe"),
        new("lower-occipital-left", "Left lower occipital lobe"),
        new("lower-occipital-right", "Right lower occipital lobe"),
    ];
}

/// <summary>Common bodily reactions. The Kotlin UI has the same list with the same ids (PhysicalReaction); keep them in step.</summary>
public static class PhysicalReactionCatalogue
{
    public static readonly Choice[] All =
    [
        new("racing-heart", "Racing or pounding heart"),
        new("tight-chest", "Tight chest"),
        new("short-breath", "Short of breath"),
        new("sweating", "Sweating"),
        new("trembling", "Trembling or shaking"),
        new("nausea", "Nausea or churning stomach"),
        new("dizzy", "Dizzy or light-headed"),
        new("tense-muscles", "Tense muscles"),
        new("headache", "Headache"),
        new("hot-flushed", "Hot or flushed"),
        new("cold-numb", "Cold or numb"),
        new("tingling", "Tingling or pins and needles"),
        new("dry-mouth", "Dry mouth"),
        new("tired-heavy", "Tired or heavy body"),
    ];
}

/// <summary>Cleaning, naming and parsing of the id lists stored on an entry.</summary>
public static class ChoiceList
{
    /// <summary>Separator between labels in one CSV cell. No label contains it.</summary>
    public const string CsvSeparator = "; ";

    /// <summary>Known ids only, each once, in catalogue order. Null, blank and unknown ids are dropped.</summary>
    public static List<string> Clean(IEnumerable<string?>? ids, Choice[] catalogue)
    {
        if (ids is null)
        {
            return [];
        }

        var wanted = ids
            .Where(id => id is not null)
            .Select(id => id!.Trim().ToLowerInvariant())
            .ToHashSet(StringComparer.Ordinal);
        return [.. catalogue.Where(c => wanted.Contains(c.Id)).Select(c => c.Id)];
    }

    /// <summary>The labels for the ids, in catalogue order, joined with <paramref name="separator"/>.</summary>
    public static string Labels(IEnumerable<string>? ids, Choice[] catalogue, string separator) =>
        string.Join(separator, Clean(ids, catalogue).Select(id => catalogue.First(c => c.Id == id).Label));

    /// <summary>
    /// Reads a cell of labels (as written by <see cref="Labels"/>; ids work too) back into ids. Pieces that match
    /// nothing in the catalogue are returned in <paramref name="unknown"/> so the caller can keep them.
    /// </summary>
    public static List<string> FromLabels(string? cell, Choice[] catalogue, out List<string> unknown)
    {
        var found = new List<string>();
        unknown = [];
        foreach (var raw in (cell ?? "").Split(';'))
        {
            var piece = raw.Trim();
            if (piece.Length == 0)
            {
                continue;
            }

            var match = catalogue.FirstOrDefault(c =>
                string.Equals(c.Label, piece, StringComparison.OrdinalIgnoreCase)
                || string.Equals(c.Id, piece, StringComparison.OrdinalIgnoreCase));
            if (match.Id is null)
            {
                unknown.Add(piece);
            }
            else
            {
                found.Add(match.Id);
            }
        }

        return Clean(found, catalogue);
    }
}

/// <summary>Rules for the optional "more about this moment" fields of an entry.</summary>
public static class EntryRules
{
    /// <summary>
    /// The entry with its sensation fields made safe: no nulls (an older file simply lacks them, and some
    /// System.Text.Json versions then leave null), only known ids, each once.
    /// </summary>
    public static DiaryEntry CleanExtras(DiaryEntry entry) =>
        entry with
        {
            BrainAreas = ChoiceList.Clean(entry.BrainAreas, BrainAreaCatalogue.All),
            PhysicalReactions = ChoiceList.Clean(entry.PhysicalReactions, PhysicalReactionCatalogue.All),
            PhysicalOther = entry.PhysicalOther ?? "",
            BeforeTrigger = entry.BeforeTrigger ?? "",
        };

    /// <summary>The ticked reactions and the free-text one as a single line or block of text for people to read.</summary>
    public static string PhysicalSummary(DiaryEntry e, string labelSeparator, string otherJoiner, string otherPrefix)
    {
        var labels = ChoiceList.Labels(e.PhysicalReactions, PhysicalReactionCatalogue.All, labelSeparator);
        var other = (e.PhysicalOther ?? "").Trim();
        if (other.Length == 0)
        {
            return labels;
        }

        return labels.Length == 0 ? otherPrefix + other : labels + otherJoiner + otherPrefix + other;
    }
}
