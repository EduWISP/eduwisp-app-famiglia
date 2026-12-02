// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AbbinamentiTest {
    @Test
    fun unoAUnoESalvato() {
        val a = StudenteScuola(5, 3036)
        val altraScuola = StudenteScuola(6, 3036)
        val x = Abbinamenti().abbina(1, a).abbina(2, altraScuola)
        assertEquals(x, Abbinamenti.da(x.testo()))
        assertEquals(1, x.figlio(a))
        assertEquals(2, x.figlio(altraScuola))
        // Lo stesso studente passa a un altro figlio: il vecchio abbinamento sparisce.
        val y = x.abbina(3, a)
        assertNull(y.studente(1))
        assertEquals(a, y.studente(3))
        assertNull(y.togli(3).figlio(a))
    }

    @Test
    fun datiRovinati() {
        for (t in listOf(null, "", "non json", "{\"1\":\"x\"}", "{\"1\":\"2\"}", "{\"a\":\"1:2\"}")) {
            assertEquals(Abbinamenti(), Abbinamenti.da(t))
        }
    }
}
