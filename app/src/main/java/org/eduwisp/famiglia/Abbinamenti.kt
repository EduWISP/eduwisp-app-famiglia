// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia

import org.json.JSONException
import org.json.JSONObject

/** Studente della scuola: il numero vale solo insieme al ruolo (istituto) del familiare. */
data class StudenteScuola(val ruolo: Int, val id: Int)

/**
 * Quale figlio del controllo familiare è quale studente della scuola (ADR-0026). Solo numeri,
 * solo su questo telefono: nessuno dei due server conosce l'abbinamento.
 */
data class Abbinamenti(val perFiglio: Map<Int, StudenteScuola> = emptyMap()) {
    fun studente(figlio: Int): StudenteScuola? = perFiglio[figlio]

    fun figlio(s: StudenteScuola): Int? = perFiglio.entries.firstOrNull { it.value == s }?.key

    /** Uno a uno: un abbinamento precedente dello stesso studente si sostituisce. */
    fun abbina(figlio: Int, s: StudenteScuola) = Abbinamenti(perFiglio.filterValues { it != s } + (figlio to s))

    fun togli(figlio: Int) = Abbinamenti(perFiglio - figlio)

    fun testo(): String = JSONObject(perFiglio.map { (f, s) -> "$f" to "${s.ruolo}:${s.id}" }.toMap()).toString()

    companion object {
        fun da(testo: String?): Abbinamenti = try {
            val j = JSONObject(testo ?: "{}")
            Abbinamenti(
                j.keys().asSequence().associate { k ->
                    val (ruolo, id) = j.getString(k).split(":").map(String::toInt)
                    k.toInt() to StudenteScuola(ruolo, id)
                },
            )
        } catch (e: JSONException) {
            Abbinamenti()
        } catch (e: IllegalArgumentException) {
            Abbinamenti()
        } catch (e: IndexOutOfBoundsException) {
            Abbinamenti()
        }
    }
}
