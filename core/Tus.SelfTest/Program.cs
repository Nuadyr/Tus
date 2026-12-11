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
        "\uFEFF\"Date\",\"Situation / Trigger\",\"Automatic thought(s)\",\"Belief in thoughts (%)\",\"Feelings\",\"Feeling intensity (%)\",\"Response\",\"Created (UTC)\"\r\n" +
        "\"2026-01-01 13:00\",\"early\",\"t1\",\"80\",\"f1\",\"20\",\"r1\",\"2026-01-01T12:00:00.000Z\"\r\n" +
        "\"2026-01-01 13:00\",\"late, \"\"quoted\"\"\nline\",\"t2\",\"50\",\"f2\",\"50\",\"\",\"2026-01-01T13:00:00.000Z\"\r\n";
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
        rows[0].Descendants(w + "tblHeader").Any() && rows[0].Descendants(w + "b").Count() == 7);
    Check("docx header text", CellText(rows[0], 0) == "Date" && CellText(rows[0], 6) == "Response" && rows[0].Elements(w + "tc").Count() == 7);
    Check("docx rows oldest first", CellText(rows[1], 1) == "early" && CellText(rows[1], 3) == "80" && CellText(rows[2], 0) == "2026-01-01 13:00");
    Check("docx escapes, keeps breaks and tabs", CellText(rows[2], 1) == "a & b <c>\nsecond line\ttabbed");
    Check("docx drops control characters, keeps emoji", CellText(rows[2], 2) == "bell gone 😟");
    Check("docx grid matches the cells", body.Element(w + "tbl")!.Element(w + "tblGrid")!.Elements(w + "gridCol").Count() == 7);
    Check("docx is the same every time for the same input",
        bytes.SequenceEqual(DiaryDocx.Build(entries, 0, new DateTimeOffset(2026, 12, 10, 8, 30, 0, TimeSpan.Zero))));
    File.WriteAllBytes(Path.Combine(Path.GetTempPath(), "tus-selftest-sample.docx"), bytes);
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
