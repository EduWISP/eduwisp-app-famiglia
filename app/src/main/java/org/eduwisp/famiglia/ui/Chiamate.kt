// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.eduwisp.famiglia.R
import org.eduwisp.famiglia.api.FiglioControllo
import org.eduwisp.famiglia.api.NumeroConsentito

/** Blocco delle chiamate in uscita del figlio (ADR-0029); i numeri sono nella rubrica di famiglia. */
@Composable
fun Chiamate(
    f: FiglioControllo,
    numeri: List<NumeroConsentito>,
    solaLettura: Boolean,
    onBlocca: (Boolean) -> Unit,
) {
    val bloccate = f.regole?.bloccaChiamate == true
    Scheda(stringResource(R.string.chiamate)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.chiamate_blocca), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            // Prima la rubrica: il figlio non deve restare senza nessuno da chiamare.
            Switch(bloccate, onBlocca, enabled = !solaLettura && (bloccate || numeri.isNotEmpty()))
        }
        if (numeri.isEmpty()) Text(stringResource(R.string.chiamate_prima_un_numero), style = MaterialTheme.typography.bodySmall)
        if (bloccate) {
            Text(stringResource(R.string.chiamate_emergenze), color = Verde)
            for (t in f.telefoniAttivi) {
                val modello = t.modello.ifBlank { stringResource(if (t.tablet) R.string.cf_tablet else R.string.cf_telefono) }
                when (t.chiamate) {
                    "ready" -> Text("✓ " + stringResource(R.string.chiamate_attivo, modello), color = Verde)
                    "missing" -> Text("⚠ " + stringResource(R.string.chiamate_da_attivare, modello), color = Rosso)
                    "unsupported" -> Text("⚠ " + stringResource(R.string.chiamate_non_possibile, modello), color = Rosso)
                    else -> Text("… " + stringResource(R.string.chiamate_in_attesa, modello))
                }
            }
        }
        if (numeri.isNotEmpty()) {
            Text(stringResource(R.string.chiamate_rubrica), fontWeight = FontWeight.SemiBold)
            Text(numeri.joinToString(" · ") { it.nome })
        }
        Text(stringResource(R.string.rubrica_dove), style = MaterialTheme.typography.bodySmall)
    }
}

/** Rubrica di famiglia: i numeri si scrivono una volta e valgono per tutti i figli. */
@Composable
fun RubricaFamiglia(
    numeri: List<NumeroConsentito>,
    solaLettura: Boolean,
    onAggiungi: (nome: String, numero: String) -> Unit,
    onTogli: (NumeroConsentito) -> Unit,
) {
    var nuovo by remember { mutableStateOf(false) }
    Scheda(stringResource(R.string.rubrica_famiglia)) {
        Text(stringResource(R.string.rubrica_spiegazione), style = MaterialTheme.typography.bodySmall)
        for (n in numeri) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(n.nome)
                    Text(n.numero, style = MaterialTheme.typography.bodySmall)
                }
                if (!solaLettura) TextButton(onClick = { onTogli(n) }) { Text(stringResource(R.string.chiamate_togli)) }
            }
        }
        if (!solaLettura) OutlinedButton(onClick = { nuovo = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.chiamate_aggiungi)) }
    }
    if (nuovo) {
        NuovoNumero({ nuovo = false }) { nome, numero ->
            nuovo = false
            onAggiungi(nome, numero)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NuovoNumero(chiudi: () -> Unit, salva: (nome: String, numero: String) -> Unit) {
    val ctx = LocalContext.current
    var nome by remember { mutableStateOf("") }
    var numero by remember { mutableStateOf("") }
    // Android dà accesso al solo contatto scelto: nessun permesso sulla rubrica.
    val rubrica = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.data?.let { contatto(ctx, it) }?.let { (n, t) ->
            if (nome.isBlank()) nome = n.take(40)
            numero = t
        }
    }
    AlertDialog(
        onDismissRequest = chiudi,
        title = { Text(stringResource(R.string.chiamate_aggiungi)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    try {
                        rubrica.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI))
                    } catch (e: ActivityNotFoundException) {
                        // Senza app Contatti il numero si scrive a mano.
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.chiamate_dai_contatti)) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (n in stringArrayResource(R.array.chiamate_persone)) FilterChip(nome == n, { nome = n }, { Text(n) })
                }
                OutlinedTextField(nome, { nome = it.take(40) }, label = { Text(stringResource(R.string.cf_nome)) }, singleLine = true)
                OutlinedTextField(
                    numero,
                    { numero = it.take(25) },
                    label = { Text(stringResource(R.string.chiamate_numero)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
            }
        },
        confirmButton = {
            Button(enabled = nome.isNotBlank() && numero.count { it.isDigit() } >= 3, onClick = { salva(nome.trim(), numero.trim()) }) {
                Text(stringResource(R.string.cf_salva))
            }
        },
        dismissButton = { TextButton(onClick = chiudi) { Text(stringResource(R.string.cf_annulla)) } },
    )
}

private fun contatto(ctx: Context, uri: Uri): Pair<String, String>? = try {
    ctx.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0).orEmpty() to c.getString(1).orEmpty() else null
    }
} catch (e: SecurityException) {
    null
}
