// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.LocalActivity
import androidx.fragment.app.FragmentActivity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.eduwisp.famiglia.R
import org.eduwisp.famiglia.Sessione
import org.eduwisp.famiglia.StudenteScuola
import org.eduwisp.famiglia.testoQr
import org.eduwisp.famiglia.api.Esito
import org.eduwisp.famiglia.api.AppFiglio
import org.eduwisp.famiglia.api.FiglioControllo
import org.eduwisp.famiglia.api.NumeroConsentito
import org.eduwisp.famiglia.api.Posizione
import org.eduwisp.famiglia.api.RegoleFiglio
import org.eduwisp.famiglia.api.TelefonoFiglio
import org.eduwisp.famiglia.api.luogoDi
import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

internal val Verde: Color @androidx.compose.runtime.Composable get() = if (Colori.attuale == Tavolozza.SCURO) Color(0xFF5EEAD4) else Color(0xFF0F766E)
internal val Rosso: Color @androidx.compose.runtime.Composable get() = if (Colori.attuale == Tavolozza.SCURO) Color(0xFFFCA5A5) else Color(0xFFB91C1C)

/** «2026-11-30T09:00:00+00:00» → millisecondi; null se non leggibile. */
private fun ms(iso: String?): Long? = try {
    iso?.let { OffsetDateTime.parse(it).toInstant().toEpochMilli() }
} catch (e: DateTimeParseException) {
    null
}

/** «5 minuti fa» nella lingua del telefono. */
@Composable
private fun fa(iso: String?): String {
    val t = ms(iso) ?: return stringResource(R.string.cf_mai)
    val adesso = System.currentTimeMillis()
    return if (adesso - t < 60_000) {
        stringResource(R.string.cf_adesso)
    } else {
        DateUtils.getRelativeTimeSpanString(t, adesso, DateUtils.MINUTE_IN_MILLIS).toString()
    }
}

private fun oraLocale(iso: String?): String = try {
    iso?.let { OffsetDateTime.parse(it).atZoneSameInstant(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")) }.orEmpty()
} catch (e: DateTimeParseException) {
    ""
}

fun durata(secondi: Long): String {
    val min = secondi / 60
    return when {
        min >= 60 && min % 60 == 0L -> "${min / 60} h"
        min >= 60 -> "${min / 60} h ${min % 60} min"
        else -> "$min min"
    }
}

/** Minuti da adesso alle 7 di domattina, per la pausa «fino a domattina». */
fun minutiFinoAlMattino(adesso: LocalDateTime = LocalDateTime.now()): Int {
    var mattino = adesso.toLocalDate().atTime(7, 0)
    if (!mattino.isAfter(adesso)) mattino = mattino.plusDays(1)
    return Duration.between(adesso, mattino).toMinutes().toInt().coerceIn(1, 24 * 60)
}

@Composable
internal fun Scheda(
    titolo: String? = null,
    colore: Color = MaterialTheme.colorScheme.surfaceVariant,
    contenuto: @Composable () -> Unit,
) = Card(Modifier.fillMaxWidth().padding(vertical = 6.dp), colors = CardDefaults.cardColors(containerColor = colore)) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        titolo?.let { Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
        contenuto()
    }
}

@Composable
private fun BottoneGrande(testo: String, abilitato: Boolean = true, azione: () -> Unit) =
    Button(onClick = azione, enabled = abilitato, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(testo) }

// --- Elenco ----------------------------------------------------------------------

@Composable
fun ElencoControllo(sessione: Sessione, solaLettura: Boolean, onSicurezza: () -> Unit, onFiglio: (Int) -> Unit) {
    var giro by remember { mutableIntStateOf(0) }
    var stato by remember { mutableStateOf<Esito<List<FiglioControllo>>?>(null) }
    var aggiungi by remember { mutableStateOf(false) }
    var invito by remember { mutableStateOf(false) }
    var rubrica by remember { mutableStateOf<List<NumeroConsentito>?>(null) }
    var erroreRubrica by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(giro) {
        stato = suspendIo { sessione.controllo().figli() }
        rubrica = (suspendIo { sessione.controllo().rubrica() } as? Esito.Ok)?.valore
    }
    fun cambiaRubrica(azione: () -> Esito<Unit>) {
        scope.launch {
            when (val e = suspendIo(azione)) {
                is Esito.Ok -> {
                    erroreRubrica = null
                    giro++
                }
                else -> erroreRubrica = messaggio(e)
            }
        }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Text(stringResource(R.string.cf_spiegazione), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 12.dp))
        }
        when (val s = stato) {
            null -> item { Text(stringResource(R.string.cf_caricamento)) }
            is Esito.Errore -> item {
                if (s.tipo == "totp_richiesto") {
                    // Posizione di un minore: con la sola password non si vede (ADR-0025).
                    Scheda(stringResource(R.string.cf_serve_verifica), MaterialTheme.colorScheme.primaryContainer) {
                        Text(stringResource(R.string.cf_serve_verifica_spiegazione))
                        BottoneGrande(stringResource(R.string.sicurezza_attiva_bottone), azione = onSicurezza)
                    }
                } else {
                    Text(
                        if (s.codice == 404) stringResource(R.string.cf_non_attivo) else s.messaggio,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            is Esito.Rete -> item { Text(messaggio(s).orEmpty(), color = MaterialTheme.colorScheme.error) }
            is Esito.Ok -> {
                items(s.valore, key = { it.id }) { f -> SchedaBreve(f) { onFiglio(f.id) } }
                if (s.valore.isEmpty()) item { Text(stringResource(R.string.cf_nessun_figlio), Modifier.padding(vertical = 8.dp)) }
                rubrica?.takeIf { s.valore.isNotEmpty() }?.let { numeri ->
                    item(key = "rubrica") {
                        Spacer(Modifier.height(8.dp))
                        RubricaFamiglia(
                            numeri,
                            solaLettura,
                            onAggiungi = { nome, numero -> cambiaRubrica { sessione.controllo().aggiungiNumero(nome, numero) } },
                            onTogli = { n -> cambiaRubrica { sessione.controllo().togliNumero(n.id) } },
                        )
                        erroreRubrica?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                }
                if (!solaLettura) {
                    item {
                        Spacer(Modifier.height(8.dp))
                        BottoneGrande(stringResource(R.string.cf_aggiungi_figlio)) { aggiungi = true }
                        OutlinedButton(onClick = { invito = true }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Text(stringResource(R.string.cf_ho_codice_invito))
                        }
                    }
                }
            }
        }
    }
    if (invito) {
        AccettaInvito(sessione, { invito = false }) {
            invito = false
            giro++
            onFiglio(it)
        }
    }
    if (aggiungi) {
        AggiungiFiglio(sessione, { aggiungi = false }) {
            aggiungi = false
            giro++
            onFiglio(it)
        }
    }
}

@Composable
private fun SchedaBreve(f: FiglioControllo, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(f.nome, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                val da = f.avvisiDaLeggere + f.richiesteInAttesa
                if (da > 0) Badge { Text("$da") }
            }
            when {
                f.telefoni.isEmpty() -> Text(stringResource(R.string.cf_nessun_telefono))
                // Una protezione davvero spenta conta più di un dispositivo spento o da configurare.
                f.telefoniAttivi.any { !it.protetto && !it.daConfigurare && !it.nonRisponde } ->
                    Text("⚠ " + stringResource(R.string.cf_protezione_spenta), color = Rosso)
                // Spento o senza rete: non è una protezione spenta.
                f.telefoniAttivi.any { it.nonRisponde && !it.daConfigurare } -> {
                    val t = f.telefoniAttivi.first { it.nonRisponde && !it.daConfigurare }
                    val nome = t.modello.ifBlank { stringResource(if (t.computer) R.string.cf_computer else if (t.tablet) R.string.cf_tablet else R.string.cf_telefono) }
                    Text("⏻ " + stringResource(R.string.cf_non_risponde_di, nome), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                f.telefoniAttivi.all { it.protetto } -> Text("✓ " + stringResource(R.string.cf_tutto_a_posto), color = Verde)
                else -> Text("… " + stringResource(R.string.cf_da_configurare), color = MaterialTheme.colorScheme.primary)
            }
            f.posizione?.let { Text(stringResource(R.string.cf_posizione_di, fa(it.il)), style = MaterialTheme.typography.bodySmall) }
            if (f.richiesteInAttesa > 0) Text(stringResource(R.string.cf_richieste_attesa, f.richiesteInAttesa), color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun AccettaInvito(sessione: Sessione, chiudi: () -> Unit, fatto: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var codice by remember { mutableStateOf("") }
    var errore by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = chiudi,
        title = { Text(stringResource(R.string.cf_ho_codice_invito)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.cf_invito_inserisci))
                OutlinedTextField(
                    codice,
                    { v -> codice = v.uppercase().filter { it.isLetterOrDigit() }.take(10) },
                    label = { Text(stringResource(R.string.cf_codice_invito)) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace),
                )
                errore?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(enabled = codice.length == 10, onClick = {
                scope.launch {
                    when (val e = suspendIo { sessione.controllo().accettaInvito(codice) }) {
                        is Esito.Ok -> fatto(e.valore.id)
                        else -> errore = messaggio(e)
                    }
                }
            }) { Text(stringResource(R.string.cf_continua)) }
        },
        dismissButton = { TextButton(onClick = chiudi) { Text(stringResource(R.string.cf_annulla)) } },
    )
}

@Composable
private fun AggiungiFiglio(sessione: Sessione, chiudi: () -> Unit, fatto: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val res = LocalResources.current
    var nome by remember { mutableStateOf("") }
    var anno by remember { mutableStateOf("") }
    var errore by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = chiudi,
        title = { Text(stringResource(R.string.cf_aggiungi_figlio)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nome, { nome = it.take(60) }, label = { Text(stringResource(R.string.cf_nome)) }, singleLine = true)
                OutlinedTextField(
                    anno,
                    // La tastiera numerica non ha il tasto «/»: il genitore scrive solo le
                    // cifre (gg mm aaaa) e le barre le mettiamo noi. 15052013 -> 15/05/2013.
                    { v ->
                        val cifre = v.filter { it.isDigit() }.take(8)
                        anno = buildString {
                            cifre.forEachIndexed { i, c ->
                                if (i == 2 || i == 4) append('/')
                                append(c)
                            }
                        }
                    },
                    label = { Text(stringResource(R.string.cf_nascita)) },
                    placeholder = { Text("15/05/2013") },
                    supportingText = { Text(stringResource(R.string.cf_nascita_perche)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                errore?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(enabled = nome.isNotBlank(), onClick = {
                val data = anno.takeIf { it.isNotBlank() }?.let {
                    try {
                        LocalDate.parse(it, DateTimeFormatter.ofPattern("d/M/yyyy")).toString()
                    } catch (e: DateTimeParseException) {
                        errore = res.getString(R.string.cf_nascita_errore)
                        return@Button
                    }
                }
                scope.launch {
                    when (val e = suspendIo { sessione.controllo().aggiungiFiglio(nome.trim(), data) }) {
                        is Esito.Ok -> fatto(e.valore.id)
                        else -> errore = messaggio(e)
                    }
                }
            }) { Text(stringResource(R.string.cf_aggiungi)) }
        },
        dismissButton = { TextButton(onClick = chiudi) { Text(stringResource(R.string.cf_annulla)) } },
    )
}

// --- Scheda del figlio -----------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchedaFiglioControllo(
    sessione: Sessione,
    id: Int,
    solaLettura: Boolean,
    onScuola: (StudenteScuola) -> Unit,
    onIndietro: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val res = LocalResources.current
    var giro by remember { mutableIntStateOf(0) }
    var stato by remember { mutableStateOf<Esito<FiglioControllo>?>(null) }
    var avviso by remember { mutableStateOf<String?>(null) }
    var codice by remember { mutableStateOf(false) }
    var modificaRegole by remember { mutableStateOf(false) }
    // Regole di un solo dispositivo (id), o null per «Tutti».
    var regoleDi by remember { mutableStateOf<String?>(null) }
    // Scheda del dispositivo mostrata quando ce n'è più d'uno (sezione Telefoni).
    var schedaDispositivo by remember { mutableStateOf(0) }
    var spegniPc by remember { mutableStateOf<TelefonoFiglio?>(null) }
    var confermaRimozione by remember { mutableStateOf<String?>(null) }
    var togli by remember { mutableStateOf<String?>(null) }
    var invita by remember { mutableStateOf(false) }
    var tempoApp by remember { mutableStateOf<Pair<String, String>?>(null) }
    var altreApp by remember { mutableStateOf(false) }
    var gestisciApp by remember { mutableStateOf(false) }
    var cambiaPin by remember { mutableStateOf(false) }
    var nuovoLuogo by remember { mutableStateOf<Posizione?>(null) }
    var esci by remember { mutableStateOf(false) }
    LaunchedEffect(id, giro) { stato = suspendIo { sessione.controllo().figlio(id) } }
    // Si aggiorna da sola ogni minuto, ogni 5 secondi durante la posizione in tempo reale.
    val seguo = (stato as? Esito.Ok)?.valore?.telefoni.orEmpty().any { (it.dalVivo ?: 0) > 0 }
    LaunchedEffect(id, seguo) {
        while (true) {
            delay(if (seguo) 5_000 else 60_000)
            giro++
        }
    }
    fun esegui(azione: () -> Esito<Unit>) {
        scope.launch {
            avviso = messaggio(suspendIo(azione))
            giro++
        }
    }

    val f = (stato as? Esito.Ok)?.valore
    if (gestisciApp && f?.regole != null) {
        Column(Modifier.fillMaxSize()) {
            avviso?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error) }
            AppDelFiglio(
                f,
                f.regole,
                solaLettura,
                onSalva = { d, campi ->
                    esegui { if (d != null) sessione.controllo().dispositivo(d.id, campi) else sessione.controllo().regole(f.id, campi) }
                },
                onDecidi = { a, minuti -> esegui { sessione.controllo().decidiApp(f.id, a.pacchetto, minuti, a.dispositivo) } },
                onTempo = { tempoApp = it.pacchetto to it.nome },
                onIndietro = { gestisciApp = false },
            )
        }
    } else LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            TextButton(onClick = onIndietro) { Text(stringResource(R.string.indietro)) }
            if (stato is Esito.Errore || stato is Esito.Rete) Text(messaggio(stato!!).orEmpty(), color = MaterialTheme.colorScheme.error)
        }
        if (f == null) return@LazyColumn
        item {
            Text(f.nome, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            avviso?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }

        // 0. Richieste di aiuto (ADR-0043): prima di tutto quelle da leggere; se sono tutte lette, l'ultima.
        for (a in f.aiuto.filter { !it.letta }.ifEmpty { f.aiuto.take(1) }) {
            item(key = "aiuto${a.id}") {
                val studente = sessione.abbinamenti.studente(f.id)
                var inoltra by remember { mutableStateOf(false) }
                AiutoScheda(
                    f.nome,
                    a,
                    solaLettura,
                    quando = { fa(it) },
                    onLetta = { esegui { sessione.controllo().aiutoLetto(a.id) } },
                    onInoltra = studente?.let { { inoltra = true } },
                )
                if (inoltra && studente != null) {
                    SegnalaScuola(sessione, studente, a.testo, a.luogo, a.daQuando, onChiudi = { inoltra = false })
                }
            }
        }

        // 1. Cose da decidere, in alto.
        val inAttesa = f.richieste.filter { it.stato == "pending" }
        for (r in inAttesa) {
            item(key = "r${r.id}") {
                Scheda(colore = MaterialTheme.colorScheme.primaryContainer) {
                    Text(if (r.app.isBlank()) stringResource(R.string.cf_chiede_tempo, f.nome, r.minuti) else stringResource(R.string.cf_chiede_tempo_app, f.nome, r.minuti, r.app), style = MaterialTheme.typography.titleMedium)
                    if (r.nota.isNotBlank()) Text("«${r.nota}»")
                    if (!solaLettura) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { esegui { sessione.controllo().decidiTempoExtra(r.id, true) } }, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.cf_si))
                            }
                            OutlinedButton(onClick = { esegui { sessione.controllo().decidiTempoExtra(r.id, false) } }, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.cf_no))
                            }
                        }
                    }
                }
            }
        }
        for (a in f.appDaApprovare) {
            item(key = "nuova${a.dispositivo}${a.pacchetto}") {
                Scheda(colore = MaterialTheme.colorScheme.primaryContainer) {
                    Text(stringResource(R.string.app_nuova, f.nome, a.nome), style = MaterialTheme.typography.titleMedium)
                    if (a.modello.isNotBlank()) Text(stringResource(R.string.app_nuova_su, a.modello), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.app_nuova_spiegazione), style = MaterialTheme.typography.bodySmall)
                    if (!solaLettura) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { esegui { sessione.controllo().decidiApp(f.id, a.pacchetto, null, a.dispositivo) } }, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.cf_consenti))
                            }
                            OutlinedButton(onClick = { esegui { sessione.controllo().decidiApp(f.id, a.pacchetto, 30, a.dispositivo) } }, modifier = Modifier.weight(1f)) {
                                Text(durata(30 * 60L))
                            }
                            OutlinedButton(onClick = { esegui { sessione.controllo().decidiApp(f.id, a.pacchetto, 0, a.dispositivo) } }, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.app_blocca))
                            }
                        }
                    }
                }
            }
        }
        for (t in f.telefoni.filter { it.rimozioneChiesta }) {
            item(key = "rim${t.id}") {
                Scheda(colore = MaterialTheme.colorScheme.primaryContainer) {
                    Text(stringResource(R.string.cf_chiede_rimozione, f.nome, t.modello), style = MaterialTheme.typography.titleMedium)
                    if (!solaLettura) {
                        OutlinedButton(onClick = { confermaRimozione = t.id }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.cf_consenti_rimozione))
                        }
                    }
                }
            }
        }
        // Le richieste di tempo extra hanno già la loro scheda in alto.
        val nonLetti = f.avvisi.filter { !it.letto && it.tipo != "extra_time" && it.tipo != "new_app" }
        if (nonLetti.isNotEmpty()) {
            item {
                Scheda(stringResource(R.string.cf_avvisi), MaterialTheme.colorScheme.errorContainer) {
                    nonLetti.take(5).forEach { a -> Text("• " + testoAvviso(a.tipo, a.dettaglio, a.dispositivo) + " · " + fa(a.il)) }
                    if (!solaLettura) {
                        TextButton(onClick = { esegui { sessione.controllo().avvisiLetti(f.id) } }) { Text(stringResource(R.string.cf_ho_visto)) }
                    }
                }
            }
        }

        // Il tablet della scuola, insieme ai dispositivi personali (ADR-0026).
        item(key = "scuola") { SchedaScuola(sessione, f.id, giro, onScuola) }

        // 2. Nessun telefono: come collegarlo.
        if (f.telefoni.isEmpty()) {
            item {
                Scheda(stringResource(R.string.cf_collega_titolo, f.nome)) {
                    Text(stringResource(R.string.cf_collega_passi))
                    if (!solaLettura) BottoneGrande(stringResource(R.string.cf_collega_telefono)) { codice = true }
                }
            }
        }

        // 3. Dove si trova.
        if (f.telefoni.isNotEmpty()) {
            item {
                Scheda(stringResource(R.string.cf_dove)) {
                    val p = f.posizione
                    val daSeguire = f.telefoniAttivi.filter { it.posizioneAttiva == true && it.dalVivo != null }
                    if (seguo) {
                        Text(stringResource(R.string.vivo_attivo), color = Verde, fontWeight = FontWeight.SemiBold)
                    } else if (daSeguire.isNotEmpty() && !solaLettura) {
                        BottoneGrande(stringResource(R.string.vivo_segui)) {
                            esegui {
                                // Tutti i dispositivi con la posizione accesa; si segnala il primo errore.
                                val esiti = daSeguire.map { sessione.controllo().seguiOra(it.id) }
                                esiti.firstOrNull { it !is Esito.Ok } ?: esiti.first()
                            }
                        }
                        Text(stringResource(R.string.vivo_spiegazione), style = MaterialTheme.typography.bodySmall)
                    }
                    if (p == null) {
                        Text(stringResource(if (f.maggiorenne) R.string.cf_posizione_maggiorenne else R.string.cf_posizione_nessuna, f.nome))
                    } else {
                        luogoDi(f.luoghi.orEmpty(), p)?.let {
                            Text("📍 " + it.nome, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = Verde)
                        }
                        if (p.indirizzo.isNotBlank()) {
                            // Via e numero civico, per capire a colpo d'occhio dove si trova.
                            Text("🏠 " + p.indirizzo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Text(stringResource(R.string.cf_aggiornata, fa(p.il)) + (p.precisioneM?.let { " · ±$it m" } ?: ""))
                        Mappa(sessione.serverControllo, p.lat, p.lon, p.precisioneM)
                        OutlinedButton(onClick = {
                            val geo = Uri.parse("geo:${p.lat},${p.lon}?q=${p.lat},${p.lon}(${Uri.encode(f.nome)})")
                            try {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, geo))
                            } catch (e: ActivityNotFoundException) {
                                avviso = res.getString(R.string.cf_nessuna_app_mappe)
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cf_apri_mappe)) }
                        Text(stringResource(R.string.cf_solo_ultima), style = MaterialTheme.typography.bodySmall)
                        if (p.indirizzo.isNotBlank()) Text(stringResource(R.string.cf_indirizzo_fonte), style = MaterialTheme.typography.bodySmall)
                        if (f.luoghi != null && !solaLettura) {
                            OutlinedButton(onClick = { nuovoLuogo = p }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.luogo_salva)) }
                        }
                    }
                    for (l in f.luoghi.orEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("📍 ${l.nome}", Modifier.weight(1f))
                            if (!solaLettura) TextButton(onClick = { esegui { sessione.controllo().togliLuogo(l.id) } }) { Text(stringResource(R.string.cf_togli)) }
                        }
                    }
                }
            }
        }

        // 4. Pausa.
        val pausa = f.regole?.pausaFino
        item {
            Scheda(stringResource(R.string.cf_pausa)) {
                if (pausa != null) {
                    Text(stringResource(R.string.cf_in_pausa, oraLocale(pausa)), color = Rosso, style = MaterialTheme.typography.titleMedium)
                    if (!solaLettura) {
                        OutlinedButton(onClick = { esegui { sessione.controllo().pausa(f.id, 0) } }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.cf_togli_pausa))
                        }
                    }
                } else {
                    Text(stringResource(R.string.cf_pausa_spiegazione))
                    if (!solaLettura) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { esegui { sessione.controllo().pausa(f.id, 15) } }) { Text("15 min") }
                            OutlinedButton(onClick = { esegui { sessione.controllo().pausa(f.id, 60) } }) { Text("1 h") }
                            OutlinedButton(onClick = { esegui { sessione.controllo().pausa(f.id, minutiFinoAlMattino()) } }) {
                                Text(stringResource(R.string.cf_fino_domattina))
                            }
                        }
                    }
                }
            }
        }

        // 5. Tempo di oggi.
        item {
            Scheda(stringResource(R.string.cf_oggi)) {
                val oggi = f.usoOggi?.takeIf { it.giorno == LocalDate.now().toString() }
                val usato = oggi?.totale ?: 0
                val limite = f.regole?.limiteGiornaliero
                Text(durata(usato), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                if (limite != null) {
                    val totale = (limite + f.tempoExtraOggi) * 60L
                    LinearProgressIndicator(progress = { (usato.toFloat() / totale).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(8.dp))
                    Text(stringResource(R.string.cf_su, durata(totale)) + if (f.tempoExtraOggi > 0) " " + stringResource(R.string.cf_con_extra, f.tempoExtraOggi) else "")
                }
                if (f.telefoniAttivi.size > 1) Text(stringResource(R.string.cf_totale_dispositivi), style = MaterialTheme.typography.bodySmall)
                val extra = f.tempoExtraApp
                val uso = oggi?.app.orEmpty().associate { it.pacchetto to it.secondi }
                val nomi = nomiApp(f)
                // Solo le app usate oggi (o con tempo extra): le altre sono nella scheda «App».
                val usate = oggi?.app.orEmpty().filter { it.secondi >= 60 }.sortedByDescending { it.secondi }.map { it.pacchetto }
                val mostrate = if (altreApp) usate else usate.take(5)
                val elenco = mostrate + extra.orEmpty().keys.filter { it !in mostrate }
                for (p in elenco) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(nomi[p] ?: p)
                            extra?.get(p)?.let { Text(stringResource(R.string.cf_extra_app, it), color = Verde, style = MaterialTheme.typography.bodySmall) }
                        }
                        Text(durata(uso[p] ?: 0), fontWeight = FontWeight.SemiBold)
                        if (extra != null && !solaLettura) {
                            TextButton(onClick = { tempoApp = p to (nomi[p] ?: p) }) { Text(stringResource(R.string.cf_piu_tempo)) }
                        }
                    }
                }
                if (usate.size > 5) {
                    TextButton(onClick = { altreApp = !altreApp }) { Text(stringResource(if (altreApp) R.string.cf_meno_app else R.string.cf_tutte_app)) }
                }
            }
        }

        // Tutte le app installate: libera, bloccata o a tempo.
        f.appInstallate?.let { app ->
            item(key = "app") {
                Scheda(stringResource(R.string.app_titolo)) {
                    Text(if (app.isEmpty()) stringResource(R.string.app_nessuna) else stringResource(R.string.app_quante, app.size))
                    BottoneGrande(stringResource(R.string.app_gestisci), app.isNotEmpty()) { gestisciApp = true }
                }
            }
        }

        f.numeriConsentiti?.let { numeri ->
            item(key = "chiamate") {
                Chiamate(
                    f,
                    numeri,
                    solaLettura,
                    onBlocca = { si -> esegui { sessione.controllo().regole(f.id, JSONObject().put("blocca_chiamate", si)) } },
                )
            }
        }
        // Filtro dei siti per età (ADR-0042).
        f.filtroWeb?.let { w ->
            item(key = "filtro_web") {
                FiltroWebScheda(
                    w,
                    solaLettura,
                    quando = { fa(it) },
                    onSalva = { campi -> esegui { sessione.controllo().filtroWeb(f.id, campi) } },
                    onDecidi = { id, si -> esegui { sessione.controllo().decidiSito(id, si) } },
                )
            }
        }
        // 6. Regole: per «Tutti» o per un solo dispositivo.
        f.regole?.let { rFiglio ->
            item {
                val perDispositivo = f.telefoniAttivi.filter { it.regoleApp != null }
                val d = perDispositivo.firstOrNull { it.id == regoleDi }
                val r = d?.regoleApp ?: rFiglio
                Scheda(stringResource(R.string.cf_regole)) {
                    if (perDispositivo.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(d == null, { regoleDi = null }, { Text(stringResource(R.string.cf_tutti)) })
                            for (t in perDispositivo) FilterChip(t.id == d?.id, { regoleDi = t.id }, { Text(nomeDispositivo(t)) })
                        }
                        Text(
                            if (d == null) stringResource(R.string.cf_regole_tutti_spiega) else stringResource(R.string.app_regole_del_dispositivo, nomeDispositivo(d)),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    val limite = r.limiteGiornaliero?.let { stringResource(R.string.cf_al_giorno, durata(it * 60L)) } ?: stringResource(R.string.cf_nessun_limite)
                    Text("⏱ " + if (d == null && perDispositivo.isNotEmpty() && r.limiteGiornaliero != null) stringResource(R.string.cf_totale_tutti, limite) else limite)
                    Text("🌙 " + if (r.notteDalle != null && r.notteFino != null) stringResource(R.string.cf_notte, r.notteDalle, r.notteFino) else stringResource(R.string.cf_nessuna_notte))
                    val nomi = nomiApp(f)
                    Text("🚫 " + if (r.appBloccate.isEmpty()) stringResource(R.string.cf_nessuna_bloccata) else r.appBloccate.joinToString(", ") { nomi[it] ?: it })
                    for ((p, m) in r.limitiApp) Text("⏳ " + (nomi[p] ?: p) + ": " + stringResource(R.string.cf_al_giorno, durata(m * 60L)))
                    if (!solaLettura) BottoneGrande(stringResource(R.string.cf_cambia_regole)) { modificaRegole = true }
                }
            }
        }

        // 7. Telefoni.
        if (f.telefoni.isNotEmpty()) {
            item {
                Scheda(stringResource(R.string.cf_telefoni)) {
                    val dispositivoRiga: @Composable (TelefonoFiglio) -> Unit = { t ->
                        Text(t.modello.ifBlank { stringResource(if (t.computer) R.string.cf_computer else if (t.tablet) R.string.cf_tablet else R.string.cf_telefono) }, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.cf_ultimo_contatto, fa(t.ultimoContatto)), style = MaterialTheme.typography.bodySmall)
                        val spente = t.protezioni.filterValues { !it }.keys
                        when {
                            t.rimozioneConsentita -> Text(stringResource(R.string.cf_rimozione_consentita), style = MaterialTheme.typography.bodySmall)
                            t.daConfigurare -> Text("… " + stringResource(R.string.cf_da_configurare), color = MaterialTheme.colorScheme.primary)
                            t.nonRisponde -> Text("⏻ " + stringResource(R.string.cf_non_risponde), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            spente.isEmpty() -> Text("✓ " + stringResource(R.string.cf_protezioni_ok), color = Verde)
                            else -> Text("⚠ " + stringResource(R.string.cf_protezioni_spente, spente.joinToString(", ") { nomeProtezione(ctx, it) }), color = Rosso)
                        }
                        if (t.posizioneAttiva != null && !t.rimozioneConsentita) {
                            ImpostazioniDispositivo(t, solaLettura) { campi -> esegui { sessione.controllo().dispositivo(t.id, campi) } }
                        }
                        if (t.computer && !t.rimozioneConsentita && !solaLettura) {
                            val alle = t.spegniAlle?.let { oraLocale(it) }?.takeIf { it.isNotEmpty() }
                            if (alle != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("⏻ " + stringResource(R.string.cf_si_spegne_alle, alle), color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { esegui { sessione.controllo().dispositivo(t.id, JSONObject().put("spegni", JSONObject.NULL)) } }) {
                                        Text(stringResource(R.string.cf_annulla))
                                    }
                                }
                            } else {
                                OutlinedButton(onClick = { spegniPc = t }, modifier = Modifier.fillMaxWidth()) { Text("⏻ " + stringResource(R.string.cf_spegni_pc)) }
                            }
                        }
                        if (t.aggiornamentoDaAutorizzare) {
                            Text("↑ " + stringResource(R.string.cf_aggiornamento_pronto, t.aggiornamentoDisponibile), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                            if (!solaLettura) {
                                val activity = LocalActivity.current as? FragmentActivity
                                val titoloPin = stringResource(R.string.cf_autorizza_aggiornamento)
                                val sottoPin = stringResource(R.string.cf_autorizza_conferma, t.aggiornamentoDisponibile, nomeDispositivo(t))
                                Button(onClick = {
                                    // Ogni volta impronta o PIN: un aggiornamento cambia il programma sul dispositivo del figlio.
                                    if (activity != null) {
                                        confermaIdentita(activity, titoloPin, sottoPin) { esegui { sessione.controllo().autorizzaAggiornamento(t.id) } }
                                    }
                                }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.cf_autorizza_aggiornamento))
                                }
                            }
                        } else if (t.aggiornamentoAutorizzato.isNotEmpty()) {
                            Text("✓ " + stringResource(R.string.cf_aggiornamento_autorizzato, t.aggiornamentoAutorizzato), color = Verde, style = MaterialTheme.typography.bodySmall)
                        }
                        if (!solaLettura) {
                            TextButton(onClick = { togli = t.id }) { Text(stringResource(R.string.cf_togli_telefono)) }
                        }
                    }
                    val telefoni = f.telefoni
                    // Con più dispositivi: una scheda per ciascuno, invece di una pagina che scorre.
                    if (telefoni.size > 1) {
                        val sel = schedaDispositivo.coerceIn(0, telefoni.lastIndex)
                        ScrollableTabRow(selectedTabIndex = sel, edgePadding = 0.dp) {
                            telefoni.forEachIndexed { i, t ->
                                Tab(selected = i == sel, onClick = { schedaDispositivo = i }, text = { Text(nomeDispositivo(t)) })
                            }
                        }
                        dispositivoRiga(telefoni[sel])
                    } else {
                        telefoni.forEach { dispositivoRiga(it) }
                    }
                    if (!solaLettura) TextButton(onClick = { codice = true }) { Text(stringResource(R.string.cf_collega_altro)) }
                    if (!solaLettura && f.pinImpostato != null) {
                        TextButton(onClick = { cambiaPin = true }) { Text(stringResource(if (f.pinImpostato) R.string.pin_cambia else R.string.pin_scegli)) }
                    }
                }
            }
        }
        // 8. Chi segue il figlio.
        item {
            Scheda(stringResource(R.string.cf_famiglia)) {
                Text(stringResource(R.string.cf_familiari, f.familiari.joinToString(", ")))
                // Il ruolo accanto al nome: distingue anche due familiari con lo stesso nome.
                if (f.mioRuolo != null && !solaLettura) {
                    Text(stringResource(R.string.cf_tu_sei), fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "papa" to R.string.ruolo_papa, "mamma" to R.string.ruolo_mamma, "nonno" to R.string.ruolo_nonno,
                            "nonna" to R.string.ruolo_nonna, "tutore" to R.string.ruolo_tutore,
                        ).forEach { (r, testo) ->
                            FilterChip(f.mioRuolo == r, { esegui { sessione.controllo().ruolo(if (f.mioRuolo == r) "" else r) } }, { Text(stringResource(testo)) })
                        }
                    }
                }
                if (f.accessiPosizione.isNotEmpty()) {
                    Text(stringResource(R.string.cf_accessi_titolo), fontWeight = FontWeight.SemiBold)
                    f.accessiPosizione.take(5).forEach { (chi, il) -> Text("• $chi · ${fa(il)}", style = MaterialTheme.typography.bodySmall) }
                }
                if (!solaLettura) {
                    if (f.familiari.size < 2) Text(stringResource(R.string.cf_invita_perche), style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = { invita = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.cf_invita))
                    }
                    TextButton(onClick = { esci = true }) { Text(stringResource(R.string.cf_smetti, f.nome)) }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    // Prima il PIN, poi il QR: sul dispositivo del figlio non si deve scrivere niente.
    if (codice && f != null && f.pinImpostato == false) {
        ScegliPin(sessione, f.id, f.nome, { codice = false }) { giro++ }
    } else if (codice && f != null) {
        CodiceCollegamento(sessione, f) { codice = false; giro++ }
    }
    if (cambiaPin && f != null) ScegliPin(sessione, f.id, f.nome, { cambiaPin = false }) { cambiaPin = false; giro++ }
    if (modificaRegole && f?.regole != null) {
        val d = f.telefoniAttivi.firstOrNull { it.id == regoleDi && it.regoleApp != null }
        ModificaRegole(f, d?.regoleApp ?: f.regole, { modificaRegole = false }, d?.let { nomeDispositivo(it) }) { campi ->
            modificaRegole = false
            esegui { if (d != null) sessione.controllo().dispositivo(d.id, campi) else sessione.controllo().regole(f.id, campi) }
        }
    }
    spegniPc?.let { t ->
        SpegniPc(nomeDispositivo(t), { spegniPc = null }) { minuti ->
            spegniPc = null
            esegui { sessione.controllo().dispositivo(t.id, JSONObject().put("spegni", minuti)) }
        }
    }
    nuovoLuogo?.let { p ->
        SalvaLuogo({ nuovoLuogo = null }) { nome, raggio ->
            nuovoLuogo = null
            esegui { sessione.controllo().salvaLuogo(id, nome, p.lat, p.lon, raggio) }
        }
    }
    tempoApp?.let { (pacchetto, nome) ->
        ConcediTempo(nome, { tempoApp = null }) { minuti ->
            tempoApp = null
            esegui { sessione.controllo().concediTempo(id, minuti, pacchetto, nome) }
        }
    }
    // Le azioni che tolgono protezione chiedono impronta o PIN del genitore (ADR-0035, punto 6).
    val attivita = LocalActivity.current as? FragmentActivity
    val conIdentita: ((String, String, () -> Unit) -> Unit)? = attivita?.let { a -> { t, st, ok -> confermaIdentita(a, t, st, ok) } }
    val sottoIdentita = stringResource(R.string.conferma_identita)
    val titoloSmetti = stringResource(R.string.cf_smetti, f?.nome.orEmpty())
    val sottoSmetti = sottoIdentita
    val titoloTogli = stringResource(R.string.cf_togli_telefono)
    val sottoTogli = sottoIdentita
    val titoloRimozione = stringResource(R.string.cf_consenti_rimozione)
    val sottoRimozione = sottoIdentita
    if (invita && f != null) Invita(sessione, f) { invita = false }
    if (esci && f != null) {
        val ultimo = f.familiari.size <= 1
        AlertDialog(
            onDismissRequest = { esci = false },
            title = { Text(stringResource(R.string.cf_smetti, f.nome)) },
            text = {
                Text(
                    stringResource(
                        if (ultimo) R.string.cf_smetti_ultimo else R.string.cf_smetti_spiegazione,
                        f.nome,
                    ),
                )
            },
            confirmButton = {
                Button(onClick = {
                    esci = false
                    // Smettere di seguire un figlio toglie protezione: impronta o PIN ogni volta (ADR-0035).
                    conIdentita?.invoke(titoloSmetti, sottoSmetti) {
                        scope.launch {
                            val e = suspendIo { sessione.controllo().esci(f.id) }
                            if (e is Esito.Ok) {
                                sessione.abbinamenti = sessione.abbinamenti.togli(f.id)
                                onIndietro()
                            } else avviso = messaggio(e)
                        }
                    }
                }, colors = if (ultimo) ButtonDefaults.buttonColors(containerColor = Rosso) else ButtonDefaults.buttonColors()) {
                    Text(stringResource(R.string.cf_smetti_conferma))
                }
            },
            dismissButton = { TextButton(onClick = { esci = false }) { Text(stringResource(R.string.cf_annulla)) } },
        )
    }
    togli?.let { tel ->
        AlertDialog(
            onDismissRequest = { togli = null },
            title = { Text(stringResource(R.string.cf_togli_telefono)) },
            text = { Text(stringResource(R.string.cf_togli_spiegazione)) },
            confirmButton = {
                Button(onClick = {
                    togli = null
                    conIdentita?.invoke(titoloTogli, sottoTogli) { esegui { sessione.controllo().togliTelefono(tel) } }
                }) { Text(stringResource(R.string.cf_togli)) }
            },
            dismissButton = { TextButton(onClick = { togli = null }) { Text(stringResource(R.string.cf_annulla)) } },
        )
    }
    confermaRimozione?.let { tel ->
        AlertDialog(
            onDismissRequest = { confermaRimozione = null },
            title = { Text(stringResource(R.string.cf_consenti_rimozione)) },
            text = { Text(stringResource(R.string.cf_consenti_rimozione_spiegazione, f?.nome.orEmpty())) },
            confirmButton = {
                Button(onClick = {
                    confermaRimozione = null
                    conIdentita?.invoke(titoloRimozione, sottoRimozione) { esegui { sessione.controllo().consentiRimozione(tel) } }
                }) { Text(stringResource(R.string.cf_consenti)) }
            },
            dismissButton = { TextButton(onClick = { confermaRimozione = null }) { Text(stringResource(R.string.cf_annulla)) } },
        )
    }
}

@Composable
private fun ConcediTempo(nome: String, chiudi: () -> Unit, concedi: (Int) -> Unit) {
    var minuti by remember { mutableIntStateOf(15) }
    AlertDialog(
        onDismissRequest = chiudi,
        title = { Text(stringResource(R.string.cf_tempo_per, nome)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.cf_tempo_per_spiegazione, nome))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in listOf(15, 30, 60)) FilterChip(minuti == m, { minuti = m }, { Text(durata(m * 60L)) })
                }
            }
        },
        confirmButton = { Button(onClick = { concedi(minuti) }) { Text(stringResource(R.string.cf_concedi)) } },
        dismissButton = { TextButton(onClick = chiudi) { Text(stringResource(R.string.cf_annulla)) } },
    )
}

/** Posizione e limite valgono solo per questo telefono o tablet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImpostazioniDispositivo(t: TelefonoFiglio, solaLettura: Boolean, salva: (JSONObject) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.cf_posizione_dispositivo), Modifier.weight(1f))
        Switch(t.posizioneAttiva == true, { salva(JSONObject().put("posizione", it)) }, enabled = !solaLettura)
    }
    Text(stringResource(R.string.cf_limite_dispositivo), style = MaterialTheme.typography.bodySmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(t.limiteGiornaliero == null, { salva(JSONObject().put("limite_giornaliero", JSONObject.NULL)) }, { Text(stringResource(R.string.cf_solo_totale)) }, enabled = !solaLettura)
        for (m in (listOf(30, 60, 120) + listOfNotNull(t.limiteGiornaliero)).distinct().sorted()) {
            FilterChip(t.limiteGiornaliero == m, { salva(JSONObject().put("limite_giornaliero", m)) }, { Text(durata(m * 60L)) }, enabled = !solaLettura)
        }
    }
}

/** Nomi delle app viste negli ultimi giorni, per mostrare «Video» invece di «com.example.video». */
private fun nomiApp(f: FiglioControllo): Map<String, String> = f.appInstallate.orEmpty().associate { it.pacchetto to it.nome } + f.uso.flatMap { it.app }.associate { it.pacchetto to it.nome }

@Composable
private fun testoAvviso(tipo: String, dettaglio: String, dispositivo: String = ""): String = testoAvviso(LocalContext.current, tipo, dettaglio, dispositivo)

/** Testo di un avviso, anche fuori dall'interfaccia (notifiche). */
fun testoAvviso(ctx: Context, tipo: String, dettaglio: String, dispositivo: String = ""): String = when (tipo) {
    "protection" -> ctx.getString(R.string.cf_avviso_protezione, dettaglio.split(", ").joinToString(", ") { nomeProtezione(ctx, it) })
    "silent" -> if (dispositivo.isNotBlank()) ctx.getString(R.string.cf_avviso_silenzio_di, dispositivo) else ctx.getString(R.string.cf_avviso_silenzio)
    "removal" -> ctx.getString(R.string.cf_avviso_rimozione)
    "extra_time" -> ctx.getString(R.string.cf_avviso_tempo)
    "new_app" -> ctx.getString(R.string.app_da_approvare) + ": " + dettaglio
    "guardian" -> ctx.getString(R.string.cf_avviso_familiare, dettaglio)
    "web_blocked" -> ctx.getString(R.string.fw_avviso_bloccato, dettaglio)
    "web_request" -> ctx.getString(R.string.fw_avviso_richiesta)
    "web_age" -> ctx.getString(R.string.fw_avviso_fascia, dettaglio)
    "web_summary" -> ctx.getString(R.string.fw_avviso_riepilogo, dettaglio)
    "help" -> ctx.getString(R.string.aiuto_avviso, dettaglio)
    else -> dettaglio
}

private fun nomeProtezione(ctx: Context, chiave: String): String = when (chiave) {
    "admin" -> ctx.getString(R.string.cf_prot_admin)
    "accessibility" -> ctx.getString(R.string.cf_prot_accessibilita)
    "location" -> ctx.getString(R.string.cf_prot_posizione)
    "calls" -> ctx.getString(R.string.cf_prot_chiamate)
    "usage_access" -> ctx.getString(R.string.cf_prot_uso)
    "notification" -> ctx.getString(R.string.cf_prot_notifiche)
    "service" -> ctx.getString(R.string.cf_prot_servizio)
    "agent" -> ctx.getString(R.string.cf_prot_agente)
    "standard_account" -> ctx.getString(R.string.cf_prot_account_standard)
    "web_filter" -> ctx.getString(R.string.cf_prot_filtro_web)
    else -> chiave
}

@Composable
private fun CodiceCollegamento(sessione: Sessione, f: FiglioControllo, chiudi: () -> Unit) {
    var codice by remember { mutableStateOf<Esito<Pair<String, Int>>?>(null) }
    // QR della prima accensione (ADR-0039): null = QR di sempre.
    var primaAccensione by remember { mutableStateOf<Esito<AppFiglio?>?>(null) }
    var mostraPrima by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { codice = suspendIo { sessione.controllo().codice(f.id) } }
    LaunchedEffect(mostraPrima) { if (mostraPrima && primaAccensione == null) primaAccensione = suspendIo { sessione.controllo().appFiglio() } }
    AlertDialog(
        onDismissRequest = chiudi,
        title = { Text(stringResource(R.string.cf_collega_telefono)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                when (val c = codice) {
                    null -> Text(stringResource(R.string.cf_caricamento))
                    is Esito.Ok -> if (mostraPrima) {
                        val collega = testoQr(sessione.serverControllo, c.valore.first)
                        when (val a = primaAccensione) {
                            null -> Text(stringResource(R.string.cf_caricamento))
                            is Esito.Ok -> if (a.valore != null) {
                                Text(stringResource(R.string.qr_prima_passi, f.nome))
                                Qr(a.valore.qrPrimaAccensione(collega))
                                Text(stringResource(R.string.qr_prima_nota), style = MaterialTheme.typography.bodySmall)
                                Text(stringResource(R.string.cf_codice_valido, c.valore.second), style = MaterialTheme.typography.bodySmall)
                            } else {
                                Text(stringResource(R.string.qr_prima_non_disponibile))
                            }
                            else -> Text(messaggio(a).orEmpty(), color = MaterialTheme.colorScheme.error)
                        }
                        TextButton(onClick = { mostraPrima = false }) { Text(stringResource(R.string.qr_prima_torna)) }
                    } else {
                        Text(stringResource(R.string.qr_passi, f.nome))
                        Qr(testoQr(sessione.serverControllo, c.valore.first))
                        Text(stringResource(R.string.cf_codice_passi, f.nome), style = MaterialTheme.typography.bodySmall)
                        Text(
                            c.valore.first.chunked(5).joinToString(" "),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        // Il codice scritto a mano non porta il server: lo mostriamo, per «Opzioni avanzate» sul dispositivo.
                        Text(
                            stringResource(R.string.cf_codice_server, sessione.serverControllo.removePrefix("https://")),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                        Text(stringResource(R.string.cf_codice_valido, c.valore.second), style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(R.string.cf_codice_windows, sessione.serverControllo), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { mostraPrima = true }) { Text(stringResource(R.string.qr_prima_bottone)) }
                    }
                    else -> Text(messaggio(c).orEmpty(), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { Button(onClick = chiudi) { Text(stringResource(R.string.cf_fatto)) } },
    )
}

@Composable
private fun Invita(sessione: Sessione, f: FiglioControllo, chiudi: () -> Unit) {
    val ctx = LocalContext.current
    val res = LocalResources.current
    var codice by remember { mutableStateOf<Esito<Pair<String, Int>>?>(null) }
    LaunchedEffect(Unit) { codice = suspendIo { sessione.controllo().invito(f.id) } }
    AlertDialog(
        onDismissRequest = chiudi,
        title = { Text(stringResource(R.string.cf_invita)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                when (val c = codice) {
                    null -> Text(stringResource(R.string.cf_caricamento))
                    is Esito.Ok -> {
                        Text(stringResource(R.string.cf_invito_passi, f.nome))
                        Text(
                            c.valore.first.chunked(5).joinToString(" "),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(stringResource(R.string.cf_invito_valido, c.valore.second), style = MaterialTheme.typography.bodySmall)
                        Button(onClick = {
                            val testo = res.getString(R.string.cf_invito_messaggio, f.nome, c.valore.first, c.valore.second)
                            val invio = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, testo)
                            ctx.startActivity(Intent.createChooser(invio, null))
                        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cf_condividi)) }
                    }
                    else -> Text(messaggio(c).orEmpty(), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(onClick = chiudi) { Text(stringResource(R.string.cf_fatto)) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModificaRegole(f: FiglioControllo, r: RegoleFiglio, chiudi: () -> Unit, dispositivo: String? = null, salva: (JSONObject) -> Unit) {
    var limite by remember { mutableStateOf(r.limiteGiornaliero) }
    var notte by remember { mutableStateOf(r.notteDalle != null) }
    var dalle by remember { mutableStateOf(r.notteDalle ?: "22:00") }
    var fino by remember { mutableStateOf(r.notteFino ?: "07:00") }
    var bloccate by remember { mutableStateOf(r.appBloccate.toSet()) }
    val nomi = nomiApp(f)
    val candidate = (nomi.keys + r.appBloccate).sortedBy { nomi[it] ?: it }
    AlertDialog(
        onDismissRequest = chiudi,
        title = { Text(stringResource(R.string.cf_regole_di, f.nome)) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Text(dispositivo?.let { stringResource(R.string.cf_solo_su, it) } ?: stringResource(R.string.cf_regole_tutti_spiega), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(if (dispositivo == null) R.string.cf_tempo_totale else R.string.cf_tempo_giorno), fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(limite == null, { limite = null }, { Text(stringResource(R.string.cf_nessun_limite)) })
                        for (m in listOf(60, 90, 120, 180, 240)) FilterChip(limite == m, { limite = m }, { Text(durata(m * 60L)) })
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.cf_notte_titolo), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Switch(notte, { notte = it })
                    }
                    if (notte) {
                        Text(stringResource(R.string.cf_dalle))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (o in listOf("21:00", "21:30", "22:00", "22:30", "23:00")) FilterChip(dalle == o, { dalle = o }, { Text(o) })
                        }
                        Text(stringResource(R.string.cf_fino_alle))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (o in listOf("06:30", "07:00", "07:30", "08:00")) FilterChip(fino == o, { fino = o }, { Text(o) })
                        }
                    }
                }
                item {
                    Text(stringResource(R.string.cf_app_bloccate), fontWeight = FontWeight.SemiBold)
                    if (candidate.isEmpty()) Text(stringResource(R.string.cf_app_bloccate_vuoto), style = MaterialTheme.typography.bodySmall)
                }
                items(candidate) { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(nomi[p] ?: p, Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Switch(p in bloccate, { if (it) bloccate = bloccate + p else bloccate = bloccate - p })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                salva(
                    JSONObject()
                        .put("limite_giornaliero", limite ?: JSONObject.NULL)
                        .put("notte_dalle", if (notte) dalle else JSONObject.NULL)
                        .put("notte_fino", if (notte) fino else JSONObject.NULL)
                        .put("app_bloccate", JSONArray(bloccate.sorted())),
                )
            }, colors = ButtonDefaults.buttonColors()) { Text(stringResource(R.string.cf_salva)) }
        },
        dismissButton = { TextButton(onClick = chiudi) { Text(stringResource(R.string.cf_annulla)) } },
    )
}

/** Nome da mostrare per un dispositivo del figlio. */
@Composable
private fun nomeDispositivo(t: TelefonoFiglio): String =
    t.modello.ifBlank { stringResource(if (t.computer) R.string.cf_computer else if (t.tablet) R.string.cf_tablet else R.string.cf_telefono) }

/** Spegnimento del PC: il figlio ha qualche minuto per salvare quello che ha aperto. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpegniPc(nome: String, chiudi: () -> Unit, conferma: (Int) -> Unit) {
    var minuti by remember { mutableStateOf(5) }
    AlertDialog(
        onDismissRequest = chiudi,
        title = { Text(stringResource(R.string.cf_spegni_titolo, nome)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.cf_spegni_spiega))
                Text(stringResource(R.string.cf_spegni_tra), fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in listOf(2, 5, 10, 15, 30)) FilterChip(minuti == m, { minuti = m }, { Text(durata(m * 60L)) })
                }
            }
        },
        confirmButton = { Button(onClick = { conferma(minuti) }) { Text(stringResource(R.string.cf_spegni_pc)) } },
        dismissButton = { TextButton(onClick = chiudi) { Text(stringResource(R.string.cf_annulla)) } },
    )
}
