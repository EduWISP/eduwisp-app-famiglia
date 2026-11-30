// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.eduwisp.famiglia.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

/** Conversioni tra coordinate e tessere della mappa (Web Mercator), senza Android: si provano sulla JVM. */
object Tessere {
    fun x(lon: Double, zoom: Int) = (lon + 180.0) / 360.0 * 2.0.pow(zoom)

    fun y(lat: Double, zoom: Int): Double {
        val r = Math.toRadians(lat)
        return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0 * 2.0.pow(zoom)
    }

    /** Metri rappresentati da un pixel di una tessera da 256 pixel. */
    fun metriPerPixel(lat: Double, zoom: Int) = 156_543.03392 * cos(Math.toRadians(lat)) / 2.0.pow(zoom)

    /** Indirizzo della tessera sul server della famiglia, che la prende da OpenStreetMap. */
    fun url(server: String, z: Int, x: Int, y: Int) = "${server.trimEnd('/')}/tiles/$z/$x/$y.png"
}

private suspend fun scarica(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
    try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        c.setRequestProperty("User-Agent", "EduWISP-Famiglia/${BuildConfig.VERSION_NAME}")
        try {
            if (c.responseCode != 200) null else c.inputStream.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
        } finally {
            c.disconnect()
        }
    } catch (e: IOException) {
        null
    }
}

/**
 * Mappa OpenStreetMap centrata sulla posizione del figlio, con il cerchio della precisione.
 * Le tessere arrivano dal server della famiglia (proxy con cache): OpenStreetMap non vede il telefono.
 */
@Composable
fun Mappa(server: String, lat: Double, lon: Double, precisioneM: Int?, modifier: Modifier = Modifier) {
    var zoom by remember { mutableIntStateOf(16) }
    val cache = remember { mutableStateMapOf<String, ImageBitmap?>() }
    val densita = LocalDensity.current
    Column(modifier) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFE5E7EB)),
        ) {
            val lato = with(densita) { 256.dp.toPx() } * 0.75f
            val larghezza = with(densita) { maxWidth.toPx() }
            val altezza = with(densita) { maxHeight.toPx() }
            val cx = Tessere.x(lon, zoom)
            val cy = Tessere.y(lat, zoom)
            val x0 = floor(cx - larghezza / 2 / lato).toInt()
            val x1 = floor(cx + larghezza / 2 / lato).toInt()
            val y0 = floor(cy - altezza / 2 / lato).toInt()
            val y1 = floor(cy + altezza / 2 / lato).toInt()
            val massimo = 1 shl zoom
            val tessere = (x0..x1).flatMap { x -> (y0..y1).map { y -> Triple(zoom, x, y) } }
                .filter { (_, x, y) -> y in 0 until massimo }
            for ((z, x, y) in tessere) {
                val chiave = "$z/${Math.floorMod(x, massimo)}/$y"
                LaunchedEffect(chiave) {
                    if (chiave !in cache) cache[chiave] = scarica(Tessere.url(server, z, Math.floorMod(x, massimo), y))
                }
            }
            Canvas(Modifier.fillMaxSize()) {
                for ((z, x, y) in tessere) {
                    val img = cache["$z/${Math.floorMod(x, massimo)}/$y"] ?: continue
                    val px = (larghezza / 2 + (x - cx) * lato).toFloat()
                    val py = (altezza / 2 + (y - cy) * lato).toFloat()
                    drawImage(
                        img,
                        dstOffset = IntOffset(px.toInt(), py.toInt()),
                        dstSize = IntSize(lato.toInt() + 1, lato.toInt() + 1),
                    )
                }
                val centro = Offset(larghezza / 2, altezza / 2)
                precisioneM?.let {
                    val raggio = (it / Tessere.metriPerPixel(lat, zoom) * lato / 256).toFloat()
                    if (raggio > 6) {
                        drawCircle(Color(0x332563EB), raggio, centro)
                        drawCircle(Color(0x882563EB), raggio, centro, style = Stroke(2f))
                    }
                }
                drawCircle(Color.White, 14f * densita.density / 2, centro)
                drawCircle(Color(0xFF2563EB), 10f * densita.density / 2, centro)
            }
            Text(
                "© OpenStreetMap",
                fontSize = 10.sp,
                modifier = Modifier.align(Alignment.BottomEnd).background(Color(0xCCFFFFFF)).padding(horizontal = 4.dp),
            )
            Column(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                FilledTonalButton(onClick = { if (zoom < 18) zoom++ }) { Text("+") }
                FilledTonalButton(onClick = { if (zoom > 10) zoom-- }) { Text("−") }
            }
        }
        Box(Modifier.height(4.dp))
    }
}
