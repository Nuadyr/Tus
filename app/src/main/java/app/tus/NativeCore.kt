package app.tus

import android.util.Base64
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

    /** A JSON backup of every entry and check-in, or null if the core failed. */
    @JvmStatic
    external fun exportBackup(): String?

    @JvmStatic
    private external fun nativeExportDocx(fallbackOffsetMinutes: Int): String?

    @JvmStatic
    private external fun nativeImport(
        text: String,
        fallbackOffsetMinutes: Int,
    ): String?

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

    /** The Word (.docx) file, or null if the core failed. The core hands it over as base64 text. */
    fun exportDocx(fallbackOffsetMinutes: Int): ByteArray? {
        val base64 = nativeExportDocx(fallbackOffsetMinutes) ?: return null
        return try {
            Base64.decode(base64, Base64.DEFAULT)
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "Core returned unreadable Word data", e)
            null
        }
    }

    /**
     * Merges a JSON backup or a CSV into the diary without overwriting anything already there.
     * Null if the core failed; [ImportSummary.result] says whether the text was recognised and saved.
     */
    fun importText(
        text: String,
        fallbackOffsetMinutes: Int,
    ): ImportSummary? {
        val json = nativeImport(text, fallbackOffsetMinutes)
        if (json == null) {
            Log.e(TAG, "Core returned no import summary")
            return null
        }
        return try {
            JSONObject(json).toImportSummary()
        } catch (e: JSONException) {
            Log.e(TAG, "Core returned an unreadable import summary", e)
            null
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

private fun JSONObject.toImportSummary(): ImportSummary =
    ImportSummary(
        result = optString("result", IMPORT_OK),
        entriesAdded = optInt("entriesAdded", 0),
        entriesSkipped = optInt("entriesSkipped", 0),
        checkInsAdded = optInt("checkInsAdded", 0),
        checkInsSkipped = optInt("checkInsSkipped", 0),
        unreadable = optInt("unreadable", 0),
    )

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
        .put("brainAreas", JSONArray(brainAreas))
        .put("physicalReactions", JSONArray(physicalReactions))
        .put("physicalOther", physicalOther)
        .put("beforeTrigger", beforeTrigger)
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
        brainAreas = stringList("brainAreas"),
        physicalReactions = stringList("physicalReactions"),
        physicalOther = optString("physicalOther", ""),
        beforeTrigger = optString("beforeTrigger", ""),
    )

private fun JSONObject.stringList(name: String): List<String> {
    val array = optJSONArray(name) ?: return emptyList()
    return List(array.length()) { i -> array.optString(i, "") }.filter { it.isNotEmpty() }
}
