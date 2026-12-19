package com.auralis.app.ui.performance

import androidx.compose.runtime.staticCompositionLocalOf

enum class VisualPerformanceTier { HIGH, MEDIUM, LOW }

/** Kept for compatibility with the theme entry points; new code reads [LocalPerformanceProfile]. */
val LocalVisualPerformance = staticCompositionLocalOf { VisualPerformanceTier.MEDIUM }
