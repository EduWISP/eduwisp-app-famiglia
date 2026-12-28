// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.api

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

sealed interface Accesso {
    data class Token(val token: String) : Accesso
    data class Codice(val sfida: String) : Accesso
}

data class StatoSicurezza(val totpAttivo: Boolean, val codiciRecuperoRimasti: Int)

/** Esito di una chiamata all'API (ADR-0022). */
sealed interface Esito<out T> {
    data class Ok<T>(val valore: T) : Esito<T>
    /** [tipo]: codice di errore del server, se c'è (per esempio `totp_richiesto`). */
    data class Errore(val codice: Int, val messaggio: String, val tipo: String? = null) : Esito<Nothing>
    data class Rete(val motivo: String) : Esito<Nothing>
}

/** Scambio HTTP: in produzione HttpURLConnection, nei test un finto. */
fun interface Trasporto {
    @Throws(IOException::class)
    fun scambia(metodo: String, url: String, token: String?, corpo: String?): Pair<Int, String>
}

class HttpTrasporto(private val timeoutMs: Int = 20_000) : Trasporto {
    override fun scambia(metodo: String, url: String, token: String?, corpo: String?): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = metodo
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.instanceFollowRedirects = false
            c.setRequestProperty("Accept", "application/json")
            token?.let { c.setRequestProperty("Authorization", "Bearer $it") }
            if (corpo != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(corpo.toByteArray(Charsets.UTF_8)) }
            }
            val codice = c.responseCode
            val testo = (if (codice >= 400) c.errorStream else c.inputStream)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            } ?: ""
            return codice to testo
        } finally {
            c.disconnect()
        }
    }
}

/** Client dell'API `/api/app/v1/` del server della scuola. */
class EduApi(
    server: String,
    private val token: () -> String?,
    private val ruolo: () -> Int? = { null },
    private val trasporto: Trasporto = HttpTrasporto(),
) {
    private val base = server.trimEnd('/') + "/api/app/v1/"

    private fun url(percorso: String, parametri: Map<String, String?> = emptyMap()): String {
        val tutti = parametri + ("membership" to ruolo()?.toString())
        val query = tutti.filterValues { !it.isNullOrEmpty() }.entries.joinToString("&") {
            it.key + "=" + URLEncoder.encode(it.value, "UTF-8")
        }
        return base + percorso + if (query.isEmpty()) "" else "?$query"
    }

    private fun <T> chiama(metodo: String, url: String, corpo: JSONObject?, leggi: (String) -> T): Esito<T> {
        val (codice, testo) = try {
            trasporto.scambia(metodo, url, token(), corpo?.toString())
        } catch (e: IOException) {
            return Esito.Rete(e.message ?: e.javaClass.simpleName)
        }
        return try {
            if (codice in 200..299) {
                Esito.Ok(leggi(testo))
            } else {
                val messaggio = testo.takeIf { it.isNotBlank() }?.let {
                    JSONObject(it).optString("errore").ifBlank { JSONObject(it).optString("detail") }
                }.orEmpty()
                Esito.Errore(codice, messaggio.ifBlank { "Errore $codice" })
            }
        } catch (e: JSONException) {
            Esito.Rete("risposta non valida (HTTP $codice)")
        }
    }

    /** Password giusta: il token, oppure la richiesta del codice di verifica (ADR-0025). */
    fun accedi(utente: String, password: String, telefono: String): Esito<Accesso> = chiama(
        "POST",
        base + "accedi",
        JSONObject().put("username", utente).put("password", password).put("telefono", telefono),
    ) { JSONObject(it).let { j -> if (j.optBoolean("serve_codice")) Accesso.Codice(j.getString("sfida")) else Accesso.Token(j.getString("token")) } }

    fun accediCodice(sfida: String, codice: String, telefono: String): Esito<String> = chiama(
        "POST",
        base + "accedi/codice",
        JSONObject().put("sfida", sfida).put("codice", codice).put("telefono", telefono),
    ) { JSONObject(it).getString("token") }

    fun sicurezza(): Esito<StatoSicurezza> = chiama("GET", base + "sicurezza", null) {
        JSONObject(it).let { j -> StatoSicurezza(j.getBoolean("totp_attivo"), j.optInt("codici_recupero_rimasti")) }
    }

    /** Nuovo segreto TOTP: (segreto, uri otpauth). */
    fun totpInizia(): Esito<Pair<String, String>> = chiama("POST", base + "sicurezza/totp/inizia", JSONObject()) {
        JSONObject(it).let { j -> j.getString("segreto") to j.getString("uri") }
    }

    /** Primo codice giusto: verifica attiva, restituisce i codici di recupero. */
    fun totpConferma(codice: String): Esito<List<String>> =
        chiama("POST", base + "sicurezza/totp/conferma", JSONObject().put("codice", codice)) { recupero(it) }

    fun totpNuoviCodici(codice: String): Esito<List<String>> =
        chiama("POST", base + "sicurezza/totp/nuovi-codici", JSONObject().put("codice", codice)) { recupero(it) }

    fun totpDisattiva(codice: String): Esito<Unit> =
        chiama("POST", base + "sicurezza/totp/disattiva", JSONObject().put("codice", codice)) { }

    private fun recupero(testo: String) = JSONObject(testo).getJSONArray("codici_recupero").let { a -> (0 until a.length()).map { a.getString(it) } }

    fun esci(): Esito<Unit> = chiama("POST", url("esci"), JSONObject()) { }

    fun io(): Esito<Io> = chiama("GET", url("io"), null) { Io.da(JSONObject(it)) }

    fun figli(): Esito<List<FiglioBreve>> = chiama("GET", url("figli"), null) { JSONArray(it).oggetti().map(FiglioBreve::da) }

    fun figlio(id: Int): Esito<Figlio> = chiama("GET", url("figli/$id"), null) { Figlio.da(JSONObject(it)) }

    fun richieste(): Esito<List<RichiestaBreve>> =
        chiama("GET", url("richieste"), null) { JSONArray(it).oggetti().map(RichiestaBreve::da) }

    fun richiesta(id: Int): Esito<Richiesta> = chiama("GET", url("richieste/$id"), null) { Richiesta.da(JSONObject(it)) }

    /** Parere favorevole della famiglia, sempre motivato (ADR-0021): decide il docente. */
    fun parere(id: Int, motivo: String): Esito<Richiesta> =
        chiama("POST", url("richieste/$id/parere"), JSONObject().put("motivo", motivo)) { Richiesta.da(JSONObject(it)) }

    /** Richieste in attesa su cui la famiglia non ha ancora dato un parere. */
    /** Docenti della classe del figlio, per una segnalazione (ADR-0043). */
    /** SOS attivi dei propri figli (ADR-0045); il genitore li vede ma non risponde. */
    fun sosAttivi(): Esito<List<Sos>> =
        chiama("GET", url("sos"), null) { JSONObject(it).getJSONArray("attivi").oggetti().map(Sos::da) }

    fun sos(uid: String): Esito<Sos> = chiama("GET", url("sos/$uid"), null) { Sos.da(JSONObject(it)) }

    fun sosPianta(uid: String): Esito<PiantaSos> = chiama("GET", url("sos/$uid/pianta"), null) { PiantaSos.da(JSONObject(it)) }

    fun sosAzione(uid: String, azione: String, esito: String = ""): Esito<Sos> =
        chiama("POST", url("sos/$uid/$azione"), JSONObject().put("esito", esito)) { Sos.da(JSONObject(it)) }

    fun docentiFiglio(id: Int): Esito<List<Pair<Int, String>>> = chiama("GET", url("figli/$id/docenti"), null) {
        JSONArray(it).oggetti().map { d -> d.getInt("id") to d.getString("name") }
    }

    /** Segnalazione del genitore alla scuola (ADR-0043): bullismo o comportamento di un docente. */
    fun segnala(figlio: Int, tipo: String, testo: String, dove: String, daQuando: String, docente: Int?): Esito<Unit> = chiama(
        "POST",
        url("segnalazioni"),
        JSONObject().put("figlio", figlio).put("tipo", tipo).put("testo", testo.trim()).put("dove", dove)
            .put("da_quando", daQuando.trim()).apply { docente?.let { put("docente", it) } },
    ) { }

    // Notifiche immediate (ADR-0046): indirizzo UnifiedPush del ntfy del server.
    fun pushStato(): Esito<PushStato> = chiama("GET", url("push"), null) { PushStato.da(JSONObject(it)) }

    fun pushRegistra(indirizzo: String): Esito<Unit> =
        chiama("PUT", url("push"), JSONObject().put("indirizzo", indirizzo)) { }

    fun pushTogli(): Esito<Unit> = chiama("DELETE", url("push"), null) { }

    fun riepilogo(): Esito<Int> = chiama("GET", url("riepilogo"), null) {
        JSONObject(it).let { j -> j.optInt("pareri_da_dare", j.getInt("richieste_in_attesa")) }
    }

    fun vediComeElenco(ruolo: String, cerca: String = ""): Esito<List<Persona>> =
        chiama("GET", url("vedi-come", mapOf("ruolo" to ruolo, "cerca" to cerca)), null) {
            JSONArray(it).oggetti().map(Persona::da)
        }

    fun vediComeAttiva(appartenenza: Int): Esito<Unit> =
        chiama("POST", base + "vedi-come", JSONObject().put("ruolo", appartenenza)) { }

    fun vediComeEsci(): Esito<Unit> = chiama("DELETE", base + "vedi-come", null) { }
}

fun JSONArray.oggetti(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

fun JSONObject.testo(nome: String): String? = if (isNull(nome)) null else optString(nome).takeIf { it.isNotEmpty() }
