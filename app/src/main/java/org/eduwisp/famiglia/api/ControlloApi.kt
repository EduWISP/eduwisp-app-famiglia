// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.api

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Client del controllo familiare completo, `/api/family/v1/` (eduwisp-family, ADR-0024).
 * Stesso accesso dell'app: i dati del telefono del figlio non passano mai dalla scuola.
 */
class ControlloApi(
    server: String,
    private val token: () -> String?,
    private val trasporto: Trasporto = HttpTrasporto(),
) {
    private val base = server.trimEnd('/') + "/api/family/v1/"

    private fun <T> chiama(metodo: String, percorso: String, corpo: JSONObject?, leggi: (String) -> T): Esito<T> {
        val (codice, testo) = try {
            trasporto.scambia(metodo, base + percorso, token(), corpo?.toString())
        } catch (e: IOException) {
            return Esito.Rete(e.message ?: e.javaClass.simpleName)
        }
        return try {
            if (codice in 200..299) {
                Esito.Ok(leggi(testo))
            } else {
                val j = testo.takeIf { it.trimStart().startsWith("{") }?.let { JSONObject(it) }
                val messaggio = j?.let { it.optString("errore").ifBlank { it.optString("detail") } }.orEmpty()
                Esito.Errore(codice, messaggio.ifBlank { "Errore $codice" }, j?.optString("codice")?.ifBlank { null })
            }
        } catch (e: JSONException) {
            Esito.Rete("risposta non valida (HTTP $codice)")
        }
    }

    fun figli(): Esito<List<FiglioControllo>> =
        chiama("GET", "figli", null) { JSONObject(it).getJSONArray("figli").oggetti().map(FiglioControllo::da) }

    fun aggiungiFiglio(nome: String, dataNascita: String?): Esito<FiglioControllo> = chiama(
        "POST",
        "figli",
        JSONObject().put("nome", nome).put("data_nascita", dataNascita ?: JSONObject.NULL),
    ) { FiglioControllo.da(JSONObject(it)) }

    fun figlio(id: Int): Esito<FiglioControllo> = chiama("GET", "figli/$id", null) { FiglioControllo.da(JSONObject(it)) }

    fun codice(id: Int): Esito<Pair<String, Int>> = chiama("POST", "figli/$id/codice", JSONObject()) {
        JSONObject(it).let { j -> j.getString("codice") to j.getInt("valido_minuti") }
    }

    /** Codice per l'altro genitore, valido qualche ora e una sola volta. */
    fun invito(id: Int): Esito<Pair<String, Int>> = chiama("POST", "figli/$id/invito", JSONObject()) {
        JSONObject(it).let { j -> j.getString("codice") to j.getInt("valido_ore") }
    }

    fun accettaInvito(codice: String): Esito<FiglioControllo> =
        chiama("POST", "inviti/accetta", JSONObject().put("codice", codice)) { FiglioControllo.da(JSONObject(it)) }

    /** Smette di seguire il figlio; true se era l'ultimo familiare e i dati sono stati cancellati. */
    /** Chi sono per i miei figli (papà, mamma…): compare accanto al mio nome. */
    fun ruolo(ruolo: String): Esito<Unit> = chiama("PUT", "ruolo", JSONObject().put("ruolo", ruolo)) { }

    fun esci(id: Int): Esito<Boolean> =
        chiama("POST", "figli/$id/esci", JSONObject()) { JSONObject(it).optBoolean("figlio_cancellato") }

    /** Aggiorna solo i campi presenti in [campi] (chiavi come nell'API). */
    fun regole(id: Int, campi: JSONObject): Esito<Unit> = chiama("PUT", "figli/$id/regole", campi) { }

    /** [minuti] 0 toglie la pausa. */
    fun pausa(id: Int, minuti: Int): Esito<Unit> = chiama("POST", "figli/$id/pausa", JSONObject().put("minuti", minuti)) { }

    fun avvisiLetti(id: Int): Esito<Unit> = chiama("POST", "figli/$id/avvisi-letti", JSONObject()) { }

    fun decidiTempoExtra(richiesta: Int, approva: Boolean): Esito<Unit> =
        chiama("POST", "tempo-extra/$richiesta", JSONObject().put("approva", approva)) { }

    /** Concede tempo extra per oggi solo a quell'app, anche senza una richiesta del figlio. */
    fun concediTempo(id: Int, minuti: Int, pacchetto: String, nome: String): Esito<Unit> = chiama(
        "POST",
        "figli/$id/tempo-extra",
        JSONObject().put("minuti", minuti).put("pacchetto", pacchetto).put("nome", nome),
    ) { }

    /** Posizione in tempo reale per 5 minuti; il figlio lo legge nella notifica. */
    fun seguiOra(telefono: String): Esito<Unit> = chiama("POST", "telefoni/$telefono/segui", JSONObject()) { }

    fun salvaLuogo(id: Int, nome: String, lat: Double, lon: Double, raggio: Int): Esito<Unit> = chiama(
        "POST",
        "figli/$id/luoghi",
        JSONObject().put("nome", nome).put("lat", lat).put("lon", lon).put("raggio", raggio),
    ) { }

    fun togliLuogo(luogo: Int): Esito<Unit> = chiama("DELETE", "luoghi/$luogo", null) { }

    /** Rubrica di famiglia: chi i figli possono sempre chiamare; vale per tutti i figli. */
    fun rubrica(): Esito<List<NumeroConsentito>> = chiama("GET", "rubrica", null) {
        JSONObject(it).getJSONArray("rubrica").oggetti().map { n -> NumeroConsentito(n.getInt("id"), n.getString("nome"), n.getString("numero")) }
    }

    fun aggiungiNumero(nome: String, numero: String): Esito<Unit> =
        chiama("POST", "rubrica", JSONObject().put("nome", nome).put("numero", numero)) { }

    fun togliNumero(numero: Int): Esito<Unit> = chiama("DELETE", "numeri/$numero", null) { }

    /** Nuova app: [minuti] null libera, 0 bloccata, altrimenti minuti al giorno; solo su [dispositivo], se dato. */
    fun decidiApp(id: Int, pacchetto: String, minuti: Int?, dispositivo: String = ""): Esito<Unit> = chiama(
        "POST",
        "figli/$id/app-nuova",
        JSONObject().put("pacchetto", pacchetto).put("minuti", minuti ?: JSONObject.NULL)
            .apply { if (dispositivo.isNotEmpty()) put("dispositivo", dispositivo) },
    ) { }

    /** Solo l'impronta: il PIN non lascia questo telefono. */
    fun pin(id: Int, impronta: String): Esito<Unit> = chiama("PUT", "figli/$id/pin", JSONObject().put("impronta", impronta)) { }

    /** Posizione, tempo, notte, app e spegnimento di un solo dispositivo (chiavi come nell'API). */
    fun dispositivo(telefono: String, campi: JSONObject): Esito<Unit> = chiama("PUT", "telefoni/$telefono", campi) { }

    /** Toglie il telefono dall'elenco: il server cancella credenziale, posizione e uso. */
    fun togliTelefono(telefono: String): Esito<Unit> = chiama("DELETE", "telefoni/$telefono", null) { }

    fun consentiRimozione(telefono: String): Esito<Unit> = chiama("POST", "telefoni/$telefono/rimozione", JSONObject()) { }

    /** Dati per il QR della prima accensione (ADR-0039); null se il server non pubblica l'app del figlio. */
    fun appFiglio(): Esito<AppFiglio?> = chiama("GET", "app-figlio", null) { t ->
        JSONObject(t).takeIf { it.optBoolean("disponibile") }?.let {
            AppFiglio(it.getString("componente"), it.getString("download_url"), it.getString("signature_checksum"))
        }
    }

    /** Filtro web (ADR-0042): `categorie` ({categoria: bloccata}, solo le differenze dalla base), `consentiti`, `bloccati`. */
    fun filtroWeb(id: Int, campi: JSONObject): Esito<Unit> = chiama("PUT", "figli/$id/filtro-web", campi) { }

    /** Richiesta di aiuto vista: spegne anche il suo avviso (ADR-0043). */
    fun aiutoLetto(id: Int): Esito<Unit> = chiama("POST", "aiuto/$id/letto", JSONObject()) { }

    /** Richiesta del figlio di aprire un sito: se approvata il sito diventa consentito. */
    fun decidiSito(richiesta: Int, approva: Boolean): Esito<Unit> =
        chiama("POST", "filtro-web/richieste/$richiesta", JSONObject().put("approva", approva)) { }

    /** Autorizza l'aggiornamento che il dispositivo ha gia scaricato e verificato (ADR-0034). */
    fun autorizzaAggiornamento(telefono: String): Esito<Unit> =
        chiama("PUT", "telefoni/$telefono", JSONObject().put("autorizza_aggiornamento", true)) { }
}

/** [indirizzo]: via, numero civico e comune ricavati sul server (vuoto se non c'è). */
data class Posizione(val lat: Double, val lon: Double, val precisioneM: Int?, val il: String, val indirizzo: String = "")

/** Luogo salvato dai familiari: «casa», «nonni», «scuola». */
data class Luogo(val id: Int, val nome: String, val lat: Double, val lon: Double, val raggio: Int) {
    /** Metri in linea d'aria (formula dell'emisenoverso). */
    fun distanza(p: Posizione): Double {
        val dLat = Math.toRadians(p.lat - lat)
        val dLon = Math.toRadians(p.lon - lon)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat)) * cos(Math.toRadians(p.lat)) * sin(dLon / 2).pow(2)
        return 2 * 6_371_000 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}

/** Il luogo salvato più vicino, se la posizione è al suo interno e abbastanza precisa per dirlo. */
fun luogoDi(luoghi: List<Luogo>, p: Posizione): Luogo? =
    if ((p.precisioneM ?: 0) > 500) null else luoghi.filter { it.distanza(p) <= it.raggio }.minByOrNull { it.distanza(p) }

data class NumeroConsentito(val id: Int, val nome: String, val numero: String)

/** App del figlio pubblicata dal server: componente amministratore, APK e impronta del certificato. */
data class AppFiglio(val componente: String, val downloadUrl: String, val impronta: String) {
    /**
     * Testo del QR della prima accensione (provisioning di Android, ADR-0039): il telefono appena
     * ripristinato scarica l'app, controlla la firma e la rende device owner; [collega] è il testo
     * del QR di sempre, che l'app usa alla prima apertura per collegarsi da sola.
     */
    fun qrPrimaAccensione(collega: String): String {
        val p = "android.app.extra."
        return JSONObject()
            .put(p + "PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME", componente)
            .put(p + "PROVISIONING_DEVICE_ADMIN_PACKAGE_DOWNLOAD_LOCATION", downloadUrl)
            .put(p + "PROVISIONING_DEVICE_ADMIN_SIGNATURE_CHECKSUM", impronta)
            .put(p + "PROVISIONING_LEAVE_ALL_SYSTEM_APPS_ENABLED", true)
            .put(p + "PROVISIONING_ADMIN_EXTRAS_BUNDLE", JSONObject().put("eduwisp_collega", collega))
            .toString()
    }
}

data class CategoriaWeb(
    val chiave: String,
    val nome: String,
    val bloccata: Boolean,
    val diBase: Boolean,
    /** Senza notifiche al figlio e senza tentativi (la pubblicità). */
    val silenziosa: Boolean = false,
    /** Falso se nessun dispositivo del figlio la applica (app vecchia o versione dei negozi). */
    val supportata: Boolean = true,
    /** Dispositivi che non la applicano. */
    val nonSupportataDa: List<String> = emptyList(),
)

data class TentativoWeb(val sito: String, val categoria: String, val il: String)

/** Richiesta di aiuto del figlio (ADR-0043): «danger» o «bullying». */
data class RichiestaAiuto(
    val id: Int,
    val tipo: String,
    val testo: String,
    val luogo: String,
    val daQuando: String,
    val lat: Double?,
    val lon: Double?,
    val precisioneM: Double?,
    val creata: String,
    val letta: Boolean,
) {
    companion object {
        fun da(j: JSONObject): RichiestaAiuto {
            val p = j.optJSONObject("posizione")
            return RichiestaAiuto(
                id = j.getInt("id"),
                tipo = j.getString("tipo"),
                testo = j.optString("testo"),
                luogo = j.optString("luogo"),
                daQuando = j.optString("da_quando"),
                lat = p?.getDouble("lat"),
                lon = p?.getDouble("lon"),
                precisioneM = p?.takeIf { !it.isNull("accuracy") }?.getDouble("accuracy"),
                creata = j.getString("creata"),
                letta = !j.isNull("letta"),
            )
        }
    }
}

data class RichiestaSito(val id: Int, val sito: String, val nota: String, val stato: String, val il: String)

/** Filtro web per età del figlio (ADR-0042). */
data class FiltroWeb(
    val attivo: Boolean,
    val fascia: String,
    val nomeFascia: String,
    val dataNascitaMancante: Boolean,
    /** Falso da maggiorenne: decide il ragazzo. */
    val modificabile: Boolean,
    val categorie: List<CategoriaWeb>,
    val consentiti: List<String>,
    val bloccati: List<String>,
    val listePronte: Boolean,
    val tentativi: List<TentativoWeb>,
    val tentativiOggi: Int,
    val richieste: List<RichiestaSito>,
) {
    val richiesteInAttesa: List<RichiestaSito> get() = richieste.filter { it.stato == "pending" }

    /** Categorie da inviare dopo aver cambiato [chiave]: solo quelle diverse dalla base dell'età. */
    fun conCategoria(chiave: String, bloccata: Boolean): Map<String, Boolean> =
        categorie.map { if (it.chiave == chiave) it.copy(bloccata = bloccata) else it }
            .filter { it.bloccata != it.diBase }.associate { it.chiave to it.bloccata }

    companion object {
        fun da(j: JSONObject): FiltroWeb = FiltroWeb(
            attivo = j.optBoolean("attivo"),
            fascia = j.optString("fascia"),
            nomeFascia = j.optString("nome_fascia"),
            dataNascitaMancante = j.optBoolean("data_nascita_mancante"),
            modificabile = j.optBoolean("modificabile", true),
            categorie = j.optJSONArray("categorie")?.oggetti().orEmpty().map {
                CategoriaWeb(
                    it.getString("chiave"),
                    it.getString("nome"),
                    it.optBoolean("bloccata"),
                    it.optBoolean("di_base"),
                    silenziosa = it.optBoolean("silenziosa"),
                    supportata = it.optBoolean("supportata", true),
                    nonSupportataDa = it.optJSONArray("non_supportata_da")?.let { a -> (0 until a.length()).map { i -> a.getString(i) } }.orEmpty(),
                )
            },
            consentiti = j.optJSONArray("consentiti")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty(),
            bloccati = j.optJSONArray("bloccati")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty(),
            listePronte = j.optBoolean("liste_pronte"),
            tentativi = j.optJSONArray("tentativi")?.oggetti().orEmpty().map { TentativoWeb(it.getString("sito"), it.optString("categoria"), it.getString("il")) },
            tentativiOggi = j.optInt("tentativi_oggi"),
            richieste = j.optJSONArray("richieste")?.oggetti().orEmpty().map {
                RichiestaSito(it.getInt("id"), it.getString("sito"), it.optString("nota"), it.getString("stato"), it.getString("il"))
            },
        )
    }
}

data class TelefonoFiglio(
    val id: String,
    val modello: String,
    val ultimoContatto: String?,
    val protezioni: Map<String, Boolean>,
    val protetto: Boolean,
    val posizione: Posizione?,
    val rimozioneChiesta: Boolean,
    val rimozioneConsentita: Boolean,
    val tablet: Boolean = false,
    /** Computer Windows (eduwisp-family-windows). */
    val computer: Boolean = false,
    /** null = server senza la scelta per dispositivo. */
    val posizioneAttiva: Boolean? = null,
    /** Secondi di posizione in tempo reale che restano; null = server che non la gestisce. */
    val dalVivo: Int? = null,
    val limiteGiornaliero: Int? = null,
    /** Aggiornamento scaricato e verificato sul dispositivo, in attesa dell'ok del genitore (ADR-0034). */
    val aggiornamentoDisponibile: String = "",
    val aggiornamentoAutorizzato: String = "",
    /** Regole di questo dispositivo (tempo, notte, app); null = server con regole uguali per tutti. */
    val regoleApp: RegoleFiglio? = null,
    val appInstallate: List<AppInstallata>? = null,
    val appDaApprovare: List<AppInstallata> = emptyList(),
    /** Solo computer: ora (ISO) in cui si spegne su richiesta del genitore. */
    val spegniAlle: String? = null,
    /** Blocco delle chiamate: "ready", "missing", "unsupported" o "" se non lo ha ancora detto. */
    val chiamate: String = "",
    /** Nessun contatto da più di 30 minuti (spento o senza rete): le protezioni sono quelle di allora. */
    val nonRisponde: Boolean = false,
) {
    /** C'è un aggiornamento firmato pronto che il genitore non ha ancora autorizzato. */
    val aggiornamentoDaAutorizzare: Boolean get() = aggiornamentoDisponibile.isNotEmpty() && aggiornamentoDisponibile != aggiornamentoAutorizzato
    /** Collegato, ma sul dispositivo del figlio mancano ancora PIN e permessi. */
    val daConfigurare: Boolean get() = protezioni.isEmpty() && !rimozioneConsentita
}

data class RegoleFiglio(
    val limiteGiornaliero: Int?,
    val notteDalle: String?,
    val notteFino: String?,
    val appBloccate: List<String>,
    val limitiApp: Map<String, Int>,
    val pausaFino: String?,
    /** Tutto bloccato tranne [appScelte] e le app a tempo; null = server che non lo gestisce. */
    val soloScelte: Boolean? = null,
    val appScelte: List<String> = emptyList(),
    /** null = server che non lo gestisce. */
    val approvaNuove: Boolean? = null,
    val bloccaChiamate: Boolean = false,
)

/** App installata sui dispositivi personali del figlio; [dispositivo] e [modello] per quelle da approvare. */
data class AppInstallata(val pacchetto: String, val nome: String, val dispositivo: String = "", val modello: String = "")

data class UsoApp(val pacchetto: String, val nome: String, val secondi: Long)

data class UsoGiorno(val giorno: String, val totale: Long, val app: List<UsoApp>)

data class RichiestaTempo(val id: Int, val minuti: Int, val nota: String, val stato: String, val il: String, val app: String = "")

data class Avviso(val id: Int, val tipo: String, val testo: String, val dettaglio: String, val il: String, val letto: Boolean, val dispositivo: String = "")

/** Figlio nel controllo familiare: elenco (senza dettagli) o scheda completa. */
data class FiglioControllo(
    val id: Int,
    val nome: String,
    val maggiorenne: Boolean,
    val telefoni: List<TelefonoFiglio>,
    val avvisiDaLeggere: Int,
    val richiesteInAttesa: Int,
    val regole: RegoleFiglio? = null,
    val tempoExtraOggi: Int = 0,
    /** null = server che non gestisce il PIN dall'app del genitore. */
    val pinImpostato: Boolean? = null,
    /** Minuti extra di oggi per singola app; null = server che non li gestisce. */
    val tempoExtraApp: Map<String, Int>? = null,
    val uso: List<UsoGiorno> = emptyList(),
    /** null = server che non le conosce. */
    val appInstallate: List<AppInstallata>? = null,
    val appDaApprovare: List<AppInstallata> = emptyList(),
    /** null = server che non li gestisce. */
    val luoghi: List<Luogo>? = null,
    /** null = server che non gestisce le chiamate. */
    val numeriConsentiti: List<NumeroConsentito>? = null,
    val richieste: List<RichiestaTempo> = emptyList(),
    val avvisi: List<Avviso> = emptyList(),
    val familiari: List<String> = emptyList(),
    /** Il mio ruolo per il figlio ("papa", "mamma"…, "" = non scelto); null = server che non lo gestisce. */
    val mioRuolo: String? = null,
    /** Chi ha visto la posizione e quando (ADR-0025). */
    val accessiPosizione: List<Pair<String, String>> = emptyList(),
    /** null = server senza filtro web. */
    val filtroWeb: FiltroWeb? = null,
    /** Richieste di aiuto del figlio (ADR-0043), le più recenti prima. */
    val aiuto: List<RichiestaAiuto> = emptyList(),
) {
    /** Telefoni ancora sotto controllo: quelli liberati dal genitore non contano per gli avvisi. */
    val telefoniAttivi: List<TelefonoFiglio> get() = telefoni.filter { !it.rimozioneConsentita }

    /** Il telefono con la posizione più recente. */
    val posizione: Posizione? get() = telefoni.mapNotNull { it.posizione }.maxByOrNull { it.il }

    /** Uso di oggi (l'ultimo giorno arrivato dal server). */
    val usoOggi: UsoGiorno? get() = uso.maxByOrNull { it.giorno }

    companion object {
        fun da(j: JSONObject): FiglioControllo = FiglioControllo(
            id = j.getInt("id"),
            nome = j.getString("nome"),
            maggiorenne = j.optBoolean("maggiorenne"),
            telefoni = j.optJSONArray("telefoni")?.oggetti().orEmpty().map(::telefono),
            avvisiDaLeggere = j.optInt("avvisi_da_leggere"),
            richiesteInAttesa = j.optInt("richieste_in_attesa"),
            regole = j.optJSONObject("regole")?.let(::regole),
            tempoExtraOggi = j.optInt("tempo_extra_oggi"),
            pinImpostato = if (j.has("pin_impostato")) j.optBoolean("pin_impostato") else null,
            tempoExtraApp = j.optJSONObject("tempo_extra_app")?.let { o -> o.keys().asSequence().associateWith { o.getInt(it) } },
            uso = j.optJSONObject("uso")?.let { u ->
                u.keys().asSequence().map { g ->
                    val d = u.getJSONObject(g)
                    UsoGiorno(
                        g,
                        d.optLong("totale"),
                        d.optJSONArray("app")?.oggetti().orEmpty().map {
                            UsoApp(it.getString("pacchetto"), it.optString("nome").ifBlank { it.getString("pacchetto") }, it.optLong("secondi"))
                        },
                    )
                }.sortedBy { it.giorno }.toList()
            }.orEmpty(),
            appInstallate = j.optJSONArray("app_installate")?.oggetti()?.map { AppInstallata(it.getString("pacchetto"), it.getString("nome")) },
            appDaApprovare = j.optJSONArray("app_da_approvare")?.oggetti().orEmpty().map(::app),
            luoghi = j.optJSONArray("luoghi")?.oggetti()?.map {
                Luogo(it.getInt("id"), it.getString("nome"), it.getDouble("lat"), it.getDouble("lon"), it.getInt("raggio"))
            },
            numeriConsentiti = j.optJSONArray("numeri_consentiti")?.oggetti()?.map { NumeroConsentito(it.getInt("id"), it.getString("nome"), it.getString("numero")) },
            richieste = j.optJSONArray("richieste")?.oggetti().orEmpty().map {
                RichiestaTempo(it.getInt("id"), it.getInt("minuti"), it.optString("nota"), it.getString("stato"), it.getString("il"), it.optString("nome").ifBlank { it.optString("pacchetto") })
            },
            avvisi = j.optJSONArray("avvisi")?.oggetti().orEmpty().map {
                Avviso(it.getInt("id"), it.getString("tipo"), it.optString("testo"), it.optString("dettaglio"), it.getString("il"), it.optBoolean("letto"), it.optString("dispositivo"))
            },
            familiari = j.optJSONArray("familiari").stringhe(),
            mioRuolo = if (j.has("mio_ruolo")) j.optString("mio_ruolo") else null,
            accessiPosizione = j.optJSONArray("accessi_posizione")?.oggetti().orEmpty().map { it.getString("chi") to it.getString("il") },
            filtroWeb = j.optJSONObject("filtro_web")?.let(FiltroWeb::da),
            aiuto = j.optJSONArray("aiuto")?.oggetti().orEmpty().map(RichiestaAiuto::da),
        )

        private fun telefono(t: JSONObject) = TelefonoFiglio(
            id = t.getString("id"),
            modello = t.optString("modello"),
            ultimoContatto = t.testo("ultimo_contatto"),
            protezioni = t.optJSONObject("protezioni")?.let { p -> p.keys().asSequence().associateWith { p.optBoolean(it) } }.orEmpty(),
            protetto = t.optBoolean("protetto"),
            nonRisponde = t.optBoolean("non_risponde"),
            posizione = t.optJSONObject("posizione")?.let {
                Posizione(
                    it.getDouble("lat"), it.getDouble("lon"), if (it.isNull("precisione")) null else it.optInt("precisione"), it.getString("il"),
                    it.testo("indirizzo").orEmpty(),
                )
            },
            rimozioneChiesta = t.optBoolean("rimozione_chiesta"),
            rimozioneConsentita = t.optBoolean("rimozione_consentita"),
            tablet = t.optString("tipo") == "tablet",
            computer = t.optString("tipo") == "computer",
            posizioneAttiva = if (t.has("posizione_attiva")) t.optBoolean("posizione_attiva") else null,
            dalVivo = if (t.has("dal_vivo")) t.optInt("dal_vivo") else null,
            limiteGiornaliero = if (t.isNull("limite_giornaliero")) null else t.optInt("limite_giornaliero"),
            aggiornamentoDisponibile = t.optString("aggiornamento_disponibile"),
            aggiornamentoAutorizzato = t.optString("aggiornamento_autorizzato"),
            regoleApp = (t.optJSONObject("regole") ?: t.optJSONObject("regole_app"))?.let(::regole),
            spegniAlle = t.testo("spegni_alle"),
            appInstallate = t.optJSONArray("app_installate")?.oggetti()?.map(::app),
            appDaApprovare = t.optJSONArray("app_da_approvare")?.oggetti().orEmpty().map(::app),
            chiamate = t.optString("chiamate"),
        )

        private fun app(a: JSONObject) =
            AppInstallata(a.getString("pacchetto"), a.optString("nome").ifBlank { a.getString("pacchetto") }, a.optString("dispositivo"), a.optString("modello"))

        /** Regole del figlio, o solo quelle delle app di un dispositivo (i campi del tempo restano vuoti). */
        private fun regole(r: JSONObject) = RegoleFiglio(
            limiteGiornaliero = if (r.isNull("limite_giornaliero")) null else r.optInt("limite_giornaliero"),
            notteDalle = r.testo("notte_dalle"),
            notteFino = r.testo("notte_fino"),
            appBloccate = r.optJSONArray("app_bloccate").stringhe(),
            limitiApp = r.optJSONObject("limiti_app")?.let { o -> o.keys().asSequence().associateWith { o.getInt(it) } }.orEmpty(),
            pausaFino = r.testo("pausa_fino"),
            soloScelte = if (r.has("solo_scelte")) r.optBoolean("solo_scelte") else null,
            appScelte = r.optJSONArray("app_scelte").stringhe(),
            approvaNuove = if (r.has("approva_nuove")) r.optBoolean("approva_nuove") else null,
            bloccaChiamate = r.optBoolean("blocca_chiamate"),
        )

        private fun JSONArray?.stringhe(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }
    }
}
