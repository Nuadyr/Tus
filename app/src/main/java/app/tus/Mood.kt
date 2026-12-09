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
 * [feelings] are the named feelings at mild, moderate and intense.
 */
enum class Emotion(
    val id: String,
    val label: String,
    val short: String,
    val hue: Color,
    private val feelings: List<String>,
) {
    ANGER("anger", "Anger", "Ang", Color(HUE_ANGER), listOf("Annoyance", "Anger", "Rage")),
    ANTICIPATION(
        "anticipation",
        "Anticipation",
        "Ant",
        Color(HUE_ANTICIPATION),
        listOf("Interest", "Anticipation", "Vigilance"),
    ),
    JOY("joy", "Joy", "Joy", Color(HUE_JOY), listOf("Serenity", "Joy", "Ecstasy")),
    TRUST("trust", "Trust", "Tru", Color(HUE_TRUST), listOf("Acceptance", "Trust", "Admiration")),
    FEAR("fear", "Fear", "Fea", Color(HUE_FEAR), listOf("Apprehension", "Fear", "Terror")),
    SURPRISE("surprise", "Surprise", "Sur", Color(HUE_SURPRISE), listOf("Distraction", "Surprise", "Amazement")),
    SADNESS("sadness", "Sadness", "Sad", Color(HUE_SADNESS), listOf("Pensiveness", "Sadness", "Grief")),
    DISGUST("disgust", "Disgust", "Dis", Color(HUE_DISGUST), listOf("Boredom", "Disgust", "Loathing")),
    ;

    /** The named feeling at a strength: the same family gets a different word as it gets stronger. */
    fun feeling(level: Int): String = feelings[(level - LEVEL_MILD).coerceIn(0, feelings.lastIndex)]
}

fun emotionById(id: String): Emotion? = Emotion.entries.firstOrNull { it.id == id }

fun strengthLabel(level: Int): String =
    when (level) {
        LEVEL_MILD -> "Mild"
        LEVEL_MODERATE -> "Moderate"
        else -> "Intense"
    }
