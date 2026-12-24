package com.offpolice.webradiobot.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.Immutable
import com.offpolice.webradiobot.data.ApiStation
import com.offpolice.webradiobot.data.FavoriteStation
import com.offpolice.webradiobot.data.RadioRepository
import com.offpolice.webradiobot.player.EQUALIZER_BAND_COUNT
import com.offpolice.webradiobot.player.EQUALIZER_MAX_DB
import com.offpolice.webradiobot.player.EQUALIZER_MIN_DB
import com.offpolice.webradiobot.player.EqualizerPreset
import com.offpolice.webradiobot.player.PlaybackState
import com.offpolice.webradiobot.player.RadioPlayerManager
import com.offpolice.webradiobot.updater.AppUpdateManager
import com.offpolice.webradiobot.updater.GithubAsset
import com.offpolice.webradiobot.updater.GithubRelease
import com.offpolice.webradiobot.updater.UpdateState
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab {
    RADIO,
    FAVORITES,
    SETTINGS
}

@Immutable
data class EqualizerUiState(
    val enabled: Boolean = false,
    val preset: EqualizerPreset = EqualizerPreset.FLAT,
    val bandGains: List<Float> = List(EQUALIZER_BAND_COUNT) { 0f }
)

@OptIn(FlowPreview::class)
class RadioViewModel(private val application: Application) : AndroidViewModel(application) {

    private val repository = RadioRepository(application)
    val playerManager = RadioPlayerManager.getInstance(application)
    val updateManager = AppUpdateManager.getInstance(application)

    val updateState: StateFlow<UpdateState> = updateManager.updateState
    val updatePercentage: StateFlow<Float> = updateManager.percentageFlow
    val isUpdateInProcess: StateFlow<Boolean> = updateManager.isUpdateInProcessFlow

    private val _isUpdateDialogVisible = MutableStateFlow(false)
    val isUpdateDialogVisible: StateFlow<Boolean> = _isUpdateDialogVisible.asStateFlow()

    private val sharedPrefs = application.getSharedPreferences("webradio_prefs", Context.MODE_PRIVATE)

    private val _themeSetting = MutableStateFlow(
        AppThemeSetting.valueOf(
            sharedPrefs.getString("theme_setting", AppThemeSetting.SYSTEM.name) ?: AppThemeSetting.SYSTEM.name
        )
    )
    val themeSetting: StateFlow<AppThemeSetting> = _themeSetting.asStateFlow()

    private val _languageSetting = MutableStateFlow(
        AppLanguageSetting.valueOf(
            sharedPrefs.getString("language_setting", AppLanguageSetting.AUTO.name) ?: AppLanguageSetting.AUTO.name
        )
    )
    val languageSetting: StateFlow<AppLanguageSetting> = _languageSetting.asStateFlow()

    fun setThemeSetting(theme: AppThemeSetting) {
        _themeSetting.value = theme
        sharedPrefs.edit().putString("theme_setting", theme.name).apply()
    }

    fun setLanguageSetting(lang: AppLanguageSetting) {
        _languageSetting.value = lang
        sharedPrefs.edit().putString("language_setting", lang.name).apply()
    }

    private val _isLanguageScreenOpen = MutableStateFlow(false)
    val isLanguageScreenOpen: StateFlow<Boolean> = _isLanguageScreenOpen.asStateFlow()

    fun showLanguageScreen(show: Boolean) {
        _isLanguageScreenOpen.value = show
    }

    private val _isFullScreenPlayerOpen = MutableStateFlow(false)
    val isFullScreenPlayerOpen: StateFlow<Boolean> = _isFullScreenPlayerOpen.asStateFlow()

    fun showFullScreenPlayer(show: Boolean) {
        _isFullScreenPlayerOpen.value = show
    }

    private val _hasAcceptedLegal = MutableStateFlow(
        sharedPrefs.getBoolean("legal_accepted", false)
    )
    val hasAcceptedLegal: StateFlow<Boolean> = _hasAcceptedLegal.asStateFlow()

    fun acceptLegalTerms() {
        _hasAcceptedLegal.value = true
        sharedPrefs.edit().putBoolean("legal_accepted", true).apply()
    }

    private val _isEqualizerOpen = MutableStateFlow(false)
    val isEqualizerOpen: StateFlow<Boolean> = _isEqualizerOpen.asStateFlow()

    fun showEqualizer(show: Boolean) {
        _isEqualizerOpen.value = show
    }

    private val _equalizerState = MutableStateFlow(loadEqualizerState())
    val equalizerState: StateFlow<EqualizerUiState> = _equalizerState.asStateFlow()

    private fun loadEqualizerState(): EqualizerUiState {
        val enabled = sharedPrefs.getBoolean("eq_enabled", false)
        val presetName = sharedPrefs.getString("eq_preset", EqualizerPreset.FLAT.name)
        val preset = EqualizerPreset.entries.firstOrNull { it.name == presetName } ?: EqualizerPreset.FLAT
        val rawGains = sharedPrefs.getString("eq_gains", null)
        val parsed = rawGains
            ?.split(",")
            ?.mapNotNull { it.trim().toFloatOrNull()?.coerceIn(EQUALIZER_MIN_DB, EQUALIZER_MAX_DB) }
        val gains = if (parsed != null && parsed.size == EQUALIZER_BAND_COUNT) {
            parsed
        } else {
            preset.gainsDb.toList()
        }
        return EqualizerUiState(enabled = enabled, preset = preset, bandGains = gains)
    }

    private fun persistEqualizerState(state: EqualizerUiState) {
        sharedPrefs.edit()
            .putBoolean("eq_enabled", state.enabled)
            .putString("eq_preset", state.preset.name)
            .putString("eq_gains", state.bandGains.joinToString(",") { "%.2f".format(java.util.Locale.US, it) })
            .apply()
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        val updated = _equalizerState.value.copy(enabled = enabled)
        _equalizerState.value = updated
        playerManager.equalizerProcessor.setEnabled(enabled)
        persistEqualizerState(updated)
    }

    fun setEqualizerBandGain(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0 until EQUALIZER_BAND_COUNT) return
        val clamped = gainDb.coerceIn(EQUALIZER_MIN_DB, EQUALIZER_MAX_DB)
        val cur = _equalizerState.value
        val nextGains = cur.bandGains.toMutableList()
        nextGains[bandIndex] = clamped
        val updated = cur.copy(
            enabled = true,
            preset = EqualizerPreset.CUSTOM,
            bandGains = nextGains
        )
        _equalizerState.value = updated
        playerManager.equalizerProcessor.setEnabled(true)
        playerManager.equalizerProcessor.setBandGainDb(bandIndex, clamped)
        persistEqualizerState(updated)
    }

    fun selectEqualizerPreset(preset: EqualizerPreset) {
        if (preset == EqualizerPreset.CUSTOM) return
        val gains = preset.gainsDb.toList()
        val updated = EqualizerUiState(
            enabled = true,
            preset = preset,
            bandGains = gains
        )
        _equalizerState.value = updated
        playerManager.equalizerProcessor.setAllGainsDb(preset.gainsDb)
        playerManager.equalizerProcessor.setEnabled(true)
        persistEqualizerState(updated)
    }

    fun resetEqualizer() {
        val flatGains = EqualizerPreset.FLAT.gainsDb
        val updated = _equalizerState.value.copy(
            preset = EqualizerPreset.FLAT,
            bandGains = flatGains.toList()
        )
        _equalizerState.value = updated
        playerManager.equalizerProcessor.setAllGainsDb(flatGains)
        persistEqualizerState(updated)
    }

    private val _activeTab = MutableStateFlow(AppTab.RADIO)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _stations = MutableStateFlow<List<ApiStation>>(emptyList())
    val stations: StateFlow<List<ApiStation>> = _stations.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _hasMore = MutableStateFlow(true)
    val hasMore: StateFlow<Boolean> = _hasMore.asStateFlow()

    val favorites: StateFlow<List<FavoriteStation>> = repository.getFavoritesFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val favoriteUrls: StateFlow<Set<String>> = repository.getFavoritesFlow()
        .map { list -> list.mapTo(HashSet(list.size)) { it.urlResolved } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptySet()
        )

    private val _apiError = MutableStateFlow<String?>(null)
    val apiError: StateFlow<String?> = _apiError.asStateFlow()

    private val _connectionProgress = MutableStateFlow(15) // 0-100%
    val connectionProgress: StateFlow<Int> = _connectionProgress.asStateFlow()

    private val _connectionState = MutableStateFlow(ConnectionState.INITIALIZING)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _isConnecting = MutableStateFlow(true)
    val isConnecting: StateFlow<Boolean> = _isConnecting.asStateFlow()

    private var offset = 0
    private val LIMIT = 25
    private var searchJob: Job? = null
    private var isFetchingPage = false
    private val loadedStationUrls = HashSet<String>()
    private var lastFetchedQuery: String? = null

    init {
        playerManager.onNextStation = {
            playNextStation()
        }
        playerManager.onPreviousStation = {
            playPreviousStation()
        }
        // Apply persisted 12-band equalizer settings right away
        val initialEq = _equalizerState.value
        playerManager.equalizerProcessor.setAllGainsDb(initialEq.bandGains.toFloatArray())
        playerManager.equalizerProcessor.setEnabled(initialEq.enabled)

        // 1. Startup loading flow: show loading screen, load cache instantly, then fetch fresh data
        viewModelScope.launch {
            _isConnecting.value = true
            _connectionProgress.value = 20
            _connectionState.value = ConnectionState.INITIALIZING

            // Instantly load cached catalog from Room so UI is never blank
            val cached = repository.getCachedStations()
            if (cached.isNotEmpty()) {
                _stations.value = cached
                for (s in cached) {
                    val key = s.stationuuid?.ifBlank { null } ?: s.url_resolved
                    loadedStationUrls.add(key)
                }
            }

            _connectionProgress.value = 55
            _connectionState.value = ConnectionState.CONNECTING_SERVER

            repository.resolveActiveServer()

            _connectionProgress.value = 80
            _connectionState.value = ConnectionState.GETTING_STATIONS

            fetchStations(reset = true, query = "")

            _connectionProgress.value = 100
            _connectionState.value = ConnectionState.READY
            delay(350)
            _isConnecting.value = false

            // Restore last played station metadata into UI only if previously chosen
            val lastUrl = sharedPrefs.getString("last_url", null)
            val lastName = sharedPrefs.getString("last_name", null)
            val lastFavicon = sharedPrefs.getString("last_favicon", null)
            if (lastUrl != null && lastName != null) {
                playerManager.initStationWithoutPlayback(lastUrl, lastName, lastFavicon)
            }
        }

        // 2. Debounce search input (350ms)
        viewModelScope.launch {
            _searchQuery
                .drop(1)
                .debounce(350L)
                .distinctUntilChanged()
                .collect { query ->
                    fetchStations(reset = true, query = query)
                }
        }

        // 3. Check for updates automatically in background after startup
        viewModelScope.launch {
            delay(3000)
            updateManager.checkForUpdates(isManualCheck = false)
            if (updateManager.updateState.value is UpdateState.UpdateAvailable) {
                _isUpdateDialogVisible.value = true
            }
        }
    }

    fun checkForUpdates(isManual: Boolean = false) {
        viewModelScope.launch {
            if (isManual) {
                _isUpdateDialogVisible.value = true
            }
            updateManager.checkForUpdates(isManualCheck = isManual)
            val currentState = updateManager.updateState.value
            if (currentState is UpdateState.UpdateAvailable || (isManual && (currentState is UpdateState.UpToDate || currentState is UpdateState.Error))) {
                _isUpdateDialogVisible.value = true
            }
        }
    }

    fun startUpdateDownload(release: GithubRelease, asset: GithubAsset, expectedSha256: String? = null) {
        _isUpdateDialogVisible.value = true
        updateManager.startDownload(viewModelScope, release, asset, expectedSha256)
    }

    fun cancelUpdateDownload() {
        updateManager.cancelDownload()
        _isUpdateDialogVisible.value = false
    }

    fun installUpdateApk(apkFile: File) {
        updateManager.installApk(apkFile)
    }

    fun dismissUpdateDialog() {
        _isUpdateDialogVisible.value = false
        updateManager.dismissUpdate()
    }

    fun showUpdateDialog() {
        _isUpdateDialogVisible.value = true
    }

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun submitSearch(query: String = _searchQuery.value) {
        _searchQuery.value = query
        fetchStations(reset = true, query = query)
    }

    fun clearSearch() {
        _searchQuery.value = ""
        fetchStations(reset = true, query = "")
    }

    fun fetchStations(reset: Boolean, query: String = searchQuery.value) {
        if (reset) {
            // If already completed this exact search query, don't refetch needlessly
            if (query == lastFetchedQuery && _stations.value.isNotEmpty() && !_isLoading.value) {
                return
            }
            searchJob?.cancel()
            _isLoading.value = true
            _apiError.value = null
            offset = 0
            _hasMore.value = true
            // Note: do not clear _stations here to prevent cache/screen flickering until fresh data arrives
        } else {
            if (_isLoading.value || isFetchingPage || !_hasMore.value) return
            _isLoading.value = true
            _apiError.value = null
        }

        searchJob = viewModelScope.launch {
            if (!reset) isFetchingPage = true
            try {
                val currentOffset = offset
                val validResults = withContext(Dispatchers.IO) {
                    val results = repository.searchStations(query, LIMIT, currentOffset)
                    results.filter { it.url_resolved.isNotBlank() && it.name.isNotBlank() }
                }

                // Deduplicate safely on the Main thread
                if (reset) {
                    loadedStationUrls.clear()
                }
                val newUniqueResults = ArrayList<ApiStation>(validResults.size)
                for (item in validResults) {
                    val key = item.stationuuid?.ifBlank { null } ?: item.url_resolved
                    if (loadedStationUrls.add(key)) {
                        newUniqueResults.add(item)
                    }
                }

                _stations.value = if (reset) newUniqueResults else (_stations.value + newUniqueResults)
                offset += validResults.size
                _hasMore.value = validResults.size == LIMIT
                lastFetchedQuery = query

                // Cache top stations for fast offline startup
                if (reset && query.isBlank() && _stations.value.isNotEmpty()) {
                    repository.saveCachedStations(_stations.value.take(25))
                }
            } catch (e: CancellationException) {
                // Ignore search cancellation
            } catch (e: Exception) {
                e.printStackTrace()
                _apiError.value = "Ошибка сети при загрузке станций"
            } finally {
                _isLoading.value = false
                isFetchingPage = false
            }
        }
    }

    fun selectStation(url: String, name: String, favicon: String?) {
        playerManager.play(url, name, favicon)

        // Save last played
        sharedPrefs.edit()
            .putString("last_url", url)
            .putString("last_name", name)
            .putString("last_favicon", favicon)
            .apply()
    }

    fun toggleFavorite(url: String, name: String, favicon: String?, tags: String?) {
        viewModelScope.launch {
            val isFav = favorites.value.any { it.urlResolved == url }
            if (isFav) {
                repository.removeFavoriteByUrl(url)
            } else {
                repository.addFavorite(url, name, tags, favicon)
            }
        }
    }

    fun toggleCurrentStationFavorite() {
        val url = playerManager.currentUrl.value ?: return
        val name = playerManager.currentName.value ?: "Radio"
        val favicon = playerManager.currentFavicon.value
        val tags = _stations.value.firstOrNull { it.url_resolved == url }?.tags
            ?: favorites.value.firstOrNull { it.urlResolved == url }?.tags
        toggleFavorite(url, name, favicon, tags)
    }

    fun togglePlay() {
        playerManager.togglePlay()
    }

    fun playNextStation() {
        val currentUrl = playerManager.currentUrl.value
        val favList = favorites.value
        if (_activeTab.value == AppTab.FAVORITES && favList.isNotEmpty()) {
            val currentIndex = favList.indexOfFirst { it.urlResolved == currentUrl }
            val nextIndex = if (currentIndex in 0 until favList.size - 1) currentIndex + 1 else 0
            val fav = favList[nextIndex]
            selectStation(fav.urlResolved, fav.name, fav.favicon)
            return
        }
        val list = _stations.value
        if (list.isNotEmpty()) {
            val currentIndex = list.indexOfFirst { it.url_resolved == currentUrl }
            val nextIndex = if (currentIndex in 0 until list.size - 1) currentIndex + 1 else 0
            val station = list[nextIndex]
            selectStation(station.url_resolved, station.name, station.favicon)
        } else if (favList.isNotEmpty()) {
            val currentIndex = favList.indexOfFirst { it.urlResolved == currentUrl }
            val nextIndex = if (currentIndex in 0 until favList.size - 1) currentIndex + 1 else 0
            val fav = favList[nextIndex]
            selectStation(fav.urlResolved, fav.name, fav.favicon)
        }
    }

    fun playPreviousStation() {
        val currentUrl = playerManager.currentUrl.value
        val favList = favorites.value
        if (_activeTab.value == AppTab.FAVORITES && favList.isNotEmpty()) {
            val currentIndex = favList.indexOfFirst { it.urlResolved == currentUrl }
            val prevIndex = if (currentIndex > 0) currentIndex - 1 else favList.size - 1
            val fav = favList[prevIndex]
            selectStation(fav.urlResolved, fav.name, fav.favicon)
            return
        }
        val list = _stations.value
        if (list.isNotEmpty()) {
            val currentIndex = list.indexOfFirst { it.url_resolved == currentUrl }
            val prevIndex = if (currentIndex > 0) currentIndex - 1 else list.size - 1
            val station = list[prevIndex]
            selectStation(station.url_resolved, station.name, station.favicon)
        } else if (favList.isNotEmpty()) {
            val currentIndex = favList.indexOfFirst { it.urlResolved == currentUrl }
            val prevIndex = if (currentIndex > 0) currentIndex - 1 else favList.size - 1
            val fav = favList[prevIndex]
            selectStation(fav.urlResolved, fav.name, fav.favicon)
        }
    }

    override fun onCleared() {
        super.onCleared()
        playerManager.onNextStation = null
        playerManager.onPreviousStation = null
        // Player lifecycle is managed by RadioPlaybackService to support background playback
    }

    // Custom Factory for the ViewModel
    class Factory(private val application: Application) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(RadioViewModel::class.java)) {
                @Suppress("UNCHECKED_CAST")
                return RadioViewModel(application) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
