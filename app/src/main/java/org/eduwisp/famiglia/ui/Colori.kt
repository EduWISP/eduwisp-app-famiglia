// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import org.eduwisp.famiglia.R

/** Tavolozze di colori che il genitore può scegliere per l'app (solo su questo telefono). */
enum class Tavolozza(val chiave: String, @StringRes val nome: Int, val titolo: Color, val schema: ColorScheme) {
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
