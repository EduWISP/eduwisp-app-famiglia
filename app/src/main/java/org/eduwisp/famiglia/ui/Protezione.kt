// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import org.eduwisp.famiglia.R

/**
 * Sblocco del controllo familiare (ADR-0025): posizione e uso del telefono di un minore si
 * vedono solo dopo impronta, volto o PIN del telefono. Vale finché l'app resta in primo piano;
 * dopo [PAUSA_MS] in sottofondo serve di nuovo.
 */
object Sblocco {
    const val PAUSA_MS = 60_000L
    var sbloccato by mutableStateOf(false)
    private var inSottofondoDal = 0L

    fun inSottofondo() {
        inSottofondoDal = System.currentTimeMillis()
    }

    fun inPrimoPiano() {
        if (inSottofondoDal > 0 && System.currentTimeMillis() - inSottofondoDal > PAUSA_MS) sbloccato = false
        inSottofondoDal = 0
    }

    fun blocca() {
        sbloccato = false
    }

    /** Impronta o volto «forti», oppure PIN, sequenza o password del telefono. */
    fun autenticatori() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) BIOMETRIC_STRONG or DEVICE_CREDENTIAL else BIOMETRIC_WEAK or DEVICE_CREDENTIAL
}

/** Niente screenshot, registrazioni o anteprime nelle app recenti mentre è visibile. */
@Composable
fun SchermataRiservata() {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

@Composable
fun Protetto(contenuto: @Composable () -> Unit) {
    SchermataRiservata()
    if (Sblocco.sbloccato) {
        contenuto()
        return
    }
    val ctx = LocalContext.current
    val activity = LocalActivity.current as? FragmentActivity
    var errore by remember { mutableStateOf<String?>(null) }
    var tentativo by remember { mutableLongStateOf(0L) }
    val disponibile = BiometricManager.from(ctx).canAuthenticate(Sblocco.autenticatori()) == BiometricManager.BIOMETRIC_SUCCESS
    val titolo = stringResource(R.string.sblocco_titolo)
    val sottotitolo = stringResource(R.string.sblocco_sottotitolo)
    LaunchedEffect(tentativo) {
        if (!disponibile || activity == null) return@LaunchedEffect
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(ctx),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    Sblocco.sbloccato = true
                    errore = null
                }

                override fun onAuthenticationError(codice: Int, testo: CharSequence) {
                    errore = testo.toString()
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(titolo)
                .setSubtitle(sottotitolo)
                .setAllowedAuthenticators(Sblocco.autenticatori())
                .build(),
        )
    }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp))
        Text(titolo, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        if (disponibile) {
            Text(stringResource(R.string.sblocco_spiegazione), textAlign = TextAlign.Center)
            errore?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
            Button(onClick = { tentativo++ }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.sblocca)) }
        } else {
            // Senza blocco schermo chiunque prenda il telefono vedrebbe dove si trova il figlio.
            Text(stringResource(R.string.sblocco_serve_blocco), textAlign = TextAlign.Center)
            Button(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.sblocco_imposta)) }
        }
    }
}

/**
 * Conferma con impronta, volto o PIN del telefono subito prima di un'azione delicata (per esempio
 * autorizzare un aggiornamento sul dispositivo del figlio): non basta che l'app sia già sbloccata.
 */
fun confermaIdentita(activity: FragmentActivity, titolo: String, sottotitolo: String, ok: () -> Unit) {
    if (BiometricManager.from(activity).canAuthenticate(Sblocco.autenticatori()) != BiometricManager.BIOMETRIC_SUCCESS) return
    BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = ok()
        },
    ).authenticate(
        BiometricPrompt.PromptInfo.Builder()
            .setTitle(titolo)
            .setSubtitle(sottotitolo)
            .setAllowedAuthenticators(Sblocco.autenticatori())
            .build(),
    )
}
