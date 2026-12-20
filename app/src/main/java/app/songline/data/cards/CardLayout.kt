package app.songline.data.cards

import app.songline.data.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** One free text on the card back. [text] may contain variables like {title}, {artist}, {year}, {set} … */
@Serializable
data class TextElement(
    val id: String,
    val text: String,
    /** Anchor position as fraction of the card (0..1). Vertical = centre of the text block. */
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val sizePt: Float = 12f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    /** 0 = left, 1 = centre, 2 = right (relative to x) */
    val align: Int = 1,
    val color: Long = 0xFF000000,
    val maxLines: Int = 2,
    /** 0 = sans, 1 = serif, 2 = mono */
    val font: Int = 0,
    val uppercase: Boolean = false,
)

object CardDecor {
    const val NONE = 0
    const val STRIPE = 1
    const val FRAME = 2
}

@Serializable
data class CardLayout(
    val name: String = "classic",
    val sizeMm: Int = 60,
    val backBackground: Long = 0xFFFFFFFF,
    val frontBackground: Long = 0xFFFFFFFF,
    val borderColor: Long = 0xFFB0B0B0,
    val borderWidth: Float = 0.6f,
    val cornerPt: Float = 0f,
    val decor: Int = CardDecor.NONE,
    val decorColor: Long = 0xFFE83E9B,
    val cutLines: Boolean = true,
    val mirrorBack: Boolean = true,
    val qrScale: Float = 0.76f,
    val showIdOnFront: Boolean = true,
    val frontFrame: Boolean = false,
    val elements: List<TextElement> = emptyList(),
)

object CardLayouts {
    fun classic() = CardLayout(
        name = "classic",
        elements = listOf(
            TextElement("e1", "{title}", y = 0.16f, sizePt = 13f, bold = true, color = 0xFF111111, maxLines = 2),
            TextElement("e2", "{artist}", y = 0.31f, sizePt = 10.5f, color = 0xFF555555, maxLines = 1),
            TextElement("e3", "{year}", y = 0.56f, sizePt = 42f, bold = true, color = 0xFF000000, maxLines = 1),
            TextElement("e4", "{set}", y = 0.91f, sizePt = 7.5f, color = 0xFF888888, maxLines = 1),
        ),
    )

    fun retro() = CardLayout(
        name = "retro",
        backBackground = 0xFF14102A, frontBackground = 0xFFFFFFFF,
        borderColor = 0xFFFF2DA0, borderWidth = 1f, cornerPt = 8f,
        decor = CardDecor.FRAME, decorColor = 0xFFFF2DA0,
        elements = listOf(
            TextElement("e1", "{title}", y = 0.19f, sizePt = 12.5f, bold = true, color = 0xFFFFFFFF, maxLines = 2),
            TextElement("e2", "{artist}", y = 0.33f, sizePt = 10f, color = 0xFFC9B8FF, maxLines = 1),
            TextElement("e3", "{year}", y = 0.57f, sizePt = 44f, bold = true, color = 0xFFFF2DA0, maxLines = 1),
            TextElement("e4", "{set} · #{no}", y = 0.88f, sizePt = 7.5f, color = 0xFF9A90C0, maxLines = 1),
        ),
    )

    fun minimal() = CardLayout(
        name = "minimal",
        elements = listOf(
            TextElement("e1", "{year}", y = 0.44f, sizePt = 48f, color = 0xFF111111, maxLines = 1),
            TextElement("e2", "{artist} – {title}", y = 0.78f, sizePt = 9f, color = 0xFF777777, maxLines = 3),
        ),
    )

    fun bold() = CardLayout(
        name = "bold",
        decor = CardDecor.STRIPE, decorColor = 0xFF7B3FE4,
        elements = listOf(
            TextElement("e1", "{set}", y = 0.065f, sizePt = 8f, bold = true, color = 0xFFFFFFFF, maxLines = 1, uppercase = true),
            TextElement("e2", "{year}", y = 0.36f, sizePt = 54f, bold = true, color = 0xFF000000, maxLines = 1),
            TextElement("e3", "{title}", y = 0.66f, sizePt = 14f, bold = true, color = 0xFF111111, maxLines = 2),
            TextElement("e4", "{artist}", y = 0.84f, sizePt = 10.5f, color = 0xFF555555, maxLines = 1),
        ),
    )
}

/** Persists the user's card layout (DataStore, JSON). */
class CardLayoutStore(private val settings: SettingsRepository, private val json: Json) {
    val layout: Flow<CardLayout> = settings.cardLayoutJson.map { s ->
        s?.let { runCatching { json.decodeFromString<CardLayout>(it) }.getOrNull() } ?: CardLayouts.classic()
    }

    suspend fun save(l: CardLayout) = settings.setCardLayoutJson(json.encodeToString(l))
}
