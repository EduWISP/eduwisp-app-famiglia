// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia

import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PIN del genitore per i dispositivi del figlio (ADR-0025): stesse regole e stesso formato
 * dell'app del figlio, `v2:<giri>:<sale>:<hash>`. Dal telefono esce solo l'impronta.
 */
object PinFiglio {
    const val GIRI = 600_000
    val LUNGHEZZA = 6..12

    fun accettabile(pin: String): Boolean {
        if (pin.length !in LUNGHEZZA || !pin.all { it in '0'..'9' } || pin.toSet().size == 1) return false
        val passi = pin.zipWithNext { a, b -> b - a }.toSet()
        return passi != setOf(1) && passi != setOf(-1)
    }

    fun impronta(pin: String, sale: ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }): String {
        val hash = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), sale, GIRI, 256)).encoded
        val b64 = Base64.getEncoder()
        return "v2:$GIRI:" + b64.encodeToString(sale) + ":" + b64.encodeToString(hash)
    }
}

/** Contenuto del QR che l'app del figlio inquadra: server e codice monouso. */
fun testoQr(server: String, codice: String) =
    "eduwisp:collega?server=" + URLEncoder.encode(server, "UTF-8") + "&codice=" + codice
