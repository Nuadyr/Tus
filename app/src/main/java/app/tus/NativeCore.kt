package app.tus

import android.util.Log
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val TAG = "NativeCore"
private const val LIBRARY = "tuscore"

/**
 * Bridge to the C# core (core/Tus.Native, built with NativeAOT as libtuscore.so).
 * Data crosses the boundary as JSON strings; the C# side owns every rule about it.
 */
@Suppress("TooManyFunctions")
object NativeCore {
    init {
        System.loadLibrary(LIBRARY)
    }

    @JvmStatic
    external fun open(directory: String): Boolean

    @JvmStatic
    external fun delete(id: Long): Boolean

    /** CSV text, or null if the core failed. [fallbackOffsetMinutes] covers entries saved without an offset. */
    @JvmStatic
    external fun exportCsv(fallbackOffsetMinutes: Int): String?

    @JvmStatic
    external fun exportText(fallbackOffsetMinutes: Int): String?

    @JvmStatic
    private external fun nativeListEntries(): String?

    @JvmStatic
    private external fun nativeUpsert(entryJson: String): Boolean

    @JvmStatic
    private external fun nativeSaveMood(moodJson: String): Boolean

    @JvmStatic
    private external fun nativeWeekReport(today: String): String?

    fun listEntries(): List<DiaryEntry> {
        val json = nativeListEntries()
        if (json == null) {
            Log.e(TAG, "Core returned no entry list")
            return emptyList()
        }
        return try {
            val array = JSONArray(json)
            List(array.length()) { i -> array.getJSONObject(i).toEntry() }
        } catch (e: JSONException) {
            Log.e(TAG, "Core returned unreadable JSON", e)
            emptyList()
        }
    }

    fun upsert(entry: DiaryEntry): Boolean = nativeUpsert(entry.toJson().toString())

    /** Saves the check-in for [date] (yyyy-MM-dd), replacing any earlier one that day. */
    fun saveMood(
        date: String,
        emotion: String,
        level: Int,
    ): Boolean {
        val mood =
            JSONObject()
                .put("date", date)
                .put("emotion", emotion)
                .put("level", level)
                .put("savedAt", System.currentTimeMillis())
        return nativeSaveMood(mood.toString())
    }

    /** The seven days ending on [today] (yyyy-MM-dd), or null if the core failed. */
    fun weekReport(today: String): WeekReport? {
        val json = nativeWeekReport(today)
        if (json == null) {
            Log.e(TAG, "Core returned no week report")
            return null
        }
        return try {
            JSONObject(json).toWeekReport()
        } catch (e: JSONException) {
            Log.e(TAG, "Core returned an unreadable week report", e)
            null
        }
    }
}

private fun JSONObject.toWeekReport(): WeekReport {
    val days = getJSONArray("days")
    return WeekReport(
        days = List(days.length()) { i -> days.getJSONObject(i).toWeekDay() },
        checkedIn = optInt("checkedIn", 0),
        topEmotion = optString("topEmotion", "").ifEmpty { null },
        topEmotionDays = optInt("topEmotionDays", 0),
        averageLevel = if (has("averageLevel")) getDouble("averageLevel") else null,
    )
}

private fun JSONObject.toWeekDay(): WeekDay =
    WeekDay(
        date = getString("date"),
        emotion = optString("emotion", "").ifEmpty { null },
        level = optInt("level", 0),
    )

private fun DiaryEntry.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("createdAt", createdAt)
        .put("situation", situation)
        .put("thoughts", thoughts)
        .put("beliefPct", beliefPct)
        .put("feelings", feelings)
        .put("intensityPct", intensityPct)
        .put("response", response)
        .apply { utcOffsetMinutes?.let { put("utcOffsetMinutes", it) } }

private fun JSONObject.toEntry(): DiaryEntry =
    DiaryEntry(
        id = getLong("id"),
        createdAt = getLong("createdAt"),
        situation = optString("situation", ""),
        thoughts = optString("thoughts", ""),
        beliefPct = optInt("beliefPct", DEFAULT_PCT),
        feelings = optString("feelings", ""),
        intensityPct = optInt("intensityPct", DEFAULT_PCT),
        response = optString("response", ""),
        utcOffsetMinutes = if (isNull("utcOffsetMinutes")) null else getInt("utcOffsetMinutes"),
    )
