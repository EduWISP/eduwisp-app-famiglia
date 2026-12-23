// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.eduwisp.famiglia.R
import org.eduwisp.famiglia.api.EduApi
import org.eduwisp.famiglia.api.Esito
import org.eduwisp.famiglia.api.StatoSicurezza

/** Copia senza mostrare il contenuto nell'anteprima degli appunti (Android 13+). */
fun copiaRiservata(ctx: Context, testo: String) {
    val clip = ClipData.newPlainText("EduWISP", testo)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}

@Composable
private fun CampoCodice(valore: String, cambia: (String) -> Unit) = OutlinedTextField(
    valore,
    { v -> cambia(v.uppercase().filter { it.isLetterOrDigit() || it == '-' }.take(11)) },
    label = { Text(stringResource(R.string.codice_campo)) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
    modifier = Modifier.fillMaxWidth(),
)

/** Verifica in due passaggi (ADR-0025): stato, attivazione guidata, codici di recupero. */
@Composable
fun SicurezzaAccount(api: () -> EduApi, solaLettura: Boolean, onIndietro: () -> Unit) {
    SchermataRiservata() // segreto e codici di recupero non finiscono negli screenshot
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val res = LocalResources.current
    var giro by remember { mutableIntStateOf(0) }
    var stato by remember { mutableStateOf<Esito<StatoSicurezza>?>(null) }
    var segreto by remember { mutableStateOf<Pair<String, String>?>(null) }
    var codici by remember { mutableStateOf<List<String>?>(null) }
    var codice by remember { mutableStateOf("") }
    var errore by remember { mutableStateOf<String?>(null) }
    var azione by remember { mutableStateOf<String?>(null) } // "disattiva" o "nuovi"
    LaunchedEffect(giro) { stato = suspendIo { api().sicurezza() } }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            TextButton(onClick = onIndietro) { Text(stringResource(R.string.indietro)) }
            Text(stringResource(R.string.sicurezza_titolo), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.sicurezza_spiegazione))
            errore?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        val c = codici
        val s = (stato as? Esito.Ok)?.valore
        when {
            // Codici di recupero appena creati: si mostrano una volta sola.
            c != null -> item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.recupero_titolo), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.recupero_spiegazione))
                        Text(c.joinToString("\n"), fontFamily = FontFamily.Monospace, fontSize = 18.sp)
                        OutlinedButton(onClick = { copiaRiservata(ctx, c.joinToString("\n")) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.copia))
                        }
                        Button(onClick = { codici = null; giro++ }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.recupero_salvati)) }
                    }
                }
            }
            s == null -> item { Text(stato?.let { messaggio(it) } ?: stringResource(R.string.cf_caricamento)) }
            s.totpAttivo -> item {
                Text("✓ " + stringResource(R.string.sicurezza_attiva), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.sicurezza_codici_rimasti, s.codiciRecuperoRimasti))
                if (!solaLettura) {
                    val a = azione
                    if (a == null) {
                        OutlinedButton(onClick = { azione = "nuovi" }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.recupero_nuovi)) }
                        TextButton(onClick = { azione = "disattiva" }) { Text(stringResource(R.string.sicurezza_disattiva)) }
                    } else {
                        if (a == "disattiva") Text(stringResource(R.string.sicurezza_disattiva_avviso), color = MaterialTheme.colorScheme.error)
                        Text(stringResource(R.string.sicurezza_conferma_codice))
                        CampoCodice(codice) { codice = it }
                        Button(enabled = codice.length >= 6, onClick = {
                            scope.launch {
                                if (a == "disattiva") {
                                    val e = suspendIo { api().totpDisattiva(codice) }
                                    errore = messaggio(e)
                                    if (e is Esito.Ok) giro++
                                } else {
                                    val e = suspendIo { api().totpNuoviCodici(codice) }
                                    errore = messaggio(e)
                                    if (e is Esito.Ok) codici = e.valore
                                }
                                codice = ""
                                azione = null
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cf_conferma)) }
                        TextButton(onClick = { azione = null; codice = "" }) { Text(stringResource(R.string.cf_annulla)) }
                    }
                }
            }
            solaLettura -> item { Text(stringResource(R.string.sicurezza_sola_lettura)) }
            segreto == null -> item {
                Button(onClick = {
                    scope.launch {
                        val e = suspendIo { api().totpInizia() }
                        errore = messaggio(e)
                        if (e is Esito.Ok) segreto = e.valore
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.sicurezza_attiva_bottone)) }
            }
            else -> item {
                val (chiave, uri) = segreto!!
                Text(stringResource(R.string.totp_passo1))
                OutlinedButton(onClick = {
                    try {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
                    } catch (e: ActivityNotFoundException) {
                        errore = res.getString(R.string.totp_nessuna_app)
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.totp_apri)) }
                Text(stringResource(R.string.totp_oppure))
                Text(chiave.chunked(4).joinToString(" "), fontFamily = FontFamily.Monospace, fontSize = 18.sp)
                TextButton(onClick = { copiaRiservata(ctx, chiave) }) { Text(stringResource(R.string.copia)) }
                Text(stringResource(R.string.totp_passo2))
                CampoCodice(codice) { codice = it }
                Button(enabled = codice.length == 6, onClick = {
                    scope.launch {
                        val e = suspendIo { api().totpConferma(codice) }
                        errore = messaggio(e)
                        codice = ""
                        if (e is Esito.Ok) {
                            segreto = null
                            codici = e.valore
                        }
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.verifica)) }
            }
        }
    }
}
