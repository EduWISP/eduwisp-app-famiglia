// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import org.eduwisp.famiglia.R
import org.eduwisp.famiglia.api.AppInstallata
import org.eduwisp.famiglia.api.FiglioControllo
import org.eduwisp.famiglia.api.RegoleFiglio
import org.eduwisp.famiglia.api.TelefonoFiglio
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Cosa decide il genitore per un'app: libera (null), bloccata (0) o minuti al giorno. */
fun sceltaPer(r: RegoleFiglio, pacchetto: String): Int? = when {
    pacchetto in r.appBloccate -> 0
    pacchetto in r.limitiApp -> r.limitiApp[pacchetto]
    // Blocco generale: tutto ciò che il genitore non ha scelto è bloccato, anche le app nuove.
    r.soloScelte == true && pacchetto !in r.appScelte -> 0
    else -> null
}

/** Campi da inviare per cambiare una sola app, lasciando le altre come sono. */
fun campiPer(r: RegoleFiglio, pacchetto: String, scelta: Int?): JSONObject {
    val bloccate = r.appBloccate.toSet() - pacchetto + (if (scelta == 0) setOf(pacchetto) else emptySet())
    val limiti = r.limitiApp - pacchetto + (if (scelta != null && scelta > 0) mapOf(pacchetto to scelta) else emptyMap())
    val campi = JSONObject().put("app_bloccate", JSONArray(bloccate.sorted())).put("limiti_app", JSONObject(limiti))
    if (r.soloScelte == true) {
        val scelte = r.appScelte.toSet() - pacchetto + (if (scelta == null) setOf(pacchetto) else emptySet())
        campi.put("app_scelte", JSONArray(scelte.sorted()))
    }
    return campi
}

@Composable
private fun testoScelta(scelta: Int?): String = when (scelta) {
    null -> stringResource(R.string.app_libera)
    0 -> stringResource(R.string.app_bloccata)
    else -> stringResource(R.string.cf_al_giorno, durata(scelta * 60L))
}

/**
 * App installate, dispositivo per dispositivo: per ognuna libera, bloccata o a tempo.
 * Ogni dispositivo ha le sue app e le sue regole ([TelefonoFiglio.regoleApp]); con un server
 * più vecchio le regole sono quelle del figlio, uguali per tutti, e [onSalva] riceve null.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppDelFiglio(
    f: FiglioControllo,
    regoleFiglio: RegoleFiglio,
    solaLettura: Boolean,
    onSalva: (TelefonoFiglio?, JSONObject) -> Unit,
    onDecidi: (AppInstallata, Int?) -> Unit,
    onTempo: (AppInstallata) -> Unit,
    onIndietro: () -> Unit,
) {
    var cerca by remember { mutableStateOf("") }
    var scelta by remember { mutableStateOf<AppInstallata?>(null) }
    val dispositivi = f.telefoniAttivi.filter { it.regoleApp != null }
    var scelto by remember { mutableStateOf(dispositivi.firstOrNull()?.id) }
    val d = dispositivi.firstOrNull { it.id == scelto } ?: dispositivi.firstOrNull()
    val regole = d?.regoleApp ?: regoleFiglio
    val uso = f.usoOggi?.takeIf { it.giorno == LocalDate.now().toString() }?.app.orEmpty().associate { it.pacchetto to it.secondi }
    val app = (if (d != null) d.appInstallate else f.appInstallate).orEmpty()
        .filter { cerca.isBlank() || it.nome.contains(cerca.trim(), ignoreCase = true) }
    val nuove = (d?.appDaApprovare ?: f.appDaApprovare).map { it.pacchetto }.toSet()
    BackHandler(onBack = onIndietro)
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            TextButton(onClick = onIndietro) { Text(stringResource(R.string.indietro)) }
            Text(stringResource(R.string.app_di, f.nome), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            if (dispositivi.size > 1) {
                Text(stringResource(R.string.app_dispositivo), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (t in dispositivi) {
                        FilterChip(t.id == d?.id, { scelto = t.id; cerca = "" }, { Text(t.modello.ifBlank { "?" }) })
                    }
                }
            }
            if (d != null) Text(stringResource(R.string.app_regole_del_dispositivo, d.modello), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.app_spiegazione), style = MaterialTheme.typography.bodySmall)
            if (regole.approvaNuove != null) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.app_approva_nuove), fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.app_approva_nuove_spiegazione), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(regole.approvaNuove, { onSalva(d, JSONObject().put("approva_nuove", it)) }, enabled = !solaLettura)
                }
            }
            if (regole.soloScelte != null) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.app_blocca_tutte), fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.app_blocca_tutte_spiegazione), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(regole.soloScelte, { onSalva(d, JSONObject().put("solo_scelte", it)) }, enabled = !solaLettura)
                }
            }
            OutlinedTextField(cerca, { cerca = it }, label = { Text(stringResource(R.string.app_cerca)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        items(app, key = { it.pacchetto }) { a ->
            val s = sceltaPer(regole, a.pacchetto)
            Row(
                Modifier.fillMaxWidth().then(if (solaLettura) Modifier else Modifier.clickable { scelta = a }).padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(a.nome, fontWeight = FontWeight.SemiBold)
                    Text(if (a.pacchetto in nuove) stringResource(R.string.app_da_approvare) else testoScelta(s), color = if (s == 0 || a.pacchetto in nuove) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    f.tempoExtraApp?.get(a.pacchetto)?.let { Text(stringResource(R.string.cf_extra_app, it), style = MaterialTheme.typography.bodySmall) }
                }
                Text(durata(uso[a.pacchetto] ?: 0))
            }
            HorizontalDivider()
        }
        if (app.isEmpty()) item { Text(stringResource(R.string.app_nessuna), Modifier.padding(vertical = 16.dp)) }
    }
    scelta?.let { a ->
        ScegliPerApp(a, sceltaPer(regole, a.pacchetto), { scelta = null }, onTempo = { scelta = null; onTempo(a) }) {
            scelta = null
            if (a.pacchetto in nuove) onDecidi(a.copy(dispositivo = d?.id.orEmpty()), it) else onSalva(d, campiPer(regole, a.pacchetto, it))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScegliPerApp(a: AppInstallata, attuale: Int?, chiudi: () -> Unit, onTempo: () -> Unit, salva: (Int?) -> Unit) {
    var s by remember { mutableStateOf(attuale) }
    AlertDialog(
        onDismissRequest = chiudi,
        title = { Text(a.nome) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(s == null, { s = null }, { Text(stringResource(R.string.app_libera)) })
                    FilterChip(s == 0, { s = 0 }, { Text(stringResource(R.string.app_bloccata)) })
                }
                Text(stringResource(R.string.app_tempo_al_giorno))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in (listOf(15, 30, 60, 120) + listOfNotNull(attuale?.takeIf { it > 0 })).distinct().sorted()) {
                        FilterChip(s == m, { s = m }, { Text(durata(m * 60L)) })
                    }
                }
                TextButton(onClick = onTempo) { Text(stringResource(R.string.app_solo_oggi)) }
            }
        },
        confirmButton = { Button(onClick = { salva(s) }) { Text(stringResource(R.string.cf_salva)) } },
        dismissButton = { TextButton(onClick = chiudi) { Text(stringResource(R.string.cf_annulla)) } },
    )
}
