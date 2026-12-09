using System.Runtime.CompilerServices;
using System.Runtime.InteropServices;

namespace Tus.SelfTest;

/// <summary>A stand-in JNIEnv implementing only the four string calls the bridge uses.</summary>
internal static unsafe class FakeJniEnv
{
    private const int TableSlots = 256;
    private const int NewStringSlot = 163;
    private const int GetStringLengthSlot = 164;
    private const int GetStringCharsSlot = 165;
    private const int ReleaseStringCharsSlot = 166;

    public static nint Create()
    {
        var table = (nint*)NativeMemory.AllocZeroed((nuint)TableSlots, (nuint)sizeof(nint));
        table[NewStringSlot] = (nint)(delegate* unmanaged[Cdecl]<nint, char*, int, nint>)&NewString;
        table[GetStringLengthSlot] = (nint)(delegate* unmanaged[Cdecl]<nint, nint, int>)&GetStringLength;
        table[GetStringCharsSlot] = (nint)(delegate* unmanaged[Cdecl]<nint, nint, byte*, char*>)&GetStringChars;
        table[ReleaseStringCharsSlot] = (nint)(delegate* unmanaged[Cdecl]<nint, nint, char*, void>)&ReleaseStringChars;
        var env = (nint*)NativeMemory.Alloc((nuint)sizeof(nint));
        *env = (nint)table;
        return (nint)env;
    }

    public static nint ToJava(string s) => GCHandle.ToIntPtr(GCHandle.Alloc(s));

    public static string FromJava(nint handle) => (string)GCHandle.FromIntPtr(handle).Target!;

    [UnmanagedCallersOnly(CallConvs = [typeof(CallConvCdecl)])]
    private static nint NewString(nint env, char* chars, int length) => ToJava(new string(chars, 0, length));

    [UnmanagedCallersOnly(CallConvs = [typeof(CallConvCdecl)])]
    private static int GetStringLength(nint env, nint handle) => FromJava(handle).Length;

    [UnmanagedCallersOnly(CallConvs = [typeof(CallConvCdecl)])]
    private static char* GetStringChars(nint env, nint handle, byte* isCopy)
    {
        var s = FromJava(handle);
        var copy = (char*)NativeMemory.Alloc((nuint)(s.Length + 1), sizeof(char));
        s.AsSpan().CopyTo(new Span<char>(copy, s.Length));
        copy[s.Length] = '\0';
        return copy;
    }

    [UnmanagedCallersOnly(CallConvs = [typeof(CallConvCdecl)])]
    private static void ReleaseStringChars(nint env, nint handle, char* chars) => NativeMemory.Free(chars);
}
