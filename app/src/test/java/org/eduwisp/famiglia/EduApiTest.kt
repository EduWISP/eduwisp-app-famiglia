// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia

import org.eduwisp.famiglia.api.EduApi
import org.eduwisp.famiglia.api.Esito
import org.eduwisp.famiglia.sync.nuoveDaNotificare
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Il client legge le risposte dell'API eduwisp-api per la famiglia (ADR-0022). */
class EduApiTest {
    private val chiamate = mutableListOf<Triple<String, String, String?>>()
    private var risposta: Pair<Int, String> = 200 to "{}"
    private var token: String? = "1.segreto"
    private val api = EduApi("https://demo-school.eduwisp.org/", { token }, { 7 }) { metodo, url, t, corpo ->
        chiamate += Triple("$metodo $url", t ?: "", corpo)
        risposta
    }

    @Test
    fun `accesso senza token e con il nome del telefono`() {
        risposta = 201 to """{"token":"3.abc","scade":"2026-12-27T10:00:00+00:00"}"""
        token = null
        assertEquals(Esito.Ok(org.eduwisp.famiglia.api.Accesso.Token("3.abc")), api.accedi("madre", "segreta", "Pixel 8"))
        val (url, bearer, corpo) = chiamate.single()
        assertEquals("POST https://demo-school.eduwisp.org/api/app/v1/accedi", url)
        assertEquals("", bearer)
        assertEquals("Pixel 8", JSONObject(corpo!!).getString("telefono"))
    }

    @Test
    fun `accesso in due passaggi`() {
        risposta = 200 to """{"serve_codice":true,"sfida":"42:firma"}"""
        token = null
        assertEquals(Esito.Ok(org.eduwisp.famiglia.api.Accesso.Codice("42:firma")), api.accedi("madre", "segreta", "Pixel 8"))
        risposta = 201 to """{"token":"4.xyz","scade":"2026-12-27T10:00:00+00:00"}"""
        assertEquals(Esito.Ok("4.xyz"), api.accediCodice("42:firma", "123456", "Pixel 8"))
        val (url, _, corpo) = chiamate.last()
        assertEquals("POST https://demo-school.eduwisp.org/api/app/v1/accedi/codice", url)
        assertEquals("123456", JSONObject(corpo!!).getString("codice"))
        risposta = 200 to """{"codici_recupero":["AAAAA-BBBBB","CCCCC-DDDDD"]}"""
        assertEquals(Esito.Ok(listOf("AAAAA-BBBBB", "CCCCC-DDDDD")), api.totpConferma("654321"))
    }

    @Test
    fun `l'app usa solo i ruoli di familiare`() {
        risposta = 200 to """{"utente":{"nome":"Maria Rossi","amministratore":false,"sola_lettura":false},
            "vedi_come":null,"ruoli":[{"id":5,"ruolo":"teacher","nome":"Docente","istituto":"Liceo"},
                                      {"id":7,"ruolo":"guardian","nome":"Famiglia","istituto":"Liceo"}],
            "ruolo_attuale":5,"coordinatore_di":[],
            "menu":[{"id":"classi","titolo":"Le mie classi"}]}"""
        val io = (api.io() as Esito.Ok).valore
        assertEquals(listOf(7), io.ruoliFamiglia.map { it.id })
        assertFalse(io.ruoloAttualeFamiglia)
        assertNull(io.vediCome)
        assertTrue(chiamate.single().first.endsWith("/api/app/v1/io?membership=7"))
        assertEquals("1.segreto", chiamate.single().second)
    }

    @Test
    fun `figli e figlio maggiorenne senza consenso`() {
        risposta = 200 to """[{"id":1,"nome":"Rossi Anna","classe":"1ª A (2026/2027)",
            "tablet":[{"nome":"TAB-1","conforme":true,"ultimo_contatto":"2026-11-27T23:50:25+00:00","senza_contatto":false}],
            "maggiorenne_senza_consenso":false},
            {"id":2,"nome":"Rossi Luca","classe":"","tablet":[],"maggiorenne_senza_consenso":true}]"""
        val figli = (api.figli() as Esito.Ok).valore
        assertEquals("TAB-1", figli[0].tablet.single().nome)
        assertEquals("2026-11-27T23:50:25+00:00", figli[0].tablet.single().ultimoContatto)
        assertTrue(figli[1].maggiorenneSenzaConsenso && figli[1].tablet.isEmpty())
    }

    @Test
    fun `dettaglio del figlio`() {
        risposta = 200 to """{"id":1,"nome":"Rossi Anna","classe":"1ª A (2026/2027)","anno_scolastico":"2026/2027",
            "tablet":[],"app_consentite":[{"nome":"Teams","icona":null,"solo_per_lui":false},
                                         {"nome":"Atlante","icona":"https://x/a.png","solo_per_lui":true}],
            "sblocchi":[{"app":"Wikipedia","fino_alle":"2027-03-02T11:00:00+01:00"}],
            "richieste":[{"id":9,"app":"Dizionario","identificativo":"org.example.d","studente":"Rossi Anna",
                          "classe":"1ª A","chiesta_il":"2026-11-27T10:00:00+00:00","stato":"pending","pareri":0}]}"""
        val f = (api.figlio(1) as Esito.Ok).valore
        assertEquals(listOf("Atlante"), f.appConsentite.filter { it.soloPerLui }.map { it.nome })
        assertEquals("Wikipedia", f.sblocchi.single().app)
        assertEquals("pending", f.richieste.single().stato)
        assertTrue(chiamate.single().first.startsWith("GET https://demo-school.eduwisp.org/api/app/v1/figli/1"))
    }

    @Test
    fun `parere motivato`() {
        risposta = 200 to """{"id":9,"app":"Dizionario","identificativo":"org.example.d","studente":"Rossi Anna",
            "classe":"1ª A","chiesta_il":"2026-11-27T10:00:00+00:00","stato":"pending","pareri":1,
            "motivazione_studente":"Per latino","pareri_famiglia":[{"da":"Maria Rossi","motivo":"Serve","il":"2026-11-27T11:00:00+00:00"}],
            "decisione":null,"puo_decidere":false,"puo_dare_parere":true,"mio_parere":"Serve"}"""
        val r = (api.parere(9, "Serve") as Esito.Ok).valore
        assertEquals("Serve", r.pareriFamiglia.single().motivo)
        assertTrue(r.puoDareParere)
        assertEquals("Serve", r.mioParere)
        assertNull(r.decisione)
        val (url, _, corpo) = chiamate.single()
        assertTrue(url.startsWith("POST https://demo-school.eduwisp.org/api/app/v1/richieste/9/parere"))
        assertEquals("Serve", JSONObject(corpo!!).getString("motivo"))
    }

    @Test
    fun `riepilogo con i pareri da dare`() {
        risposta = 200 to """{"richieste_in_attesa":3,"pareri_da_dare":1}"""
        assertEquals(Esito.Ok(1), api.riepilogo())
        // Server meno recente: senza pareri_da_dare vale il numero delle richieste in attesa
        risposta = 200 to """{"richieste_in_attesa":3}"""
        assertEquals(Esito.Ok(3), api.riepilogo())
    }

    @Test
    fun `errori del server e della rete`() {
        risposta = 400 to """{"errore":"La motivazione è obbligatoria."}"""
        assertEquals(Esito.Errore(400, "La motivazione è obbligatoria."), api.parere(1, ""))
        risposta = 401 to """{"detail":"Credenziale non valida o scaduta."}"""
        assertEquals(401, (api.io() as Esito.Errore).codice)
        risposta = 404 to """{"detail":"Non trovato."}"""
        assertEquals(404, (api.figlio(2) as Esito.Errore).codice)
        val offline = EduApi("https://x", { null }) { _, _, _, _ -> throw IOException("rete assente") }
        assertTrue(offline.riepilogo() is Esito.Rete)
    }

    @Test
    fun `si notifica solo quando le richieste aumentano`() {
        assertTrue(nuoveDaNotificare(3, 1))
        assertFalse(nuoveDaNotificare(1, 3))
        assertFalse(nuoveDaNotificare(2, 2))
    }
}
