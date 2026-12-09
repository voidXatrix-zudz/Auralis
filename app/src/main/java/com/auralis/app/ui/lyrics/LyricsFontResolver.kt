package com.auralis.app.ui.lyrics

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.auralis.app.R
import com.auralis.app.domain.model.LyricsFontChoice

fun defaultLyricsFontFamily(choice: LyricsFontChoice): FontFamily {
    return when (choice) {
        LyricsFontChoice.SF_PRO_DISPLAY -> FontFamily.SansSerif
        LyricsFontChoice.INTER -> FontFamily.SansSerif
        LyricsFontChoice.JETBRAINS_MONO -> FontFamily.Monospace
        LyricsFontChoice.PAPYRUS -> FontFamily.Cursive
        LyricsFontChoice.MINECRAFT -> FontFamily.Monospace
        LyricsFontChoice.COMFORTAA -> FontFamily.SansSerif
        LyricsFontChoice.LOBSTER -> FontFamily.Cursive
        LyricsFontChoice.BEBAS_NEUE -> FontFamily.SansSerif
        LyricsFontChoice.ORBITRON -> FontFamily.SansSerif
        LyricsFontChoice.PLAYFAIR -> FontFamily.Serif
        LyricsFontChoice.DANCING_SCRIPT -> FontFamily.Cursive
        LyricsFontChoice.CINZEL -> FontFamily.Serif
    }
}

fun createAndroidLyricsFontResolver(): (LyricsFontChoice) -> FontFamily {
    val map = mapOf(
        LyricsFontChoice.SF_PRO_DISPLAY to FontFamily(
            Font(R.font.manrope_bold, FontWeight.Medium),
            Font(R.font.manrope_bold, FontWeight.SemiBold),
            Font(R.font.manrope_bold, FontWeight.Bold),
            Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
            Font(R.font.manrope_extrabold, FontWeight.Black),
        ),
        LyricsFontChoice.INTER to FontFamily(Font(R.font.inter)),
        LyricsFontChoice.JETBRAINS_MONO to FontFamily(Font(R.font.jetbrains_mono)),
        LyricsFontChoice.PAPYRUS to FontFamily(Font(R.font.papyrus)),
        LyricsFontChoice.MINECRAFT to FontFamily(Font(R.font.minecraft)),
        LyricsFontChoice.COMFORTAA to FontFamily(Font(R.font.comfortaa)),
        LyricsFontChoice.LOBSTER to FontFamily(Font(R.font.lobster)),
        LyricsFontChoice.BEBAS_NEUE to FontFamily(Font(R.font.bebas_neue)),
        LyricsFontChoice.ORBITRON to FontFamily(Font(R.font.orbitron)),
        LyricsFontChoice.PLAYFAIR to FontFamily(Font(R.font.playfair_display)),
        LyricsFontChoice.DANCING_SCRIPT to FontFamily(Font(R.font.dancing_script)),
        LyricsFontChoice.CINZEL to FontFamily(Font(R.font.cinzel)),
    )
    return { choice -> map[choice] ?: map[LyricsFontChoice.SF_PRO_DISPLAY] ?: FontFamily.SansSerif }
}

val LocalLyricsFontResolver = compositionLocalOf<(LyricsFontChoice) -> FontFamily> {
    { choice -> defaultLyricsFontFamily(choice) }
}

val LocalLyricsFontFamily = compositionLocalOf<FontFamily> { FontFamily.SansSerif }
