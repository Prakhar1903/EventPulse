package com.eventpulse.app.ui.theme

import androidx.compose.ui.graphics.Color

// Clean Primary Cobalt / Royal Blue
val Indigo500 = Color(0xFF2563EB)
val Indigo600 = Color(0xFF1D4ED8)
val Indigo400 = Color(0xFF5B8DEF)
val Indigo100 = Color(0xFFDBEAFE)
val Indigo900 = Color(0xFF1B2B48)
val Indigo950 = Color(0xFF0E1015)

// Secondary Neutral / Cool Steel
val Cyan400 = Color(0xFF7C9BB8)
val Cyan500 = Color(0xFF475569)
val Cyan100 = Color(0xFFE2E8F0)
val Cyan900 = Color(0xFF1E293B)

// Subtle Tertiary Accent
val Pink400 = Color(0xFF94A3B8)
val Pink500 = Color(0xFF64748B)
val Pink100 = Color(0xFFF1F5F9)
val Pink900 = Color(0xFF1E293B)

// Neutral Obsidian / Charcoal Dark Surfaces
val MidnightBg = Color(0xFF0E1015)
val Slate900 = Color(0xFF161920)
val Slate800 = Color(0xFF1F232C)
val Slate700 = Color(0xFF2B303C)
val Slate600 = Color(0xFF4B5563)
val Slate400 = Color(0xFF9CA3AF)
val Slate200 = Color(0xFFE3E6EE)
val Slate50 = Color(0xFFF3F4F6)

// Crisp Studio Light Surfaces
val LightBg = Color(0xFFF7F8FA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFEFF1F5)

// Semantic Deadline & Urgency Colors
val UrgencyCritical = Color(0xFFDC2626)
val UrgencyCriticalDark = Color(0xFFF87171)
val UrgencyCriticalBg = Color(0x1ADC2626)
val UrgencyWarning = Color(0xFFD97706)
val UrgencyWarningBg = Color(0x1AD97706)
val UrgencySafe = Color(0xFF059669)
val UrgencySafeDark = Color(0xFF34D399)
val UrgencySafeBg = Color(0x1A059669)
val PackageGreen = Color(0xFF059669)
val ClashAlert = Color(0xFFDC2626)

// High-Contrast Semantic Container & Content Tints for Light and Dark Modes
val AppliedGreen = Color(0xFF059669)
val AppliedGreenContainerDark = Color(0xFF102A22)
val AppliedGreenContentDark = Color(0xFF34D399)
val AppliedGreenContainerLight = Color(0xFFECFDF5)
val AppliedGreenContentLight = Color(0xFF047857)

val CriticalContainerDark = Color(0xFF2D1619)
val CriticalContentDark = Color(0xFFFCA5A5)
val CriticalContainerLight = Color(0xFFFEF2F2)
val CriticalContentLight = Color(0xFFB91C1C)

val WarningContainerDark = Color(0xFF2B2111)
val WarningContentDark = Color(0xFFFCD34D)
val WarningContainerLight = Color(0xFFFFFBEB)
val WarningContentLight = Color(0xFFB45309)

val SafeContainerDark = Color(0xFF102A22)
val SafeContentDark = Color(0xFF34D399)
val SafeContainerLight = Color(0xFFECFDF5)
val SafeContentLight = Color(0xFF047857)

val CtcContainerDark = Color(0xFF102A22)
val CtcContentDark = Color(0xFF34D399)
val CtcContainerLight = Color(0xFFECFDF5)
val CtcContentLight = Color(0xFF047857)

object SemanticPillColors {
    fun appliedContainer(dark: Boolean): Color = if (dark) AppliedGreenContainerDark else AppliedGreenContainerLight
    fun appliedContent(dark: Boolean): Color = if (dark) AppliedGreenContentDark else AppliedGreenContentLight

    fun criticalContainer(dark: Boolean): Color = if (dark) CriticalContainerDark else CriticalContainerLight
    fun criticalContent(dark: Boolean): Color = if (dark) CriticalContentDark else CriticalContentLight

    fun warningContainer(dark: Boolean): Color = if (dark) WarningContainerDark else WarningContainerLight
    fun warningContent(dark: Boolean): Color = if (dark) WarningContentDark else WarningContentLight

    fun safeContainer(dark: Boolean): Color = if (dark) SafeContainerDark else SafeContainerLight
    fun safeContent(dark: Boolean): Color = if (dark) SafeContentDark else SafeContentLight

    fun ctcContainer(dark: Boolean): Color = if (dark) CtcContainerDark else CtcContainerLight
    fun ctcContent(dark: Boolean): Color = if (dark) CtcContentDark else CtcContentLight
}
