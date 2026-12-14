using System.IO.Compression;
using System.Text.Json;
using System.Xml.Linq;
using Tus.Core;
using Tus.Native;
using Tus.SelfTest;

var failures = 0;
void Check(string name, bool ok)
{
    Console.WriteLine($"{(ok ? "PASS" : "FAIL")}  {name}");
    if (!ok)
    {
        failures++;
    }
}

string NewDir()
{
    var d = Path.Combine(Path.GetTempPath(), "tus-selftest-" + Guid.NewGuid().ToString("N"));
    Directory.CreateDirectory(d);
    return d;
}

const long Jan1 = 1_767_268_800_000; // 2026-01-01 12:00 UTC
const long OneHourMs = 3_600_000;
const int UkSummerOffsetMinutes = 60;

DiaryEntry Entry(long id, long at, string s = "", int? off = null) =>
    new() { Id = id, CreatedAt = at, Situation = s, UtcOffsetMinutes = off };

// --- store / service
{
    var dir = NewDir();
    var svc = new DiaryService(new DiaryStore(dir));
    Check("starts empty", svc.Snapshot().Count == 0);
    Check("upsert a", svc.Upsert(Entry(1, Jan1, "a")));
    Check("upsert b (newer)", svc.Upsert(Entry(2, Jan1 + OneHourMs, "b")));
    Check("sorted newest first", svc.Snapshot().Select(e => e.Id).SequenceEqual([2L, 1L]));
    Check("upsert replaces same id", svc.Upsert(Entry(1, Jan1, "a2")) && svc.Snapshot().Count == 2
        && svc.Snapshot().Single(e => e.Id == 1).Situation == "a2");
    var reloaded = new DiaryService(new DiaryStore(dir));
    Check("persists across reload", reloaded.Snapshot().Select(e => e.Situation).SequenceEqual(["b", "a2"]));
    Check("delete", svc.Delete(2) && svc.Snapshot().Count == 1);
    Check("no temp file left", !File.Exists(Path.Combine(dir, "cbt_diary.json.tmp")));
}

// --- original-format file written by the old org.json code
{
    var dir = NewDir();
    File.WriteAllText(
        Path.Combine(dir, "cbt_diary.json"),
        """[{"id":5,"createdAt":1000,"situation":"s","thoughts":"t","beliefPct":70,"feelings":"f","intensityPct":30,"response":"r"}]""");
    var e = new DiaryService(new DiaryStore(dir)).Snapshot().Single();
    Check("loads legacy file", e is { Id: 5, CreatedAt: 1000, BeliefPct: 70, IntensityPct: 30, Response: "r", UtcOffsetMinutes: null });
    File.WriteAllText(Path.Combine(dir, "cbt_diary.json"), """[{"id":6,"createdAt":1}]""");
    var d = new DiaryService(new DiaryStore(dir)).Snapshot().Single();
    Check("missing ratings default to 50", d.BeliefPct == DiaryScale.Default && d.IntensityPct == DiaryScale.Default);
}

// --- corrupt file
{
    var dir = NewDir();
    File.WriteAllText(Path.Combine(dir, "cbt_diary.json"), "{not json");
    var svc = new DiaryService(new DiaryStore(dir));
    Check("corrupt -> empty", svc.Snapshot().Count == 0);
    Check("corrupt file kept aside", Directory.GetFiles(dir, "cbt_diary.corrupt-*.json").Length == 1);
    Check("save works after corrupt", svc.Upsert(Entry(1, Jan1)));
}

// --- failure reporting
{
    var dir = NewDir();
    var svc = new DiaryService(new DiaryStore(dir));
    Directory.Delete(dir, recursive: true);
    Check("upsert reports failure", !svc.Upsert(Entry(1, Jan1)));
    Check("failed upsert not kept in memory", svc.Snapshot().Count == 0);
}

// --- daily check-ins
MoodEntry Mood(string date, string emotion, int level = 2) =>
    new() { Date = date, Emotion = emotion, Level = level };

{
    var dir = NewDir();
    var svc = new MoodService(new MoodStore(dir));
    Check("mood starts empty", svc.Snapshot().Count == 0);
    Check("mood save", svc.Save(Mood("2026-12-09", "joy", 3)));
    Check("mood replaces same day, cleans input",
        svc.Save(Mood("2026-12-09", "Anger ", 9)) && svc.Snapshot().Single() is { Emotion: "anger", Level: 3 });
    Check("mood rejects unknown emotion", !svc.Save(Mood("2026-12-09", "bored")));
    Check("mood rejects bad date", !svc.Save(Mood("09/12/2026", "joy")));
    Check("mood persists across reload", new MoodService(new MoodStore(dir)).Snapshot().Single().Emotion == "anger");
    Check("mood no temp file left", !File.Exists(Path.Combine(dir, "tus_moods.json.tmp")));
}

{
    var dir = NewDir();
    File.WriteAllText(Path.Combine(dir, "tus_moods.json"), "{not json");
    var svc = new MoodService(new MoodStore(dir));
    Check("mood corrupt -> empty", svc.Snapshot().Count == 0);
    Check("mood corrupt file kept aside", Directory.GetFiles(dir, "tus_moods.corrupt-*.json").Length == 1);
    Check("mood save works after corrupt", svc.Save(Mood("2026-12-09", "joy")));
}

// --- weekly report
{
    var moods = new[]
    {
        Mood("2026-12-03", "joy", 1),
        Mood("2026-12-05", "joy", 3),
        Mood("2026-12-07", "sadness"),
        Mood("2026-12-09", "sadness"),
        Mood("2026-11-30", "fear"), // before the seven-day window
    };
    var report = MoodReport.Build(moods, new DateOnly(2026, 12, 9));
    Check("report has seven days, oldest first",
        report.Days.Count == 7 && report.Days[0].Date == "2026-12-03" && report.Days[6].Date == "2026-12-09");
    Check("report counts check-ins", report.CheckedIn == 4);
    Check("report top emotion, tie goes to most recent", report.TopEmotion == "sadness" && report.TopEmotionDays == 2);
    Check("report average strength", report.AverageLevel == 2.0);
    Check("report leaves empty days empty", report.Days[1].Emotion is null);
    var empty = MoodReport.Build([], new DateOnly(2026, 12, 9));
    Check("empty report", empty is { CheckedIn: 0, TopEmotion: null, AverageLevel: null } && empty.Days.Count == 7);
}

// --- export
{
    var entries = new[]
    {
        new DiaryEntry { Id = 2, CreatedAt = Jan1 + OneHourMs, Situation = "late, \"quoted\"\nline", Thoughts = "t2", Feelings = "f2", Response = "", UtcOffsetMinutes = 0 },
        new DiaryEntry { Id = 1, CreatedAt = Jan1, Situation = "early", Thoughts = "t1", BeliefPct = 80, Feelings = "f1", IntensityPct = 20, Response = "r1" },
    };
    var csv = DiaryExporter.ToCsv(entries, UkSummerOffsetMinutes);
    var expected =
        "\uFEFF\"Date\",\"Situation / Trigger\",\"Automatic thought(s)\",\"Belief in thoughts (%)\",\"Feelings\",\"Feeling intensity (%)\",\"Response\",\"Brain activity\",\"Physical reactions\",\"Other physical reactions\",\"Before the trigger (previous 30 minutes)\",\"Created (UTC)\"\r\n" +
        "\"2026-01-01 13:00\",\"early\",\"t1\",\"80\",\"f1\",\"20\",\"r1\",\"\",\"\",\"\",\"\",\"2026-01-01T12:00:00.000Z\"\r\n" +
        "\"2026-01-01 13:00\",\"late, \"\"quoted\"\"\nline\",\"t2\",\"50\",\"f2\",\"50\",\"\",\"\",\"\",\"\",\"\",\"2026-01-01T13:00:00.000Z\"\r\n";
    // entry 1 has no offset -> fallback +60 -> 13:00; entry 2 is 1h later but offset 0 -> 13:00
    Check("csv exact", csv == expected);
    var text = DiaryExporter.ToPlainText(entries, 0);
    Check("text oldest first, blanks as dash",
        text.StartsWith("2026-01-01 12:00\n\nSituation / trigger:\nearly", StringComparison.Ordinal)
        && text.Contains("\n----------------------------------------\n\n", StringComparison.Ordinal)
        && text.Contains("Response:\n-\n", StringComparison.Ordinal)
        && text.Contains("(belief 80%)", StringComparison.Ordinal));
}


// --- Word export
{
    var entries = new[]
    {
        new DiaryEntry { Id = 2, CreatedAt = Jan1 + OneHourMs, Situation = "a & b <c>\nsecond line\ttabbed", Thoughts = "bell\u0007 gone 😟", UtcOffsetMinutes = 0 },
        new DiaryEntry { Id = 1, CreatedAt = Jan1, Situation = "early", BeliefPct = 80, UtcOffsetMinutes = 0 },
    };
    var bytes = DiaryDocx.Build(entries, 0, new DateTimeOffset(2026, 12, 10, 8, 30, 0, TimeSpan.Zero));
    using var zip = new ZipArchive(new MemoryStream(bytes), ZipArchiveMode.Read);
    var names = zip.Entries.Select(e => e.FullName).ToList();
    Check("docx has the required parts",
        names.SequenceEqual(["[Content_Types].xml", "_rels/.rels", "word/document.xml", "word/_rels/document.xml.rels", "word/styles.xml", "docProps/core.xml"]));
    XDocument Part(string name)
    {
        using var s = zip.GetEntry(name)!.Open();
        return XDocument.Load(s);
    }

    foreach (var name in names)
    {
        Part(name);
    }

    Check("docx parts are well-formed XML", true);
    XNamespace w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    var doc = Part("word/document.xml");
    var body = doc.Root!.Element(w + "body")!;
    Check("docx body is one table, a closing paragraph and the page setup",
        body.Elements().Select(e => e.Name.LocalName).SequenceEqual(["tbl", "p", "sectPr"]));
    var rows = body.Element(w + "tbl")!.Elements(w + "tr").ToList();
    string CellText(XElement row, int i) =>
        string.Concat(row.Elements(w + "tc").ElementAt(i).Descendants().Where(d => d.Name == w + "t" || d.Name == w + "br" || d.Name == w + "tab")
            .Select(d => d.Name == w + "br" ? "\n" : d.Name == w + "tab" ? "\t" : d.Value));
    Check("docx has a header row plus one row per entry", rows.Count == 3);
    Check("docx header row repeats and is bold",
        rows[0].Descendants(w + "tblHeader").Any() && rows[0].Descendants(w + "b").Count() == 10);
    Check("docx header text", CellText(rows[0], 0) == "Date" && CellText(rows[0], 6) == "Response" && CellText(rows[0], 9) == "Before the trigger (previous 30 minutes)" && rows[0].Elements(w + "tc").Count() == 10);
    Check("docx rows oldest first", CellText(rows[1], 1) == "early" && CellText(rows[1], 3) == "80" && CellText(rows[2], 0) == "2026-01-01 13:00");
    Check("docx escapes, keeps breaks and tabs", CellText(rows[2], 1) == "a & b <c>\nsecond line\ttabbed");
    Check("docx drops control characters, keeps emoji", CellText(rows[2], 2) == "bell gone 😟");
    Check("docx grid matches the cells", body.Element(w + "tbl")!.Element(w + "tblGrid")!.Elements(w + "gridCol").Count() == 10);
    Check("docx is the same every time for the same input",
        bytes.SequenceEqual(DiaryDocx.Build(entries, 0, new DateTimeOffset(2026, 12, 10, 8, 30, 0, TimeSpan.Zero))));
    File.WriteAllBytes(Path.Combine(Path.GetTempPath(), "tus-selftest-sample.docx"), bytes);
}

// --- brain activity, physical reactions and what happened before the trigger
{
    Check("catalogue ids are unique, lower-case and free of separators",
        new[] { BrainAreaCatalogue.All, PhysicalReactionCatalogue.All }.All(cat =>
            cat.Select(c => c.Id).Distinct().Count() == cat.Length
            && cat.All(c => c.Id == c.Id.ToLowerInvariant() && !c.Id.Contains(';', StringComparison.Ordinal) && !c.Id.Contains(' ', StringComparison.Ordinal))));
    Check("catalogue labels are unique and safe in a CSV cell",
        new[] { BrainAreaCatalogue.All, PhysicalReactionCatalogue.All }.All(cat =>
            cat.Select(c => c.Label).Distinct(StringComparer.OrdinalIgnoreCase).Count() == cat.Length
            && cat.All(c => c.Label.Trim().Length > 0 && !c.Label.Contains(';', StringComparison.Ordinal))));

    var cleaned = ChoiceList.Clean(["TOP", " front ", "front", "nonsense", null, ""], BrainAreaCatalogue.All);
    Check("clean keeps known ids once, in catalogue order", cleaned.SequenceEqual(["front", "top"]));
    Check("clean of null is empty", ChoiceList.Clean(null, BrainAreaCatalogue.All).Count == 0);

    // the 3D brain: lobes by hemisphere, with the older broad areas still readable
    var lobes = ChoiceList.Clean(["occipital-right", "FRONTAL-LEFT", "brainstem", "deep", "cerebellum-left", "top", "frontal-left"], BrainAreaCatalogue.All);
    Check("lobe ids are kept once, in catalogue order, next to older broad areas",
        lobes.SequenceEqual(["frontal-left", "occipital-right", "cerebellum-left", "brainstem", "deep", "top"]));
    Check("every lobe and each half of the cerebellum has a left and a right",
        new[] { "frontal", "parietal", "temporal", "occipital", "cerebellum" }.All(lobe =>
            BrainAreaCatalogue.All.Any(c => c.Id == lobe + "-left") && BrainAreaCatalogue.All.Any(c => c.Id == lobe + "-right")));
    Check("older broad areas are still in the catalogue",
        new[] { "front", "top", "back", "left", "right", "base" }.All(id => BrainAreaCatalogue.All.Any(c => c.Id == id)));
    Check("lobe labels read in catalogue order",
        ChoiceList.Labels(["temporal-right", "frontal-left"], BrainAreaCatalogue.All, ChoiceList.CsvSeparator) == "Left frontal lobe; Right temporal lobe");
    var fromCsv = ChoiceList.FromLabels("Right temporal lobe; Left frontal lobe; Front (forehead); somewhere odd", BrainAreaCatalogue.All, out var unknownAreas);
    Check("csv labels of lobes and older areas read back into ids, unknown pieces are returned",
        fromCsv.SequenceEqual(["frontal-left", "temporal-right", "front"]) && unknownAreas.SequenceEqual(["somewhere odd"]));
    var lobeApi = new DiaryApi();
    lobeApi.Open(NewDir());
    Check("lobe choices are stored cleaned and in catalogue order",
        lobeApi.UpsertJson("""{"id":40,"createdAt":9,"situation":"s","thoughts":"","beliefPct":50,"feelings":"","intensityPct":50,"response":"","brainAreas":["temporal-left","bogus","parietal-right"]}""")
        && lobeApi.ListJson().Contains("\"brainAreas\":[\"parietal-right\",\"temporal-left\"]", StringComparison.Ordinal));

    var full = new DiaryEntry
    {
        Id = 21,
        CreatedAt = Jan1,
        Situation = "s",
        UtcOffsetMinutes = 0,
        BrainAreas = ["left", "front"],
        PhysicalReactions = ["sweating", "racing-heart"],
        PhysicalOther = "ringing ears; \"buzzing\"\nlegs",
        BeforeTrigger = "Slept badly.\nArgued with a colleague, then skipped lunch.",
    };

    // stored and listed
    var dir = NewDir();
    var api = new DiaryApi();
    api.Open(dir);
    Check("upsert with the new fields", api.UpsertJson(JsonSerializer.Serialize(full, DiaryJson.Default.DiaryEntry)));
    var listed = JsonSerializer.Deserialize(api.ListJson(), DiaryJson.Default.ListDiaryEntry)!.Single();
    Check("new fields are stored cleaned and in catalogue order",
        listed.BrainAreas.SequenceEqual(["front", "left"])
        && listed.PhysicalReactions.SequenceEqual(["racing-heart", "sweating"])
        && listed.PhysicalOther == full.PhysicalOther
        && listed.BeforeTrigger == full.BeforeTrigger);
    var reopened = new DiaryApi();
    reopened.Open(dir);
    Check("new fields survive a reload", reopened.ListJson() == api.ListJson());
    Check("list uses camelCase keys the Kotlin side reads",
        api.ListJson().Contains("\"brainAreas\":[\"front\",\"left\"]", StringComparison.Ordinal)
        && api.ListJson().Contains("\"physicalReactions\":", StringComparison.Ordinal)
        && api.ListJson().Contains("\"physicalOther\":", StringComparison.Ordinal)
        && api.ListJson().Contains("\"beforeTrigger\":", StringComparison.Ordinal));

    // explicit nulls and unknown ids from a hand-edited file or an older build
    Check("upsert cleans nulls and unknown ids",
        api.UpsertJson("""{"id":22,"createdAt":5,"situation":"x","thoughts":"","beliefPct":50,"feelings":"","intensityPct":50,"response":"","brainAreas":null,"physicalReactions":["bogus","tingling"],"physicalOther":null,"beforeTrigger":null}""")
        && JsonSerializer.Deserialize(api.ListJson(), DiaryJson.Default.ListDiaryEntry)!.Single(e => e.Id == 22)
            is { BrainAreas.Count: 0, PhysicalOther: "", BeforeTrigger: "" } cleanedEntry
        && cleanedEntry.PhysicalReactions.SequenceEqual(["tingling"]));

    // a file written before these fields existed
    var legacyDir = NewDir();
    File.WriteAllText(
        Path.Combine(legacyDir, "cbt_diary.json"),
        """[{"id":5,"createdAt":1000,"situation":"s","thoughts":"t","beliefPct":70,"feelings":"f","intensityPct":30,"response":"r"}]""");
    var old = new DiaryService(new DiaryStore(legacyDir)).Snapshot().Single();
    Check("legacy file loads with empty new fields",
        old.BrainAreas is { Count: 0 } && old.PhysicalReactions is { Count: 0 } && old.PhysicalOther == "" && old.BeforeTrigger == "");

    // equality compares the lists by content
    var copy = JsonSerializer.Deserialize(JsonSerializer.Serialize(full, DiaryJson.Default.DiaryEntry), DiaryJson.Default.DiaryEntry)!;
    Check("entries with the same list contents are equal", copy.Equals(full) && copy.GetHashCode() == full.GetHashCode());
    Check("entries with different lists are not equal", !(full with { BrainAreas = ["top"] }).Equals(full));

    // exports
    var csv = DiaryExporter.ToCsv([full], 0);
    Check("csv carries the new columns",
        csv.Contains("\"Front (forehead); Left side\"", StringComparison.Ordinal)
        && csv.Contains("\"Racing or pounding heart; Sweating\"", StringComparison.Ordinal)
        && csv.Contains("Slept badly.\nArgued with a colleague", StringComparison.Ordinal));
    var text = DiaryExporter.ToPlainText([full], 0);
    Check("text shows the new sections",
        text.Contains("Brain activity (where it felt most active):\nFront (forehead), Left side\n", StringComparison.Ordinal)
        && text.Contains("Physical reactions:\nRacing or pounding heart, Sweating, other: ringing ears", StringComparison.Ordinal)
        && text.Contains("Before the trigger (previous 30 minutes):\nSlept badly.", StringComparison.Ordinal));
    Check("text leaves the new sections out when empty",
        !DiaryExporter.ToPlainText([new DiaryEntry { Id = 1, CreatedAt = Jan1, Situation = "s" }], 0).Contains("Brain activity", StringComparison.Ordinal)
        && !DiaryExporter.ToPlainText([new DiaryEntry { Id = 1, CreatedAt = Jan1, Situation = "s" }], 0).Contains("Before the trigger", StringComparison.Ordinal));
    Check("text shows only other physical reactions when none are ticked",
        DiaryExporter.ToPlainText([new DiaryEntry { Id = 1, CreatedAt = Jan1, PhysicalOther = "cold hands" }], 0)
            .Contains("Physical reactions:\nother: cold hands\n", StringComparison.Ordinal));

    var docx = DiaryDocx.Build([full], 0, new DateTimeOffset(2026, 12, 10, 8, 30, 0, TimeSpan.Zero));
    using var zip = new ZipArchive(new MemoryStream(docx), ZipArchiveMode.Read);
    using var stream = zip.GetEntry("word/document.xml")!.Open();
    XNamespace w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    var row = XDocument.Load(stream).Root!.Element(w + "body")!.Element(w + "tbl")!.Elements(w + "tr").ElementAt(1);
    string Cell(int i) =>
        string.Concat(row.Elements(w + "tc").ElementAt(i).Descendants().Where(d => d.Name == w + "t" || d.Name == w + "br")
            .Select(d => d.Name == w + "br" ? "\n" : d.Value));
    Check("docx row has the new cells",
        row.Elements(w + "tc").Count() == 10
        && Cell(7) == "Front (forehead); Left side"
        && Cell(8).StartsWith("Racing or pounding heart; Sweating\nOther: ringing ears", StringComparison.Ordinal)
        && Cell(9).StartsWith("Slept badly.\nArgued", StringComparison.Ordinal));

    // backup and CSV round trips
    var backup = api.ExportBackupJson();
    var viaBackup = new DiaryApi();
    viaBackup.Open(NewDir());
    viaBackup.ImportText(backup, 0);
    Check("backup round trip keeps the new fields", viaBackup.ListJson() == api.ListJson());

    var viaCsv = new DiaryApi();
    viaCsv.Open(NewDir());
    viaCsv.ImportText(api.ExportCsv(0), 0);
    var back = JsonSerializer.Deserialize(viaCsv.ListJson(), DiaryJson.Default.ListDiaryEntry)!.Single(e => e.Id != 22 && e.Situation == "s");
    Check("csv round trip keeps the new fields",
        back.BrainAreas.SequenceEqual(["front", "left"])
        && back.PhysicalReactions.SequenceEqual(["racing-heart", "sweating"])
        && back.PhysicalOther == full.PhysicalOther
        && back.BeforeTrigger == full.BeforeTrigger);

    // a CSV whose reaction cell holds something off the list keeps it as text
    var offList = new DiaryApi();
    offList.Open(NewDir());
    const string Header = "Date,Situation / Trigger,Brain activity,Physical reactions,Other physical reactions\r\n";
    offList.ImportText(Header + "2026-01-01 12:00,x,Top (crown),\"Sweating; Goosebumps\",jittery\r\n", 0);
    var kept = JsonSerializer.Deserialize(offList.ListJson(), DiaryJson.Default.ListDiaryEntry)!.Single();
    Check("csv reactions off the list are kept as text",
        kept.PhysicalReactions.SequenceEqual(["sweating"]) && kept.PhysicalOther == "Goosebumps; jittery" && kept.BrainAreas.SequenceEqual(["top"]));

    // an older backup of an entry that has since gained these fields is not added a second time
    var edited = new DiaryApi();
    edited.Open(NewDir());
    edited.UpsertJson("""{"id":31,"createdAt":1767268800000,"situation":"s","thoughts":"t","beliefPct":50,"feelings":"","intensityPct":50,"response":""}""");
    edited.UpsertJson("""{"id":31,"createdAt":1767268800000,"situation":"s","thoughts":"t","beliefPct":50,"feelings":"","intensityPct":50,"response":"","brainAreas":["top"],"beforeTrigger":"tired"}""");
    var summary = JsonSerializer.Deserialize(
        edited.ImportText("""[{"id":31,"createdAt":1767268800000,"situation":"s","thoughts":"t","beliefPct":50,"feelings":"","intensityPct":50,"response":""}]""", 0), DiaryJson.Default.ImportSummary)!;
    Check("an older copy of an edited entry is skipped", summary is { EntriesAdded: 0, EntriesSkipped: 1 });
}

// --- backup, import and merge
{
    var src = NewDir();
    var api = new DiaryApi();
    api.Open(src);
    api.UpsertJson(JsonSerializer.Serialize(
        new DiaryEntry { Id = 11, CreatedAt = Jan1 + 5_123, Situation = "a \"q\", b\nline", Thoughts = "t", BeliefPct = 70, Feelings = "f", IntensityPct = 30, Response = "r", UtcOffsetMinutes = 60 },
        DiaryJson.Default.DiaryEntry));
    api.UpsertJson(JsonSerializer.Serialize(
        new DiaryEntry { Id = 12, CreatedAt = Jan1 + OneHourMs, Situation = "second", UtcOffsetMinutes = -300 },
        DiaryJson.Default.DiaryEntry));
    api.SaveMoodJson("""{"date":"2026-12-08","emotion":"joy","level":3,"savedAt":1}""");
    api.SaveMoodJson("""{"date":"2026-12-09","emotion":"fear","level":1,"savedAt":2}""");
    var backup = api.ExportBackupJson();
    var csv = api.ExportCsv(0);
    Check("backup names its format", backup.Contains("\"format\":\"tus-backup\"", StringComparison.Ordinal));

    ImportSummary Summary(string json) => JsonSerializer.Deserialize(json, DiaryJson.Default.ImportSummary)!;

    // backup into an empty diary restores everything exactly
    var dst = NewDir();
    var fresh = new DiaryApi();
    fresh.Open(dst);
    var r = Summary(fresh.ImportText(backup, 0));
    Check("backup import adds entries and check-ins",
        r is { Result: ImportSummary.Ok, EntriesAdded: 2, EntriesSkipped: 0, CheckInsAdded: 2, CheckInsSkipped: 0, Unreadable: 0 });
    var restored = JsonSerializer.Deserialize(fresh.ListJson(), DiaryJson.Default.ListDiaryEntry)!;
    var original = JsonSerializer.Deserialize(api.ListJson(), DiaryJson.Default.ListDiaryEntry)!;
    Check("backup import is lossless", restored.SequenceEqual(original));
    Check("backup import keeps check-ins", fresh.WeekReportJson("2026-12-09").Contains("\"checkedIn\":2", StringComparison.Ordinal));

    // importing the same file again changes nothing
    var again = Summary(fresh.ImportText(backup, 0));
    Check("second import adds nothing", again is { Result: ImportSummary.Ok, EntriesAdded: 0, EntriesSkipped: 2, CheckInsAdded: 0, CheckInsSkipped: 2 });

    // a CSV made by this app comes back exactly, even from a different time zone
    var viaCsv = NewDir();
    var csvApi = new DiaryApi();
    csvApi.Open(viaCsv);
    var c = Summary(csvApi.ImportText(csv, 480));
    Check("csv import adds the entries", c is { Result: ImportSummary.Ok, EntriesAdded: 2, CheckInsAdded: 0, Unreadable: 0 });
    var fromCsv = JsonSerializer.Deserialize(csvApi.ListJson(), DiaryJson.Default.ListDiaryEntry)!;
    Check("csv import keeps exact time, offset, ratings and text",
        fromCsv.Select(e => (e.CreatedAt, e.UtcOffsetMinutes, e.BeliefPct, e.IntensityPct, e.Situation, e.Response))
            .SequenceEqual(original.Select(e => (e.CreatedAt, e.UtcOffsetMinutes, e.BeliefPct, e.IntensityPct, e.Situation, e.Response))));
    Check("csv import into the original diary finds only duplicates", Summary(api.ImportText(csv, 0)) is { EntriesAdded: 0, EntriesSkipped: 2 });

    // a CSV in the original 7-column layout, as Excel in a semicolon locale might save it
    var legacy = NewDir();
    var legacyApi = new DiaryApi();
    legacyApi.Open(legacy);
    const string Old = "﻿Date;Situation / Trigger;Automatic thought(s);Belief in thoughts (%);Feelings;Feeling intensity (%);Response\r\n" +
        "2026-01-01 13:00;\"met; a friend\";\"line1\r\nline2\";80%;ok;20;fine\r\n" +
        "not a date;x;x;1;x;1;x\r\n\r\n" +
        "2026-01-02 09:30;next;;250;;abc;\r\n";
    var o = Summary(legacyApi.ImportText(Old, 60));
    Check("original-layout csv: reads rows, counts the bad one", o is { Result: ImportSummary.Ok, EntriesAdded: 2, Unreadable: 1 });
    var olds = JsonSerializer.Deserialize(legacyApi.ListJson(), DiaryJson.Default.ListDiaryEntry)!;
    var first = olds.Single(e => e.Situation == "met; a friend");
    Check("original-layout csv: local time uses the device offset", first is { CreatedAt: Jan1, UtcOffsetMinutes: 60, BeliefPct: 80, IntensityPct: 20 } && first.Thoughts == "line1\nline2");
    var second = olds.Single(e => e.Situation == "next");
    Check("original-layout csv: out-of-range and bad ratings are fixed", second is { BeliefPct: 100, IntensityPct: DiaryScale.Default });

    // the original app's own JSON file
    var bare = NewDir();
    var bareApi = new DiaryApi();
    bareApi.Open(bare);
    var b = Summary(bareApi.ImportText("""[{"id":5,"createdAt":1000,"situation":"s","beliefPct":70},{"id":6,"createdAt":0}]""", 0));
    Check("bare entry list imports, drops the bad record", b is { Result: ImportSummary.Ok, EntriesAdded: 1, Unreadable: 1 });

    // existing entries and check-ins are never overwritten
    var keep = NewDir();
    var keepApi = new DiaryApi();
    keepApi.Open(keep);
    keepApi.SaveMoodJson("""{"date":"2026-12-09","emotion":"anger","level":2,"savedAt":3}""");
    keepApi.UpsertJson(JsonSerializer.Serialize(new DiaryEntry { Id = 11, CreatedAt = 42, Situation = "mine" }, DiaryJson.Default.DiaryEntry));
    var k = Summary(keepApi.ImportText(backup, 0));
    Check("existing check-in is kept", k is { CheckInsAdded: 1, CheckInsSkipped: 1 } && keepApi.WeekReportJson("2026-12-09").Contains("\"emotion\":\"anger\"", StringComparison.Ordinal));
    var merged = JsonSerializer.Deserialize(keepApi.ListJson(), DiaryJson.Default.ListDiaryEntry)!;
    Check("an id clash gets a new id and nothing is lost",
        merged.Count == 3 && merged.Select(e => e.Id).Distinct().Count() == 3 && merged.Any(e => e is { Id: 11, Situation: "mine" }));

    // things that are not diary files
    Check("empty text is not recognised", Summary(fresh.ImportText("   ", 0)).Result == ImportSummary.Unrecognised);
    Check("plain prose is not recognised", Summary(fresh.ImportText("hello there", 0)).Result == ImportSummary.Unrecognised);
    Check("csv without diary columns is not recognised", Summary(fresh.ImportText("a,b\n1,2\n", 0)).Result == ImportSummary.Unrecognised);
    Check("broken json is not recognised", Summary(fresh.ImportText("{not json", 0)).Result == ImportSummary.Unrecognised);
    Check("a backup from a newer version is not recognised",
        Summary(fresh.ImportText("""{"format":"tus-backup","version":99,"entries":[],"checkIns":[]}""", 0)).Result == ImportSummary.Unrecognised);
    Check("a different json document is not recognised", Summary(fresh.ImportText("""{"hello":"world"}""", 0)).Result == ImportSummary.Unrecognised);
    Check("json with no format name is not recognised", Summary(fresh.ImportText("""{"version":1,"entries":[]}""", 0)).Result == ImportSummary.Unrecognised);
    Check("json with a format name but no version is not recognised", Summary(fresh.ImportText("""{"format":"tus-backup","entries":[]}""", 0)).Result == ImportSummary.Unrecognised);
    var gone = NewDir();
    var goneApi = new DiaryApi();
    goneApi.Open(gone);
    Directory.Delete(gone, recursive: true);
    Check("import reports a failed write", Summary(goneApi.ImportText(backup, 0)).Result == ImportSummary.WriteFailed);
}

// --- JNI bridge through a fake JNIEnv, incl. emoji (surrogate pairs)
unsafe
{
    var env = FakeJniEnv.Create();
    var dir = NewDir();
    var open = (delegate* unmanaged[Cdecl]<nint, nint, nint, byte>)&JniExports.Open;
    var list = (delegate* unmanaged[Cdecl]<nint, nint, nint>)&JniExports.ListEntries;
    var upsert = (delegate* unmanaged[Cdecl]<nint, nint, nint, byte>)&JniExports.Upsert;
    var delete = (delegate* unmanaged[Cdecl]<nint, nint, long, byte>)&JniExports.Delete;
    var csv = (delegate* unmanaged[Cdecl]<nint, nint, int, nint>)&JniExports.ExportCsv;
    var txt = (delegate* unmanaged[Cdecl]<nint, nint, int, nint>)&JniExports.ExportText;
    var saveMood = (delegate* unmanaged[Cdecl]<nint, nint, nint, byte>)&JniExports.SaveMood;
    var weekReport = (delegate* unmanaged[Cdecl]<nint, nint, nint, nint>)&JniExports.GetWeekReport;
    var backupExport = (delegate* unmanaged[Cdecl]<nint, nint, nint>)&JniExports.ExportBackup;
    var docxExport = (delegate* unmanaged[Cdecl]<nint, nint, int, nint>)&JniExports.ExportDocx;
    var importText = (delegate* unmanaged[Cdecl]<nint, nint, nint, int, nint>)&JniExports.ImportText;

    Check("jni open", open(env, 0, FakeJniEnv.ToJava(dir)) == 1);
    const string Emoji = "Felt 😟 about the “meeting” — 日本語";
    var json = JsonSerializer.Serialize(
        new DiaryEntry { Id = 9, CreatedAt = Jan1, Situation = Emoji, UtcOffsetMinutes = 0 },
        DiaryJson.Default.DiaryEntry);
    Check("jni upsert", upsert(env, 0, FakeJniEnv.ToJava(json)) == 1);
    var listed = FakeJniEnv.FromJava(list(env, 0));
    Check("jni list round-trips emoji", JsonSerializer.Deserialize(listed, DiaryJson.Default.ListDiaryEntry)!.Single().Situation == Emoji);
    Check("jni csv has emoji", FakeJniEnv.FromJava(csv(env, 0, 0)).Contains(Emoji, StringComparison.Ordinal));
    Check("jni text has emoji", FakeJniEnv.FromJava(txt(env, 0, 0)).Contains(Emoji, StringComparison.Ordinal));
    Check("jni upsert of bad json fails safely", upsert(env, 0, FakeJniEnv.ToJava("{bad")) == 0);
    Check("jni delete", delete(env, 0, 9) == 1 && FakeJniEnv.FromJava(list(env, 0)) == "[]");

    var moodJson = """{"date":"2026-12-09","emotion":"joy","level":3,"savedAt":1}""";
    Check("jni save mood", saveMood(env, 0, FakeJniEnv.ToJava(moodJson)) == 1);
    var week = JsonSerializer.Deserialize(
        FakeJniEnv.FromJava(weekReport(env, 0, FakeJniEnv.ToJava("2026-12-09"))),
        DiaryJson.Default.WeekReport)!;
    Check("jni week report", week.CheckedIn == 1 && week.Days[6] is { Emotion: "joy", Level: 3 });
    Check("jni bad mood json fails safely", saveMood(env, 0, FakeJniEnv.ToJava("{bad")) == 0);
    Check("jni bad report date returns null", weekReport(env, 0, FakeJniEnv.ToJava("nope")) == 0);

    var backupJson = FakeJniEnv.FromJava(backupExport(env, 0));
    Check("jni backup has the check-in", backupJson.Contains("\"emotion\":\"joy\"", StringComparison.Ordinal));
    var docx = Convert.FromBase64String(FakeJniEnv.FromJava(docxExport(env, 0, 0)));
    Check("jni docx is a zip", docx.Length > 4 && docx[0] == (byte)'P' && docx[1] == (byte)'K');
    var other = NewDir();
    Check("jni open second folder", open(env, 0, FakeJniEnv.ToJava(other)) == 1);
    var summaryJson = FakeJniEnv.FromJava(importText(env, 0, FakeJniEnv.ToJava(backupJson), 0));
    Check("jni import reports what it added",
        JsonSerializer.Deserialize(summaryJson, DiaryJson.Default.ImportSummary) is { Result: ImportSummary.Ok, CheckInsAdded: 1 });
    Check("jni import of junk reports unrecognised",
        JsonSerializer.Deserialize(FakeJniEnv.FromJava(importText(env, 0, FakeJniEnv.ToJava("nope"), 0)), DiaryJson.Default.ImportSummary)!.Result == ImportSummary.Unrecognised);
}

Console.WriteLine(failures == 0 ? "ALL PASSED" : $"{failures} FAILED");
return failures;
