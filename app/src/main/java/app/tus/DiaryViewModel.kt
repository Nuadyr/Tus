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

    /** Adds or replaces an entry. Returns false if the core could not write it to disk. */
    fun upsert(entry: DiaryEntry): Boolean = NativeCore.upsert(entry).also { if (it) refresh() }

    fun delete(id: Long): Boolean = NativeCore.delete(id).also { if (it) refresh() }

    private fun refresh() {
        entries = NativeCore.listEntries()
    }
}
