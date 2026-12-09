using System.Globalization;
using System.Text;

namespace Tus.Core;

/// <summary>CSV and plain-text renderings of the diary. Times use each entry's own UTC offset.</summary>
public static class DiaryExporter
{
    private const string Bom = "\uFEFF"; // so Excel reads UTF-8 correctly
    private const string CrLf = "\r\n";
    private const string TimeFormat = "yyyy-MM-dd HH:mm";
    private const string Blank = "-";
    private const string EntrySeparator = "\n----------------------------------------\n\n";
    private const string Quote = "\"";
    private const string EscapedQuote = "\"\"";

    private static readonly string[] CsvHeaders =
    [
        "Date",
        "Situation / Trigger",
        "Automatic thought(s)",
        "Belief in thoughts (%)",
        "Feelings",
        "Feeling intensity (%)",
        "Response",
    ];

    /// <param name="fallbackOffsetMinutes">Offset for entries that predate the stored per-entry offset.</param>
    public static string ToCsv(IEnumerable<DiaryEntry> entries, int fallbackOffsetMinutes)
    {
        var sb = new StringBuilder(Bom);
        AppendCsvRow(sb, CsvHeaders);
        foreach (var e in Oldest(entries))
        {
            AppendCsvRow(
                sb,
                [
                    LocalTime(e, fallbackOffsetMinutes),
                    e.Situation,
                    e.Thoughts,
                    e.BeliefPct.ToString(CultureInfo.InvariantCulture),
                    e.Feelings,
                    e.IntensityPct.ToString(CultureInfo.InvariantCulture),
                    e.Response,
                ]);
        }

        return sb.ToString();
    }

    public static string ToPlainText(IEnumerable<DiaryEntry> entries, int fallbackOffsetMinutes)
    {
        var sb = new StringBuilder();
        var first = true;
        foreach (var e in Oldest(entries))
        {
            if (!first)
            {
                sb.Append(EntrySeparator);
            }

            first = false;
            sb.Append(LocalTime(e, fallbackOffsetMinutes)).Append("\n\n");
            sb.Append("Situation / trigger:\n").Append(OrBlank(e.Situation)).Append("\n\n");
            sb.Append($"Automatic thought(s) (belief {e.BeliefPct}%):\n").Append(OrBlank(e.Thoughts)).Append("\n\n");
            sb.Append($"Feelings (intensity {e.IntensityPct}%):\n").Append(OrBlank(e.Feelings)).Append("\n\n");
            sb.Append("Response:\n").Append(OrBlank(e.Response)).Append('\n');
        }

        return sb.ToString();
    }

    private static IEnumerable<DiaryEntry> Oldest(IEnumerable<DiaryEntry> entries) =>
        entries.OrderBy(e => e.CreatedAt);

    private static string OrBlank(string s) => string.IsNullOrWhiteSpace(s) ? Blank : s;

    private static string LocalTime(DiaryEntry e, int fallbackOffsetMinutes) =>
        DateTimeOffset.FromUnixTimeMilliseconds(e.CreatedAt)
            .ToOffset(TimeSpan.FromMinutes(e.UtcOffsetMinutes ?? fallbackOffsetMinutes))
            .ToString(TimeFormat, CultureInfo.InvariantCulture);

    private static void AppendCsvRow(StringBuilder sb, IReadOnlyList<string> cells)
    {
        for (var i = 0; i < cells.Count; i++)
        {
            if (i > 0)
            {
                sb.Append(',');
            }

            sb.Append(Quote).Append(cells[i].Replace(Quote, EscapedQuote, StringComparison.Ordinal)).Append(Quote);
        }

        sb.Append(CrLf);
    }
}
