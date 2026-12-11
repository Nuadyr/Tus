package app.tus

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel

class DiaryViewModel(
    app: Application,
) : AndroidViewModel(app) {
    init {
        check(NativeCore.open(app.filesDir.absolutePath)) { "C# core could not open the diary folder" }
    }

    var entries: List<DiaryEntry> by mutableStateOf(NativeCore.listEntries())
        private set

    /** Today as yyyy-MM-dd. Kept as state so the week strip and the check-in move on when the date changes. */
    var today: String by mutableStateOf(todayIso())
        private set

    var week: WeekReport? by mutableStateOf(NativeCore.weekReport(today))
        private set

    private var skippedDay: String? by mutableStateOf<String?>(null)

    /** True on the first open of a day, until the person checks in or skips. Never blocks if the core failed. */
    val needsCheckIn: Boolean
        get() = week?.checkedInToday == false && skippedDay != today

    /** Adds or replaces an entry. Returns false if the core could not write it to disk. */
    fun upsert(entry: DiaryEntry): Boolean = NativeCore.upsert(entry).also { if (it) refresh() }

    fun delete(id: Long): Boolean = NativeCore.delete(id).also { if (it) refresh() }

    /** Merges a CSV or JSON backup into the diary. Null if the core failed; the lists are refreshed either way. */
    fun importText(
        text: String,
        fallbackOffsetMinutes: Int,
    ): ImportSummary? =
        NativeCore.importText(text, fallbackOffsetMinutes).also {
            refresh()
            refreshWeek()
        }

    fun saveMood(
        emotion: Emotion,
        level: Int,
    ): Boolean = NativeCore.saveMood(today, emotion.id, level).also { if (it) refreshWeek() }

    fun skipToday() {
        skippedDay = today
    }

    /** Call when the app comes back to the screen: a new calendar day means a new check-in. */
    fun refreshDay() {
        val now = todayIso()
        if (now != today) {
            today = now
            refreshWeek()
        }
    }

    private fun refreshWeek() {
        week = NativeCore.weekReport(today)
    }

    private fun refresh() {
        entries = NativeCore.listEntries()
    }
}
