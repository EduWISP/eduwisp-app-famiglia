// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.eduwisp.famiglia.R
import org.eduwisp.famiglia.Sessione
import org.eduwisp.famiglia.StudenteScuola
import org.eduwisp.famiglia.api.Esito
import org.eduwisp.famiglia.api.Figlio
import org.eduwisp.famiglia.api.FiglioBreve

/**
 * Il tablet della scuola nella pagina del figlio, accanto ai dispositivi personali (ADR-0026).
 * Se il figlio non è ancora abbinato, il genitore sceglie quale studente è.
 */
@Composable
fun SchedaScuola(sessione: Sessione, figlio: Int, giro: Int, onScuola: (StudenteScuola) -> Unit) {
    var abbinamenti by remember { mutableStateOf(sessione.abbinamenti) }
    val s = abbinamenti.studente(figlio)
    if (s != null) {
        var dati by remember(s) { mutableStateOf<Esito<Figlio>?>(null) }
        LaunchedEffect(s, giro) { dati = suspendIo { sessione.api(s.ruolo).figlio(s.id) } }
        Scheda(stringResource(R.string.tablet_della_scuola)) {
            when (val d = dati) {
                null -> Text(stringResource(R.string.cf_caricamento))
                is Esito.Ok -> {
                    val f = d.valore
                    Text(listOf(f.nome, f.classe).filter { it.isNotBlank() }.joinToString(" · "))
                    if (f.tablet.isEmpty()) Text(stringResource(R.string.nessun_tablet))
                    f.tablet.forEach { Text(statoTablet(it)) }
                    val inAttesa = f.richieste.count { it.stato == "pending" }
                    if (inAttesa > 0) Text(stringResource(R.string.scuola_richieste, inAttesa), color = MaterialTheme.colorScheme.primary)
                    OutlinedButton(onClick = { onScuola(s) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.scuola_apri))
                    }
                    var segnala by remember { mutableStateOf(false) }
                    OutlinedButton(onClick = { segnala = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.segnala_scuola_titolo))
                    }
                    if (segnala) SegnalaScuola(sessione, s, onChiudi = { segnala = false })
                }
                else -> Text(messaggio(d).orEmpty(), color = MaterialTheme.colorScheme.error)
            }
            Text(stringResource(R.string.scuola_mai_posizione), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = {
                sessione.abbinamenti = sessione.abbinamenti.togli(figlio)
                abbinamenti = sessione.abbinamenti
            }) { Text(stringResource(R.string.scuola_togli)) }
        }
        return
    }
    // Chi non ha figli nella scuola (o un altro ruolo) non vede niente.
    val ruolo = sessione.ruolo ?: return
    var studenti by remember { mutableStateOf<List<FiglioBreve>>(emptyList()) }
    LaunchedEffect(ruolo) { (suspendIo { sessione.api(ruolo).figli() } as? Esito.Ok)?.let { studenti = it.valore } }
    val liberi = studenti.filter { !it.maggiorenneSenzaConsenso && abbinamenti.figlio(StudenteScuola(ruolo, it.id)) == null }
    if (liberi.isEmpty()) return
    Scheda(stringResource(R.string.tablet_della_scuola)) {
        Text(stringResource(R.string.scuola_abbina))
        for (f in liberi) {
            OutlinedButton(onClick = {
                sessione.abbinamenti = sessione.abbinamenti.abbina(figlio, StudenteScuola(ruolo, f.id))
                abbinamenti = sessione.abbinamenti
            }, modifier = Modifier.fillMaxWidth()) {
                Text(listOf(f.nome, f.classe).filter { it.isNotBlank() }.joinToString(" · "))
            }
        }
    }
}
