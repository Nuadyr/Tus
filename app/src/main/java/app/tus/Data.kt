package app.tus

/** Percentage scale used by the belief and intensity sliders (the stored data lives in the C# core). */
const val DEFAULT_PCT = 50
const val MAX_PCT = 100
const val PCT_STEP = 5

/** One diary row as the UI sees it; the C# core owns validation, storage and export. */
data class DiaryEntry(
    val id: Long,
    val createdAt: Long,
    val situation: String = "",
    val thoughts: String = "",
    val beliefPct: Int = DEFAULT_PCT,
    val feelings: String = "",
    val intensityPct: Int = DEFAULT_PCT,
    val response: String = "",
    val utcOffsetMinutes: Int? = null,
    /** [BrainArea] ids: where in the head the writer felt the most physical activity. */
    val brainAreas: List<String> = emptyList(),
    /** [PhysicalReaction] ids. */
    val physicalReactions: List<String> = emptyList(),
    /** Any other physical reaction, in the writer's words. */
    val physicalOther: String = "",
    /** The half hour before the trigger: feelings, actions and events. */
    val beforeTrigger: String = "",
)

/** One day of the weekly report; [emotion] is null when there was no check-in that day. */
data class WeekDay(
    val date: String,
    val emotion: String?,
    val level: Int,
)

/** The last seven days up to today, oldest first, plus the summary the C# core worked out. */
data class WeekReport(
    val days: List<WeekDay>,
    val checkedIn: Int,
    val topEmotion: String?,
    val topEmotionDays: Int,
    val averageLevel: Double?,
) {
    val checkedInToday: Boolean get() = days.lastOrNull()?.emotion != null
}

const val IMPORT_OK = "ok"
const val IMPORT_UNRECOGNISED = "unrecognised"

/** What an import did, as worked out by the C# core. [result] is [IMPORT_OK], [IMPORT_UNRECOGNISED] or a failure. */
data class ImportSummary(
    val result: String,
    val entriesAdded: Int,
    val entriesSkipped: Int,
    val checkInsAdded: Int,
    val checkInsSkipped: Int,
    val unreadable: Int,
)
