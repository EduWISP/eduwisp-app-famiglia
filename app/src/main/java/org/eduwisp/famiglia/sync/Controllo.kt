// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.eduwisp.famiglia.MainActivity
import org.eduwisp.famiglia.R
import org.eduwisp.famiglia.Sessione
import org.eduwisp.famiglia.api.Esito
import org.eduwisp.famiglia.api.FiglioControllo
import org.eduwisp.famiglia.ui.testoAvviso
import java.util.concurrent.TimeUnit

/**
 * Controllo periodico (ADR-0022): nessun servizio di notifica proprietario, Android lo esegue al più
 * ogni 15 minuti. Le notifiche della scuola non contengono nomi di studenti; quelle del controllo
 * familiare dicono che cosa è successo, ma sulla schermata di blocco mostrano solo «una novità».
 */
class ControlloWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val sessione = Sessione(applicationContext)
        if (!sessione.connesso) return Result.success()
        // Controllo familiare: una notifica per ogni novità, con che cosa è successo.
        val figli = sessione.controllo().figli()
        if (figli is Esito.Ok) {
            val novita = figli.valore.filter { it.avvisiDaLeggere + it.richiesteInAttesa > 0 }
                .mapNotNull { (sessione.controllo().figlio(it.id) as? Esito.Ok)?.valore }
                .flatMap { Novita.di(applicationContext, it) }
            val gia = sessione.novitaNotificate
            novita.filter { it.chiave !in gia }.forEach { Controllo.notificaNovita(applicationContext, it) }
            // Si ricordano solo quelle ancora aperte: l'elenco non cresce all'infinito.
            sessione.novitaNotificate = novita.map { it.chiave }.toSet()
        }
        return when (val e = sessione.api().riepilogo()) {
            is Esito.Ok -> {
                if (nuoveDaNotificare(e.valore, sessione.ultimeInAttesa)) Controllo.notifica(applicationContext, e.valore)
                sessione.ultimeInAttesa = e.valore
                Result.success()
            }
            is Esito.Errore -> Result.success()
            is Esito.Rete -> Result.retry()
        }
    }
}

/** Una novità del controllo familiare da notificare una volta sola ([chiave] stabile). */
data class Novita(val chiave: String, val titolo: String, val testo: String, val urgente: Boolean = false) {
    companion object {
        fun di(ctx: Context, f: FiglioControllo): List<Novita> {
            val l = mutableListOf<Novita>()
            for (r in f.richieste.filter { it.stato == "pending" }) {
                val per = if (r.app.isNotBlank()) ctx.getString(R.string.notifica_per_app, r.app) else ""
                val nota = if (r.nota.isNotBlank()) " — «${r.nota}»" else ""
                l += Novita("r:${r.id}", f.nome, ctx.getString(R.string.notifica_chiede_minuti, r.minuti) + per + nota)
            }
            for (a in f.appDaApprovare) {
                val dove = a.modello.ifBlank { a.dispositivo }
                l += Novita("n:${a.dispositivo}:${a.pacchetto}", f.nome, ctx.getString(R.string.notifica_nuova_app, a.nome, dove))
            }
            for (t in f.telefoniAttivi.filter { it.aggiornamentoDaAutorizzare }) {
                l += Novita("u:${t.id}:${t.aggiornamentoDisponibile}", f.nome, ctx.getString(R.string.notifica_aggiornamento, t.aggiornamentoDisponibile, t.modello))
            }
            for (a in f.avvisi.filter { !it.letto && it.tipo != "new_app" && it.tipo != "extra_time" }) {
                l += Novita("a:${a.id}", f.nome, testoAvviso(ctx, a.tipo, a.dettaglio, a.dispositivo), urgente = a.tipo == "help")
            }
            return l
        }
    }
}

/** Si notifica solo quando le richieste su cui dare un parere aumentano. */
fun nuoveDaNotificare(adesso: Int, prima: Int) = adesso > prima

object Controllo {
    private const val CANALE = "richieste"

    fun pianifica(context: Context) {
        val richiesta = PeriodicWorkRequestBuilder<ControlloWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork("eduwisp-famiglia-controllo", ExistingPeriodicWorkPolicy.KEEP, richiesta)
    }

    fun notifica(context: Context, quante: Int) = mostra(
        context, CANALE, R.string.canale_richieste, 1,
        context.getString(R.string.notifica_titolo),
        context.resources.getQuantityString(R.plurals.notifica_testo, quante, quante),
    )

    /** Con il nome e il dettaglio; sulla schermata di blocco solo «Controllo familiare: una novità». */
    /** Le richieste di aiuto (ADR-0043) hanno un canale a priorità alta, con suono anche se le altre sono silenziose. */
    fun notificaNovita(context: Context, n: Novita) = mostra(
        context, if (n.urgente) "aiuto" else "controllo", if (n.urgente) R.string.canale_aiuto else R.string.canale_controllo,
        1000 + (n.chiave.hashCode() and 0xFFFFFF),
        n.titolo, n.testo,
        pubblica = context.resources.getQuantityString(R.plurals.notifica_controllo_testo, 1, 1),
        importanza = if (n.urgente) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT,
    )

    /** SOS a scuola (ADR-0045/0046): avviso forte, senza nomi sulla schermata di blocco. */
    fun notificaSos(context: Context, dove: String) = mostra(
        context, "sos", R.string.canale_sos, 2,
        context.getString(R.string.notifica_sos_titolo),
        if (dove.isBlank()) context.getString(R.string.notifica_sos_testo) else context.getString(R.string.notifica_sos_dove, dove),
        pubblica = if (dove.isBlank()) context.getString(R.string.notifica_sos_testo) else context.getString(R.string.notifica_sos_dove, dove),
        importanza = NotificationManager.IMPORTANCE_HIGH,
    )

    private fun mostra(
        context: Context,
        canale: String,
        nomeCanale: Int,
        id: Int,
        titolo: String,
        testo: String,
        pubblica: String? = null,
        importanza: Int = NotificationManager.IMPORTANCE_DEFAULT,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(canale, context.getString(nomeCanale), importanza),
        )
        val apri = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val n = android.app.Notification.Builder(context, canale)
            .setSmallIcon(R.drawable.ic_eduwisp)
            .setContentTitle(titolo)
            .setContentText(testo)
            .setContentIntent(apri)
            .setAutoCancel(true)
            .setStyle(android.app.Notification.BigTextStyle().bigText(testo))
            .setVisibility(android.app.Notification.VISIBILITY_PRIVATE)
            .apply {
                if (pubblica != null) {
                    setPublicVersion(
                        android.app.Notification.Builder(context, canale)
                            .setSmallIcon(R.drawable.ic_eduwisp)
                            .setContentTitle(context.getString(R.string.notifica_controllo_titolo))
                            .setContentText(pubblica)
                            .build(),
                    )
                }
            }
            .build()
        nm.notify(id, n)
    }
}
