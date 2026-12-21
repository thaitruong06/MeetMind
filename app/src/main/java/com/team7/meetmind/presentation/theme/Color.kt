package com.team7.meetmind.presentation.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

// --- Material 3 Expressive Light Palette (Iris Indigo + Soft Lavender + Warm Coral Voice) ---
internal val MdLightPrimary = Color(0xFF4F46E5)
internal val MdLightOnPrimary = Color(0xFFFFFFFF)
internal val MdLightPrimaryContainer = Color(0xFFE3E0FF)
internal val MdLightOnPrimaryContainer = Color(0xFF130863)

internal val MdLightSecondary = Color(0xFF5D5B72)
internal val MdLightOnSecondary = Color(0xFFFFFFFF)
internal val MdLightSecondaryContainer = Color(0xFFE3DFF9)
internal val MdLightOnSecondaryContainer = Color(0xFF1A182C)

internal val MdLightTertiary = Color(0xFFD9532F)
internal val MdLightOnTertiary = Color(0xFFFFFFFF)
internal val MdLightTertiaryContainer = Color(0xFFFFDBD1)
internal val MdLightOnTertiaryContainer = Color(0xFF3B0900)

internal val MdLightError = Color(0xFFBA1A1A)
internal val MdLightOnError = Color(0xFFFFFFFF)
internal val MdLightErrorContainer = Color(0xFFFFDAD6)
internal val MdLightOnErrorContainer = Color(0xFF410002)

internal val MdLightBackground = Color(0xFFFBF9FF)
internal val MdLightOnBackground = Color(0xFF1B1B21)
internal val MdLightSurface = Color(0xFFFBF9FF)
internal val MdLightOnSurface = Color(0xFF1B1B21)
internal val MdLightSurfaceVariant = Color(0xFFE4E1EC)
internal val MdLightOnSurfaceVariant = Color(0xFF47464F)
internal val MdLightSurfaceContainerLowest = Color(0xFFFFFFFF)
internal val MdLightSurfaceContainerLow = Color(0xFFF5F2FA)
internal val MdLightSurfaceContainer = Color(0xFFEFECF4)
internal val MdLightSurfaceContainerHigh = Color(0xFFE9E7EF)
internal val MdLightSurfaceContainerHighest = Color(0xFFE3E1E9)
internal val MdLightOutline = Color(0xFF777680)
internal val MdLightOutlineVariant = Color(0xFFC8C5D0)

// --- Material 3 Expressive Dark Palette ---
internal val MdDarkPrimary = Color(0xFFC4C0FF)
internal val MdDarkOnPrimary = Color(0xFF23177A)
internal val MdDarkPrimaryContainer = Color(0xFF3A3091)
internal val MdDarkOnPrimaryContainer = Color(0xFFE3E0FF)

internal val MdDarkSecondary = Color(0xFFC6C3DD)
internal val MdDarkOnSecondary = Color(0xFF2F2D42)
internal val MdDarkSecondaryContainer = Color(0xFF454359)
internal val MdDarkOnSecondaryContainer = Color(0xFFE3DFF9)

internal val MdDarkTertiary = Color(0xFFFFB5A0)
internal val MdDarkOnTertiary = Color(0xFF5E1703)
internal val MdDarkTertiaryContainer = Color(0xFF81280F)
internal val MdDarkOnTertiaryContainer = Color(0xFFFFDBD1)

internal val MdDarkError = Color(0xFFFFB4AB)
internal val MdDarkOnError = Color(0xFF690005)
internal val MdDarkErrorContainer = Color(0xFF93000A)
internal val MdDarkOnErrorContainer = Color(0xFFFFDAD6)

internal val MdDarkBackground = Color(0xFF121218)
internal val MdDarkOnBackground = Color(0xFFE4E1E9)
internal val MdDarkSurface = Color(0xFF121218)
internal val MdDarkOnSurface = Color(0xFFE4E1E9)
internal val MdDarkSurfaceVariant = Color(0xFF47464F)
internal val MdDarkOnSurfaceVariant = Color(0xFFC8C5D0)
internal val MdDarkSurfaceContainerLowest = Color(0xFF0D0D13)
internal val MdDarkSurfaceContainerLow = Color(0xFF1A1A22)
internal val MdDarkSurfaceContainer = Color(0xFF1F1E27)
internal val MdDarkSurfaceContainerHigh = Color(0xFF292932)
internal val MdDarkSurfaceContainerHighest = Color(0xFF34333D)
internal val MdDarkOutline = Color(0xFF918F9A)
internal val MdDarkOutlineVariant = Color(0xFF47464F)

// Semantic status tokens synced dynamically with active theme mode
internal object MeetMindPalette {
    private var dark by mutableStateOf(false)
    fun update(isDark: Boolean) { dark = isDark }

    val background get() = if (dark) MdDarkBackground else MdLightBackground
    val surface get() = if (dark) MdDarkSurfaceContainerLow else MdLightSurfaceContainerLow
    val elevated get() = if (dark) MdDarkSurfaceContainerHigh else MdLightSurfaceContainerHigh
    val outline get() = if (dark) MdDarkOutlineVariant else MdLightOutlineVariant
    val primaryText get() = if (dark) MdDarkOnSurface else MdLightOnSurface
    val muted get() = if (dark) MdDarkOnSurfaceVariant else MdLightOnSurfaceVariant
    val faint get() = if (dark) MdDarkOutline else MdLightOutline
    val amber get() = if (dark) MdDarkPrimary else MdLightPrimary
    val coral get() = if (dark) MdDarkTertiary else MdLightTertiary
    val violet get() = if (dark) MdDarkSecondary else MdLightSecondary
    val success get() = if (dark) Color(0xFF6DD59C) else Color(0xFF146C43)
    val successContainer get() = if (dark) Color(0xFF0D3B23) else Color(0xFFD1F7E0)
    val error get() = if (dark) MdDarkError else MdLightError
}

// Backward-compatible semantic getters (used by UiMappers.kt and semantic states)
val InkBackground get() = MeetMindPalette.background
val InkSurface get() = MeetMindPalette.surface
val InkSurfaceElevated get() = MeetMindPalette.elevated
val InkOutline get() = MeetMindPalette.outline

val SignalAmber get() = MeetMindPalette.amber
val SignalCoral get() = MeetMindPalette.coral
val SignalViolet get() = MeetMindPalette.violet

val TextPrimary get() = MeetMindPalette.primaryText
val TextMuted get() = MeetMindPalette.muted
val TextFaint get() = MeetMindPalette.faint

val StateSuccess get() = MeetMindPalette.success
val StateSuccessContainer get() = MeetMindPalette.successContainer
val StateError get() = MeetMindPalette.error
