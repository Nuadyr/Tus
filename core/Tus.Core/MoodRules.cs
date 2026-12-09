using System.Globalization;

namespace Tus.Core;

/// <summary>Validation and date handling shared by the mood store, service and report.</summary>
public static class MoodRules
{
    public const string DateFormat = "yyyy-MM-dd";

    public static bool TryParseDate(string? text, out DateOnly date) =>
        DateOnly.TryParseExact(text, DateFormat, CultureInfo.InvariantCulture, DateTimeStyles.None, out date);

    public static DateOnly ParseDate(string text) =>
        TryParseDate(text, out var date)
            ? date
            : throw new ArgumentException($"Not a {DateFormat} date.", nameof(text));

    public static string FormatDate(DateOnly date) => date.ToString(DateFormat, CultureInfo.InvariantCulture);

    /// <summary>Returns the cleaned-up mood, or null if its date or emotion is not valid.</summary>
    public static MoodEntry? Normalise(MoodEntry mood)
    {
        if (!TryParseDate(mood.Date, out var date))
        {
            return null;
        }

        var emotion = mood.Emotion.Trim().ToLowerInvariant();
        if (!Emotions.IsKnown(emotion))
        {
            return null;
        }

        return mood with
        {
            Date = FormatDate(date),
            Emotion = emotion,
            Level = Math.Clamp(mood.Level, MoodScale.Min, MoodScale.Max),
        };
    }
}
