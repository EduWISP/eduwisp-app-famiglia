// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.eduwisp.famiglia.R

/** Dà un nome al punto in cui si trova adesso il figlio. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SalvaLuogo(chiudi: () -> Unit, salva: (nome: String, raggio: Int) -> Unit) {
    var nome by remember { mutableStateOf("") }
    var raggio by remember { mutableIntStateOf(150) }
    AlertDialog(
        onDismissRequest = chiudi,
        title = { Text(stringResource(R.string.luogo_salva)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.luogo_spiegazione))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (n in stringArrayResource(R.array.luoghi_comuni)) FilterChip(nome == n, { nome = n }, { Text(n) })
                }
                OutlinedTextField(nome, { nome = it.take(40) }, label = { Text(stringResource(R.string.cf_nome)) }, singleLine = true)
                Text(stringResource(R.string.luogo_raggio))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in listOf(100, 150, 300, 500)) FilterChip(raggio == m, { raggio = m }, { Text("$m m") })
                }
            }
        },
        confirmButton = { Button(enabled = nome.isNotBlank(), onClick = { salva(nome.trim(), raggio) }) { Text(stringResource(R.string.cf_salva)) } },
        dismissButton = { TextButton(onClick = chiudi) { Text(stringResource(R.string.cf_annulla)) } },
    )
}
