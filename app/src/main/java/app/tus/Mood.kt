package app.tus

import androidx.compose.ui.graphics.Color

const val LEVEL_MILD = 1
const val LEVEL_MODERATE = 2
const val LEVEL_INTENSE = 3

// Emotion family hues. They only mark a dot or a bar; every emotion is also named in text wherever it appears.
private const val HUE_ANGER = 0xFFD32F2FL
private const val HUE_ANTICIPATION = 0xFFEF6C00L
private const val HUE_JOY = 0xFFF9A825L
private const val HUE_TRUST = 0xFF43A047L
private const val HUE_FEAR = 0xFF00897BL
private const val HUE_SURPRISE = 0xFF1E88E5L
private const val HUE_SADNESS = 0xFF3949ABL
private const val HUE_DISGUST = 0xFF8E24AAL

/**
 * The eight emotion families, in wheel order: the first is on the right, then clockwise.
 * [id] is the key the C# core stores; [short] is the three-letter form used on the wheel and the week strip;
 * [feelings] are the named feelings at mild, moderate and intense, and [definitions] are one plain-language
 * sentence for each of them, in the same order.
 */
enum class Emotion(
    val id: String,
    val label: String,
    val short: String,
    val hue: Color,
    private val feelings: List<String>,
    private val definitions: List<String>,
) {
    ANGER(
        "anger",
        "Anger",
        "Ang",
        Color(HUE_ANGER),
        listOf("Annoyance", "Anger", "Rage"),
        listOf(
            "A mild irritation at something that bothers or inconveniences you.",
            "A strong feeling of displeasure and hostility, usually because you feel wronged or blocked.",
            "Intense, overpowering anger that is hard to keep in check.",
        ),
    ),
    ANTICIPATION(
        "anticipation",
        "Anticipation",
        "Ant",
        Color(HUE_ANTICIPATION),
        listOf("Interest", "Anticipation", "Vigilance"),
        listOf(
            "A feeling of curiosity, wanting to know or find out more about something.",
            "Looking forward to something you expect to happen and getting ready for it.",
            "Staying watchful and alert, on the lookout for something that might happen.",
        ),
    ),
    JOY(
        "joy",
        "Joy",
        "Joy",
        Color(HUE_JOY),
        listOf("Serenity", "Joy", "Ecstasy"),
        listOf(
            "A calm, peaceful contentment, free from worry.",
            "A feeling of happiness and pleasure, often because something good has happened.",
            "Overwhelming happiness or delight.",
        ),
    ),
    TRUST(
        "trust",
        "Trust",
        "Tru",
        Color(HUE_TRUST),
        listOf("Acceptance", "Trust", "Admiration"),
        listOf(
            "Being willing to take people or things as they are, without resisting them.",
            "Feeling that someone or something is reliable, honest and safe to depend on.",
            "Deep respect and warm approval for someone or something.",
        ),
    ),
    FEAR(
        "fear",
        "Fear",
        "Fea",
        Color(HUE_FEAR),
        listOf("Apprehension", "Fear", "Terror"),
        listOf(
            "A mild uneasiness about something that might go wrong.",
            "The feeling that someone or something is a danger or a threat to you.",
            "Extreme, overwhelming fear.",
        ),
    ),
    SURPRISE(
        "surprise",
        "Surprise",
        "Sur",
        Color(HUE_SURPRISE),
        listOf("Distraction", "Surprise", "Amazement"),
        listOf(
            "Having your attention pulled away from what you were doing by something unexpected.",
            "The feeling caused by something sudden or unexpected.",
            "Great surprise, mixed with wonder, at something unexpected or remarkable.",
        ),
    ),
    SADNESS(
        "sadness",
        "Sadness",
        "Sad",
        Color(HUE_SADNESS),
        listOf("Pensiveness", "Sadness", "Grief"),
        listOf(
            "A quiet, thoughtful sadness.",
            "Feeling unhappy or sorrowful, often because of a loss or a disappointment.",
            "Deep sorrow, especially after a loss.",
        ),
    ),
    DISGUST(
        "disgust",
        "Disgust",
        "Dis",
        Color(HUE_DISGUST),
        listOf("Boredom", "Disgust", "Loathing"),
        listOf(
            "Feeling weary and uninterested because something holds no appeal or variety.",
            "Strong disapproval or revulsion towards something unpleasant or offensive.",
            "Intense dislike or hatred of something.",
        ),
    ),
    ;

    /** The named feeling at a strength: the same family gets a different word as it gets stronger. */
    fun feeling(level: Int): String = feelings[indexOf(level)]

    /** One plain-language sentence saying what the named feeling at a strength means. */
    fun definition(level: Int): String = definitions[indexOf(level)]

    private fun indexOf(level: Int): Int = (level - LEVEL_MILD).coerceIn(0, feelings.lastIndex)
}

fun emotionById(id: String): Emotion? = Emotion.entries.firstOrNull { it.id == id }

fun strengthLabel(level: Int): String =
    when (level) {
        LEVEL_MILD -> "Mild"
        LEVEL_MODERATE -> "Moderate"
        else -> "Intense"
    }
