// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.eduwisp.famiglia.R
import org.eduwisp.famiglia.api.FiltroWeb
import org.json.JSONArray
import org.json.JSONObject

/**
 * Filtro dei siti per età (ADR-0042): categorie di base secondo l'età, eccezioni del genitore,
 * richieste del figlio e ultimi siti bloccati. Il server non vede la navigazione, solo i blocchi.
 */
@Composable
fun FiltroWebScheda(
    w: FiltroWeb,
    solaLettura: Boolean,
    quando: @Composable (String) -> String,
    onSalva: (JSONObject) -> Unit,
    onDecidi: (Int, Boolean) -> Unit,
) {
    var tuttiTentativi by remember { mutableStateOf(false) }
    val modifica = !solaLettura && w.modificabile
    Scheda(stringResource(R.string.fw_titolo)) {
        if (!w.modificabile) {
            Text(stringResource(if (w.attivo) R.string.fw_adulto_acceso else R.string.fw_adulto_spento))
            return@Scheda
        }
        Text(stringResource(R.string.fw_fascia, w.nomeFascia), fontWeight = FontWeight.SemiBold)
        if (w.dataNascitaMancante) Text(stringResource(R.string.fw_senza_data), style = MaterialTheme.typography.bodySmall, color = Rosso)
        if (!w.listePronte) Text(stringResource(R.string.fw_liste_in_arrivo), style = MaterialTheme.typography.bodySmall)

        // Prima le richieste del figlio: sono la cosa da decidere.
        for (r in w.richiesteInAttesa) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.fw_chiede, r.sito), fontWeight = FontWeight.SemiBold)
                if (r.nota.isNotBlank()) Text("«${r.nota}»", style = MaterialTheme.typography.bodySmall)
                if (!solaLettura) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onDecidi(r.id, true) }) { Text(stringResource(R.string.fw_consenti)) }
                        TextButton(onClick = { onDecidi(r.id, false) }) { Text(stringResource(R.string.fw_rifiuta)) }
                    }
                }
            }
        }

        Text(stringResource(R.string.fw_categorie), fontWeight = FontWeight.SemiBold)
        for (c in w.categorie) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(nomeCategoria(c.chiave, c.nome).replaceFirstChar { it.uppercase() })
                    if (c.bloccata != c.diBase) {
                        Text(stringResource(if (c.diBase) R.string.fw_di_base_bloccata else R.string.fw_di_base_aperta), style = MaterialTheme.typography.bodySmall)
                    }
                    if (c.silenziosa && c.supportata) Text(stringResource(R.string.fw_silenziosa), style = MaterialTheme.typography.bodySmall)
                    if (!c.supportata) {
                        // ADR-0042: la versione per i negozi di app non blocca la pubblicità.
                        Text(stringResource(R.string.fw_non_supportata), style = MaterialTheme.typography.bodySmall)
                    } else if (c.nonSupportataDa.isNotEmpty()) {
                        Text(stringResource(R.string.fw_non_supportata_da, c.nonSupportataDa.joinToString(", ")), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (c.supportata) {
                    Switch(c.bloccata, { si -> onSalva(JSONObject().put("categorie", JSONObject(w.conCategoria(c.chiave, si)))) }, enabled = modifica)
                }
            }
        }
        Text(stringResource(R.string.fw_ricerca_sicura), style = MaterialTheme.typography.bodySmall)

        ElencoSiti(stringResource(R.string.fw_consentiti), w.consentiti, modifica) { onSalva(JSONObject().put("consentiti", JSONArray(it))) }
        ElencoSiti(stringResource(R.string.fw_bloccati), w.bloccati, modifica) { onSalva(JSONObject().put("bloccati", JSONArray(it))) }

        Text(stringResource(R.string.fw_tentativi, w.tentativiOggi), fontWeight = FontWeight.SemiBold)
        if (w.tentativi.isEmpty()) Text(stringResource(R.string.fw_nessun_tentativo), style = MaterialTheme.typography.bodySmall)
        val mostrati = if (tuttiTentativi) w.tentativi else w.tentativi.take(5)
        for (t in mostrati) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.sito)
                    Text(nomeCategoria(w, t.categoria) + " · " + quando(t.il), style = MaterialTheme.typography.bodySmall)
                }
                if (modifica && t.sito !in w.consentiti) {
                    TextButton(onClick = { onSalva(JSONObject().put("consentiti", JSONArray(w.consentiti + t.sito))) }) { Text(stringResource(R.string.fw_consenti)) }
                }
            }
        }
        if (w.tentativi.size > 5) {
            TextButton(onClick = { tuttiTentativi = !tuttiTentativi }) { Text(stringResource(if (tuttiTentativi) R.string.cf_meno_app else R.string.fw_tutti_tentativi)) }
        }
        Text(stringResource(R.string.fw_limiti), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun nomeCategoria(w: FiltroWeb, chiave: String): String = when (chiave) {
    "genitore" -> stringResource(R.string.fw_da_te)
    "doh" -> stringResource(R.string.fw_doh)
    else -> nomeCategoria(chiave, w.categorie.firstOrNull { it.chiave == chiave }?.nome)
}

/** Nome di una categoria nella lingua del telefono; quello del server (in italiano) solo per le chiavi nuove. */
@Composable
private fun nomeCategoria(chiave: String, delServer: String?): String = when (chiave) {
    "adulti" -> stringResource(R.string.fw_cat_adulti)
    "azzardo" -> stringResource(R.string.fw_cat_azzardo)
    "incontri" -> stringResource(R.string.fw_cat_incontri)
    "chat" -> stringResource(R.string.fw_cat_chat)
    "social" -> stringResource(R.string.fw_cat_social)
    "armi" -> stringResource(R.string.fw_cat_armi)
    "droghe" -> stringResource(R.string.fw_cat_droghe)
    "pubblicita" -> stringResource(R.string.fw_cat_pubblicita)
    "violenza" -> stringResource(R.string.fw_cat_violenza)
    else -> delServer ?: chiave
}

/** Siti consentiti o bloccati: nome del sito, valgono anche per i sottodomini. */
@Composable
private fun ElencoSiti(titolo: String, siti: List<String>, modifica: Boolean, salva: (List<String>) -> Unit) {
    var nuovo by remember { mutableStateOf("") }
    Text(titolo, fontWeight = FontWeight.SemiBold)
    if (siti.isEmpty()) Text(stringResource(R.string.fw_nessuno), style = MaterialTheme.typography.bodySmall)
    for (s in siti) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(s, Modifier.weight(1f))
            if (modifica) TextButton(onClick = { salva(siti - s) }) { Text(stringResource(R.string.fw_togli)) }
        }
    }
    if (modifica) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                nuovo,
                { nuovo = it.trim() },
                Modifier.weight(1f),
                label = { Text(stringResource(R.string.fw_sito)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            TextButton(onClick = { salva(siti + nuovo); nuovo = "" }, enabled = nuovo.contains('.')) { Text(stringResource(R.string.fw_aggiungi)) }
        }
    }
}
