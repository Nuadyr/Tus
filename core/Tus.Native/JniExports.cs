using System.Runtime.CompilerServices;
using System.Runtime.InteropServices;
using Tus.Core;

namespace Tus.Native;

/// <summary>
/// JNI entry points for app.tus.NativeCore. Names follow Java_{package}_{class}_{method};
/// exceptions must never cross this boundary, so every export catches and returns a failure value.
/// </summary>
public static unsafe class JniExports
{
    private static readonly DiaryApi Api = new();

    [UnmanagedCallersOnly(EntryPoint = "Java_app_tus_NativeCore_open", CallConvs = [typeof(CallConvCdecl)])]
    public static byte Open(nint env, nint clazz, nint directory) =>
        Guard(() => Api.Open(Jni.ReadString(env, directory)));

    [UnmanagedCallersOnly(EntryPoint = "Java_app_tus_NativeCore_nativeListEntries", CallConvs = [typeof(CallConvCdecl)])]
    public static nint ListEntries(nint env, nint clazz) =>
        GuardString(env, Api.ListJson);

    [UnmanagedCallersOnly(EntryPoint = "Java_app_tus_NativeCore_nativeUpsert", CallConvs = [typeof(CallConvCdecl)])]
    public static byte Upsert(nint env, nint clazz, nint entryJson) =>
        Guard(() => Api.UpsertJson(Jni.ReadString(env, entryJson)));

    [UnmanagedCallersOnly(EntryPoint = "Java_app_tus_NativeCore_delete", CallConvs = [typeof(CallConvCdecl)])]
    public static byte Delete(nint env, nint clazz, long id) =>
        Guard(() => Api.Delete(id));

    [UnmanagedCallersOnly(EntryPoint = "Java_app_tus_NativeCore_exportCsv", CallConvs = [typeof(CallConvCdecl)])]
    public static nint ExportCsv(nint env, nint clazz, int fallbackOffsetMinutes) =>
        GuardString(env, () => Api.ExportCsv(fallbackOffsetMinutes));

    [UnmanagedCallersOnly(EntryPoint = "Java_app_tus_NativeCore_exportText", CallConvs = [typeof(CallConvCdecl)])]
    public static nint ExportText(nint env, nint clazz, int fallbackOffsetMinutes) =>
        GuardString(env, () => Api.ExportText(fallbackOffsetMinutes));

    [UnmanagedCallersOnly(EntryPoint = "Java_app_tus_NativeCore_exportBackup", CallConvs = [typeof(CallConvCdecl)])]
    public static nint ExportBackup(nint env, nint clazz) =>
        GuardString(env, Api.ExportBackupJson);

    [UnmanagedCallersOnly(EntryPoint = "Java_app_tus_NativeCore_nativeExportDocx", CallConvs = [typeof(CallConvCdecl)])]
    public static nint ExportDocx(nint env, nint clazz, int fallbackOffsetMinutes) =>
        GuardString(env, () => Api.ExportDocxBase64(fallbackOffsetMinutes));

    [UnmanagedCallersOnly(EntryPoint = "Java_app_tus_NativeCore_nativeImport", CallConvs = [typeof(CallConvCdecl)])]
    public static nint ImportText(nint env, nint clazz, nint text, int fallbackOffsetMinutes) =>
        GuardString(env, () => Api.ImportText(Jni.ReadString(env, text), fallbackOffsetMinutes));

    [UnmanagedCallersOnly(EntryPoint = "Java_app_tus_NativeCore_nativeSaveMood", CallConvs = [typeof(CallConvCdecl)])]
    public static byte SaveMood(nint env, nint clazz, nint moodJson) =>
        Guard(() => Api.SaveMoodJson(Jni.ReadString(env, moodJson)));

    [UnmanagedCallersOnly(EntryPoint = "Java_app_tus_NativeCore_nativeWeekReport", CallConvs = [typeof(CallConvCdecl)])]
    public static nint GetWeekReport(nint env, nint clazz, nint today) =>
        GuardString(env, () => Api.WeekReportJson(Jni.ReadString(env, today)));

    private static byte Guard(Func<bool> action)
    {
        try
        {
            return action() ? Jni.True : Jni.False;
        }
        catch (Exception)
        {
            return Jni.False;
        }
    }

    /// <summary>Returns a Java string, or null (0) on failure.</summary>
    private static nint GuardString(nint env, Func<string> action)
    {
        try
        {
            return Jni.NewString(env, action());
        }
        catch (Exception)
        {
            return 0;
        }
    }
}
