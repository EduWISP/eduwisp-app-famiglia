// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinFiglioTest {
    @Test
    fun soloPinAccettabili() {
        assertTrue(PinFiglio.accettabile("482915"))
        for (p in listOf("", "4829", "111111", "123456", "987654", "48291a", "1234567890123")) assertFalse(p, PinFiglio.accettabile(p))
    }

    @Test
    fun formatoCheIlServerAccetta() {
        val i = PinFiglio.impronta("482915", ByteArray(16))
        assertTrue(i, Regex("v2:600000:[A-Za-z0-9+/]{22}==:[A-Za-z0-9+/]{43}=").matches(i))
        assertFalse("482915" in i)
    }

    @Test
    fun qrPerIlFiglio() {
        assertEquals("eduwisp:collega?server=https%3A%2F%2Fdemo-school.eduwisp.org&codice=ABCDEFGH23", testoQr("https://demo-school.eduwisp.org", "ABCDEFGH23"))
    }
}
