// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.eduwisp.famiglia.R
import org.eduwisp.famiglia.Sessione
import org.eduwisp.famiglia.StudenteScuola
import org.eduwisp.famiglia.api.Esito

/**
 * Segnalazione del genitore alla scuola (ADR-0043). Si apre vuota dalla scheda della scuola,
 * oppure con il testo di una richiesta di aiuto del figlio, che il genitore rivede prima di inviare:
 * senza questo passo la scuola non riceve nulla.
 */
@Composable
fun SegnalaScuola(
    sessione: Sessione,
    s: StudenteScuola,
    testoIniziale: String = "",
    luogoIniziale: String = "",
    daQuandoIniziale: String = "",
    onChiudi: () -> Unit,
) {
    var tipo by remember { mutableStateOf("bullismo") }
    var testo by remember { mutableStateOf(testoIniziale) }
    var dove by remember { mutableStateOf(luogoIniziale) }
    var daQuando by remember { mutableStateOf(daQuandoIniziale) }
    var docente by remember { mutableStateOf<Int?>(null) }
    var docenti by remember { mutableStateOf<List<Pair<Int, String>>?>(null) }
    var errore by remember { mutableStateOf<String?>(null) }
    var inviata by remember { mutableStateOf(false) }
    var inCorso by remember { mutableStateOf(false) }
    val ambito = rememberCoroutineScope()
    LaunchedEffect(tipo) {
        if (tipo == "docente" && docenti == null) {
            when (val e = suspendIo { sessione.api(s.ruolo).docentiFiglio(s.id) }) {
                is Esito.Ok -> docenti = e.valore
                else -> errore = messaggio(e)
            }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!inCorso) onChiudi() },
        title = { Text(stringResource(R.string.segnala_scuola_titolo)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (inviata) {
                    Text(stringResource(R.string.segnala_scuola_inviata))
                    return@Column
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(tipo == "bullismo", { tipo = "bullismo"; docente = null }, { Text(stringResource(R.string.segnala_scuola_bullismo)) })
                    FilterChip(tipo == "docente", { tipo = "docente" }, { Text(stringResource(R.string.segnala_scuola_docente)) })
                }
                Text(
                    stringResource(if (tipo == "docente") R.string.segnala_scuola_chi_docente else R.string.segnala_scuola_chi_bullismo),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (tipo == "docente") {
                    if (docenti == null && errore == null) Text(stringResource(R.string.cf_caricamento))
                    docenti?.forEach { (id, nome) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = docente == id, onClick = { docente = id })
                            Text(nome)
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((k, t) in listOf("scuola" to R.string.aiuto_a_scuola, "online" to R.string.aiuto_online, "fuori" to R.string.aiuto_fuori)) {
                            FilterChip(dove == k, { dove = if (dove == k) "" else k }, { Text(stringResource(t)) })
                        }
                    }
                    OutlinedTextField(daQuando, { daQuando = it.take(100) }, label = { Text(stringResource(R.string.segnala_scuola_da_quando)) }, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(
                    testo,
                    { testo = it.take(4000) },
                    label = { Text(stringResource(R.string.segnala_scuola_cosa)) },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                errore?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            if (inviata) {
                Button(onClick = onChiudi) { Text(stringResource(R.string.aiuto_ho_letto_ok)) }
            } else {
                Button(
                    enabled = !inCorso && testo.isNotBlank() && (tipo != "docente" || docente != null),
                    onClick = {
                        inCorso = true
                        errore = null
                        ambito.launch {
                            val e = suspendIo {
                                sessione.api(s.ruolo).segnala(s.id, tipo, testo, if (tipo == "docente") "" else dove, if (tipo == "docente") "" else daQuando, docente)
                            }
                            inCorso = false
                            if (e is Esito.Ok) inviata = true else errore = messaggio(e)
                        }
                    },
                ) { Text(stringResource(R.string.segnala_scuola_invia)) }
            }
        },
        dismissButton = { if (!inviata) TextButton(onClick = onChiudi, enabled = !inCorso) { Text(stringResource(R.string.annulla)) } },
    )
}
