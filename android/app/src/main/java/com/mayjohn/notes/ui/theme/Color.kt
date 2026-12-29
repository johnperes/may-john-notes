package com.mayjohn.notes.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Paleta Oficial May & John
val PaletteEmerald = Color(0xFF00544A)
val PaletteEmeraldDark = Color(0xFF0F7A6D)
val PaletteBurgundy = Color(0xFF801525)
val PaletteTerracotta = Color(0xFFA63803)
val PaletteTerracottaDark = Color(0xFFD95A1E)
val PaletteAmber = Color(0xFFF27C0E)
val PaletteSand = Color(0xFFCCAD91)
val PaletteIvory = Color(0xFFF3F0E9)

// Superfícies Light
val LightBg = Color(0xFFF3F0E9)
val LightSurface = Color(0xFFFBFAF7)
val LightSurfaceSubtle = Color(0xFFE7DFD3)
val LightText = Color(0xFF1F2422)
val LightTextMuted = Color(0xFF665C52)
val LightBorder = Color(0xFFD6C5B3)
val LightPrimarySoft = Color(0xFFDFEEEC)
val LightDangerSoft = Color(0xFFF4E3E6)

// Superfícies Dark
val DarkBg = Color(0xFF141918)
val DarkSurface = Color(0xFF1D2422)
val DarkSurfaceSubtle = Color(0xFF27302D)
val DarkText = Color(0xFFF3F0E9)
val DarkTextMuted = Color(0xFFB5AA9E)
val DarkBorder = Color(0xFF333E3A)
val DarkPrimarySoft = Color(0xFF133531)
val DarkDanger = Color(0xFFE06C7D)
val DarkDangerSoft = Color(0xFF3B171E)

@Immutable
data class CardPalette(
    val background: Color,
    val border: Color
)

@Immutable
data class MayJohnExtraColors(
    val mayBg: Color,
    val mayText: Color,
    val johnBg: Color,
    val johnText: Color,
    val accentWarm: Color,
    val accentAmber: Color,
    val primarySoft: Color,
    val dangerSoft: Color,
    val surfaceSubtle: Color,
    val textMuted: Color,
    val cardDefault: CardPalette,
    val cardEmerald: CardPalette,
    val cardBurgundy: CardPalette,
    val cardTerracotta: CardPalette,
    val cardAmber: CardPalette,
    val cardSand: CardPalette
) {
    fun cardFor(colorKey: String?): CardPalette = when (colorKey) {
        "emerald", "sage", "sky" -> cardEmerald
        "burgundy", "rose", "lavender" -> cardBurgundy
        "terracotta" -> cardTerracotta
        "amber" -> cardAmber
        "sand" -> cardSand
        else -> cardDefault
    }
}

val LightExtraColors = MayJohnExtraColors(
    mayBg = Color(0xFFF4E2E5),
    mayText = PaletteBurgundy,
    johnBg = Color(0xFFDCEFED),
    johnText = PaletteEmerald,
    accentWarm = PaletteTerracotta,
    accentAmber = PaletteAmber,
    primarySoft = LightPrimarySoft,
    dangerSoft = LightDangerSoft,
    surfaceSubtle = LightSurfaceSubtle,
    textMuted = LightTextMuted,
    cardDefault = CardPalette(LightSurface, LightBorder),
    cardEmerald = CardPalette(Color(0xFFE4F0EE), Color(0xFF9EC7C1)),
    cardBurgundy = CardPalette(Color(0xFFF5E6E8), Color(0xFFD9AFB6)),
    cardTerracotta = CardPalette(Color(0xFFF8EAE3), Color(0xFFE3BBA8)),
    cardAmber = CardPalette(Color(0xFFFDF0E2), Color(0xFFF2CB9F)),
    cardSand = CardPalette(Color(0xFFEFE6DC), PaletteSand)
)

val DarkExtraColors = MayJohnExtraColors(
    mayBg = Color(0xFF45151E),
    mayText = Color(0xFFF5B5C0),
    johnBg = Color(0xFF0E3833),
    johnText = Color(0xFF8CE0D5),
    accentWarm = PaletteTerracottaDark,
    accentAmber = PaletteAmber,
    primarySoft = DarkPrimarySoft,
    dangerSoft = DarkDangerSoft,
    surfaceSubtle = DarkSurfaceSubtle,
    textMuted = DarkTextMuted,
    cardDefault = CardPalette(DarkSurface, DarkBorder),
    cardEmerald = CardPalette(Color(0xFF142C29), Color(0xFF1F5750)),
    cardBurgundy = CardPalette(Color(0xFF2D171B), Color(0xFF5E242E)),
    cardTerracotta = CardPalette(Color(0xFF2E1D15), Color(0xFF6B3116)),
    cardAmber = CardPalette(Color(0xFF2F2315), Color(0xFF734514)),
    cardSand = CardPalette(Color(0xFF29241E), Color(0xFF57493B))
)

// Os 6 círculos de cor exibidos no seletor do editor (compatíveis com a versão web)
data class NoteColorOption(val key: String, val label: String, val swatch: Color)

val NoteColorOptions = listOf(
    NoteColorOption("default", "Marfim", PaletteIvory),
    NoteColorOption("emerald", "Esmeralda", PaletteEmerald),
    NoteColorOption("burgundy", "Marsala", PaletteBurgundy),
    NoteColorOption("terracotta", "Terracota", PaletteTerracotta),
    NoteColorOption("amber", "Âmbar", PaletteAmber),
    NoteColorOption("sand", "Areia", PaletteSand)
)
