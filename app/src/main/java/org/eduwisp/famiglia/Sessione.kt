// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.eduwisp.famiglia.api.ControlloApi
import org.eduwisp.famiglia.api.EduApi
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Server, token (cifrato con il Keystore) e ruolo scelto. Nessun dato di studenti sul telefono. */
class Sessione(context: Context) {
    private val prefs = context.getSharedPreferences("sessione", Context.MODE_PRIVATE)

    /** Tavolozza di colori scelta su questo telefono. */
    var colori: String?
        get() = prefs.getString("colori", null)
        set(v) = prefs.edit().putString("colori", v).apply()

    var server: String
        get() = prefs.getString("server", SERVER_PREDEFINITO)!!
        set(v) = prefs.edit().putString("server", v.trim().trimEnd('/')).apply()

    var token: String?
        get() = prefs.getString("token", null)?.let(Cifratura::decifra)
        set(v) = prefs.edit().putString("token", v?.let(Cifratura::cifra)).apply()

    var ruolo: Int?
        get() = prefs.getInt("ruolo", -1).takeIf { it >= 0 }
        set(v) = prefs.edit().putInt("ruolo", v ?: -1).apply()

    /** Ultimo numero di pareri da dare già notificato. */
    var ultimeInAttesa: Int
        get() = prefs.getInt("ultime_in_attesa", 0)
        set(v) = prefs.edit().putInt("ultime_in_attesa", v).apply()

    /** Avvisi e richieste del controllo familiare già notificati. */
    /** Chiavi delle novità del controllo familiare già notificate (e ancora aperte). */
    var novitaNotificate: Set<String>
        get() = prefs.getStringSet("novita_notificate", emptySet()).orEmpty()
        set(v) = prefs.edit().putStringSet("novita_notificate", v).apply()

    var ultimeNovitaControllo: Int
        get() = prefs.getInt("ultime_novita_controllo", 0)
        set(v) = prefs.edit().putInt("ultime_novita_controllo", v).apply()

    /** Figlio del controllo familiare ↔ studente della scuola, solo su questo telefono (ADR-0026). */
    var abbinamenti: Abbinamenti
        get() = Abbinamenti.da(prefs.getString("abbinamenti", null))
        set(v) = prefs.edit().putString("abbinamenti", v.testo()).apply()

    val connesso: Boolean get() = token != null

    fun api() = EduApi(server, { token }, { ruolo })

    /** Come [api], ma nell'istituto di uno studente abbinato. */
    fun api(ruoloScelto: Int) = EduApi(server, { token }, { ruoloScelto })

    /** Server separato per il controllo familiare; null = quello dell'accesso principale. */
    private val famiglia: Collegamento?
        get() = prefs.getString("server_famiglia", null)
            ?.let { Collegamento(it, prefs.getString("token_famiglia", null)?.let(Cifratura::decifra)) }

    val serverFamiglia: String? get() = famiglia?.server

    private fun collegamentoControllo() = perControllo(Collegamento(server, token), famiglia)

    /** Server del controllo familiare: mappa e QR del telefono del figlio. */
    val serverControllo: String get() = collegamentoControllo().server

    /** I figli dei due server hanno numeri diversi: abbinamenti e novità ripartono da zero. */
    fun collegaFamiglia(nuovo: String, token: String) {
        prefs.edit().putString("server_famiglia", nuovo.trim().trimEnd('/')).putString("token_famiglia", Cifratura.cifra(token))
            .remove("abbinamenti").remove("ultime_novita_controllo").apply()
    }

    fun scollegaFamiglia() = prefs.edit().remove("server_famiglia").remove("token_famiglia")
        .remove("abbinamenti").remove("ultime_novita_controllo").apply()

    /** Account (accesso, sicurezza, uscita) sul server del controllo familiare. */
    fun apiControllo() = collegamentoControllo().let { c -> EduApi(c.server, { c.token }, { null }) }

    /** Controllo familiare completo (ADR-0024): dati separati dalla scuola, sul server scelto dal genitore. */
    fun controllo() = collegamentoControllo().let { c -> ControlloApi(c.server, { c.token }) }

    fun esci() = prefs.edit().remove("token").remove("ruolo").remove("ultime_in_attesa").remove("ultime_novita_controllo")
        .remove("abbinamenti").remove("server_famiglia").remove("token_famiglia").apply()

    companion object {
        const val SERVER_PREDEFINITO = "https://demo-school.eduwisp.org"
        const val SERVER_FAMIGLIA_PREDEFINITO = "https://family.eduwisp.org"
    }
}

private object Cifratura {
    private const val ALIAS = "eduwisp-famiglia-token"
    private const val T = "AES/GCM/NoPadding"

    private fun chiave(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as SecretKey?)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return g.generateKey()
    }

    fun cifra(testo: String): String {
        val c = Cipher.getInstance(T).apply { init(Cipher.ENCRYPT_MODE, chiave()) }
        return Base64.encodeToString(c.iv + c.doFinal(testo.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    fun decifra(dati: String): String? = try {
        val b = Base64.decode(dati, Base64.NO_WRAP)
        val c = Cipher.getInstance(T)
        c.init(Cipher.DECRYPT_MODE, chiave(), GCMParameterSpec(128, b, 0, 12))
        String(c.doFinal(b, 12, b.size - 12), Charsets.UTF_8)
    } catch (e: java.security.GeneralSecurityException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }
}
