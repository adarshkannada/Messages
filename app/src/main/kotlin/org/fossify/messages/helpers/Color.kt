package org.fossify.messages.helpers

import androidx.compose.ui.graphics.Color
import java.util.Locale

// Premium WhatsApp-inspired Teal/Green fallback palette
val DynamicGreen40 = Color(0xFF008069) // WhatsApp Teal (Light Primary)
val DynamicGreen80 = Color(0xFF128C7E) // WhatsApp Dark Teal (Dark Primary)
val DynamicLightGreen = Color(0xFF25D366) // WhatsApp Bright Green

val LightGreenSecondary = Color(0xFF005A49)
val LightGreenTertiary = Color(0xFF006C59)
val LightBackground = Color(0xFFFFFFFF)
val LightSurface = Color(0xFFF7F7F7)
val LightOnSurface = Color(0xFF1C1D1F)

val DarkGreenSecondary = Color(0xFF0A1F1C)
val DarkGreenTertiary = Color(0xFF1F4C44)
val DarkBackground = Color(0xFF0B141A) // WhatsApp Dark background
val DarkSurface = Color(0xFF111B21) // WhatsApp Chat list item background
val DarkOnSurface = Color(0xFFE9EDEF)
val DarkBubbleSent = Color(0xFF005C4B) // WhatsApp Sent message green bubble
val DarkBubbleReceived = Color(0xFF202C33) // WhatsApp Received message dark bubble
val LightBubbleSent = Color(0xFFE7FFDB) // WhatsApp Light Sent bubble
val LightBubbleReceived = Color(0xFFFFFFFF) // WhatsApp Light Received bubble

data class AvatarColorPair(
    val background: Color,
    val content: Color,
)

// Google Messages-inspired Material 3 tonal avatar palettes (high contrast for light & dark themes)
private val LightAvatarPalette = listOf(
    AvatarColorPair(background = Color(0xFFFAD2CF), content = Color(0xFFA50E0E)), // Red
    AvatarColorPair(background = Color(0xFFFCCEE8), content = Color(0xFF9C166B)), // Pink
    AvatarColorPair(background = Color(0xFFE9D2FD), content = Color(0xFF681DA8)), // Purple
    AvatarColorPair(background = Color(0xFFD2E3FC), content = Color(0xFF174EA6)), // Blue
    AvatarColorPair(background = Color(0xFFCBF0F8), content = Color(0xFF007B83)), // Cyan
    AvatarColorPair(background = Color(0xFFCEEAD6), content = Color(0xFF0D652D)), // Green
    AvatarColorPair(background = Color(0xFFE6F4C7), content = Color(0xFF4C6A00)), // Lime
    AvatarColorPair(background = Color(0xFFFEEFC3), content = Color(0xFFB06000)), // Amber
    AvatarColorPair(background = Color(0xFFFEDFC8), content = Color(0xFFC2410C)), // Orange
    AvatarColorPair(background = Color(0xFFEDE0D4), content = Color(0xFF6D4C41)), // Brown
    AvatarColorPair(background = Color(0xFFDDE1F9), content = Color(0xFF3949AB)), // Indigo
    AvatarColorPair(background = Color(0xFFDAE2EA), content = Color(0xFF455A64)), // Blue-Gray
)

private val DarkAvatarPalette = listOf(
    AvatarColorPair(background = Color(0xFF5C1D1A), content = Color(0xFFF6AEA9)), // Red
    AvatarColorPair(background = Color(0xFF5A1D42), content = Color(0xFFFF8BCB)), // Pink
    AvatarColorPair(background = Color(0xFF3D1E5E), content = Color(0xFFD7AEFB)), // Purple
    AvatarColorPair(background = Color(0xFF173A6B), content = Color(0xFF8AB4F8)), // Blue
    AvatarColorPair(background = Color(0xFF0F444A), content = Color(0xFF78D9EC)), // Cyan
    AvatarColorPair(background = Color(0xFF13472A), content = Color(0xFF81C995)), // Green
    AvatarColorPair(background = Color(0xFF334410), content = Color(0xFFC5E17A)), // Lime
    AvatarColorPair(background = Color(0xFF543C08), content = Color(0xFFFDD663)), // Amber
    AvatarColorPair(background = Color(0xFF592B0F), content = Color(0xFFFCAD70)), // Orange
    AvatarColorPair(background = Color(0xFF453129), content = Color(0xFFD7B7A8)), // Brown
    AvatarColorPair(background = Color(0xFF283063), content = Color(0xFF9FA8DA)), // Indigo
    AvatarColorPair(background = Color(0xFF2A3B44), content = Color(0xFFB0BEC5)), // Blue-Gray
)

fun getContactAvatarColor(
    identifier: String,
    isDarkTheme: Boolean
): AvatarColorPair {
    val palette = if (isDarkTheme) DarkAvatarPalette else LightAvatarPalette
    val key = identifier.trim().lowercase(Locale.ROOT)
    val index = if (key.isEmpty()) 0 else (key.hashCode() and Int.MAX_VALUE) % palette.size
    return palette[index]
}
