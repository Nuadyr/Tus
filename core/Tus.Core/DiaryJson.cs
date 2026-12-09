using System.Text.Json;
using System.Text.Json.Serialization;

namespace Tus.Core;

/// <summary>Source-generated JSON (no reflection, so it is safe under NativeAOT). Same camelCase keys as the original app.</summary>
[JsonSourceGenerationOptions(
    PropertyNamingPolicy = JsonKnownNamingPolicy.CamelCase,
    DefaultIgnoreCondition = JsonIgnoreCondition.WhenWritingNull)]
[JsonSerializable(typeof(DiaryEntry))]
[JsonSerializable(typeof(List<DiaryEntry>))]
public partial class DiaryJson : JsonSerializerContext
{
}
