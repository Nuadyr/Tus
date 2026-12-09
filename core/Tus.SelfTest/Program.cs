using System.Text.Json;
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
        "\uFEFF\"Date\",\"Situation / Trigger\",\"Automatic thought(s)\",\"Belief in thoughts (%)\",\"Feelings\",\"Feeling intensity (%)\",\"Response\"\r\n" +
        "\"2026-01-01 13:00\",\"early\",\"t1\",\"80\",\"f1\",\"20\",\"r1\"\r\n" +
        "\"2026-01-01 13:00\",\"late, \"\"quoted\"\"\nline\",\"t2\",\"50\",\"f2\",\"50\",\"\"\r\n";
    // entry 1 has no offset -> fallback +60 -> 13:00; entry 2 is 1h later but offset 0 -> 13:00
    Check("csv exact", csv == expected);
    var text = DiaryExporter.ToPlainText(entries, 0);
    Check("text oldest first, blanks as dash",
        text.StartsWith("2026-01-01 12:00\n\nSituation / trigger:\nearly", StringComparison.Ordinal)
        && text.Contains("\n----------------------------------------\n\n", StringComparison.Ordinal)
        && text.Contains("Response:\n-\n", StringComparison.Ordinal)
        && text.Contains("(belief 80%)", StringComparison.Ordinal));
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
}

Console.WriteLine(failures == 0 ? "ALL PASSED" : $"{failures} FAILED");
return failures;
