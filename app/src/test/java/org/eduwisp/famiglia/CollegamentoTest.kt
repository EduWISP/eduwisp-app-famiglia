// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia

import org.junit.Assert.assertEquals
import org.junit.Test

class CollegamentoTest {
    private val scuola = Collegamento("https://scuola.example", "token-scuola")

    @Test
    fun `senza server della famiglia vale quello dell'accesso`() = assertEquals(scuola, perControllo(scuola, null))

    @Test
    fun `server e token vanno sempre insieme`() {
        val famiglia = Collegamento("https://famiglia.example", "token-famiglia")
        assertEquals(famiglia, perControllo(scuola, famiglia))
    }

    @Test
    fun `con l'accesso scaduto non si torna mai al server della scuola`() {
        val scaduto = Collegamento("https://famiglia.example", null)
        assertEquals(scaduto, perControllo(scuola, scaduto))
    }
}
