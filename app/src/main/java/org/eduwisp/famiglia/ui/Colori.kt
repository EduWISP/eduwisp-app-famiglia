// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import org.eduwisp.famiglia.R

/** Tavolozze di colori che il genitore può scegliere per l'app (solo su questo telefono). */
enum class Tavolozza(
    val chiave: String,
    @StringRes val nome: Int,
    val titolo: Color,
    val schema: ColorScheme,
    /** Barra in alto colorata (sfondo, testo); null = quella normale di Material. */
    val barra: Pair<Color, Color>? = null,
    /** Barra in basso colorata (sfondo, testo); null = quella normale di Material. */
    val barraSotto: Pair<Color, Color>? = null,
) {
    BLU("blu", R.string.colori_blu, Color(0xFF163E73), lightColorScheme()),
    PORPORA_ORO(
        "porpora_oro",
        R.string.colori_porpora_oro,
        Color(0xFF8E1F2F),
        lightColorScheme(
            primary = Color(0xFF8E1F2F),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFDAD9),
            onPrimaryContainer = Color(0xFF3F0010),
            secondary = Color(0xFF8A6100),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFF7C948),
            onSecondaryContainer = Color(0xFF2B1D00),
            tertiary = Color(0xFFB8860B),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFFFE08A),
            onTertiaryContainer = Color(0xFF2B1D00),
            background = Color(0xFFFFFBF2),
            surface = Color(0xFFFFFBF2),
            surfaceVariant = Color(0xFFF8E9C4),
            onSurfaceVariant = Color(0xFF4A3A1F),
            surfaceContainer = Color(0xFFF9EFD8),
        ),
        barra = Color(0xFF8E1F2F) to Color(0xFFF7C948),
        barraSotto = Color(0xFF8E1F2F) to Color(0xFFFFF4D6),
    ),
    SCURO(
        "scuro",
        R.string.colori_scuro,
        Color(0xFFAFC6FF),
        darkColorScheme(
            primary = Color(0xFFAFC6FF),
            onPrimary = Color(0xFF0B2A57),
            primaryContainer = Color(0xFF163E73),
            onPrimaryContainer = Color(0xFFD7E2FF),
            secondaryContainer = Color(0xFF2C3A55),
            onSecondaryContainer = Color(0xFFD7E2FF),
        ),
    ),
    ;

    companion object {
        fun da(chiave: String?) = entries.firstOrNull { it.chiave == chiave } ?: BLU
    }
}

/** Tavolozza in uso: cambiarla ridisegna subito tutta l'app. */
object Colori {
    var attuale by mutableStateOf(Tavolozza.BLU)
}
