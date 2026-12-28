// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import android.media.RingtoneManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.eduwisp.famiglia.R
import org.eduwisp.famiglia.Sessione
import org.eduwisp.famiglia.api.Esito
import org.eduwisp.famiglia.api.PiantaSos
import org.eduwisp.famiglia.api.Sos

/** Ogni quanto l'app aperta controlla gli SOS (ADR-0045, prima versione senza notifiche push). */
const val SOS_OGNI_MS = 15_000L

/** Controlla gli SOS finché l'app è aperta; suona una volta per ogni SOS nuovo. */
@Composable
internal fun ControlloSos(sessione: Sessione, onSos: (List<Sos>) -> Unit) {
    val ctx = LocalContext.current
    val visti = remember { mutableSetOf<String>() }
    LaunchedEffect(Unit) {
        while (true) {
            val e = withContext(Dispatchers.IO) { sessione.api().sosAttivi() }
            if (e is Esito.Ok) {
                val nuovi = e.valore.filter { it.uid !in visti }
                if (nuovi.isNotEmpty()) {
                    visti += nuovi.map { it.uid }
                    try {
                        RingtoneManager.getRingtone(ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))?.play()
                    } catch (e: RuntimeException) {
                        // Nessun suono disponibile: resta il banner rosso.
                    }
                }
                onSos(e.valore)
            }
            delay(SOS_OGNI_MS)
        }
    }
}

/** Banner rosso in cima a ogni pagina, uno per SOS attivo. */
@Composable
internal fun BannerSos(s: Sos, onApri: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.error),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(stringResource(R.string.sos_banner, s.studente, s.classe), color = MaterialTheme.colorScheme.onError, fontWeight = FontWeight.Bold)
            Text(
                (s.zona.ifBlank { stringResource(R.string.sos_senza_zona) }) +
                    (s.chiStaAndando.takeIf { it.isNotBlank() }?.let { " · " + stringResource(R.string.sos_sta_andando, it) } ?: ""),
                color = MaterialTheme.colorScheme.onError,
            )
            TextButton(onClick = onApri) { Text(stringResource(R.string.sos_apri), color = MaterialTheme.colorScheme.onError) }
        }
    }
}

@Composable
internal fun DettaglioSos(sessione: Sessione, uid: String, solaLettura: Boolean, onIndietro: () -> Unit) {
    val scope = rememberCoroutineScope()
    var sos by remember { mutableStateOf<Sos?>(null) }
    var pianta by remember { mutableStateOf<PiantaSos?>(null) }
    var esito by remember { mutableStateOf("") }
    var errore by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(uid) {
        when (val e = withContext(Dispatchers.IO) { sessione.api().sos(uid) }) {
            is Esito.Ok -> {
                sos = e.valore
                if (e.valore.haPianta) (withContext(Dispatchers.IO) { sessione.api().sosPianta(uid) } as? Esito.Ok)?.let { pianta = it.valore }
            }
            else -> errore = messaggio(e)
        }
    }
    fun azione(nome: String) {
        scope.launch {
            when (val e = withContext(Dispatchers.IO) { sessione.api().sosAzione(uid, nome, esito) }) {
                is Esito.Ok -> {
                    sos = e.valore
                    errore = null
                }
                else -> errore = messaggio(e)
            }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = onIndietro) { Text(stringResource(R.string.indietro)) }
        val s = sos
        if (s == null) {
            Text(errore ?: stringResource(R.string.caricamento))
            return@Column
        }
        Text(stringResource(R.string.sos_banner, s.studente, s.classe), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(s.zona.ifBlank { stringResource(R.string.sos_senza_zona) }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
        if (s.pianta.isNotBlank()) Text(s.pianta, style = MaterialTheme.typography.bodySmall)
        pianta?.let { Pianta(it) }
        if (s.chiStaAndando.isNotBlank()) Text(stringResource(R.string.sos_sta_andando, s.chiStaAndando))
        if (s.stato == "chiuso") Text(stringResource(R.string.sos_chiuso))
        if (s.puoRispondere && !solaLettura) {
            if (s.stato == "attivo") {
                Button(onClick = { azione("vado") }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error), modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.sos_vado))
                }
            }
            OutlinedTextField(esito, { esito = it.take(1000) }, label = { Text(stringResource(R.string.sos_esito)) }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { azione("chiudi") }, enabled = esito.isNotBlank()) { Text(stringResource(R.string.sos_chiudi)) }
        }
        errore?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

/** Disegno semplice della pianta: zone, quella dell'SOS in rosso, il punto stimato. */
@Composable
private fun Pianta(p: PiantaSos) {
    val bordo = MaterialTheme.colorScheme.outline
    val rosso = MaterialTheme.colorScheme.error
    Canvas(Modifier.fillMaxWidth().aspectRatio((p.larghezza / p.altezza).toFloat().coerceIn(0.5f, 4f))) {
        val k = minOf(size.width / p.larghezza.toFloat(), size.height / p.altezza.toFloat())
        fun o(x: Double, y: Double) = Offset(x.toFloat() * k, y.toFloat() * k)
        for ((_, punti, questa) in p.zone) {
            if (punti.size < 3) continue
            val path = Path().apply {
                moveTo(o(punti[0].first, punti[0].second).x, o(punti[0].first, punti[0].second).y)
                punti.drop(1).forEach { (x, y) -> lineTo(o(x, y).x, o(x, y).y) }
                close()
            }
            if (questa) drawPath(path, rosso.copy(alpha = 0.35f))
            drawPath(path, bordo, style = Stroke(width = 2f))
        }
        if (p.x != null && p.y != null) {
            val c = o(p.x, p.y)
            p.incertezza?.let { drawCircle(rosso.copy(alpha = 0.15f), radius = it.toFloat() * k, center = c) }
            drawCircle(Color.White, radius = 10f, center = c)
            drawCircle(rosso, radius = 7f, center = c)
        }
    }
}
