// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.push

import android.app.Activity
import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.eduwisp.famiglia.Sessione
import org.eduwisp.famiglia.api.Esito
import org.eduwisp.famiglia.sync.Controllo
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.PushService
import org.unifiedpush.android.connector.UnifiedPush
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage

/**
 * Notifiche immediate (ADR-0046) con UnifiedPush e il ntfy del server della scuola (SOS dei figli).
 * Il messaggio è vuoto: l'app si sveglia e chiede gli SOS al server con il suo token.
 */
class ServizioPush : PushService() {
    override fun onNewEndpoint(endpoint: PushEndpoint, instance: String) {
        Push.preferenze(this).edit().putString(Push.INDIRIZZO, endpoint.url).remove(Push.ERRORE).apply()
        Push.inviaIndirizzo(this)
    }

    override fun onMessage(message: PushMessage, instance: String) = Push.controllaSubito(this)

    override fun onRegistrationFailed(reason: FailedReason, instance: String) {
        Push.preferenze(this).edit().putString(Push.ERRORE, reason.name).apply()
    }

    override fun onUnregistered(instance: String) {
        Push.preferenze(this).edit().remove(Push.INDIRIZZO).apply()
        Push.inviaIndirizzo(this)
    }
}

object Push {
    const val INDIRIZZO = "indirizzo"
    const val ERRORE = "errore"
    private const val SOS_VISTI = "sos_visti"

    fun preferenze(context: Context) = context.getSharedPreferences("push", Context.MODE_PRIVATE)

    /** È installata un'app che consegna le notifiche (per esempio ntfy)? */
    fun distributoreInstallato(context: Context) = UnifiedPush.getDistributors(context).isNotEmpty()

    fun attiva(activity: Activity) {
        UnifiedPush.tryUseCurrentOrDefaultDistributor(activity) { ok ->
            if (ok) UnifiedPush.register(activity)
        }
    }

    fun disattiva(context: Context) {
        UnifiedPush.unregister(context)
        preferenze(context).edit().clear().apply()
    }

    /** Manda (o toglie) l'indirizzo sul server, appena c'è rete. */
    fun inviaIndirizzo(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "eduwisp-famiglia-push-indirizzo",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<IndirizzoWorker>().setConstraints(conRete()).build(),
        )
    }

    fun controllaSubito(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "eduwisp-famiglia-push-sos",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SosWorker>().setConstraints(conRete()).build(),
        )
    }

    private fun conRete() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** SOS attivi non ancora notificati; ricorda quelli visti. */
    fun nuoviSos(context: Context, attivi: List<String>): Int {
        val p = preferenze(context)
        val visti = p.getStringSet(SOS_VISTI, emptySet()).orEmpty()
        p.edit().putStringSet(SOS_VISTI, attivi.toSet()).apply()
        return attivi.count { it !in visti }
    }
}

class IndirizzoWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val sessione = Sessione(applicationContext)
        if (!sessione.connesso) return Result.success()
        val p = Push.preferenze(applicationContext)
        val indirizzo = p.getString(Push.INDIRIZZO, null)
        val esito = if (indirizzo != null) sessione.api().pushRegistra(indirizzo) else sessione.api().pushTogli()
        return when (esito) {
            is Esito.Ok -> {
                p.edit().remove(Push.ERRORE).apply()
                Result.success()
            }
            is Esito.Errore -> {
                p.edit().putString(Push.ERRORE, esito.messaggio).apply()
                Result.success()
            }
            is Esito.Rete -> Result.retry()
        }
    }
}

class SosWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val sessione = Sessione(applicationContext)
        if (!sessione.connesso) return Result.success()
        return when (val e = sessione.api().sosAttivi()) {
            is Esito.Ok -> {
                val visti = Push.preferenze(applicationContext).getStringSet("sos_visti", emptySet()).orEmpty()
                val nuovo = e.valore.firstOrNull { it.uid !in visti }
                Push.nuoviSos(applicationContext, e.valore.map { it.uid })
                // La zona arriva dal server con il token, mai nel messaggio push.
                if (nuovo != null) Controllo.notificaSos(applicationContext, listOf(nuovo.zona, nuovo.pianta).filter { it.isNotBlank() }.joinToString(" · "))
                Result.success()
            }
            is Esito.Errore -> Result.success()
            is Esito.Rete -> Result.retry()
        }
    }
}
