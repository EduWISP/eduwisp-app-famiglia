// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import android.os.Build
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.RadioButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import org.eduwisp.famiglia.BuildConfig
import org.eduwisp.famiglia.R
import org.eduwisp.famiglia.Sessione
import org.eduwisp.famiglia.StudenteScuola
import org.eduwisp.famiglia.api.Accesso
import org.eduwisp.famiglia.api.EduApi
import org.eduwisp.famiglia.api.Esito
import org.eduwisp.famiglia.api.PushStato
import org.eduwisp.famiglia.push.Push
import org.eduwisp.famiglia.api.Figlio
import org.eduwisp.famiglia.api.FiglioBreve
import org.eduwisp.famiglia.api.Io
import org.eduwisp.famiglia.api.Persona
import org.eduwisp.famiglia.api.RUOLO_FAMIGLIA
import org.eduwisp.famiglia.api.Richiesta
import org.eduwisp.famiglia.api.RichiestaBreve
import org.eduwisp.famiglia.api.Tablet
import org.eduwisp.famiglia.api.VoceMenu

private val Blu: Color @Composable get() = Colori.attuale.titolo

/** Messaggio da mostrare per un esito non riuscito. */
fun messaggio(e: Esito<*>): String? = when (e) {
    is Esito.Ok -> null
    is Esito.Errore -> e.messaggio
    is Esito.Rete -> "Server non raggiungibile: ${e.motivo}"
}

private suspend fun <T> io(blocco: () -> T): T = withContext(Dispatchers.IO) { blocco() }

internal suspend fun <T> suspendIo(blocco: () -> T): T = io(blocco)

/** Voce del controllo familiare completo: la aggiunge l'app se il server ha il modulo (ADR-0024). */
private const val CONTROLLO = "controllo"

@Composable
fun AppFamiglia(sessione: Sessione) {
    var connesso by remember { mutableStateOf(sessione.connesso) }
    LaunchedEffect(Unit) { Colori.attuale = Tavolozza.da(sessione.colori) }
    MaterialTheme(colorScheme = Colori.attuale.schema) {
        Surface(Modifier.fillMaxSize()) {
            if (!connesso) {
                Accesso(sessione.server, stringResource(R.string.server), stringResource(R.string.app_name), stringResource(R.string.accesso_spiegazione)) { server, token ->
                    sessione.server = server
                    sessione.token = token
                    connesso = true
                }
            } else {
                Principale(sessione) {
                    sessione.esci()
                    connesso = false
                }
            }
        }
    }
}

@Composable
private fun Accesso(serverIniziale: String, etichettaServer: String, titolo: String, spiegazione: String, onFatto: (String, String) -> Unit) {
    var server by remember { mutableStateOf(serverIniziale) }
    var utente by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var mostraPassword by remember { mutableStateOf(false) }
    var errore by remember { mutableStateOf<String?>(null) }
    var attesa by remember { mutableStateOf(false) }
    // Secondo passaggio (ADR-0025): la sfida del server dopo la password giusta.
    var sfida by remember { mutableStateOf<String?>(null) }
    var codice by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val sicuro = server.startsWith("https://") || (BuildConfig.DEBUG && (server.startsWith("http://10.0.2.2") || server.startsWith("http://127.0.0.1")))
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(titolo, style = MaterialTheme.typography.headlineMedium, color = Blu)
        val s = sfida
        if (s == null) {
            Text(spiegazione)
            OutlinedTextField(server, { server = it }, label = { Text(etichettaServer) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(utente, { utente = it }, label = { Text(stringResource(R.string.utente)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(password, { password = it }, label = { Text(stringResource(R.string.password)) }, singleLine = true,
                visualTransformation = if (mostraPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { mostraPassword = !mostraPassword }) {
                        Text(stringResource(if (mostraPassword) R.string.nascondi else R.string.mostra))
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
            if (server.trimEnd('/') == Sessione.SERVER_PREDEFINITO) Text(stringResource(R.string.accesso_demo))
            errore?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(enabled = !attesa && utente.isNotBlank() && password.isNotBlank() && sicuro, onClick = {
                attesa = true
                errore = null
                scope.launch {
                    val e = io { accessoA(server).accedi(utente.trim(), password, Build.MODEL) }
                    attesa = false
                    when {
                        e is Esito.Ok && e.valore is Accesso.Token -> {
                            password = ""
                            onFatto(server, (e.valore as Accesso.Token).token)
                        }
                        e is Esito.Ok && e.valore is Accesso.Codice -> {
                            password = ""
                            sfida = (e.valore as Accesso.Codice).sfida
                        }
                        else -> errore = messaggio(e)
                    }
                }
            }) { Text(stringResource(R.string.accedi)) }
        } else {
            Text(stringResource(R.string.codice_titolo), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.codice_spiegazione))
            OutlinedTextField(
                codice,
                { v -> codice = v.uppercase().filter { it.isLetterOrDigit() || it == '-' }.take(11) },
                label = { Text(stringResource(R.string.codice_campo)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                modifier = Modifier.fillMaxWidth(),
            )
            errore?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(enabled = !attesa && codice.length >= 6, onClick = {
                attesa = true
                errore = null
                scope.launch {
                    val e = io { accessoA(server).accediCodice(s, codice, Build.MODEL) }
                    attesa = false
                    if (e is Esito.Ok) {
                        onFatto(server, e.valore)
                    } else {
                        codice = ""
                        errore = messaggio(e)
                        // Sfida scaduta o troppi errori: si ricomincia dalla password.
                        if (e is Esito.Errore && (e.codice == 429 || e.messaggio.contains("password"))) sfida = null
                    }
                }
            }) { Text(stringResource(R.string.verifica)) }
            TextButton(onClick = { sfida = null; codice = ""; errore = null }) { Text(stringResource(R.string.annulla)) }
        }
    }
}

/** Accesso senza token: nessuna credenziale di un server va all'altro. */
private fun accessoA(server: String) = EduApi(server.trim().trimEnd('/'), { null }, { null })

/** Server separato per il controllo familiare (ADR-0024): collegarlo, cambiarlo o tornare a uno solo. */
@Composable
private fun ServerFamiglia(sessione: Sessione, onCambiato: () -> Unit, onSicurezza: () -> Unit, onIndietro: () -> Unit) {
    val scope = rememberCoroutineScope()
    var accedi by remember { mutableStateOf(sessione.serverFamiglia == null) }
    var conferma by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TextButton(onClick = onIndietro) { Text(stringResource(R.string.indietro)) }
        if (accedi) {
            Accesso(
                sessione.serverFamiglia ?: Sessione.SERVER_FAMIGLIA_PREDEFINITO,
                stringResource(R.string.server_famiglia),
                stringResource(R.string.server_famiglia),
                stringResource(R.string.server_famiglia_spiegazione),
            ) { server, token ->
                sessione.collegaFamiglia(server, token)
                onCambiato()
            }
        } else {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.server_famiglia), style = MaterialTheme.typography.headlineMedium, color = Blu)
                Text(stringResource(R.string.server_famiglia_collegato, sessione.serverFamiglia.orEmpty()))
                Button(onClick = onSicurezza) { Text(stringResource(R.string.sicurezza_titolo)) }
                TextButton(onClick = { accedi = true }) { Text(stringResource(R.string.server_famiglia_accedi_di_nuovo)) }
                if (conferma) {
                    Text(stringResource(R.string.server_famiglia_scollega_avviso), color = MaterialTheme.colorScheme.error)
                    Button(onClick = {
                        scope.launch {
                            io { sessione.apiControllo().esci() }
                            sessione.scollegaFamiglia()
                            onCambiato()
                        }
                    }) { Text(stringResource(R.string.cf_conferma)) }
                    TextButton(onClick = { conferma = false }) { Text(stringResource(R.string.annulla)) }
                } else {
                    TextButton(onClick = { conferma = true }) { Text(stringResource(R.string.server_famiglia_scollega)) }
                }
            }
        }
    }
}

private sealed interface Pagina {
    data class Sezione(val id: String) : Pagina
    data class DettaglioFiglio(val id: Int) : Pagina
    data class DettaglioRichiesta(val id: Int, val daFiglio: Int?) : Pagina
    data class DettaglioControllo(val id: Int) : Pagina
    data object VediCome : Pagina
    data class Sicurezza(val famiglia: Boolean) : Pagina
    data object ServerFamiglia : Pagina
    data class Sos(val uid: String) : Pagina
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Principale(sessione: Sessione, onEsci: () -> Unit) {
    val scope = rememberCoroutineScope()
    var io by remember { mutableStateOf<Io?>(null) }
    var errore by remember { mutableStateOf<String?>(null) }
    var pagina by remember { mutableStateOf<Pagina?>(null) }
    // SOS a scuola (ADR-0045): controllati ogni 15 secondi finché l'app è aperta.
    var sosAttivi by remember { mutableStateOf<List<org.eduwisp.famiglia.api.Sos>>(emptyList()) }
    ControlloSos(sessione) { sosAttivi = it }
    // Notifiche immediate (ADR-0046): stato sul server della scuola, per spiegare come attivarle.
    val contesto = LocalContext.current
    var push by remember { mutableStateOf<PushStato?>(null) }
    var aggiorna by remember { mutableIntStateOf(0) }
    var menuRuoli by remember { mutableStateOf(false) }
    var menuAccount by remember { mutableStateOf(false) }
    var sceltaColori by remember { mutableStateOf(false) }
    if (sceltaColori) {
        AlertDialog(
            onDismissRequest = { sceltaColori = false },
            title = { Text(stringResource(R.string.colori)) },
            text = {
                Column {
                    Tavolozza.entries.forEach { t ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                Colori.attuale = t
                                sessione.colori = t.chiave
                                sceltaColori = false
                            }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = Colori.attuale == t, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Box(Modifier.size(20.dp).background(t.titolo, CircleShape))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(t.nome))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { sceltaColori = false }) { Text(stringResource(android.R.string.ok)) } },
        )
    }
    // null finché non si sa; poi se il server ha il controllo familiare completo.
    var controllo by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(aggiorna) {
        if (Push.preferenze(contesto).getString(Push.INDIRIZZO, null) != null) Push.inviaIndirizzo(contesto)
        push = (io { sessione.api().pushStato() } as? Esito.Ok)?.valore
    }

    LaunchedEffect(aggiorna) {
        val e = io { sessione.controllo().figli() }
        controllo = e is Esito.Ok || (e is Esito.Errore && e.codice != 404)
    }

    LaunchedEffect(aggiorna) {
        when (val e = io { sessione.api().io() }) {
            is Esito.Ok -> {
                val dati = e.valore
                // L'app della famiglia usa solo il ruolo di familiare (chi è anche docente usa l'app Scuola)
                val famiglia = dati.ruoliFamiglia
                if (!dati.ruoloAttualeFamiglia && famiglia.isNotEmpty()) {
                    sessione.ruolo = famiglia.first().id
                    aggiorna++
                    return@LaunchedEffect
                }
                io = dati
                errore = null
                val menu = (if (dati.ruoloAttualeFamiglia) dati.menu else emptyList()) +
                    listOfNotNull(VoceMenu(CONTROLLO, "").takeIf { controllo == true })
                if (pagina == null || pagina is Pagina.Sezione && menu.none { it.id == (pagina as Pagina.Sezione).id }) {
                    pagina = menu.firstOrNull()?.let { Pagina.Sezione(it.id) }
                        ?: if (dati.amministratore) Pagina.VediCome else null
                }
            }
            is Esito.Errore -> if (e.codice == 401) onEsci() else errore = e.messaggio
            is Esito.Rete -> errore = messaggio(e)
        }
    }
    val dati = io
    val voci = (if (dati?.ruoloAttualeFamiglia == true) dati.menu else emptyList()) +
        listOfNotNull(VoceMenu(CONTROLLO, "").takeIf { controllo == true && dati?.vediCome == null })
    // Senza ruoli nella scuola si apre direttamente il controllo familiare.
    LaunchedEffect(controllo, dati) {
        if (pagina == null && controllo == true && dati != null && dati.vediCome == null) pagina = Pagina.Sezione(CONTROLLO)
    }
    Scaffold(
        topBar = {
            val barra = Colori.attuale.barra
            TopAppBar(
                colors = if (barra == null) TopAppBarDefaults.topAppBarColors() else TopAppBarDefaults.topAppBarColors(
                    containerColor = barra.first,
                    titleContentColor = barra.second,
                    actionIconContentColor = barra.second,
                    navigationIconContentColor = barra.second,
                ),
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    val famiglia = dati?.ruoliFamiglia.orEmpty()
                    if (dati?.vediCome == null && famiglia.size > 1) {
                        TextButton(onClick = { menuRuoli = true }) {
                            Text(famiglia.firstOrNull { it.id == dati?.ruoloAttuale }?.istituto ?: stringResource(R.string.istituto))
                        }
                        DropdownMenu(menuRuoli, { menuRuoli = false }) {
                            famiglia.forEach { r ->
                                DropdownMenuItem(text = { Text(r.istituto) }, onClick = {
                                    menuRuoli = false
                                    sessione.ruolo = r.id
                                    pagina = null
                                    aggiorna++
                                })
                            }
                        }
                    }
                    if (dati?.amministratore == true && dati.vediCome == null) {
                        TextButton(onClick = { pagina = Pagina.VediCome }) { Text(stringResource(R.string.vedi_come)) }
                    }
                    IconButton(onClick = { menuAccount = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.altro))
                    }
                    DropdownMenu(menuAccount, { menuAccount = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.sicurezza_titolo)) }, onClick = {
                            menuAccount = false
                            pagina = Pagina.Sicurezza(famiglia = false)
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.colori)) }, onClick = {
                            menuAccount = false
                            sceltaColori = true
                        })
                        if (dati?.vediCome == null) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.server_famiglia)) }, onClick = {
                                menuAccount = false
                                pagina = Pagina.ServerFamiglia
                            })
                        }
                        DropdownMenuItem(text = { Text(stringResource(R.string.esci)) }, onClick = {
                            menuAccount = false
                            Sblocco.blocca()
                            scope.launch {
                                if (sessione.serverFamiglia != null) io { sessione.apiControllo().esci() }
                                Push.disattiva(contesto)
                                io { sessione.api().esci() }
                                onEsci()
                            }
                        })
                    }
                },
            )
        },
        bottomBar = {
            // Con una sola voce la barra serve solo per tornarci da «Vedi come» o da un dettaglio.
            if (voci.size > 1 || (voci.isNotEmpty() && pagina !is Pagina.Sezione)) {
                val sotto = Colori.attuale.barraSotto
                NavigationBar(
                    containerColor = sotto?.first ?: NavigationBarDefaults.containerColor,
                    contentColor = sotto?.second ?: MaterialTheme.colorScheme.onSurface,
                ) {
                    voci.forEach { v ->
                        NavigationBarItem(
                            selected = (pagina as? Pagina.Sezione)?.id == v.id,
                            onClick = { pagina = Pagina.Sezione(v.id) },
                            icon = { voceIcona(v.id)?.let { Icon(painterResource(it), contentDescription = null) } ?: Text(v.titolo.take(1)) },
                            label = { Text(voceTitolo(v)) },
                            colors = if (sotto == null) NavigationBarItemDefaults.colors() else NavigationBarItemDefaults.colors(
                                selectedIconColor = sotto.first,
                                selectedTextColor = sotto.second,
                                indicatorColor = Colori.attuale.barra?.second ?: MaterialTheme.colorScheme.secondaryContainer,
                                unselectedIconColor = sotto.second,
                                unselectedTextColor = sotto.second,
                            ),
                        )
                    }
                }
            }
        },
    ) { margini ->
        Column(Modifier.padding(margini).fillMaxSize()) {
            sosAttivi.forEach { s -> BannerSos(s) { pagina = Pagina.Sos(s.uid) } }
            push?.let { st ->
                if (st.disponibili && !st.attive && dati?.solaLettura != true) {
                    RiquadroPush(st, contesto) { aggiorna++ }
                }
            }
            if (dati?.solaLettura == true) {
                Banner(
                    dati.vediCome?.let { stringResource(R.string.banner_vedi_come, it) } ?: stringResource(R.string.banner_sola_lettura),
                    azione = if (dati.vediCome != null) stringResource(R.string.esci_dalla_vista) else null,
                ) {
                    scope.launch {
                        io { sessione.api().vediComeEsci() }
                        pagina = null
                        aggiorna++
                    }
                }
            }
            errore?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
            val solaLettura = dati?.solaLettura == true
            when (val p = pagina) {
                null -> if (dati != null) Text(stringResource(R.string.nessun_figlio_collegato), Modifier.padding(16.dp)) else Caricamento()
                is Pagina.Sezione -> when (p.id) {
                    "figli" -> ElencoFigli(sessione) { pagina = Pagina.DettaglioFiglio(it) }
                    "richieste" -> ElencoRichieste(sessione) { pagina = Pagina.DettaglioRichiesta(it, null) }
                    CONTROLLO -> Protetto {
                        ElencoControllo(sessione, solaLettura, onSicurezza = { pagina = Pagina.Sicurezza(famiglia = sessione.serverFamiglia != null) }) {
                            pagina = Pagina.DettaglioControllo(it)
                        }
                    }
                    else -> Text(p.id, Modifier.padding(16.dp))
                }
                is Pagina.DettaglioFiglio -> DettaglioFiglio(sessione, p.id,
                    // Tutti i dispositivi: la pagina del figlio abbinato, o l'elenco per abbinarlo.
                    onPersonali = if (controllo == true && dati?.vediCome == null) {
                        {
                            val figlio = sessione.ruolo?.let { sessione.abbinamenti.figlio(StudenteScuola(it, p.id)) }
                            pagina = figlio?.let { Pagina.DettaglioControllo(it) } ?: Pagina.Sezione(CONTROLLO)
                        }
                    } else {
                        null
                    },
                    onRichiesta = { pagina = Pagina.DettaglioRichiesta(it, p.id) },
                    onIndietro = { pagina = Pagina.Sezione("figli") })
                is Pagina.DettaglioRichiesta -> DettaglioRichiesta(sessione, p.id, solaLettura) {
                    pagina = p.daFiglio?.let { Pagina.DettaglioFiglio(it) } ?: Pagina.Sezione("richieste")
                }
                is Pagina.DettaglioControllo -> Protetto {
                    SchedaFiglioControllo(sessione, p.id, solaLettura, onScuola = { s ->
                        // Lo studente può essere in un altro istituto: si passa a quel ruolo.
                        if (sessione.ruolo != s.ruolo) {
                            sessione.ruolo = s.ruolo
                            aggiorna++
                        }
                        pagina = Pagina.DettaglioFiglio(s.id)
                    }) { pagina = Pagina.Sezione(CONTROLLO) }
                }
                is Pagina.Sicurezza -> SicurezzaAccount(
                    if (p.famiglia) sessione::apiControllo else sessione::api,
                    !p.famiglia && dati?.solaLettura == true,
                ) { pagina = null; aggiorna++ }
                is Pagina.Sos -> DettaglioSos(sessione, p.uid, true) { pagina = null }
                Pagina.ServerFamiglia -> Protetto {
                    ServerFamiglia(
                        sessione,
                        onCambiato = { pagina = null; controllo = null; aggiorna++ },
                        onSicurezza = { pagina = Pagina.Sicurezza(famiglia = true) },
                    ) { pagina = null; aggiorna++ }
                }
                Pagina.VediCome -> VediCome(sessione) {
                    pagina = null
                    aggiorna++
                }
            }
        }
    }
}

@Composable
private fun Banner(testo: String, azione: String?, onAzione: () -> Unit) {
    Surface(color = Color(0xFF7C2D12), contentColor = Color.White, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(testo, Modifier.weight(1f))
            if (azione != null) TextButton(onClick = onAzione) { Text(azione, color = Color.White) }
        }
    }
}

@Composable
private fun Caricamento() {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) { CircularProgressIndicator() }
}

@Composable
private fun <T> Carica(chiave: Any, carica: () -> Esito<T>, contenuto: @Composable (T, () -> Unit) -> Unit) {
    var stato by remember(chiave) { mutableStateOf<Esito<T>?>(null) }
    var giro by remember(chiave) { mutableIntStateOf(0) }
    LaunchedEffect(chiave, giro) { stato = io(carica) }
    when (val s = stato) {
        null -> Caricamento()
        is Esito.Ok -> contenuto(s.valore) { giro++ }
        else -> Text(messaggio(s).orEmpty(), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
    }
}

@Composable
private fun ElencoFigli(sessione: Sessione, onFiglio: (Int) -> Unit) {
    Carica("figli", { sessione.api().figli() }) { figli, _ ->
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            items(figli, key = { it.id }) { RigaFiglio(it) { onFiglio(it.id) } }
            if (figli.isEmpty()) item { Text(stringResource(R.string.nessun_figlio), Modifier.padding(16.dp)) }
        }
    }
}

@Composable
private fun RigaFiglio(f: FiglioBreve, onClick: () -> Unit) {
    val modificatore = if (f.maggiorenneSenzaConsenso) Modifier else Modifier.clickable(onClick = onClick)
    Column(Modifier.fillMaxWidth().then(modificatore).padding(vertical = 12.dp)) {
        Text(f.nome, fontWeight = FontWeight.SemiBold)
        if (f.maggiorenneSenzaConsenso) {
            Text(stringResource(R.string.maggiorenne_senza_consenso), style = MaterialTheme.typography.bodySmall)
        } else {
            Text(f.classe.ifBlank { stringResource(R.string.nessuna_classe) }, style = MaterialTheme.typography.bodySmall)
            f.tablet.forEach { Text(statoTablet(it), style = MaterialTheme.typography.bodySmall) }
            if (f.tablet.isEmpty()) Text(stringResource(R.string.nessun_tablet), style = MaterialTheme.typography.bodySmall)
        }
    }
    HorizontalDivider()
}

@Composable
internal fun statoTablet(t: Tablet): String = when {
    t.conforme == false -> stringResource(R.string.tablet_non_conforme, t.nome)
    t.senzaContatto -> stringResource(R.string.tablet_senza_contatto, t.nome)
    else -> stringResource(R.string.tablet_ok, t.nome)
}

@Composable
private fun DettaglioFiglio(
    sessione: Sessione,
    id: Int,
    onPersonali: (() -> Unit)?,
    onRichiesta: (Int) -> Unit,
    onIndietro: () -> Unit,
) {
    Carica("figlio$id", { sessione.api().figlio(id) }) { f: Figlio, _ ->
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            item {
                TextButton(onClick = onIndietro) { Text(stringResource(R.string.indietro)) }
                Text(f.nome, style = MaterialTheme.typography.headlineSmall, color = Blu)
                Text(f.classe.ifBlank { stringResource(R.string.nessuna_classe) }, style = MaterialTheme.typography.bodySmall)
                if (onPersonali != null) {
                    Button(onClick = onPersonali, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        Text(stringResource(R.string.tutti_i_dispositivi))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.tablet_della_scuola), fontWeight = FontWeight.SemiBold)
                if (f.tablet.isEmpty()) Text(stringResource(R.string.nessun_tablet))
                f.tablet.forEach { t ->
                    Text(statoTablet(t))
                    t.ultimoContatto?.let { Text(stringResource(R.string.ultimo_contatto, dataOra(it)), style = MaterialTheme.typography.bodySmall) }
                }
                if (f.sblocchi.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.sblocchi_in_corso), fontWeight = FontWeight.SemiBold)
                    f.sblocchi.forEach { Text(stringResource(R.string.sbloccata_fino, it.app, ora(it.finoAlle))) }
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.app_consentite_n, f.appConsentite.size), fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.app_consentite_spiegazione), style = MaterialTheme.typography.bodySmall)
                val personali = f.appConsentite.filter { it.soloPerLui }
                if (personali.isNotEmpty()) {
                    Text(stringResource(R.string.app_solo_per_lui, personali.joinToString(", ") { it.nome }))
                }
                Text(f.appConsentite.filterNot { it.soloPerLui }.joinToString(", ") { it.nome }.ifEmpty { stringResource(R.string.nessuna) },
                    style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.richieste_di_app), fontWeight = FontWeight.SemiBold)
                if (f.richieste.isEmpty()) Text(stringResource(R.string.nessuna_richiesta))
            }
            items(f.richieste, key = { it.id }) { RigaRichiesta(it) { onRichiesta(it.id) } }
        }
    }
}

/** Ora del server nel fuso orario del telefono: «2027-03-02T11:00:00+01:00» → «11:00». */
private fun ora(iso: String) = locale(iso, "HH:mm")

/** «2026-11-27T23:50:25+00:00» → «28/11/2026 00:50» in Italia. */
private fun dataOra(iso: String) = locale(iso, "dd/MM/yyyy HH:mm")

private fun locale(iso: String, formato: String): String = try {
    OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(formato))
} catch (e: DateTimeParseException) {
    iso
}

@Composable
private fun ElencoRichieste(sessione: Sessione, onRichiesta: (Int) -> Unit) {
    Carica("richieste", { sessione.api().richieste() }) { elenco, _ ->
        val ordinate = elenco.sortedBy { if (it.stato == "pending") 0 else 1 }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            item { Text(stringResource(R.string.richieste_spiegazione), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp)) }
            items(ordinate, key = { it.id }) { RigaRichiesta(it) { onRichiesta(it.id) } }
            if (elenco.isEmpty()) item { Text(stringResource(R.string.nessuna_richiesta), Modifier.padding(16.dp)) }
        }
    }
}

@Composable
private fun nomeStato(stato: String) = stringResource(
    when (stato) {
        "pending" -> R.string.in_attesa
        "approved" -> R.string.approvata
        else -> R.string.respinta
    },
)

@Composable
private fun RigaRichiesta(r: RichiestaBreve, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp)) {
        Text("${r.app} · ${nomeStato(r.stato)}", fontWeight = FontWeight.SemiBold)
        Text(r.studente + if (r.pareri > 0) " · " + pluralStringResource(R.plurals.pareri_n, r.pareri, r.pareri) else "",
            style = MaterialTheme.typography.bodySmall)
    }
    HorizontalDivider()
}

@Composable
private fun DettaglioRichiesta(sessione: Sessione, id: Int, solaLettura: Boolean, onIndietro: () -> Unit) {
    val scope = rememberCoroutineScope()
    var motivo by remember { mutableStateOf("") }
    var avviso by remember { mutableStateOf<String?>(null) }
    Carica("richiesta$id", { sessione.api().richiesta(id) }) { r: Richiesta, ricarica ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onIndietro) { Text(stringResource(R.string.indietro)) }
            Text(r.breve.app, style = MaterialTheme.typography.headlineSmall, color = Blu)
            Text("${r.identificativo} · ${r.breve.studente}", style = MaterialTheme.typography.bodySmall)
            Text(nomeStato(r.breve.stato), fontWeight = FontWeight.SemiBold)
            if (r.motivazioneStudente.isNotBlank()) Text(stringResource(R.string.motivazione_studente, r.motivazioneStudente))
            Text(stringResource(R.string.pareri_famiglia), fontWeight = FontWeight.SemiBold)
            if (r.pareriFamiglia.isEmpty()) Text(stringResource(R.string.nessun_parere))
            r.pareriFamiglia.forEach { Text("${it.da}: ${it.motivo}") }
            r.decisione?.let { Text(stringResource(R.string.decisione, it)) }
            avviso?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (r.puoDareParere && !solaLettura) {
                LaunchedEffect(r.mioParere) { if (motivo.isBlank()) motivo = r.mioParere.orEmpty() }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.dai_parere), fontWeight = FontWeight.SemiBold)
                OutlinedTextField(motivo, { motivo = it }, label = { Text(stringResource(R.string.motivazione_obbligatoria)) },
                    modifier = Modifier.fillMaxWidth())
                Button(enabled = motivo.isNotBlank() && motivo.trim() != r.mioParere, onClick = {
                    scope.launch {
                        avviso = messaggio(io { sessione.api().parere(r.breve.id, motivo.trim()) })
                        if (avviso == null) ricarica()
                    }
                }) { Text(stringResource(if (r.mioParere == null) R.string.parere_favorevole else R.string.aggiorna_parere)) }
                Text(stringResource(R.string.parere_spiegazione), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun VediCome(sessione: Sessione, onAttivata: () -> Unit) {
    val scope = rememberCoroutineScope()
    var cerca by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(stringResource(R.string.vedi_come), style = MaterialTheme.typography.headlineSmall, color = Blu)
        Text(stringResource(R.string.vedi_come_spiegazione), style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(cerca, { cerca = it }, label = { Text(stringResource(R.string.cerca)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Carica("vedi$cerca", { sessione.api().vediComeElenco(RUOLO_FAMIGLIA, cerca) }) { persone: List<Persona>, _ ->
            LazyColumn {
                items(persone, key = { it.id }) { p ->
                    Column(Modifier.fillMaxWidth().clickable {
                        scope.launch {
                            if (io { sessione.api().vediComeAttiva(p.id) } is Esito.Ok) onAttivata()
                        }
                    }.padding(vertical = 10.dp)) {
                        Text(p.persona)
                        Text(p.istituto, style = MaterialTheme.typography.bodySmall)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

/** Icona della voce di menu, scelta dall'id che manda il server. */
private fun voceIcona(id: String): Int? = when (id) {
    "richieste" -> R.drawable.ic_richieste
    "figli" -> R.drawable.ic_figli
    CONTROLLO -> R.drawable.ic_controllo
    else -> null
}

/** Titolo della voce nella lingua del telefono; per un id sconosciuto usa quello del server. */
@Composable
private fun voceTitolo(v: VoceMenu): String = when (v.id) {
    "richieste" -> stringResource(R.string.menu_richieste)
    "figli" -> stringResource(R.string.menu_figli)
    CONTROLLO -> stringResource(R.string.menu_controllo)
    else -> v.titolo
}

@Composable
private fun RiquadroPush(stato: PushStato, contesto: android.content.Context, onCambiato: () -> Unit) {
    val server = stato.server.orEmpty()
    val errore = Push.preferenze(contesto).getString(Push.ERRORE, null)
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.push_titolo), style = MaterialTheme.typography.titleSmall)
            Text(
                if (errore != null) stringResource(R.string.push_errore, errore, server) else stringResource(R.string.push_spiega, server),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (Push.distributoreInstallato(contesto)) {
                TextButton(onClick = {
                    (contesto as? android.app.Activity)?.let { Push.attiva(it) }
                    onCambiato()
                }) { Text(stringResource(R.string.push_attiva)) }
            }
        }
    }
}
