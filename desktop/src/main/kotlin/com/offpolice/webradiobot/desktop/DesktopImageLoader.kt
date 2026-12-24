package com.offpolice.webradiobot.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.offpolice.webradiobot.shared.isValidFaviconUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jetbrains.skia.Image as SkiaImage
import java.util.Collections
import java.util.concurrent.TimeUnit

object DesktopImageLoader {

    private const val MAX_CACHE_ENTRIES = 160
    private val cacheLock = Any()
    private val memoryCache = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }
    private val failedUrls = Collections.synchronizedSet(mutableSetOf<String>())

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun load(url: String?): ImageBitmap? {
        if (!isValidFaviconUrl(url)) return null
        val cleanUrl = url!!.trim()
        synchronized(cacheLock) {
            memoryCache[cleanUrl]?.let { return it }
        }
        if (cleanUrl in failedUrls) return null

        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(cleanUrl)
                    .header("User-Agent", "WebRadioBot-Desktop/1.0")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        failedUrls.add(cleanUrl)
                        return@withContext null
                    }
                    val bytes = response.body?.bytes()
                    if (bytes == null || bytes.isEmpty() || bytes.size > 4 * 1024 * 1024) {
                        failedUrls.add(cleanUrl)
                        return@withContext null
                    }
                    val bitmap = SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
                    synchronized(cacheLock) {
                        memoryCache[cleanUrl] = bitmap
                    }
                    bitmap
                }
            } catch (_: Exception) {
                failedUrls.add(cleanUrl)
                null
            }
        }
    }
}

@Composable
fun rememberRemoteImage(url: String?): ImageBitmap? {
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        bitmap = DesktopImageLoader.load(url)
    }
    return bitmap
}
