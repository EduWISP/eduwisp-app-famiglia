// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.launch
import org.eduwisp.famiglia.PinFiglio
import org.eduwisp.famiglia.R
import org.eduwisp.famiglia.Sessione
import org.eduwisp.famiglia.api.Esito

/** QR nero su bianco anche con il tema scuro, con il suo margine. */
@Composable
fun Qr(testo: String) {
    val m = remember(testo) { QRCodeWriter().encode(testo, BarcodeFormat.QR_CODE, 0, 0) }
    Canvas(Modifier.size(240.dp).background(Color.White)) {
        val lato = size.width / m.width
        for (y in 0 until m.height) for (x in 0 until m.width) {
            if (m.get(x, y)) drawRect(Color.Black, Offset(x * lato, y * lato), Size(lato + 0.5f, lato + 0.5f))
        }
    }
}

/** Il genitore sceglie il PIN qui, non sul dispositivo del figlio. */
@Composable
fun ScegliPin(sessione: Sessione, figlio: Int, nome: String, chiudi: () -> Unit, fatto: () -> Unit) {
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var ripeti by remember { mutableStateOf("") }
    var mostra by remember { mutableStateOf(false) }
    var attesa by remember { mutableStateOf(false) }
    var errore by remember { mutableStateOf<String?>(null) }
    val campo = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
    AlertDialog(
        onDismissRequest = chiudi,
        title = { Text(stringResource(R.string.pin_titolo)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.pin_spiegazione, nome))
                OutlinedTextField(pin, { v -> pin = v.filter { it in '0'..'9' }.take(12) }, label = { Text("PIN") }, singleLine = true,
                    trailingIcon = { TextButton(onClick = { mostra = !mostra }) { Text(stringResource(if (mostra) R.string.nascondi else R.string.mostra)) } },
                    visualTransformation = if (mostra) VisualTransformation.None else PasswordVisualTransformation(), keyboardOptions = campo)
                OutlinedTextField(ripeti, { v -> ripeti = v.filter { it in '0'..'9' }.take(12) }, label = { Text(stringResource(R.string.pin_ripeti)) },
                    singleLine = true, visualTransformation = if (mostra) VisualTransformation.None else PasswordVisualTransformation(), keyboardOptions = campo)
                if (pin.length >= 6 && !PinFiglio.accettabile(pin)) Text(stringResource(R.string.pin_banale), color = MaterialTheme.colorScheme.error)
                errore?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(enabled = !attesa && PinFiglio.accettabile(pin) && pin == ripeti, onClick = {
                attesa = true
                scope.launch {
                    val e = suspendIo { sessione.controllo().pin(figlio, PinFiglio.impronta(pin)) }
                    attesa = false
                    if (e is Esito.Ok) fatto() else errore = messaggio(e)
                }
            }) { Text(stringResource(R.string.cf_salva)) }
        },
        dismissButton = { TextButton(onClick = chiudi) { Text(stringResource(R.string.cf_annulla)) } },
    )
}
