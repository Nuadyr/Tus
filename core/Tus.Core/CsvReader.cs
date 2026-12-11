using System.Text;

namespace Tus.Core;

/// <summary>A small RFC 4180 reader: quoted cells, doubled quotes, newlines inside quotes, CRLF or LF rows.</summary>
internal static class CsvReader
{
    private const char Quote = '"';

    /// <summary>Comma, or semicolon when the header line has more of those (spreadsheets in some locales write them).</summary>
    public static char DetectDelimiter(string text)
    {
        var commas = 0;
        var semicolons = 0;
        var quoted = false;
        foreach (var c in text)
        {
            if (c == Quote)
            {
                quoted = !quoted;
            }
            else if (!quoted)
            {
                if (c is '\n' or '\r')
                {
                    break;
                }

                if (c == ',')
                {
                    commas++;
                }
                else if (c == ';')
                {
                    semicolons++;
                }
            }
        }

        return semicolons > commas ? ';' : ',';
    }

    /// <summary>Rows of cells. Blank lines are dropped; line breaks inside cells are normalised to \n.</summary>
    public static List<List<string>> Parse(string text, char delimiter)
    {
        var rows = new List<List<string>>();
        var row = new List<string>();
        var cell = new StringBuilder();
        var quoted = false;

        void EndCell()
        {
            row.Add(cell.ToString().Replace("\r\n", "\n", StringComparison.Ordinal).Replace('\r', '\n'));
            cell.Clear();
        }

        void EndRow()
        {
            EndCell();
            if (row.Any(c => c.Length > 0))
            {
                rows.Add(row);
            }

            row = [];
        }

        for (var i = 0; i < text.Length; i++)
        {
            var c = text[i];
            if (quoted)
            {
                if (c != Quote)
                {
                    cell.Append(c);
                }
                else if (i + 1 < text.Length && text[i + 1] == Quote)
                {
                    cell.Append(Quote);
                    i++;
                }
                else
                {
                    quoted = false;
                }
            }
            else if (c == Quote)
            {
                quoted = true;
            }
            else if (c == delimiter)
            {
                EndCell();
            }
            else if (c is '\r' or '\n')
            {
                if (c == '\r' && i + 1 < text.Length && text[i + 1] == '\n')
                {
                    i++;
                }

                EndRow();
            }
            else
            {
                cell.Append(c);
            }
        }

        if (cell.Length > 0 || row.Count > 0)
        {
            EndRow();
        }

        return rows;
    }
}
