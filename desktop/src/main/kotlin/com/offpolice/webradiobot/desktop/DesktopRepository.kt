package com.offpolice.webradiobot.desktop

import com.offpolice.webradiobot.player.EQUALIZER_BAND_COUNT
import com.offpolice.webradiobot.player.EqualizerPreset
import com.offpolice.webradiobot.shared.RadioBrowserEndpoints
import com.offpolice.webradiobot.shared.SharedLanguageSetting
import com.offpolice.webradiobot.shared.SharedStation
import com.offpolice.webradiobot.shared.SharedThemeSetting
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class PersistedStationDto(
    val stationuuid: String? = null,
    val name: String = "",
    val url_resolved: String = "",
    val favicon: String? = null,
    val tags: String? = null,
    val country: String? = null,
    val language: String? = null,
    val votes: Int? = null,
    val codec: String? = null,
    val bitrate: Int? = null
)

data class DesktopAppPrefs(
    val language: String = SharedLanguageSetting.AUTO.name,
    val theme: String = SharedThemeSetting.DARK.name,
    val resolvedServer: String = RadioBrowserEndpoints.FALLBACK_SERVER,
    val volume: Float = 0.85f,
    val eqEnabled: Boolean = false,
    val eqPreset: String = EqualizerPreset.FLAT.name,
    val eqGains: List<Float> = List(EQUALIZER_BAND_COUNT) { 0f },
    val legalAccepted: Boolean = false,
    val favorites: List<PersistedStationDto> = emptyList(),
    val lastStation: PersistedStationDto? = null
)

private data class ServerDto(
    val name: String = "",
    val ip: String? = null
)

class DesktopRepository {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val serverListAdapter = moshi.adapter<List<ServerDto>>(
        Types.newParameterizedType(List::class.java, ServerDto::class.java)
    )
    private val stationListAdapter = moshi.adapter<List<PersistedStationDto>>(
        Types.newParameterizedType(List::class.java, PersistedStationDto::class.java)
    )
    private val prefsAdapter = moshi.adapter(DesktopAppPrefs::class.java).indent("  ")

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val configDir = File(System.getProperty("user.home"), ".webradiobot")
    private val prefsFile = File(configDir, "settings.json")

    @Volatile
    private var resolvedServer = RadioBrowserEndpoints.FALLBACK_SERVER

    fun loadPrefs(): DesktopAppPrefs {
        return try {
            if (!prefsFile.exists()) return DesktopAppPrefs()
            val loaded = prefsAdapter.fromJson(prefsFile.readText()) ?: DesktopAppPrefs()
            resolvedServer = loaded.resolvedServer.ifBlank { RadioBrowserEndpoints.FALLBACK_SERVER }
            loaded
        } catch (_: Exception) {
            DesktopAppPrefs()
        }
    }

    fun savePrefs(prefs: DesktopAppPrefs) {
        try {
            if (!configDir.exists()) configDir.mkdirs()
            prefsFile.writeText(prefsAdapter.toJson(prefs))
        } catch (_: Exception) {
            // Ignore write errors in read-only home folders
        }
    }

    suspend fun discoverServer(): String = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(RadioBrowserEndpoints.SERVERS_URL)
                .header("User-Agent", "WebRadioBot-Desktop/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext resolvedServer
                val body = resp.body?.string().orEmpty()
                val servers = serverListAdapter.fromJson(body).orEmpty()
                    .filter { it.name.isNotBlank() }
                if (servers.isNotEmpty()) {
                    resolvedServer = "https://${servers.random().name}"
                }
            }
        } catch (_: Exception) {
            // Keep existing fallback server
        }
        resolvedServer
    }

    suspend fun fetchStations(
        query: String,
        offset: Int,
        limit: Int = RadioBrowserEndpoints.PAGE_SIZE
    ): List<SharedStation> = withContext(Dispatchers.IO) {
        val serversToTry = listOf(resolvedServer, RadioBrowserEndpoints.FALLBACK_SERVER).distinct()
        var lastError: Exception? = null
        for (server in serversToTry) {
            try {
                val baseUrl = RadioBrowserEndpoints.searchUrl(server).toHttpUrlOrNull() ?: continue
                val httpUrl = baseUrl.newBuilder().apply {
                    val trimmed = query.trim()
                    if (trimmed.isNotEmpty()) {
                        addQueryParameter("name", trimmed)
                    }
                    addQueryParameter("limit", limit.toString())
                    addQueryParameter("offset", offset.toString())
                    addQueryParameter("order", "votes")
                    addQueryParameter("reverse", "true")
                    addQueryParameter("hidebroken", "true")
                }.build()

                val req = Request.Builder()
                    .url(httpUrl)
                    .header("User-Agent", "WebRadioBot-Desktop/1.0")
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code}")
                    }
                    val body = resp.body?.string().orEmpty()
                    val dtos = stationListAdapter.fromJson(body).orEmpty()
                    resolvedServer = server
                    return@withContext dtos
                        .filter { it.url_resolved.isNotBlank() }
                        .map { it.toSharedStation() }
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Failed to load stations")
    }

    fun close() {
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }
}

fun PersistedStationDto.toSharedStation() = SharedStation(
    stationuuid = stationuuid,
    name = name,
    urlResolved = url_resolved,
    favicon = favicon,
    tags = tags,
    country = country,
    language = language,
    votes = votes,
    codec = codec,
    bitrate = bitrate
)

fun SharedStation.toPersistedDto() = PersistedStationDto(
    stationuuid = stationuuid,
    name = name,
    url_resolved = urlResolved,
    favicon = favicon,
    tags = tags,
    country = country,
    language = language,
    votes = votes,
    codec = codec,
    bitrate = bitrate
)
