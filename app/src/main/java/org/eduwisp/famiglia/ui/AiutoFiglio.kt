// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.eduwisp.famiglia.R
import org.eduwisp.famiglia.api.RichiestaAiuto

/**
 * Richieste di aiuto del figlio (ADR-0043), in cima al dettaglio: quelle da leggere in rosso.
 * Arrivano solo ai familiari; la scuola non le vede.
 */
@Composable
fun AiutoScheda(
    nome: String,
    r: RichiestaAiuto,
    solaLettura: Boolean,
    quando: @Composable (String) -> String,
    onLetta: () -> Unit,
    /** Solo se il figlio è abbinato a uno studente della scuola: il genitore rivede e inoltra. */
    onInoltra: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val colore = if (r.letta) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.errorContainer
    Scheda(colore = colore) {
        Text(
            stringResource(if (r.tipo == "danger") R.string.aiuto_pericolo_di else R.string.aiuto_bullismo_di, nome),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(quando(r.creata), style = MaterialTheme.typography.bodySmall)
        if (r.testo.isNotBlank()) Text("«${r.testo}»")
        val dettagli = listOfNotNull(
            luogo(r.luogo)?.let { stringResource(it) },
            r.daQuando.takeIf { it.isNotBlank() }?.let { stringResource(R.string.aiuto_da_quando, it) },
        )
        if (dettagli.isNotEmpty()) Text(dettagli.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        if (r.tipo == "danger") Text(stringResource(R.string.aiuto_consiglio_pericolo), style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (r.lat != null && r.lon != null) {
                OutlinedButton(onClick = {
                    val geo = Uri.parse("geo:${r.lat},${r.lon}?q=${r.lat},${r.lon}(${Uri.encode(nome)})")
                    try {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, geo))
                    } catch (e: ActivityNotFoundException) {
                        // Nessuna app di mappe: le coordinate restano scritte sotto.
                    }
                }) { Text(stringResource(R.string.aiuto_dove_si_trova)) }
            }
            if (!r.letta && !solaLettura) Button(onClick = onLetta) { Text(stringResource(R.string.aiuto_ho_letto)) }
        }
        if (r.tipo == "bullying" && onInoltra != null && !solaLettura) {
            OutlinedButton(onClick = onInoltra) { Text(stringResource(R.string.aiuto_inoltra_scuola)) }
        }
        if (r.lat != null && r.lon != null) {
            Column {
                Text(
                    "%.5f, %.5f".format(r.lat, r.lon) + (r.precisioneM?.let { " (± ${it.toInt()} m)" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun luogo(k: String) = when (k) {
    "scuola" -> R.string.aiuto_a_scuola
    "online" -> R.string.aiuto_online
    "fuori" -> R.string.aiuto_fuori
    else -> null
}
