using System.Globalization;
using System.Text;

namespace Tus.Core;

/// <summary>
/// A Word (.docx) copy of the diary. The whole document is one table: a header row that repeats on every page,
/// then one row per entry, oldest first, on landscape A4. Word needs a paragraph after a table, so there is one
/// empty one at the end.
/// </summary>
public static class DiaryDocx
{
    private const string Ns = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private const string Declaration = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>";
    private const string HeaderFill = "D9D9D9";
    private const string BorderColour = "808080";
    private const string Title = "Tus thought diary";
    private const string Caption = "Thought diary entries";
    private const string Description =
        "One row per diary entry, oldest first: date, situation, automatic thoughts and belief, feelings and intensity, response, brain activity, physical reactions and what happened before the trigger.";

    // Column widths in twips (1/20 pt). They add up to the width of landscape A4 inside 0.5 inch margins.
    private static readonly int[] Widths = [1250, 1800, 2000, 1100, 1450, 1100, 1800, 1250, 1600, 2048];

    // The CSV has a separate column for "other" physical reactions; the Word table folds them into the one cell.
    private static readonly string[] Headers =
    [
        CsvColumns.Date,
        CsvColumns.Situation,
        CsvColumns.Thoughts,
        CsvColumns.Belief,
        CsvColumns.Feelings,
        CsvColumns.Intensity,
        CsvColumns.Response,
        CsvColumns.BrainActivity,
        CsvColumns.PhysicalReactions,
        CsvColumns.BeforeTrigger,
    ];

    public static byte[] Build(IEnumerable<DiaryEntry> entries, int fallbackOffsetMinutes, DateTimeOffset created)
    {
        var zip = new StoredZip();
        zip.Add("[Content_Types].xml", ContentTypes);
        zip.Add("_rels/.rels", RootRelationships);
        zip.Add("word/document.xml", DocumentXml(entries, fallbackOffsetMinutes));
        zip.Add("word/_rels/document.xml.rels", DocumentRelationships);
        zip.Add("word/styles.xml", StylesXml);
        zip.Add("docProps/core.xml", CorePropertiesXml(created));
        return zip.Finish();
    }

    private static string DocumentXml(IEnumerable<DiaryEntry> entries, int fallbackOffsetMinutes)
    {
        var sb = new StringBuilder(Declaration);
        sb.Append($"<w:document xmlns:w=\"{Ns}\"><w:body>");
        sb.Append("<w:tbl><w:tblPr><w:tblStyle w:val=\"TableGrid\"/>");
        sb.Append($"<w:tblW w:w=\"{Widths.Sum()}\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/>");
        sb.Append("<w:tblCellMar><w:top w:w=\"60\" w:type=\"dxa\"/><w:left w:w=\"100\" w:type=\"dxa\"/>");
        sb.Append("<w:bottom w:w=\"60\" w:type=\"dxa\"/><w:right w:w=\"100\" w:type=\"dxa\"/></w:tblCellMar>");
        sb.Append("<w:tblLook w:val=\"04A0\" w:firstRow=\"1\" w:lastRow=\"0\" w:firstColumn=\"0\" w:lastColumn=\"0\" w:noHBand=\"1\" w:noVBand=\"1\"/>");
        sb.Append($"<w:tblCaption w:val=\"{Caption}\"/><w:tblDescription w:val=\"{Description}\"/></w:tblPr>");
        sb.Append("<w:tblGrid>");
        foreach (var width in Widths)
        {
            sb.Append($"<w:gridCol w:w=\"{width}\"/>");
        }

        sb.Append("</w:tblGrid>");

        AppendRow(sb, Headers, header: true);
        foreach (var e in DiaryExporter.Oldest(entries))
        {
            AppendRow(
                sb,
                [
                    DiaryExporter.LocalTime(e, fallbackOffsetMinutes),
                    e.Situation,
                    e.Thoughts,
                    e.BeliefPct.ToString(CultureInfo.InvariantCulture),
                    e.Feelings,
                    e.IntensityPct.ToString(CultureInfo.InvariantCulture),
                    e.Response,
                    ChoiceList.Labels(e.BrainAreas, BrainAreaCatalogue.All, "; "),
                    EntryRules.PhysicalSummary(e, "; ", "\n", "Other: "),
                    e.BeforeTrigger ?? "",
                ],
                header: false);
        }

        sb.Append("</w:tbl>");
        sb.Append("<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"20\" w:lineRule=\"exact\"/>");
        sb.Append("<w:rPr><w:sz w:val=\"2\"/></w:rPr></w:pPr></w:p>");
        sb.Append("<w:sectPr><w:pgSz w:w=\"16838\" w:h=\"11906\" w:orient=\"landscape\"/>");
        sb.Append("<w:pgMar w:top=\"720\" w:right=\"720\" w:bottom=\"720\" w:left=\"720\" w:header=\"360\" w:footer=\"360\" w:gutter=\"0\"/>");
        sb.Append("</w:sectPr></w:body></w:document>");
        return sb.ToString();
    }

    private static void AppendRow(StringBuilder sb, string[] cells, bool header)
    {
        sb.Append("<w:tr>");
        // Rows stay whole across pages where they fit; the header row repeats on every page.
        sb.Append(header ? "<w:trPr><w:cantSplit/><w:tblHeader/></w:trPr>" : "<w:trPr><w:cantSplit/></w:trPr>");
        for (var i = 0; i < cells.Length; i++)
        {
            sb.Append($"<w:tc><w:tcPr><w:tcW w:w=\"{Widths[i]}\" w:type=\"dxa\"/>");
            sb.Append(header ? $"<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"{HeaderFill}\"/>" : "");
            sb.Append("</w:tcPr><w:p>");
            AppendRuns(sb, cells[i], bold: header);
            sb.Append("</w:p></w:tc>");
        }

        sb.Append("</w:tr>");
    }

    /// <summary>Text as runs, with line breaks and tabs as Word elements.</summary>
    private static void AppendRuns(StringBuilder sb, string text, bool bold)
    {
        var lines = Clean(text).Replace("\r\n", "\n", StringComparison.Ordinal).Replace('\r', '\n').Split('\n');
        for (var l = 0; l < lines.Length; l++)
        {
            if (l > 0)
            {
                sb.Append("<w:r><w:br/></w:r>");
            }

            var pieces = lines[l].Split('\t');
            for (var p = 0; p < pieces.Length; p++)
            {
                if (p > 0)
                {
                    sb.Append("<w:r><w:tab/></w:r>");
                }

                if (pieces[p].Length == 0)
                {
                    continue;
                }

                sb.Append("<w:r>");
                sb.Append(bold ? "<w:rPr><w:b/><w:bCs/></w:rPr>" : "");
                sb.Append("<w:t xml:space=\"preserve\">").Append(Escape(pieces[p])).Append("</w:t></w:r>");
            }
        }
    }

    private static string Escape(string s) =>
        s.Replace("&", "&amp;", StringComparison.Ordinal)
            .Replace("<", "&lt;", StringComparison.Ordinal)
            .Replace(">", "&gt;", StringComparison.Ordinal);

    /// <summary>Drops the characters XML 1.0 cannot hold (most control characters, lone surrogates).</summary>
    internal static string Clean(string s)
    {
        var sb = new StringBuilder(s.Length);
        for (var i = 0; i < s.Length; i++)
        {
            var c = s[i];
            if (char.IsHighSurrogate(c) && i + 1 < s.Length && char.IsLowSurrogate(s[i + 1]))
            {
                sb.Append(c).Append(s[i + 1]);
                i++;
            }
            else if (c is '\t' or '\n' or '\r' || (c >= ' ' && c <= '퟿') || (c >= '' && c <= '�'))
            {
                sb.Append(c);
            }
        }

        return sb.ToString();
    }

    private static string CorePropertiesXml(DateTimeOffset created)
    {
        var stamp = created.UtcDateTime.ToString("yyyy-MM-dd'T'HH:mm:ss'Z'", CultureInfo.InvariantCulture);
        return Declaration +
            "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" " +
            "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:dcterms=\"http://purl.org/dc/terms/\" " +
            "xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">" +
            $"<dc:title>{Title}</dc:title><dc:creator>Tus</dc:creator><dc:language>en-GB</dc:language>" +
            $"<dcterms:created xsi:type=\"dcterms:W3CDTF\">{stamp}</dcterms:created>" +
            $"<dcterms:modified xsi:type=\"dcterms:W3CDTF\">{stamp}</dcterms:modified></cp:coreProperties>";
    }

    private const string ContentTypes =
        Declaration +
        "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
        "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>" +
        "<Override PartName=\"/docProps/core.xml\" ContentType=\"application/vnd.openxmlformats-package.core-properties+xml\"/>" +
        "</Types>";

    private const string RootRelationships =
        Declaration +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>" +
        "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties\" Target=\"docProps/core.xml\"/>" +
        "</Relationships>";

    private const string DocumentRelationships =
        Declaration +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>" +
        "</Relationships>";

    private const string StylesXml =
        Declaration +
        $"<w:styles xmlns:w=\"{Ns}\">" +
        "<w:docDefaults><w:rPrDefault><w:rPr>" +
        "<w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:eastAsia=\"Calibri\" w:cs=\"Calibri\"/>" +
        "<w:sz w:val=\"20\"/><w:szCs w:val=\"20\"/><w:lang w:val=\"en-GB\" w:eastAsia=\"en-GB\" w:bidi=\"ar-SA\"/>" +
        "</w:rPr></w:rPrDefault>" +
        "<w:pPrDefault><w:pPr><w:spacing w:after=\"0\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault></w:docDefaults>" +
        "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/><w:qFormat/></w:style>" +
        "<w:style w:type=\"table\" w:default=\"1\" w:styleId=\"TableNormal\"><w:name w:val=\"Normal Table\"/>" +
        "<w:uiPriority w:val=\"99\"/><w:semiHidden/><w:unhideWhenUsed/><w:tblPr><w:tblInd w:w=\"0\" w:type=\"dxa\"/>" +
        "<w:tblCellMar><w:top w:w=\"0\" w:type=\"dxa\"/><w:left w:w=\"108\" w:type=\"dxa\"/>" +
        "<w:bottom w:w=\"0\" w:type=\"dxa\"/><w:right w:w=\"108\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr></w:style>" +
        "<w:style w:type=\"table\" w:styleId=\"TableGrid\"><w:name w:val=\"Table Grid\"/><w:basedOn w:val=\"TableNormal\"/>" +
        "<w:uiPriority w:val=\"39\"/><w:tblPr><w:tblBorders>" +
        $"<w:top w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"{BorderColour}\"/>" +
        $"<w:left w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"{BorderColour}\"/>" +
        $"<w:bottom w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"{BorderColour}\"/>" +
        $"<w:right w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"{BorderColour}\"/>" +
        $"<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"{BorderColour}\"/>" +
        $"<w:insideV w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"{BorderColour}\"/>" +
        "</w:tblBorders></w:tblPr></w:style></w:styles>";
}
