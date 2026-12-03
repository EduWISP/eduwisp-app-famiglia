// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia

/** Un server e il suo accesso: il token di uno non va mai all'altro. */
data class Collegamento(val server: String, val token: String?)

/**
 * Server da usare per il controllo familiare (ADR-0024). Se il genitore ha scelto un server della famiglia
 * vale sempre quello, anche con l'accesso scaduto: i dati del figlio non devono mai finire a quello della scuola.
 */
fun perControllo(scuola: Collegamento, famiglia: Collegamento?): Collegamento = famiglia ?: scuola
