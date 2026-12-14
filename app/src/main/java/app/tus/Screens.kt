@file:OptIn(ExperimentalMaterial3Api::class)

package app.tus

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch

private const val NEW_ENTRY = 0L
private const val MAX_SHARE_TEXT_CHARS = 200_000
private const val WEEK_ITEM_KEY = "week"
private const val EMPTY_ITEM_KEY = "empty"
private const val OTHER_FIELD_MIN_LINES = 2

@Composable
fun DiaryApp(vm: DiaryViewModel = viewModel()) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notify: (String) -> Unit = { message -> scope.launch { snackbar.showSnackbar(message) } }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var checkInOpen by rememberSaveable { mutableStateOf(false) }

    val transfer = rememberTransfer(vm, notify)

    val id = editingId
    when {
        id != null -> {
            EntryEditorScreen(
                existing = vm.entries.firstOrNull { it.id == id },
                snackbar = snackbar,
                onSave = { entry ->
                    if (vm.upsert(entry)) editingId = null else notify("Couldn't save this entry. Try again.")
                },
                onDelete = {
                    if (!vm.delete(id)) notify("Couldn't delete this entry. Try again.")
                    editingId = null
                },
                onClose = { editingId = null },
            )
        }

        vm.needsCheckIn || checkInOpen -> {
            CheckInScreen(
                existing = vm.week?.days?.lastOrNull(),
                snackbar = snackbar,
                onSave = { emotion, level ->
                    val saved = vm.saveMood(emotion, level)
                    if (saved) checkInOpen = false else notify("Couldn't save your check-in. Try again.")
                },
                onSkip = {
                    vm.skipToday()
                    checkInOpen = false
                },
            )
        }

        else -> {
            EntryListScreen(
                entries = vm.entries,
                week = vm.week,
                snackbar = snackbar,
                onNew = { editingId = NEW_ENTRY },
                onOpen = { editingId = it.id },
                onEditToday = { checkInOpen = true },
                transfer = transfer,
                onShareText = {
                    val text = NativeCore.exportText(utcOffsetMinutesAt())
                    when {
                        text == null -> {
                            notify("Couldn't build the text export. Try again.")
                        }

                        text.length > MAX_SHARE_TEXT_CHARS -> {
                            notify("Too long to share as text. Use Export as CSV.")
                        }

                        else -> {
                            val subject =
                                context.getString(
                                    R.string.share_subject,
                                    context.getString(R.string.app_name),
                                )
                            val send =
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, subject)
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                            context.startActivity(Intent.createChooser(send, "Share diary"))
                        }
                    }
                },
            )
        }
    }
}

// ---------------------------------------------------------------- list

@Composable
private fun EntryListScreen(
    entries: List<DiaryEntry>,
    week: WeekReport?,
    snackbar: SnackbarHostState,
    onNew: () -> Unit,
    onOpen: (DiaryEntry) -> Unit,
    onEditToday: () -> Unit,
    transfer: Transfer,
    onShareText: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TusTopBar(
                title = stringResource(R.string.app_name),
                actions = {
                    Box {
                        TusBarIconButton(R.drawable.tus_ic_more, "More options") { menuOpen = true }
                        TusMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                            TusMenuItem(
                                text = "Export as CSV",
                                icon = R.drawable.tus_ic_download,
                                enabled = entries.isNotEmpty(),
                                onClick = {
                                    menuOpen = false
                                    transfer.exportCsv()
                                },
                            )
                            TusMenuItem(
                                text = "Export as Word",
                                icon = R.drawable.tus_ic_download,
                                enabled = entries.isNotEmpty(),
                                onClick = {
                                    menuOpen = false
                                    transfer.exportDocx()
                                },
                            )
                            TusMenuItem(
                                text = "Back up as JSON",
                                icon = R.drawable.tus_ic_download,
                                onClick = {
                                    menuOpen = false
                                    transfer.backup()
                                },
                            )
                            TusMenuItem(
                                text = "Share as text",
                                icon = R.drawable.tus_ic_share,
                                enabled = entries.isNotEmpty(),
                                onClick = {
                                    menuOpen = false
                                    onShareText()
                                },
                            )
                            TusMenuItem(
                                text = "Import from file",
                                icon = R.drawable.tus_ic_upload,
                                onClick = {
                                    menuOpen = false
                                    transfer.importFile()
                                },
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { TusSnackbarHost(snackbar) },
        floatingActionButton = { TusFab(R.drawable.tus_ic_plus, "New entry", onNew) },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (week != null) {
                item(key = WEEK_ITEM_KEY) { WeekStrip(week, onEditToday) }
            }
            if (entries.isEmpty()) {
                item(key = EMPTY_ITEM_KEY) { NoEntriesMessage() }
            } else {
                items(entries, key = { it.id }) { entry ->
                    EntryCard(entry, onClick = { onOpen(entry) })
                }
            }
        }
    }
}

@Composable
private fun NoEntriesMessage() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "No entries yet",
            style = MaterialTheme.typography.titleMedium,
            color = LocalTusColors.current.heading,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Tap the plus button to record a situation, the thoughts it triggered, " +
                "how you felt and what you did.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun EntryCard(
    entry: DiaryEntry,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val shape = MaterialTheme.shapes.medium
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().tusFocusRing(source, shape, scheme.primary),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = scheme.surface, contentColor = scheme.onSurface),
        border = BorderStroke(1.dp, scheme.outlineVariant),
        interactionSource = source,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                formatDate(entry.createdAt),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
            CardSection("Situation / trigger", entry.situation)
            CardSection("Automatic thought(s)", entry.thoughts, "Belief", entry.beliefPct)
            CardSection("Feelings", entry.feelings, "Intensity", entry.intensityPct)
            CardSection("Response", entry.response)
            CardSection("Brain activity", choiceLabels(entry.brainAreas, BrainArea.entries))
            CardSection("Physical reactions", physicalSummary(entry))
            CardSection("Before the trigger (previous 30 minutes)", entry.beforeTrigger)
        }
    }
}

@Composable
private fun CardSection(
    title: String,
    body: String,
    meterLabel: String? = null,
    meterPct: Int = 0,
) {
    if (body.isBlank()) return
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = LocalTusColors.current.heading)
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
        if (meterLabel != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "$meterLabel $meterPct%",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                PctBar(meterPct, Modifier.weight(1f))
            }
        }
    }
}

// ---------------------------------------------------------------- editor

@Composable
private fun EntryEditorScreen(
    existing: DiaryEntry?,
    snackbar: SnackbarHostState,
    onSave: (DiaryEntry) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    val key = existing?.id ?: NEW_ENTRY
    var situation by rememberSaveable(key) { mutableStateOf(existing?.situation ?: "") }
    var thoughts by rememberSaveable(key) { mutableStateOf(existing?.thoughts ?: "") }
    var belief by rememberSaveable(key) { mutableStateOf(existing?.beliefPct ?: DEFAULT_PCT) }
    var feelings by rememberSaveable(key) { mutableStateOf(existing?.feelings ?: "") }
    var intensity by rememberSaveable(key) { mutableStateOf(existing?.intensityPct ?: DEFAULT_PCT) }
    var response by rememberSaveable(key) { mutableStateOf(existing?.response ?: "") }
    var brainAreas by rememberSaveable(key) { mutableStateOf(existing?.brainAreas.orEmpty()) }
    var reactions by rememberSaveable(key) { mutableStateOf(existing?.physicalReactions.orEmpty()) }
    var physicalOther by rememberSaveable(key) { mutableStateOf(existing?.physicalOther ?: "") }
    var beforeTrigger by rememberSaveable(key) { mutableStateOf(existing?.beforeTrigger ?: "") }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var step by rememberSaveable(key) { mutableStateOf(EntryStep.Situation) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    val dirty =
        situation != (existing?.situation ?: "") ||
            thoughts != (existing?.thoughts ?: "") ||
            belief != (existing?.beliefPct ?: DEFAULT_PCT) ||
            feelings != (existing?.feelings ?: "") ||
            intensity != (existing?.intensityPct ?: DEFAULT_PCT) ||
            response != (existing?.response ?: "") ||
            brainAreas.toSet() != existing?.brainAreas.orEmpty().toSet() ||
            reactions.toSet() != existing?.physicalReactions.orEmpty().toSet() ||
            physicalOther != (existing?.physicalOther ?: "") ||
            beforeTrigger != (existing?.beforeTrigger ?: "")
    val canSave =
        listOf(situation, thoughts, feelings, response, physicalOther, beforeTrigger).any { it.isNotBlank() } ||
            brainAreas.isNotEmpty() ||
            reactions.isNotEmpty()

    fun attemptClose() {
        if (dirty) confirmDiscard = true else onClose()
    }

    fun save() {
        val now = System.currentTimeMillis()
        onSave(
            DiaryEntry(
                id = existing?.id ?: now,
                createdAt = existing?.createdAt ?: now,
                situation = situation.trim(),
                thoughts = thoughts.trim(),
                beliefPct = belief,
                feelings = feelings.trim(),
                intensityPct = intensity,
                response = response.trim(),
                utcOffsetMinutes = existing?.utcOffsetMinutes ?: utcOffsetMinutesAt(now),
                brainAreas = brainAreas,
                physicalReactions = reactions,
                physicalOther = physicalOther.trim(),
                beforeTrigger = beforeTrigger.trim(),
            ),
        )
    }

    BackHandler {
        if (step == EntryStep.entries.first()) attemptClose() else step = EntryStep.entries[step.ordinal - 1]
    }

    Scaffold(
        topBar = {
            TusTopBar(
                title = if (existing == null) "New entry" else "Edit entry",
                navigation = { TusBarIconButton(R.drawable.tus_ic_arrow_left, "Back") { attemptClose() } },
                actions = {
                    if (existing != null) {
                        TusBarIconButton(R.drawable.tus_ic_delete, "Delete entry") { confirmDelete = true }
                    }
                    if (existing != null) {
                        TusBarTextButton(text = "Save", enabled = canSave, onClick = { save() })
                    }
                },
            )
        },
        snackbarHost = { TusSnackbarHost(snackbar) },
    ) { inner ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(inner)
                .consumeWindowInsets(inner)
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            StepProgress(step)
            key(step) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (step) {
                        EntryStep.Situation -> {
                            TusTextField(
                                label = "Situation / trigger",
                                hint = "What happened? Where were you? Who were you with?",
                                value = situation,
                                onChange = { situation = it },
                            )
                        }

                        EntryStep.Thoughts -> {
                            TusTextField(
                                label = "Automatic thought(s)",
                                hint = "What thoughts about the situation popped into your head?",
                                value = thoughts,
                                onChange = { thoughts = it },
                            )
                        }

                        EntryStep.Belief -> {
                            TusSlider("How much do you believe the thoughts?", belief) { belief = it }
                        }

                        EntryStep.Feelings -> {
                            TusTextField(
                                label = "Feelings",
                                hint = "Describe your feelings (e.g. sad, low, frustrated, worried)",
                                value = feelings,
                                onChange = { feelings = it },
                            )
                        }

                        EntryStep.Intensity -> {
                            TusSlider("Feeling intensity", intensity) { intensity = it }
                        }

                        EntryStep.Response -> {
                            TusTextField(
                                label = "Response",
                                hint =
                                    "What did you find yourself doing in response " +
                                        "(e.g. further self-criticism, ruminating, being snappy, withdrawing)?",
                                value = response,
                                onChange = { response = it },
                            )
                        }

                        EntryStep.Brain -> {
                            BrainPicker(
                                selected = brainAreas,
                                onToggle = { id, ticked -> brainAreas = brainAreas.toggled(id, ticked) },
                                onClear = { brainAreas = emptyList() },
                            )
                        }

                        EntryStep.Reactions -> {
                            TusCheckGroup(
                                title = "Physical reactions",
                                hint = "What did you notice in your body at the time? Tick any that apply.",
                                options = PhysicalReaction.entries,
                                selected = reactions,
                                onToggle = { id, ticked -> reactions = reactions.toggled(id, ticked) },
                            )
                        }

                        EntryStep.OtherReactions -> {
                            TusTextField(
                                label = "Other physical reactions",
                                hint = "Anything else you noticed in your body",
                                value = physicalOther,
                                onChange = { physicalOther = it },
                                minLines = OTHER_FIELD_MIN_LINES,
                            )
                        }

                        EntryStep.Before -> {
                            TusTextField(
                                label = "Before the trigger (previous 30 minutes)",
                                hint =
                                    "In the half hour before: how were you feeling, what were you doing, " +
                                        "what happened?",
                                value = beforeTrigger,
                                onChange = { beforeTrigger = it },
                            )
                        }
                    }
                }
            }
            StepButtons(step, canSave, onStep = { step = it }, onSave = { save() })
        }
    }

    if (confirmDelete) {
        DeleteEntryDialog(
            onDelete = {
                confirmDelete = false
                onDelete()
            },
            onCancel = { confirmDelete = false },
        )
    }

    if (confirmDiscard) {
        DiscardChangesDialog(
            onDiscard = {
                confirmDiscard = false
                onClose()
            },
            onKeepEditing = { confirmDiscard = false },
        )
    }
}

/** Adds [id] once, or removes it. Order does not matter: the C# core puts the ids in list order when it saves. */
private fun List<String>.toggled(
    id: String,
    ticked: Boolean,
): List<String> = if (ticked) (this - id) + id else this - id

/** The questions of a record, in the order they are asked. */
private enum class EntryStep {
    Situation,
    Thoughts,
    Belief,
    Feelings,
    Intensity,
    Response,
    Brain,
    Reactions,
    OtherReactions,
    Before,
}

@Composable
private fun StepProgress(step: EntryStep) {
    val number = step.ordinal + 1
    val total = EntryStep.entries.size
    Text(
        "Question $number of $total",
        style = MaterialTheme.typography.labelLarge,
        color = LocalTusColors.current.heading,
        modifier = Modifier.semantics { heading() },
    )
    LinearProgressIndicator(progress = { number.toFloat() / total }, modifier = Modifier.fillMaxWidth())
}

/** Every question can be left blank; the last one saves. */
@Composable
private fun StepButtons(
    step: EntryStep,
    canSave: Boolean,
    onStep: (EntryStep) -> Unit,
    onSave: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(
            enabled = step.ordinal > 0,
            onClick = { onStep(EntryStep.entries[step.ordinal - 1]) },
        ) { Text("Previous") }
        val last = step == EntryStep.entries.last()
        Button(
            enabled = !last || canSave,
            onClick = { if (last) onSave() else onStep(EntryStep.entries[step.ordinal + 1]) },
        ) { Text(if (last) "Save" else "Next") }
    }
}
