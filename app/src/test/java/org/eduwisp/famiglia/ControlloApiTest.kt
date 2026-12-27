// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia

import org.eduwisp.famiglia.api.ControlloApi
import org.eduwisp.famiglia.api.Esito
import org.eduwisp.famiglia.ui.Tessere
import org.eduwisp.famiglia.ui.minutiFinoAlMattino
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** Controllo familiare completo (ADR-0024): solo dati fittizi. */
class ControlloApiTest {
    private val figlio = """
        {"id":1,"nome":"Luca","data_nascita":"2013-05-10","maggiorenne":false,
         "telefoni":[
           {"id":"a","modello":"Vecchio","ultimo_contatto":"2026-11-29T10:00:00+00:00","protezioni":{"admin":false},
            "protetto":false,"posizione":null,"rimozione_chiesta":false,"rimozione_consentita":true},
           {"id":"b","modello":"Telefono","ultimo_contatto":"2026-11-30T10:00:00+00:00","protezioni":{"admin":true},
            "protetto":true,"posizione":{"lat":40.66,"lon":16.6,"precisione":5,"il":"2026-11-30T10:00:00+00:00"},
            "rimozione_chiesta":false,"rimozione_consentita":false}],
         "avvisi_da_leggere":1,"richieste_in_attesa":1,
         "regole":{"limite_giornaliero":60,"notte_dalle":"22:00","notte_fino":"07:00","app_bloccate":["com.example.gioco"],
                   "limiti_app":{},"sempre_consentite":[],"pausa_fino":null},
         "tempo_extra_oggi":30,
         "uso":{"2026-11-29":{"totale":600,"app":[]},
                "2026-11-30":{"totale":1500,"app":[{"pacchetto":"com.example.video","nome":"Video","secondi":1500}]}},
         "richieste":[{"id":7,"minuti":30,"nota":"compiti","stato":"pending","il":"2026-11-30T10:00:00+00:00"}],
         "avvisi":[{"id":3,"tipo":"silent","testo":"…","dettaglio":"10:00","il":"2026-11-30T10:00:00+00:00","letto":false}],
         "familiari":["Anna Prova"]}
    """.trimIndent()

    @Test
    fun schedaDelFiglio() {
        val chiamate = mutableListOf<String>()
        val api = ControlloApi("https://demo.example/", { "tok" }) { metodo, url, token, _ ->
            chiamate += "$metodo $url $token"
            200 to figlio
        }
        val f = (api.figlio(1) as Esito.Ok).valore
        assertEquals("GET https://demo.example/api/family/v1/figli/1 tok", chiamate.single())
        assertEquals(60, f.regole?.limiteGiornaliero)
        assertEquals(listOf("b"), f.telefoniAttivi.map { it.id }) // il telefono liberato non conta
        assertEquals(40.66, f.posizione!!.lat, 0.0)
        assertEquals("2026-11-30", f.usoOggi!!.giorno)
        assertEquals("Video", f.usoOggi!!.app.single().nome)
        assertEquals("compiti", f.richieste.single().nota)
    }

    @Test
    fun azioniDelGenitore() {
        val chiamate = mutableListOf<Pair<String, String?>>()
        val api = ControlloApi("https://demo.example", { "tok" }) { metodo, url, _, corpo ->
            chiamate += "$metodo $url" to corpo
            if (metodo == "DELETE") 204 to "" else 200 to "{}"
        }
        api.pausa(1, 15)
        api.regole(1, JSONObject().put("limite_giornaliero", JSONObject.NULL))
        api.decidiTempoExtra(7, true)
        assertTrue(api.togliTelefono("b") is Esito.Ok)
        assertEquals(
            listOf(
                "POST https://demo.example/api/family/v1/figli/1/pausa",
                "PUT https://demo.example/api/family/v1/figli/1/regole",
                "POST https://demo.example/api/family/v1/tempo-extra/7",
                "DELETE https://demo.example/api/family/v1/telefoni/b",
            ),
            chiamate.map { it.first },
        )
        assertEquals(15, JSONObject(chiamate[0].second!!).getInt("minuti"))
        assertTrue(JSONObject(chiamate[1].second!!).isNull("limite_giornaliero"))
    }

    @Test
    fun tempoPerAppEDispositivo() {
        val chiamate = mutableListOf<Pair<String, String?>>()
        val api = ControlloApi("https://demo.example", { "tok" }) { metodo, url, _, corpo ->
            chiamate += "$metodo $url" to corpo
            200 to "{}"
        }
        api.concediTempo(1, 15, "com.example.video", "Video")
        api.dispositivo("b", JSONObject().put("posizione", false))
        assertEquals("POST https://demo.example/api/family/v1/figli/1/tempo-extra", chiamate[0].first)
        assertEquals("com.example.video", JSONObject(chiamate[0].second!!).getString("pacchetto"))
        assertEquals("PUT https://demo.example/api/family/v1/telefoni/b", chiamate[1].first)
        // Server precedente: le nuove funzioni non compaiono.
        val vecchio = org.eduwisp.famiglia.api.FiglioControllo.da(JSONObject(figlio))
        assertEquals(null, vecchio.tempoExtraApp)
        assertEquals(null, vecchio.telefoni.first().posizioneAttiva)
        val nuovo = JSONObject(figlio).put("tempo_extra_app", JSONObject().put("com.example.video", 25))
        nuovo.getJSONArray("telefoni").getJSONObject(0).put("tipo", "tablet").put("posizione_attiva", false).put("limite_giornaliero", 45)
        val f = org.eduwisp.famiglia.api.FiglioControllo.da(nuovo)
        val tel = f.telefoni.last()
        assertEquals(false, tel.daConfigurare)
        assertEquals(true, tel.copy(protezioni = emptyMap(), protetto = false).daConfigurare)
        assertEquals(25, f.tempoExtraApp!!["com.example.video"])
        assertEquals(Triple(true, false, 45), f.telefoni.first().let { Triple(it.tablet, it.posizioneAttiva, it.limiteGiornaliero) })
    }

    @Test
    fun appPerApp() {
        val j = JSONObject(figlio).put("app_installate", org.json.JSONArray("""[{"pacchetto":"com.v","nome":"Video","dispositivi":["b"]}]"""))
        assertEquals("Video", org.eduwisp.famiglia.api.FiglioControllo.da(j).appInstallate!!.single().nome)
        assertEquals(null, org.eduwisp.famiglia.api.FiglioControllo.da(JSONObject(figlio)).appInstallate)
        val r = org.eduwisp.famiglia.api.RegoleFiglio(null, null, null, listOf("com.gioco"), mapOf("com.v" to 30), null)
        assertEquals(listOf(0, 30, null), listOf("com.gioco", "com.v", "com.x").map { org.eduwisp.famiglia.ui.sceltaPer(r, it) })
        // Da «30 minuti» a «bloccata»: il limite sparisce e le altre app non cambiano.
        val bloccata = org.eduwisp.famiglia.ui.campiPer(r, "com.v", 0)
        assertEquals("[\"com.gioco\",\"com.v\"]", bloccata.getJSONArray("app_bloccate").toString())
        assertEquals(0, bloccata.getJSONObject("limiti_app").length())
        val aTempo = org.eduwisp.famiglia.ui.campiPer(r, "com.gioco", 60)
        assertEquals(0, aTempo.getJSONArray("app_bloccate").length())
        assertEquals(60, aTempo.getJSONObject("limiti_app").getInt("com.gioco"))
        assertEquals(30, aTempo.getJSONObject("limiti_app").getInt("com.v"))
        assertEquals(0, org.eduwisp.famiglia.ui.campiPer(r, "com.gioco", null).getJSONArray("app_bloccate").length())
    }

    @Test
    fun regoleAppPerDispositivo() {
        val j = JSONObject(figlio)
        j.getJSONArray("telefoni").getJSONObject(1)
            .put("regole_app", JSONObject("""{"app_bloccate":["gioco.exe"],"solo_scelte":false,"app_scelte":[],"approva_nuove":true,"limiti_app":{"chat.exe":20},"sempre_consentite":[]}"""))
            .put("app_installate", org.json.JSONArray("""[{"pacchetto":"gioco.exe","nome":"Gioco"}]"""))
            .put("app_da_approvare", org.json.JSONArray("""[{"pacchetto":"chat.exe","nome":"Chat","dispositivo":"b","modello":"PC"}]"""))
        val f = org.eduwisp.famiglia.api.FiglioControllo.da(j)
        val pc = f.telefoni[1]
        assertEquals(listOf("gioco.exe"), pc.regoleApp!!.appBloccate)
        assertEquals(mapOf("chat.exe" to 20), pc.regoleApp!!.limitiApp)
        assertEquals(null, pc.regoleApp!!.limiteGiornaliero)
        assertEquals("Gioco", pc.appInstallate!!.single().nome)
        assertEquals("b" to "PC", pc.appDaApprovare.single().let { it.dispositivo to it.modello })
        // Indirizzo calcolato dal server, se c'è.
        j.getJSONArray("telefoni").getJSONObject(1).getJSONObject("posizione").put("indirizzo", "Via Roma 12, Città di Esempio")
        assertEquals("Via Roma 12, Città di Esempio", org.eduwisp.famiglia.api.FiglioControllo.da(j).posizione!!.indirizzo)
        assertEquals("", f.telefoni[0].posizione?.indirizzo.orEmpty())
        // Server più vecchio: niente regole per dispositivo.
        assertEquals(null, f.telefoni[0].regoleApp)
    }

    @Test
    fun tutteBloccateTranneLeScelte() {
        val r = org.eduwisp.famiglia.api.RegoleFiglio(null, null, null, emptyList(), mapOf("com.v" to 30), null, true, listOf("com.libro"))
        assertEquals(listOf(null, 30, 0), listOf("com.libro", "com.v", "com.nuova").map { org.eduwisp.famiglia.ui.sceltaPer(r, it) })
        val libera = org.eduwisp.famiglia.ui.campiPer(r, "com.nuova", null)
        assertEquals("[\"com.libro\",\"com.nuova\"]", libera.getJSONArray("app_scelte").toString())
        assertEquals("[]", org.eduwisp.famiglia.ui.campiPer(r, "com.libro", 0).getJSONArray("app_scelte").toString())
    }

    @Test
    fun luoghiSalvati() {
        val casa = org.eduwisp.famiglia.api.Luogo(1, "Casa", 40.6660, 16.6000, 150)
        val scuola = org.eduwisp.famiglia.api.Luogo(2, "Scuola", 40.6700, 16.6000, 150)
        fun qui(lat: Double, m: Int?) = org.eduwisp.famiglia.api.Posizione(lat, 16.6000, m, "")
        assertEquals(444.8, casa.distanza(qui(40.6700, 5)), 1.0)
        val luoghi = listOf(casa, scuola)
        assertEquals("Casa", org.eduwisp.famiglia.api.luogoDi(luoghi, qui(40.6661, 10))?.nome)
        assertEquals("Scuola", org.eduwisp.famiglia.api.luogoDi(luoghi, qui(40.6695, null))?.nome)
        assertEquals(null, org.eduwisp.famiglia.api.luogoDi(luoghi, qui(40.6680, 10)))
        assertEquals(null, org.eduwisp.famiglia.api.luogoDi(luoghi, qui(40.6660, 2000))) // troppo imprecisa
    }

    @Test
    fun rubricaEBloccoDelleChiamate() {
        val j = org.json.JSONObject(
            """{"id":1,"nome":"Luca","regole":{"blocca_chiamate":true},"numeri_consentiti":[{"id":7,"nome":"Mamma","numero":"+393330000001"}],
               "telefoni":[{"id":"a","chiamate":"missing"}]}""",
        )
        val f = org.eduwisp.famiglia.api.FiglioControllo.da(j)
        assertEquals("Mamma", f.numeriConsentiti?.single()?.nome)
        assertEquals(true, f.regole?.bloccaChiamate)
        assertEquals("missing", f.telefoni.single().chiamate)
        j.remove("numeri_consentiti") // server precedente: la scheda non compare
        assertEquals(null, org.eduwisp.famiglia.api.FiglioControllo.da(j).numeriConsentiti)
    }

    @Test
    fun serverSenzaControlloFamiliare() {
        val api = ControlloApi("https://demo.example", { "tok" }) { _, _, _, _ -> 404 to "<html>Not found</html>" }
        assertEquals(404, (api.figli() as Esito.Errore).codice)
    }

    @Test
    fun tessereDellaMappa() {
        // Matera, zoom 16
        assertEquals(35789, Tessere.x(16.6, 16).toInt())
        assertEquals(24651, Tessere.y(40.666, 16).toInt())
        assertEquals("https://demo.example/tiles/16/35789/24651.png", Tessere.url("https://demo.example/", 16, 35789, 24651))
    }

    @Test
    fun pausaFinoAlMattino() {
        assertEquals(9 * 60, minutiFinoAlMattino(LocalDateTime.of(2026, 11, 30, 22, 0)))
        assertEquals(60, minutiFinoAlMattino(LocalDateTime.of(2026, 11, 30, 6, 0)))
        assertEquals(24 * 60, minutiFinoAlMattino(LocalDateTime.of(2026, 11, 30, 7, 0)))
    }

    @Test
    fun filtroWeb() {
        val chiamate = mutableListOf<Pair<String, String?>>()
        val api = ControlloApi("https://demo.example", { "tok" }) { metodo, url, _, corpo ->
            chiamate += "$metodo $url" to corpo
            if (url.endsWith("figli/1")) {
                200 to JSONObject(figlio).put(
                    "filtro_web",
                    JSONObject(
                        """{"attivo":true,"fascia":"14_15","nome_fascia":"14 e 15 anni","data_nascita_mancante":false,"modificabile":true,
                        "categorie":[{"chiave":"adulti","nome":"contenuti per adulti","bloccata":true,"di_base":true},
                                     {"chiave":"social","nome":"social network","bloccata":true,"di_base":false},
                                     {"chiave":"violenza","nome":"violenza","bloccata":true,"di_base":true},
                                     {"chiave":"pubblicita","nome":"pubblicità e tracciamento","bloccata":true,"di_base":true,
                                      "silenziosa":true,"supportata":true,"non_supportata_da":["Vecchio"]}],
                        "consentiti":["scuola.example"],"bloccati":[],"liste_pronte":true,
                        "tentativi":[{"sito":"gioco.example","categoria":"azzardo","il":"2026-12-22T10:00:00+00:00"}],"tentativi_oggi":1,
                        "richieste":[{"id":4,"sito":"social.example","nota":"ricerca","stato":"pending","il":"2026-12-22T10:00:00+00:00"},
                                     {"id":3,"sito":"vecchio.example","nota":"","stato":"rejected","il":"2026-12-21T10:00:00+00:00"}]}""",
                    ),
                ).toString()
            } else {
                200 to "{}"
            }
        }
        val w = (api.figlio(1) as Esito.Ok).valore.filtroWeb!!
        assertEquals("14 e 15 anni", w.nomeFascia)
        assertEquals(listOf(4), w.richiesteInAttesa.map { it.id })
        // Si mandano solo le differenze dalla base dell'età: social resta bloccata, violenza aperta.
        assertEquals(mapOf("social" to true, "violenza" to false), w.conCategoria("violenza", false))
        assertEquals(emptyMap<String, Boolean>(), w.conCategoria("social", false))
        val pub = w.categorie.single { it.chiave == "pubblicita" }
        assertTrue(pub.silenziosa && pub.supportata)
        assertEquals(listOf("Vecchio"), pub.nonSupportataDa)
        // Server di prima: i campi nuovi mancano e valgono i valori prudenti.
        assertTrue(w.categorie.single { it.chiave == "adulti" }.let { it.supportata && !it.silenziosa && it.nonSupportataDa.isEmpty() })
        api.filtroWeb(1, JSONObject().put("consentiti", org.json.JSONArray(listOf("a.example"))))
        api.decidiSito(4, true)
        assertEquals("PUT https://demo.example/api/family/v1/figli/1/filtro-web", chiamate[1].first)
        assertEquals("""{"consentiti":["a.example"]}""", chiamate[1].second)
        assertEquals("POST https://demo.example/api/family/v1/filtro-web/richieste/4" to """{"approva":true}""", chiamate[2])
        // Server senza filtro web: niente scheda.
        val vecchio = ControlloApi("https://demo.example", { "tok" }) { _, _, _, _ -> 200 to figlio }
        assertEquals(null, (vecchio.figlio(1) as Esito.Ok).valore.filtroWeb)
    }

    @Test
    fun qrPrimaAccensione() {
        val api = ControlloApi("https://demo.example", { "tok" }) { _, _, _, _ ->
            200 to """{"disponibile":true,"componente":"org.eduwisp.family/.servizio.Amministratore",
                "download_url":"https://demo.example/app/eduwisp-controllo-familiare.apk","signature_checksum":"WGMOwRe_yGOg"}"""
        }
        val app = (api.appFiglio() as Esito.Ok).valore!!
        val j = JSONObject(app.qrPrimaAccensione("eduwisp:collega?server=https%3A%2F%2Fdemo.example&codice=ABCDE"))
        val p = "android.app.extra."
        assertEquals("org.eduwisp.family/.servizio.Amministratore", j.getString(p + "PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME"))
        assertEquals("WGMOwRe_yGOg", j.getString(p + "PROVISIONING_DEVICE_ADMIN_SIGNATURE_CHECKSUM"))
        assertTrue(j.getBoolean(p + "PROVISIONING_LEAVE_ALL_SYSTEM_APPS_ENABLED"))
        assertEquals(
            "eduwisp:collega?server=https%3A%2F%2Fdemo.example&codice=ABCDE",
            j.getJSONObject(p + "PROVISIONING_ADMIN_EXTRAS_BUNDLE").getString("eduwisp_collega"),
        )
        val senza = ControlloApi("https://demo.example", { "tok" }) { _, _, _, _ -> 200 to """{"disponibile":false}""" }
        assertEquals(null, (senza.appFiglio() as Esito.Ok).valore)
    }
}
