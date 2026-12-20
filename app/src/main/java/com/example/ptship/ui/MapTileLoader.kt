package com.example.ptship.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

object MapProjection {
    const val TILE_SIZE = 256.0

    fun latLngToWorldPx(lat: Double, lng: Double, zoom: Int): Pair<Double, Double> {
        val clampedLat = lat.coerceIn(-85.05112878, 85.05112878)
        val scale = TILE_SIZE * 2.0.pow(zoom.toDouble())
        val x = (lng + 180.0) / 360.0 * scale
        val latRad = Math.toRadians(clampedLat)
        val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * scale
        return x to y
    }

    fun metersPerPixel(lat: Double, zoom: Float): Double {
        val latRad = Math.toRadians(lat.coerceIn(-85.0, 85.0))
        return 156543.03392 * cos(latRad) / 2.0.pow(zoom.toDouble())
    }
}

class MapTileLoader(context: Context) {
    private val cacheDir = File(context.applicationContext.cacheDir, "osm_tiles").apply {
        if (!exists()) mkdirs()
    }

    private val memoryCache = object : LruCache<String, Bitmap>(96) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

    private val failedTiles = ConcurrentHashMap<String, Long>()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val tileUrls = listOf(
        "https://tile.openstreetmap.org/%d/%d/%d.png",
        "https://basemaps.cartocdn.com/rastertiles/voyager/%d/%d/%d.png"
    )

    fun getCached(z: Int, x: Int, y: Int): Bitmap? {
        val key = "${z}_${x}_${y}"
        return memoryCache.get(key)
    }

    suspend fun loadTile(z: Int, x: Int, y: Int): Bitmap? {
        val maxIdx = (1 shl z)
        if (z < 0 || z > 19 || y < 0 || y >= maxIdx) return null
        val wrappedX = ((x % maxIdx) + maxIdx) % maxIdx
        val key = "${z}_${wrappedX}_${y}"

        memoryCache.get(key)?.let { return it }

        val lastFail = failedTiles[key]
        if (lastFail != null && System.currentTimeMillis() - lastFail < 30_000L) {
            return null
        }

        return withContext(Dispatchers.IO) {
            // 1. Check disk cache
            val diskFile = File(cacheDir, "$key.png")
            if (diskFile.exists() && diskFile.length() > 0L) {
                val bmp = BitmapFactory.decodeFile(diskFile.absolutePath)
                if (bmp != null) {
                    memoryCache.put(key, bmp)
                    return@withContext bmp
                }
            }

            // 2. Download from tile providers with proper User-Agent
            for (template in tileUrls) {
                val url = String.format(template, z, wrappedX, y)
                try {
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", "PTshipDriver/6.0 (Android; https://vast-spirit-ff6vf.web.app)")
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val bytes = resp.body?.bytes()
                            if (bytes != null && bytes.isNotEmpty()) {
                                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                if (bmp != null) {
                                    memoryCache.put(key, bmp)
                                    try {
                                        diskFile.writeBytes(bytes)
                                    } catch (_: Exception) {
                                    }
                                    failedTiles.remove(key)
                                    return@withContext bmp
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }

            failedTiles[key] = System.currentTimeMillis()
            null
        }
    }
}
