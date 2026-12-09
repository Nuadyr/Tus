namespace Tus.Native;

/// <summary>
/// Minimal JNI string marshalling through the JNIEnv function table.
/// Uses the UTF-16 calls (not the *UTF ones) because JNI's "modified UTF-8" mangles emoji.
/// </summary>
internal static unsafe class Jni
{
    // Slot numbers in the JNINativeInterface table (see jni.h).
    private const int NewStringSlot = 163;
    private const int GetStringLengthSlot = 164;
    private const int GetStringCharsSlot = 165;
    private const int ReleaseStringCharsSlot = 166;

    public const byte True = 1;
    public const byte False = 0;

    public static string ReadString(nint env, nint jstring)
    {
        var table = *(nint**)env;
        var getLength = (delegate* unmanaged[Cdecl]<nint, nint, int>)table[GetStringLengthSlot];
        var getChars = (delegate* unmanaged[Cdecl]<nint, nint, byte*, char*>)table[GetStringCharsSlot];
        var release = (delegate* unmanaged[Cdecl]<nint, nint, char*, void>)table[ReleaseStringCharsSlot];

        var length = getLength(env, jstring);
        var chars = getChars(env, jstring, null);
        if (chars == null)
        {
            throw new InvalidOperationException("JNI GetStringChars returned null.");
        }

        try
        {
            return new string(chars, 0, length);
        }
        finally
        {
            release(env, jstring, chars);
        }
    }

    public static nint NewString(nint env, string value)
    {
        var table = *(nint**)env;
        var newString = (delegate* unmanaged[Cdecl]<nint, char*, int, nint>)table[NewStringSlot];
        fixed (char* chars = value)
        {
            return newString(env, chars, value.Length);
        }
    }
}
