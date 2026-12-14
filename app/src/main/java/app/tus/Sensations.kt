package app.tus

/** A tickable option. [id] is what the C# core stores; [label] is what people read. */
interface Choice {
    val id: String
    val label: String
}

/**
 * Where in the head the writer felt the most physical activity: the lobes of each half of the brain, the cerebellum
 * of each half, the brainstem and the deep centre. Left and right are the writer's own. [short] is the name drawn on
 * the 3D brain, [where] says in plain words where to feel for it, and [legacy] marks the broad head areas (front,
 * top, back, ...) that earlier versions offered: they are still read, shown and exported, but no longer offered.
 * The C# core has the same list with the same ids and order (BrainAreaCatalogue); keep the two in step.
 */
enum class BrainArea(
    override val id: String,
    override val label: String,
    val short: String,
    val where: String,
    val legacy: Boolean = false,
) : Choice {
    FRONTAL_LEFT("frontal-left", "Left frontal lobe", "Frontal", "Behind the forehead, on the left"),
    FRONTAL_RIGHT("frontal-right", "Right frontal lobe", "Frontal", "Behind the forehead, on the right"),
    PARIETAL_LEFT(
        "parietal-left",
        "Left parietal lobe",
        "Parietal",
        "Under the crown and upper back of the head, on the left",
    ),
    PARIETAL_RIGHT(
        "parietal-right",
        "Right parietal lobe",
        "Parietal",
        "Under the crown and upper back of the head, on the right",
    ),
    TEMPORAL_LEFT("temporal-left", "Left temporal lobe", "Temporal", "Above and around the left ear"),
    TEMPORAL_RIGHT("temporal-right", "Right temporal lobe", "Temporal", "Above and around the right ear"),
    OCCIPITAL_LEFT("occipital-left", "Left occipital lobe", "Occipital", "The back of the head, on the left"),
    OCCIPITAL_RIGHT("occipital-right", "Right occipital lobe", "Occipital", "The back of the head, on the right"),
    CEREBELLUM_LEFT(
        "cerebellum-left",
        "Left cerebellum",
        "Cerebellum",
        "Low at the back of the head, above the neck, on the left",
    ),
    CEREBELLUM_RIGHT(
        "cerebellum-right",
        "Right cerebellum",
        "Cerebellum",
        "Low at the back of the head, above the neck, on the right",
    ),
    BRAINSTEM("brainstem", "Brainstem", "Brainstem", "Deep at the base, where the head meets the neck"),
    DEEP("deep", "Deep inside (centre)", "Deep", "Deep inside, in the middle of the head"),

    FRONT("front", "Front (forehead)", "Front", "", legacy = true),
    TOP("top", "Top (crown)", "Top", "", legacy = true),
    BACK("back", "Back of head", "Back", "", legacy = true),
    LEFT("left", "Left side", "Left", "", legacy = true),
    RIGHT("right", "Right side", "Right", "", legacy = true),
    BASE("base", "Base (where head meets neck)", "Base", "", legacy = true),

    // Finer regions, chosen by tapping in ADHD mode.
    SUPERIOR_FRONTAL_LEFT("superior-frontal-left", "Left superior frontal gyrus", "Frontal", ""),
    SUPERIOR_FRONTAL_RIGHT("superior-frontal-right", "Right superior frontal gyrus", "Frontal", ""),
    MIDDLE_FRONTAL_LEFT("middle-frontal-left", "Left middle frontal gyrus", "Frontal", ""),
    MIDDLE_FRONTAL_RIGHT("middle-frontal-right", "Right middle frontal gyrus", "Frontal", ""),
    INFERIOR_FRONTAL_LEFT("inferior-frontal-left", "Left inferior frontal gyrus", "Frontal", ""),
    INFERIOR_FRONTAL_RIGHT("inferior-frontal-right", "Right inferior frontal gyrus", "Frontal", ""),
    PRECENTRAL_FRONTAL_LEFT("precentral-frontal-left", "Left precentral gyrus", "Frontal", ""),
    PRECENTRAL_FRONTAL_RIGHT("precentral-frontal-right", "Right precentral gyrus", "Frontal", ""),
    ORBITOFRONTAL_FRONTAL_LEFT("orbitofrontal-frontal-left", "Left orbitofrontal cortex", "Frontal", ""),
    ORBITOFRONTAL_FRONTAL_RIGHT("orbitofrontal-frontal-right", "Right orbitofrontal cortex", "Frontal", ""),
    POSTCENTRAL_PARIETAL_LEFT("postcentral-parietal-left", "Left postcentral gyrus", "Parietal", ""),
    POSTCENTRAL_PARIETAL_RIGHT("postcentral-parietal-right", "Right postcentral gyrus", "Parietal", ""),
    SUPERIOR_PARIETAL_LEFT("superior-parietal-left", "Left superior parietal lobule", "Parietal", ""),
    SUPERIOR_PARIETAL_RIGHT("superior-parietal-right", "Right superior parietal lobule", "Parietal", ""),
    SUPRAMARGINAL_PARIETAL_LEFT("supramarginal-parietal-left", "Left supramarginal gyrus", "Parietal", ""),
    SUPRAMARGINAL_PARIETAL_RIGHT("supramarginal-parietal-right", "Right supramarginal gyrus", "Parietal", ""),
    ANGULAR_PARIETAL_LEFT("angular-parietal-left", "Left angular gyrus", "Parietal", ""),
    ANGULAR_PARIETAL_RIGHT("angular-parietal-right", "Right angular gyrus", "Parietal", ""),
    SUPERIOR_TEMPORAL_LEFT("superior-temporal-left", "Left superior temporal gyrus", "Temporal", ""),
    SUPERIOR_TEMPORAL_RIGHT("superior-temporal-right", "Right superior temporal gyrus", "Temporal", ""),
    MIDDLE_TEMPORAL_LEFT("middle-temporal-left", "Left middle temporal gyrus", "Temporal", ""),
    MIDDLE_TEMPORAL_RIGHT("middle-temporal-right", "Right middle temporal gyrus", "Temporal", ""),
    INFERIOR_TEMPORAL_LEFT("inferior-temporal-left", "Left inferior temporal gyrus", "Temporal", ""),
    INFERIOR_TEMPORAL_RIGHT("inferior-temporal-right", "Right inferior temporal gyrus", "Temporal", ""),
    UPPER_OCCIPITAL_LEFT("upper-occipital-left", "Left upper occipital lobe", "Occipital", ""),
    UPPER_OCCIPITAL_RIGHT("upper-occipital-right", "Right upper occipital lobe", "Occipital", ""),
    LOWER_OCCIPITAL_LEFT("lower-occipital-left", "Left lower occipital lobe", "Occipital", ""),
    LOWER_OCCIPITAL_RIGHT("lower-occipital-right", "Right lower occipital lobe", "Occipital", ""),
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
