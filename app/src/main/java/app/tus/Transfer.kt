package app.tus

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

private const val TAG = "Transfer"
private const val MIME_CSV = "text/csv"
private const val MIME_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
private const val MIME_JSON = "application/json"
private const val ANY_FILE = "*/*"
private const val MAX_IMPORT_BYTES = 10 * 1024 * 1024
private const val READ_BUFFER_BYTES = 16 * 1024

/** The four file actions in the menu. Each one opens the system file picker; [rememberTransfer] does the work. */
class Transfer(
    val exportCsv: () -> Unit,
    val exportDocx: () -> Unit,
    val backup: () -> Unit,
    val importFile: () -> Unit,
)

/**
 * Wires the menu's export and import actions to the system file pickers, so the app still needs no storage
 * permission. Exports are named with today's date. Import merges into the diary and never overwrites anything.
 */
@Composable
fun rememberTransfer(
    vm: DiaryViewModel,
    notify: (String) -> Unit,
): Transfer {
    val context = LocalContext.current

    val csvLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(MIME_CSV)) { uri ->
            saveTo(context, uri, notify, "Diary exported as CSV") {
                NativeCore.exportCsv(utcOffsetMinutesAt())?.toByteArray(Charsets.UTF_8)
            }
        }
    val docxLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(MIME_DOCX)) { uri ->
            saveTo(context, uri, notify, "Diary exported as a Word document") {
                NativeCore.exportDocx(utcOffsetMinutesAt())
            }
        }
    val backupLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(MIME_JSON)) { uri ->
            saveTo(context, uri, notify, "Backup saved") {
                NativeCore.exportBackup()?.toByteArray(Charsets.UTF_8)
            }
        }
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) notify(importFrom(context, vm, uri))
        }

    return Transfer(
        exportCsv = { csvLauncher.launch(context.getString(R.string.export_file_name, todayIso())) },
        exportDocx = { docxLauncher.launch(context.getString(R.string.export_docx_file_name, todayIso())) },
        backup = { backupLauncher.launch(context.getString(R.string.backup_file_name, todayIso())) },
        importFile = { importLauncher.launch(arrayOf(ANY_FILE)) },
    )
}

private fun saveTo(
    context: Context,
    uri: Uri?,
    notify: (String) -> Unit,
    done: String,
    build: () -> ByteArray?,
) {
    if (uri == null) return
    val ok =
        runCatching {
            val bytes = build() ?: error("Core produced no data")
            context.contentResolver.openOutputStream(uri, "wt")?.use { out -> out.write(bytes) }
                ?: error("Could not open file")
        }.onFailure { Log.e(TAG, "Export failed", it) }.isSuccess
    notify(if (ok) done else "Couldn't export the diary. Try again.")
}

/** Reads the chosen file, merges it into the diary and returns the message to show. */
private fun importFrom(
    context: Context,
    vm: DiaryViewModel,
    uri: Uri,
): String {
    val bytes = readFile(context, uri)
    return when {
        bytes == null -> "Couldn't read that file. Try again."
        bytes.size > MAX_IMPORT_BYTES -> "That file is too large to import."
        else -> importMessage(vm.importText(String(bytes, Charsets.UTF_8), utcOffsetMinutesAt()))
    }
}

private fun readFile(
    context: Context,
    uri: Uri,
): ByteArray? =
    try {
        context.contentResolver.openInputStream(uri)?.use(::readCapped)
    } catch (e: IOException) {
        Log.e(TAG, "Import read failed", e)
        null
    } catch (e: SecurityException) {
        Log.e(TAG, "Import file not readable", e)
        null
    }

/** Reads at most one byte more than the limit, so a huge file is noticed without loading all of it. */
private fun readCapped(input: InputStream): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(READ_BUFFER_BYTES)
    while (out.size() <= MAX_IMPORT_BYTES) {
        val read = input.read(buffer)
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

private fun importMessage(summary: ImportSummary?): String {
    val nothingNew = summary != null && summary.entriesAdded + summary.checkInsAdded + summary.unreadable == 0
    return when {
        summary == null -> "Couldn't import that file. Try again."
        summary.result == IMPORT_UNRECOGNISED -> "That doesn't look like a Tus export or backup."
        summary.result != IMPORT_OK -> "Couldn't save the imported data. Try again."
        nothingNew -> "Nothing new to import. Everything in that file is already here."
        else -> importedText(summary)
    }
}

private fun importedText(s: ImportSummary): String {
    val added =
        listOfNotNull(
            count(s.entriesAdded, "entry", "entries"),
            count(s.checkInsAdded, "check-in", "check-ins"),
        ).joinToString(" and ")
    val left =
        listOfNotNull(
            (s.entriesSkipped + s.checkInsSkipped).takeIf { it > 0 }?.let { "$it already here" },
            s.unreadable.takeIf { it > 0 }?.let { "$it couldn't be read" },
        ).joinToString(", ")
    val head = if (added.isEmpty()) "Nothing imported" else "Imported $added"
    return if (left.isEmpty()) "$head." else "$head. $left."
}

private fun count(
    n: Int,
    one: String,
    many: String,
): String? = if (n == 0) null else "$n ${if (n == 1) one else many}"
