package app.tus

/** A tickable option. [id] is what the C# core stores; [label] is what people read. */
interface Choice {
    val id: String
    val label: String
}

/**
 * Where in the head the writer felt the most physical activity. Left and right are the writer's own.
 * The C# core has the same list with the same ids (BrainAreaCatalogue); keep the two in step.
 */
enum class BrainArea(
    override val id: String,
    override val label: String,
) : Choice {
    FRONT("front", "Front (forehead)"),
    TOP("top", "Top (crown)"),
    BACK("back", "Back of head"),
    LEFT("left", "Left side"),
    RIGHT("right", "Right side"),
    DEEP("deep", "Deep inside (centre)"),
    BASE("base", "Base (where head meets neck)"),
}

/** Common bodily reactions. The C# core has the same list with the same ids (PhysicalReactionCatalogue). */
enum class PhysicalReaction(
    override val id: String,
    override val label: String,
) : Choice {
    RACING_HEART("racing-heart", "Racing or pounding heart"),
    TIGHT_CHEST("tight-chest", "Tight chest"),
    SHORT_BREATH("short-breath", "Short of breath"),
    SWEATING("sweating", "Sweating"),
    TREMBLING("trembling", "Trembling or shaking"),
    NAUSEA("nausea", "Nausea or churning stomach"),
    DIZZY("dizzy", "Dizzy or light-headed"),
    TENSE_MUSCLES("tense-muscles", "Tense muscles"),
    HEADACHE("headache", "Headache"),
    HOT_FLUSHED("hot-flushed", "Hot or flushed"),
    COLD_NUMB("cold-numb", "Cold or numb"),
    TINGLING("tingling", "Tingling or pins and needles"),
    DRY_MOUTH("dry-mouth", "Dry mouth"),
    TIRED_HEAVY("tired-heavy", "Tired or heavy body"),
}

/** The labels of the chosen [ids], in list order, for reading on a card. Ids the app does not know are skipped. */
fun choiceLabels(
    ids: List<String>,
    options: List<Choice>,
): String = options.filter { it.id in ids }.joinToString(", ") { it.label }

/** The ticked reactions followed by the free-text ones, as one block of text for a card. */
fun physicalSummary(entry: DiaryEntry): String {
    val ticked = choiceLabels(entry.physicalReactions, PhysicalReaction.entries)
    val other = entry.physicalOther.trim()
    return when {
        other.isEmpty() -> ticked
        ticked.isEmpty() -> "Other: $other"
        else -> "$ticked\nOther: $other"
    }
}
