// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.api

import org.json.JSONObject

const val RUOLO_FAMIGLIA = "guardian"

data class Ruolo(val id: Int, val ruolo: String, val nome: String, val istituto: String)

data class VoceMenu(val id: String, val titolo: String)

data class Io(
    val nome: String,
    val amministratore: Boolean,
    val solaLettura: Boolean,
    val vediCome: String?,
    val ruoli: List<Ruolo>,
    val ruoloAttuale: Int?,
    val menu: List<VoceMenu>,
) {
    /** Ruoli di familiare: l'app della famiglia usa solo questi (ADR-0022). */
    val ruoliFamiglia: List<Ruolo> get() = ruoli.filter { it.ruolo == RUOLO_FAMIGLIA }

    val ruoloAttualeFamiglia: Boolean get() = vediCome != null || ruoliFamiglia.any { it.id == ruoloAttuale }

    companion object {
        fun da(j: JSONObject): Io {
            val u = j.getJSONObject("utente")
            val vc = j.optJSONObject("vedi_come")
            return Io(
                nome = u.getString("nome"),
                amministratore = u.getBoolean("amministratore"),
                solaLettura = u.getBoolean("sola_lettura"),
                vediCome = vc?.let { "${it.getString("persona")} · ${it.getString("ruolo")} · ${it.getString("istituto")}" },
                ruoli = j.getJSONArray("ruoli").oggetti().map {
                    Ruolo(it.getInt("id"), it.getString("ruolo"), it.getString("nome"), it.getString("istituto"))
                },
                ruoloAttuale = if (j.isNull("ruolo_attuale")) null else j.getInt("ruolo_attuale"),
                menu = j.getJSONArray("menu").oggetti().map { VoceMenu(it.getString("id"), it.getString("titolo")) },
            )
        }
    }
}

data class Tablet(val nome: String, val conforme: Boolean?, val ultimoContatto: String?, val senzaContatto: Boolean) {
    companion object {
        fun da(j: JSONObject?): Tablet? = j?.let {
            Tablet(
                it.getString("nome"),
                if (it.isNull("conforme")) null else it.getBoolean("conforme"),
                it.testo("ultimo_contatto"),
                it.getBoolean("senza_contatto"),
            )
        }
    }
}

data class FiglioBreve(
    val id: Int,
    val nome: String,
    val classe: String,
    val tablet: List<Tablet>,
    val maggiorenneSenzaConsenso: Boolean,
) {
    companion object {
        fun da(j: JSONObject) = FiglioBreve(
            j.getInt("id"),
            j.getString("nome"),
            j.optString("classe"),
            j.getJSONArray("tablet").oggetti().mapNotNull { Tablet.da(it) },
            j.optBoolean("maggiorenne_senza_consenso", false),
        )
    }
}

data class AppConsentita(val nome: String, val icona: String?, val soloPerLui: Boolean)

data class Sblocco(val app: String, val finoAlle: String)

data class Figlio(
    val id: Int,
    val nome: String,
    val classe: String,
    val annoScolastico: String,
    val tablet: List<Tablet>,
    val appConsentite: List<AppConsentita>,
    val sblocchi: List<Sblocco>,
    val richieste: List<RichiestaBreve>,
) {
    companion object {
        fun da(j: JSONObject) = Figlio(
            id = j.getInt("id"),
            nome = j.getString("nome"),
            classe = j.optString("classe"),
            annoScolastico = j.optString("anno_scolastico"),
            tablet = j.getJSONArray("tablet").oggetti().mapNotNull { Tablet.da(it) },
            appConsentite = j.getJSONArray("app_consentite").oggetti().map {
                AppConsentita(it.getString("nome"), it.testo("icona"), it.optBoolean("solo_per_lui", false))
            },
            sblocchi = j.getJSONArray("sblocchi").oggetti().map { Sblocco(it.getString("app"), it.getString("fino_alle")) },
            richieste = j.getJSONArray("richieste").oggetti().map(RichiestaBreve::da),
        )
    }
}

data class RichiestaBreve(
    val id: Int,
    val app: String,
    val studente: String,
    val classe: String,
    val chiestaIl: String,
    val stato: String,
    val pareri: Int,
) {
    companion object {
        fun da(j: JSONObject) = RichiestaBreve(
            j.getInt("id"), j.getString("app"), j.getString("studente"), j.optString("classe"),
            j.getString("chiesta_il"), j.getString("stato"), j.getInt("pareri"),
        )
    }
}

data class Parere(val da: String, val motivo: String)

data class Richiesta(
    val breve: RichiestaBreve,
    val identificativo: String,
    val motivazioneStudente: String,
    val pareriFamiglia: List<Parere>,
    val decisione: String?,
    val puoDareParere: Boolean,
    val mioParere: String?,
) {
    companion object {
        fun da(j: JSONObject) = Richiesta(
            breve = RichiestaBreve.da(j),
            identificativo = j.getString("identificativo"),
            motivazioneStudente = j.optString("motivazione_studente"),
            pareriFamiglia = j.getJSONArray("pareri_famiglia").oggetti().map { Parere(it.getString("da"), it.getString("motivo")) },
            decisione = j.optJSONObject("decisione")?.let { d -> listOf(d.optString("da"), d.optString("motivo")).filter { it.isNotBlank() }.joinToString(": ") },
            puoDareParere = j.optBoolean("puo_dare_parere", false),
            mioParere = j.testo("mio_parere"),
        )
    }
}

data class Persona(val id: Int, val persona: String, val istituto: String) {
    companion object {
        fun da(j: JSONObject) = Persona(j.getInt("id"), j.getString("persona"), j.getString("istituto"))
    }
}

/** SOS attivo (ADR-0045): chi, dove, chi sta andando. */
data class Sos(
    val uid: String,
    val stato: String,
    val studente: String,
    val classe: String,
    val il: String,
    val pianta: String,
    val zona: String,
    val haPianta: Boolean,
    val chiStaAndando: String,
    val puoRispondere: Boolean,
) {
    companion object {
        fun da(j: JSONObject) = Sos(
            uid = j.getString("uid"),
            stato = j.getString("stato"),
            studente = j.getString("studente"),
            classe = j.optString("classe"),
            il = j.getString("il"),
            pianta = j.optString("pianta_nome"),
            zona = j.optString("zona"),
            haPianta = !j.isNull("pianta"),
            chiStaAndando = j.optString("chi_sta_andando"),
            puoRispondere = j.optBoolean("puo_rispondere"),
        )
    }
}

/** Pianta di un SOS: zone in metri e punto stimato. */
data class PiantaSos(
    val nome: String,
    val larghezza: Double,
    val altezza: Double,
    val zone: List<Triple<String, List<Pair<Double, Double>>, Boolean>>,
    val x: Double?,
    val y: Double?,
    val incertezza: Double?,
) {
    companion object {
        fun da(j: JSONObject) = PiantaSos(
            nome = j.getString("nome"),
            larghezza = j.getDouble("larghezza_m"),
            altezza = j.getDouble("altezza_m"),
            zone = j.getJSONArray("zone").oggetti().map { z ->
                val p = z.getJSONArray("poligono")
                Triple(z.getString("nome"), (0 until p.length()).map { p.getJSONArray(it).let { xy -> xy.getDouble(0) to xy.getDouble(1) } }, z.getBoolean("questa"))
            },
            x = if (j.isNull("x")) null else j.getDouble("x"),
            y = if (j.isNull("y")) null else j.getDouble("y"),
            incertezza = if (j.isNull("incertezza_m")) null else j.getDouble("incertezza_m"),
        )
    }
}

/** Notifiche immediate sul server (ADR-0046). */
data class PushStato(val disponibili: Boolean, val server: String?, val attive: Boolean) {
    companion object {
        fun da(o: JSONObject) = PushStato(
            o.optBoolean("disponibili"),
            if (o.isNull("server")) null else o.optString("server"),
            o.optBoolean("attive"),
        )
    }
}
