package com.offpolice.webradiobot.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.WindowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offpolice.webradiobot.player.EQUALIZER_BAND_COUNT
import com.offpolice.webradiobot.player.EqualizerPreset
import com.offpolice.webradiobot.shared.RadioBrowserEndpoints
import com.offpolice.webradiobot.shared.SharedLanguageSetting
import com.offpolice.webradiobot.shared.SharedLegalDocType
import kotlin.system.exitProcess
import com.offpolice.webradiobot.shared.SharedLoc
import com.offpolice.webradiobot.shared.SharedPlaybackState
import com.offpolice.webradiobot.shared.SharedStation
import com.offpolice.webradiobot.shared.SharedThemeSetting
import com.offpolice.webradiobot.shared.WebRadioLinks
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class DesktopTab { RADIO, FAVORITES, SETTINGS }

@Composable
fun DesktopApp(
    windowScope: WindowScope,
    appIcon: ImageBitmap?,
    isMaximized: Boolean,
    showCustomTitleBar: Boolean = true,
    useNativeRoundedCorners: Boolean = false,
    onDarkThemeChange: (Boolean) -> Unit = {},
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
    onImmediateClose: () -> Unit = onClose,
    repository: DesktopRepository,
    player: DesktopAudioPlayer,
    updateManager: DesktopUpdateManager
) {
    val scope = rememberCoroutineScope()
    val initialPrefs = remember { repository.loadPrefs() }

    var themeSetting by remember {
        mutableStateOf(runCatching { SharedThemeSetting.valueOf(initialPrefs.theme) }.getOrDefault(SharedThemeSetting.DARK))
    }
    var languageSetting by remember {
        mutableStateOf(runCatching { SharedLanguageSetting.valueOf(initialPrefs.language) }.getOrDefault(SharedLanguageSetting.AUTO))
    }
    var legalAccepted by remember { mutableStateOf(initialPrefs.legalAccepted) }
    var favorites by remember { mutableStateOf(initialPrefs.favorites.map { it.toSharedStation() }) }
    var eqEnabled by remember { mutableStateOf(initialPrefs.eqEnabled) }
    var eqPreset by remember {
        mutableStateOf(runCatching { EqualizerPreset.valueOf(initialPrefs.eqPreset) }.getOrDefault(EqualizerPreset.FLAT))
    }
    var eqGains by remember {
        mutableStateOf(
            if (initialPrefs.eqGains.size == EQUALIZER_BAND_COUNT) initialPrefs.eqGains
            else List(EQUALIZER_BAND_COUNT) { 0f }
        )
    }

    var activeTab by remember { mutableStateOf(DesktopTab.RADIO) }
    var searchQuery by remember { mutableStateOf("") }
    var stations by remember { mutableStateOf<List<SharedStation>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var currentOffset by remember { mutableIntStateOf(0) }
    var hasNextPage by remember { mutableStateOf(false) }

    var showFullPlayer by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var trackActionsQuery by remember { mutableStateOf<String?>(null) }
    var legalDocToShow by remember { mutableStateOf<SharedLegalDocType?>(null) }

    val currentStation by player.currentStation.collectAsState()
    val playbackState by player.playbackState.collectAsState()
    val currentArtist by player.currentArtist.collectAsState()
    val currentTrackTitle by player.currentTrackTitle.collectAsState()
    val errorKey by player.errorKey.collectAsState()
    val volume by player.volume.collectAsState()
    val isMuted by player.isMuted.collectAsState()
    val updateState by updateManager.updateState.collectAsState()

    val persist: () -> Unit = {
        repository.savePrefs(
            DesktopAppPrefs(
                language = languageSetting.name,
                theme = themeSetting.name,
                resolvedServer = RadioBrowserEndpoints.FALLBACK_SERVER,
                volume = player.volume.value,
                eqEnabled = eqEnabled,
                eqPreset = eqPreset.name,
                eqGains = eqGains,
                legalAccepted = legalAccepted,
                favorites = favorites.map { it.toPersistedDto() },
                lastStation = player.currentStation.value?.toPersistedDto()
            )
        )
    }

    // Apply initial audio preferences
    LaunchedEffect(Unit) {
        player.setVolume(initialPrefs.volume)
        player.setEqualizerEnabled(eqEnabled)
        player.setEqualizerGains(eqGains.toFloatArray())
        repository.discoverServer()
    }

    // Check GitHub Releases once on launch after legal consent (matching Android)
    LaunchedEffect(legalAccepted) {
        if (legalAccepted) {
            updateManager.checkForUpdates(isManualCheck = false)
        }
    }

    val loadStations: (String, Int) -> Unit = { query, offset ->
        scope.launch {
            isLoading = true
            loadError = null
            try {
                val result = repository.fetchStations(query, offset, RadioBrowserEndpoints.PAGE_SIZE)
                stations = result
                currentOffset = offset
                hasNextPage = result.size >= RadioBrowserEndpoints.PAGE_SIZE
            } catch (e: Exception) {
                loadError = SharedLoc.get(languageSetting, "api_error")
            } finally {
                isLoading = false
            }
        }
    }

    // Debounced search fetch
    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotEmpty()) {
            delay(350)
        }
        loadStations(searchQuery, 0)
    }

    val favoriteKeys = remember(favorites) { favorites.map { it.stableKey }.toSet() }
    val toggleFavorite: (SharedStation) -> Unit = { station ->
        favorites = if (station.stableKey in favoriteKeys) {
            favorites.filterNot { it.stableKey == station.stableKey }
        } else {
            listOf(station) + favorites
        }
        persist()
    }

    val currentQueue = if (activeTab == DesktopTab.FAVORITES) favorites else stations
    val playRelative: (Int) -> Unit = { delta ->
        val list = if (currentQueue.isNotEmpty()) currentQueue else stations
        if (list.isNotEmpty()) {
            val curIdx = list.indexOfFirst { it.stableKey == currentStation?.stableKey }
            val nextIdx = if (curIdx == -1) 0 else (curIdx + delta + list.size) % list.size
            player.play(list[nextIdx])
            persist()
        }
    }

    val buildSearchQuery: () -> String = {
        when {
            !currentArtist.isNullOrBlank() && !currentTrackTitle.isNullOrBlank() ->
                "$currentArtist - $currentTrackTitle"
            !currentTrackTitle.isNullOrBlank() -> currentTrackTitle.orEmpty()
            !currentArtist.isNullOrBlank() -> currentArtist.orEmpty()
            else -> currentStation?.name.orEmpty()
        }
    }

    val systemAnimationsEnabled = remember { DesktopWindowEffects.areSystemAnimationsEnabled() }
    val useDark = remember(themeSetting) { resolveDesktopDarkTheme(themeSetting) }

    LaunchedEffect(useDark) {
        onDarkThemeChange(useDark)
    }

    WebRadioDesktopTheme(themeSetting = themeSetting) {
        // When Windows DWM handles rounded corners natively (non-layered HWND), avoid
        // double-clipping in Compose so there are no dark corner gaps or shifting borders.
        val windowCornerRadius by animateDpAsState(
            targetValue = if (!useNativeRoundedCorners && showCustomTitleBar && !isMaximized) 12.dp else 0.dp,
            animationSpec = tween(
                durationMillis = if (systemAnimationsEnabled && !useNativeRoundedCorners && showCustomTitleBar) 140 else 0,
                easing = FastOutSlowInEasing
            )
        )
        val windowShape = RoundedCornerShape(windowCornerRadius)
        val windowBorderModifier = if (!useNativeRoundedCorners && showCustomTitleBar) {
            Modifier.border(1.dp, DividerColor, windowShape)
        } else {
            Modifier
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(windowShape)
                .background(DarkBg)
                .then(windowBorderModifier)
        ) {
            // Custom title bar is shown on non-Windows undecorated builds only.
            // On Windows the native DWM title bar provides real OS animations & Snap Layouts.
            if (showCustomTitleBar) {
                with(windowScope) {
                    DesktopTitleBar(
                        appIcon = appIcon,
                        isMaximized = isMaximized,
                        topCornerRadius = windowCornerRadius,
                        onMinimize = onMinimize,
                        onToggleMaximize = onToggleMaximize,
                        onClose = onClose
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        // Left Sidebar Navigation
                        DesktopSidebar(
                            appIcon = appIcon,
                            activeTab = activeTab,
                            lang = languageSetting,
                            onSelectTab = {
                                activeTab = it
                                showFullPlayer = false
                            }
                        )

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(DividerColor)
                    )

                    // Main Content Panel with smooth clipped directional transition
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
                        AnimatedContent(
                            targetState = activeTab,
                            transitionSpec = {
                                val enterMs = if (systemAnimationsEnabled) 220 else 0
                                val exitMs = if (systemAnimationsEnabled) 150 else 0
                                val movingDown = targetState.ordinal >= initialState.ordinal
                                if (!systemAnimationsEnabled) {
                                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                } else {
                                    (fadeIn(tween(enterMs, easing = FastOutSlowInEasing)) +
                                        slideInVertically(tween(enterMs, easing = FastOutSlowInEasing)) { h ->
                                            if (movingDown) (h / 18).coerceAtMost(28)
                                            else -(h / 18).coerceAtMost(28)
                                        }) togetherWith
                                        (fadeOut(tween(exitMs, easing = FastOutSlowInEasing)) +
                                            slideOutVertically(tween(exitMs, easing = FastOutSlowInEasing)) { h ->
                                                if (movingDown) -(h / 24).coerceAtMost(18)
                                                else (h / 24).coerceAtMost(18)
                                            })
                                }
                            },
                            label = "desktop_tab_transition"
                        ) { tab ->
                            when (tab) {
                                DesktopTab.RADIO -> {
                                    RadioListScreen(
                                        query = searchQuery,
                                        onQueryChange = { searchQuery = it },
                                        stations = stations,
                                        favoriteKeys = favoriteKeys,
                                        currentStationKey = currentStation?.stableKey,
                                        playbackState = playbackState,
                                        isLoading = isLoading,
                                        loadError = loadError,
                                        offset = currentOffset,
                                        hasNextPage = hasNextPage,
                                        lang = languageSetting,
                                        onPlay = {
                                            player.play(it)
                                            persist()
                                        },
                                        onToggleFavorite = toggleFavorite,
                                        onRefresh = { loadStations(searchQuery, currentOffset) },
                                        onPrevPage = {
                                            val prev = (currentOffset - RadioBrowserEndpoints.PAGE_SIZE).coerceAtLeast(0)
                                            loadStations(searchQuery, prev)
                                        },
                                        onNextPage = {
                                            loadStations(searchQuery, currentOffset + RadioBrowserEndpoints.PAGE_SIZE)
                                        }
                                    )
                                }

                                DesktopTab.FAVORITES -> {
                                    FavoritesScreen(
                                        favorites = favorites,
                                        currentStationKey = currentStation?.stableKey,
                                        playbackState = playbackState,
                                        lang = languageSetting,
                                        onPlay = {
                                            player.play(it)
                                            persist()
                                        },
                                        onToggleFavorite = toggleFavorite
                                    )
                                }

                                DesktopTab.SETTINGS -> {
                                    SettingsScreen(
                                        themeSetting = themeSetting,
                                        languageSetting = languageSetting,
                                        updateState = updateState,
                                        onThemeChange = {
                                            themeSetting = it
                                            persist()
                                        },
                                        onOpenLanguageDialog = { showLanguageDialog = true },
                                        onCheckUpdates = {
                                            scope.launch {
                                                updateManager.checkForUpdates(isManualCheck = true)
                                            }
                                        },
                                        onOpenLegal = { legalDocToShow = it }
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Docked Player Bar
                DesktopPlayerBar(
                    station = currentStation,
                    artist = currentArtist,
                    trackTitle = currentTrackTitle,
                    playbackState = playbackState,
                    errorKey = errorKey,
                    isFavorite = currentStation?.stableKey in favoriteKeys,
                    eqEnabled = eqEnabled,
                    volume = volume,
                    isMuted = isMuted,
                    fftCore = player.fftCore,
                    lang = languageSetting,
                    onTogglePlayPause = { player.togglePlayPause() },
                    onPrev = { playRelative(-1) },
                    onNext = { playRelative(1) },
                    onToggleFavorite = { currentStation?.let(toggleFavorite) },
                    onOpenEq = { showEqualizer = true },
                    onOpenTrackActions = {
                        val q = buildSearchQuery()
                        if (q.isNotBlank()) trackActionsQuery = q
                    },
                    onVolumeChange = {
                        player.setVolume(it)
                        persist()
                    },
                    onToggleMute = { player.toggleMute() },
                    onExpand = { if (currentStation != null) showFullPlayer = true }
                )
            }

            // Full-Screen Player Overlay
            androidx.compose.animation.AnimatedVisibility(
                visible = showFullPlayer,
                enter = fadeIn(tween(if (systemAnimationsEnabled) 220 else 0, easing = FastOutSlowInEasing)) +
                    slideInVertically(tween(if (systemAnimationsEnabled) 260 else 0, easing = FastOutSlowInEasing)) { it / 6 },
                exit = fadeOut(tween(if (systemAnimationsEnabled) 180 else 0, easing = FastOutSlowInEasing)) +
                    slideOutVertically(tween(if (systemAnimationsEnabled) 220 else 0, easing = FastOutSlowInEasing)) { it / 6 }
            ) {
                DesktopFullScreenPlayer(
                    station = currentStation,
                    artist = currentArtist,
                    trackTitle = currentTrackTitle,
                    playbackState = playbackState,
                    errorKey = errorKey,
                    isFavorite = currentStation?.stableKey in favoriteKeys,
                    eqEnabled = eqEnabled,
                    volume = volume,
                    isMuted = isMuted,
                    fftCore = player.fftCore,
                    lang = languageSetting,
                    onClose = { showFullPlayer = false },
                    onTogglePlayPause = { player.togglePlayPause() },
                    onPrev = { playRelative(-1) },
                    onNext = { playRelative(1) },
                    onToggleFavorite = { currentStation?.let(toggleFavorite) },
                    onOpenEq = { showEqualizer = true },
                    onOpenTrackActions = {
                        val q = buildSearchQuery()
                        if (q.isNotBlank()) trackActionsQuery = q
                    },
                    onVolumeChange = {
                        player.setVolume(it)
                        persist()
                    },
                    onToggleMute = { player.toggleMute() }
                )
            }

            if (showEqualizer) {
                DesktopEqualizerDialog(
                    enabled = eqEnabled,
                    selectedPreset = eqPreset,
                    gains = eqGains,
                    lang = languageSetting,
                    onToggleEnabled = {
                        eqEnabled = it
                        player.setEqualizerEnabled(it)
                        persist()
                    },
                    onSelectPreset = { preset ->
                        eqPreset = preset
                        if (preset != EqualizerPreset.CUSTOM) {
                            eqGains = preset.gainsDb.toList()
                            player.setEqualizerGains(preset.gainsDb)
                        }
                        persist()
                    },
                    onBandChange = { band, gainDb ->
                        val mutable = eqGains.toMutableList()
                        mutable[band] = gainDb
                        eqGains = mutable
                        eqPreset = EqualizerPreset.CUSTOM
                        if (!eqEnabled) {
                            eqEnabled = true
                            player.setEqualizerEnabled(true)
                        }
                        player.setEqualizerBand(band, gainDb)
                        persist()
                    },
                    onReset = {
                        eqPreset = EqualizerPreset.FLAT
                        eqGains = List(EQUALIZER_BAND_COUNT) { 0f }
                        player.setEqualizerGains(FloatArray(EQUALIZER_BAND_COUNT))
                        persist()
                    },
                    onDismiss = { showEqualizer = false }
                )
            }

            trackActionsQuery?.let { q ->
                DesktopTrackActionsDialog(
                    query = q,
                    lang = languageSetting,
                    onDismiss = { trackActionsQuery = null }
                )
            }

            if (showLanguageDialog) {
                DesktopLanguageDialog(
                    selected = languageSetting,
                    onSelect = {
                        languageSetting = it
                        persist()
                    },
                    onDismiss = { showLanguageDialog = false }
                )
            }

            legalDocToShow?.let { docType ->
                DesktopLegalDocumentDialog(
                    type = docType,
                    lang = languageSetting,
                    onDismiss = { legalDocToShow = null }
                )
            }

            if (legalAccepted) {
                DesktopUpdateDialog(
                    updateState = updateState,
                    lang = languageSetting,
                    onDismiss = { updateManager.dismiss() },
                    onStartDownload = { release, asset ->
                        updateManager.startDownload(scope, release, asset)
                    },
                    onCancelDownload = { updateManager.cancelDownload() },
                    onInstall = { ready ->
                        val launched = if (ready.isSelfUpdate && ready.extractedAppDir != null) {
                            updateManager.launchSelfUpdate(ready.extractedAppDir)
                        } else {
                            updateManager.launchInstaller(ready.installerFile)
                        }
                        if (launched) {
                            onImmediateClose()
                            exitProcess(0)
                        } else {
                            updateManager.reportError("Failed to launch update")
                        }
                    }
                )
            } else {
                DesktopLegalConsentDialog(
                    lang = languageSetting,
                    onAccept = {
                        legalAccepted = true
                        persist()
                    }
                )
            }
            }
        }
    }
}

@Composable
private fun WindowScope.DesktopTitleBar(
    appIcon: ImageBitmap?,
    isMaximized: Boolean,
    topCornerRadius: Dp,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit
) {
    val topShape = RoundedCornerShape(topStart = topCornerRadius, topEnd = topCornerRadius)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(topShape)
            .background(CardBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val titleContent: @Composable () -> Unit = {
                Row(
                    modifier = Modifier.fillMaxSize().padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MobileAppIcon(appIcon = appIcon, size = 18.dp, cornerRadius = 4.dp)
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = "WebRadioBot",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isMaximized) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = { onToggleMaximize() })
                        }
                ) {
                    titleContent()
                }
            } else {
                WindowDraggableArea(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = { onToggleMaximize() })
                        }
                ) {
                    titleContent()
                }
            }

            WindowCaptionButton(
                icon = Icons.Default.Remove,
                contentDescription = "Minimize",
                hoverBackground = TextPrimary.copy(alpha = 0.08f),
                hoverTint = TextPrimary,
                onClick = onMinimize
            )
            WindowCaptionButton(
                icon = if (isMaximized) Icons.Default.FilterNone else Icons.Default.CropSquare,
                contentDescription = if (isMaximized) "Restore" else "Maximize",
                hoverBackground = TextPrimary.copy(alpha = 0.08f),
                hoverTint = TextPrimary,
                iconSize = if (isMaximized) 13.dp else 15.dp,
                onClick = onToggleMaximize
            )
            WindowCaptionButton(
                icon = Icons.Default.Close,
                contentDescription = "Close",
                hoverBackground = Color(0xFFE81123),
                hoverTint = Color.White,
                onClick = onClose
            )
        }
        HorizontalDivider(color = DividerColor, thickness = 1.dp)
    }
}

@Composable
private fun WindowCaptionButton(
    icon: ImageVector,
    contentDescription: String,
    hoverBackground: Color,
    hoverTint: Color,
    iconSize: Dp = 16.dp,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val bgColor by animateColorAsState(
        targetValue = if (isHovered) hoverBackground else Color.Transparent,
        animationSpec = tween(durationMillis = 120)
    )
    val tintColor by animateColorAsState(
        targetValue = if (isHovered) hoverTint else TextSecondary,
        animationSpec = tween(durationMillis = 120)
    )

    Box(
        modifier = Modifier
            .width(46.dp)
            .fillMaxHeight()
            .hoverable(interactionSource)
            .background(bgColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tintColor,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Renders the exact mobile WebRadioBot adaptive launcher icon (from ic_launcher_background.xml
 * and ic_launcher_foreground.xml) as a crisp vector Canvas, or displays the loaded PNG bitmap.
 */
@Composable
fun MobileAppIcon(
    appIcon: ImageBitmap?,
    size: Dp,
    cornerRadius: Dp,
    modifier: Modifier = Modifier
) {
    if (appIcon != null) {
        Image(
            bitmap = appIcon,
            contentDescription = "WebRadioBot",
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
        )
    } else {
        Canvas(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
        ) {
            drawRect(
                brush = Brush.linearGradient(
                    0f to Color(0xFF121212),
                    0.5f to Color(0xFF1A1215),
                    1f to Color(0xFF350819),
                    start = Offset.Zero,
                    end = Offset(this.size.width, this.size.height)
                )
            )
            val crop = 16f
            val visible = 108f - crop * 2f
            val s = this.size.minDimension / visible
            withTransform({
                translate(-crop * s, -crop * s)
                scale(s, s, Offset.Zero)
            }) {
                val tower = Path().apply {
                    moveTo(54f, 65f)
                    lineTo(50f, 84f)
                    lineTo(58f, 84f)
                    close()
                    moveTo(54f, 54f)
                    cubicTo(56.76f, 54f, 59f, 51.76f, 59f, 49f)
                    cubicTo(59f, 46.24f, 56.76f, 44f, 54f, 44f)
                    cubicTo(51.24f, 44f, 49f, 46.24f, 49f, 49f)
                    cubicTo(49f, 51.76f, 51.24f, 54f, 54f, 54f)
                    close()
                }
                drawPath(tower, color = PrimaryPink)

                val innerWave = Path().apply {
                    moveTo(43f, 40.5f)
                    cubicTo(38.5f, 45.5f, 38.5f, 52.5f, 43f, 57.5f)
                    moveTo(65f, 40.5f)
                    cubicTo(69.5f, 45.5f, 69.5f, 52.5f, 65f, 57.5f)
                }
                drawPath(
                    innerWave,
                    color = LightPink,
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                val outerWave = Path().apply {
                    moveTo(34f, 31.5f)
                    cubicTo(26.5f, 40.5f, 26.5f, 57.5f, 34f, 66.5f)
                    moveTo(74f, 31.5f)
                    cubicTo(81.5f, 40.5f, 81.5f, 57.5f, 74f, 66.5f)
                }
                drawPath(
                    outerWave,
                    color = PrimaryPink,
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

@Composable
private fun DesktopSidebar(
    appIcon: ImageBitmap?,
    activeTab: DesktopTab,
    lang: SharedLanguageSetting,
    onSelectTab: (DesktopTab) -> Unit
) {
    Column(
        modifier = Modifier
            .width(220.dp)
            .fillMaxHeight()
            .background(CardBg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            MobileAppIcon(appIcon = appIcon, size = 38.dp, cornerRadius = 10.dp)
            Spacer(Modifier.width(10.dp))
            Column {
                Text("WebRadioBot", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
                Text("Desktop", fontSize = 11.sp, color = PrimaryPink, fontWeight = FontWeight.Medium)
            }
        }

        Spacer(Modifier.height(10.dp))

        SidebarItem(
            icon = Icons.Default.Radio,
            label = SharedLoc.get(lang, "tab_radio"),
            selected = activeTab == DesktopTab.RADIO,
            onClick = { onSelectTab(DesktopTab.RADIO) }
        )
        SidebarItem(
            icon = if (activeTab == DesktopTab.FAVORITES) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
            label = SharedLoc.get(lang, "tab_favorites"),
            selected = activeTab == DesktopTab.FAVORITES,
            onClick = { onSelectTab(DesktopTab.FAVORITES) }
        )
        SidebarItem(
            icon = Icons.Default.Settings,
            label = SharedLoc.get(lang, "tab_settings"),
            selected = activeTab == DesktopTab.SETTINGS,
            onClick = { onSelectTab(DesktopTab.SETTINGS) }
        )

        Spacer(Modifier.weight(1f))
        Text(
            text = "v${DesktopBuildInfo.VERSION_NAME}",
            fontSize = 11.sp,
            color = TextMuted,
            modifier = Modifier.padding(horizontal = 10.dp)
        )
    }
}

@Composable
private fun SidebarItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val bgColor by animateColorAsState(
        targetValue = when {
            selected -> ActiveCardBg
            isHovered -> TextPrimary.copy(alpha = 0.05f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 160)
    )
    val iconColor by animateColorAsState(
        targetValue = if (selected) PrimaryPink else TextSecondary,
        animationSpec = tween(durationMillis = 160)
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) PrimaryPink else TextPrimary,
        animationSpec = tween(durationMillis = 160)
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .hoverable(interactionSource)
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconColor,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = labelColor,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun RadioListScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    stations: List<SharedStation>,
    favoriteKeys: Set<String>,
    currentStationKey: String?,
    playbackState: SharedPlaybackState,
    isLoading: Boolean,
    loadError: String?,
    offset: Int,
    hasNextPage: Boolean,
    lang: SharedLanguageSetting,
    onPlay: (SharedStation) -> Unit,
    onToggleFavorite: (SharedStation) -> Unit,
    onRefresh: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .weight(1f)
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    SharedLoc.get(lang, "all_stations"),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
                Text(
                    SharedLoc.get(lang, "app_subtitle"),
                    fontSize = 12.sp,
                    color = TextSecondary
                )
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = TextSecondary)
            }
        }

        Spacer(Modifier.height(14.dp))

        // Search input bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SearchBg)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(SharedLoc.get(lang, "search_placeholder"), fontSize = 13.sp, color = TextMuted)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp),
                    cursorBrush = SolidColor(PrimaryPink),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = SharedLoc.get(lang, "clear_search"),
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                isLoading && stations.isEmpty() -> {
                    CircularProgressIndicator(
                        color = PrimaryPink,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                loadError != null && stations.isEmpty() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(loadError, color = TextSecondary, fontSize = 14.sp)
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onRefresh,
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPink, contentColor = Color.White)
                        ) {
                            Text(SharedLoc.get(lang, "retry"))
                        }
                    }
                }

                stations.isEmpty() -> {
                    Text(
                        SharedLoc.get(lang, "nothing_found"),
                        color = TextMuted,
                        fontSize = 14.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 18.dp)
                    ) {
                        items(stations, key = { it.stableKey }) { station ->
                            StationRowCard(
                                station = station,
                                isActive = station.stableKey == currentStationKey,
                                isPlaying = station.stableKey == currentStationKey &&
                                    playbackState == SharedPlaybackState.PLAYING,
                                isFavorite = station.stableKey in favoriteKeys,
                                lang = lang,
                                onClick = { onPlay(station) },
                                onToggleFavorite = { onToggleFavorite(station) }
                            )
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = onPrevPage,
                                    enabled = offset > 0 && !isLoading,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CardBg,
                                        contentColor = TextPrimary,
                                        disabledContainerColor = CardBg.copy(alpha = 0.4f),
                                        disabledContentColor = TextMuted
                                    )
                                ) {
                                    Text(SharedLoc.get(lang, "prev_page"))
                                }
                                Spacer(Modifier.width(16.dp))
                                val pageNum = (offset / RadioBrowserEndpoints.PAGE_SIZE) + 1
                                Text(
                                    text = "$pageNum",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryPink
                                )
                                Spacer(Modifier.width(16.dp))
                                Button(
                                    onClick = onNextPage,
                                    enabled = hasNextPage && !isLoading,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CardBg,
                                        contentColor = TextPrimary,
                                        disabledContainerColor = CardBg.copy(alpha = 0.4f),
                                        disabledContentColor = TextMuted
                                    )
                                ) {
                                    Text(SharedLoc.get(lang, "next_page"))
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun FavoritesScreen(
    favorites: List<SharedStation>,
    currentStationKey: String?,
    playbackState: SharedPlaybackState,
    lang: SharedLanguageSetting,
    onPlay: (SharedStation) -> Unit,
    onToggleFavorite: (SharedStation) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (favorites.isEmpty()) {
                Spacer(Modifier.height(18.dp))
                Text(
                    SharedLoc.get(lang, "tab_favorites"),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(SharedLoc.get(lang, "empty_favorites"), color = TextMuted, fontSize = 14.sp)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(top = 18.dp, bottom = 18.dp)
                ) {
                    item(key = "favorites_header") {
                        Text(
                            SharedLoc.get(lang, "tab_favorites"),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    items(favorites, key = { it.stableKey }) { station ->
                        StationRowCard(
                            station = station,
                            isActive = station.stableKey == currentStationKey,
                            isPlaying = station.stableKey == currentStationKey &&
                                playbackState == SharedPlaybackState.PLAYING,
                            isFavorite = true,
                            lang = lang,
                            onClick = { onPlay(station) },
                            onToggleFavorite = { onToggleFavorite(station) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StationRowCard(
    station: SharedStation,
    isActive: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    lang: SharedLanguageSetting,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val cardBgColor by animateColorAsState(
        targetValue = when {
            isActive -> ActiveCardBg
            isHovered -> SearchBg.copy(alpha = 0.45f)
            else -> CardBg
        },
        animationSpec = tween(durationMillis = 160)
    )
    val borderColor by animateColorAsState(
        targetValue = if (isActive) PrimaryPink.copy(alpha = 0.4f) else TextPrimary.copy(alpha = 0.05f),
        animationSpec = tween(durationMillis = 180)
    )
    val titleColor by animateColorAsState(
        targetValue = if (isActive) PrimaryPink else TextPrimary,
        animationSpec = tween(durationMillis = 180)
    )
    val favScale by animateFloatAsState(
        targetValue = if (isFavorite) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        )
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .hoverable(interactionSource)
            .background(cardBgColor)
            .border(
                width = 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StationArtwork(url = station.favicon, size = 46.dp, cornerRadius = 10.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = station.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isPlaying) {
                    Spacer(Modifier.width(6.dp))
                    DesktopCompactEqualizerAnimation()
                }
            }
            Spacer(Modifier.height(3.dp))
            val tags = station.topTags
            val metaParts = listOfNotNull(station.streamSpec, station.country?.takeIf { it.isNotBlank() }, tags.first)
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" • "),
                    fontSize = 11.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = SharedLoc.get(lang, if (isFavorite) "remove_favorite" else "add_favorite"),
                tint = if (isFavorite) PrimaryPink else TextMuted,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        scaleX = favScale
                        scaleY = favScale
                    }
            )
        }
    }
}

private val DesktopCompactEqAnimTimes = floatArrayOf(0.3f, 0.6f, 0.4f, 0.5f)

@Composable
private fun DesktopCompactEqualizerAnimation(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        val infiniteTransition = rememberInfiniteTransition(label = "desktop_compact_eq")

        for (i in 0 until 4) {
            val ratio by infiniteTransition.animateFloat(
                initialValue = 0.2f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = (500 * DesktopCompactEqAnimTimes[i % DesktopCompactEqAnimTimes.size]).toInt(),
                        easing = FastOutSlowInEasing
                    ),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "desktop_comp_eq_bar_$i"
            )

            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleY = ratio
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(PrimaryPink)
            )
        }
    }
}

@Composable
private fun StationArtwork(url: String?, size: Dp, cornerRadius: Dp, modifier: Modifier = Modifier) {
    val image = rememberRemoteImage(url)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(SearchBg),
        contentAlignment = Alignment.Center
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Default.Radio,
                contentDescription = null,
                tint = PrimaryPink.copy(alpha = 0.7f),
                modifier = Modifier.size(size * 0.45f)
            )
        }
    }
}

@Composable
private fun SettingsScreen(
    themeSetting: SharedThemeSetting,
    languageSetting: SharedLanguageSetting,
    updateState: DesktopUpdateState,
    onThemeChange: (SharedThemeSetting) -> Unit,
    onOpenLanguageDialog: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenLegal: (SharedLegalDocType) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                SharedLoc.get(languageSetting, "tab_settings"),
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary
            )

            // Theme card
            SettingsCard(title = SharedLoc.get(languageSetting, "setting_theme")) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        SharedThemeSetting.DARK to "theme_dark",
                        SharedThemeSetting.LIGHT to "theme_light",
                        SharedThemeSetting.SYSTEM to "theme_system"
                    ).forEach { (theme, key) ->
                        ChoiceChip(
                            label = SharedLoc.get(languageSetting, key),
                            selected = themeSetting == theme,
                            onClick = { onThemeChange(theme) }
                        )
                    }
                }
            }

            // Language selector row (matching Android, opens dialog with all languages)
            val currentLangOption = remember(languageSetting) {
                desktopLanguageOptions.find { it.setting == languageSetting } ?: desktopLanguageOptions.first()
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardBg)
                    .border(1.dp, TextPrimary.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenLanguageDialog)
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(PrimaryPink.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = PrimaryPink,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = SharedLoc.get(languageSetting, "setting_language").uppercase(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryPink,
                    letterSpacing = 1.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = SharedLoc.get(languageSetting, currentLangOption.labelKey),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = SharedLoc.get(languageSetting, "setting_language"),
                    tint = TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Useful Links card
            SettingsCard(title = SharedLoc.get(languageSetting, "socials_heading")) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinkRow("Telegram", "@OFFpolice", WebRadioLinks.TELEGRAM)
                    HorizontalDivider(color = DividerColor)
                    LinkRow("X (Twitter)", "@OFFpolice2077", WebRadioLinks.X_TWITTER)
                    HorizontalDivider(color = DividerColor)
                    LinkRow("Instagram", "@offpolice2077", WebRadioLinks.INSTAGRAM)
                    HorizontalDivider(color = DividerColor)
                    LinkRow("Telegram Mini App", "t.me/Web_radio_bot/app", WebRadioLinks.TELEGRAM_APP)
                    HorizontalDivider(color = DividerColor)
                    LinkRow(SharedLoc.get(languageSetting, "link_dev_api"), "api.radio-browser.info", WebRadioLinks.RADIO_BROWSER_API)
                }
            }

            // Legal card
            SettingsCard(title = SharedLoc.get(languageSetting, "legal_heading")) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenLegal(SharedLegalDocType.PRIVACY_POLICY) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.PrivacyTip, contentDescription = null, tint = PrimaryPink, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(SharedLoc.get(languageSetting, "privacy_policy"), fontSize = 14.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                    }
                    HorizontalDivider(color = DividerColor)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenLegal(SharedLegalDocType.TERMS_OF_USE) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Description, contentDescription = null, tint = PrimaryPink, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(SharedLoc.get(languageSetting, "terms_of_use"), fontSize = 14.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                    }
                }
            }

            // Updates card (GitHub Releases, matching Android)
            SettingsCard(title = SharedLoc.get(languageSetting, "setting_updates")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(PrimaryPink.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdateAlt,
                            contentDescription = null,
                            tint = PrimaryPink,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${SharedLoc.get(languageSetting, "current_version")}: v${DesktopBuildInfo.VERSION_NAME}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                        val statusText = when (updateState) {
                            is DesktopUpdateState.Checking -> SharedLoc.get(languageSetting, "checking_updates")
                            is DesktopUpdateState.UpToDate -> SharedLoc.get(languageSetting, "latest_version_installed")
                            is DesktopUpdateState.UpdateAvailable ->
                                "${SharedLoc.get(languageSetting, "new_version_available")}: ${updateState.newVersion}"
                            is DesktopUpdateState.Downloading -> SharedLoc.get(languageSetting, "downloading_update")
                            is DesktopUpdateState.ReadyToInstall -> SharedLoc.get(languageSetting, "update_downloaded")
                            is DesktopUpdateState.Error -> SharedLoc.get(languageSetting, "update_error")
                            is DesktopUpdateState.Idle -> SharedLoc.get(languageSetting, "check_updates")
                        }
                        Text(
                            text = statusText,
                            fontSize = 12.sp,
                            color = if (updateState is DesktopUpdateState.UpdateAvailable) PrimaryPink else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val isBusy = updateState is DesktopUpdateState.Checking ||
                        updateState is DesktopUpdateState.Downloading
                    Button(
                        onClick = onCheckUpdates,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryPink,
                            contentColor = Color.White,
                            disabledContainerColor = PrimaryPink.copy(alpha = 0.4f),
                            disabledContentColor = Color.White.copy(alpha = 0.7f)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text(
                                text = SharedLoc.get(languageSetting, "check_updates"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // About card
            SettingsCard(title = SharedLoc.get(languageSetting, "about_heading")) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(SharedLoc.get(languageSetting, "about_text"), fontSize = 13.sp, color = TextSecondary, lineHeight = 19.sp)
                    Text(
                        SharedLoc.get(languageSetting, "version_info").format(DesktopBuildInfo.VERSION_NAME),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryPink
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardBg)
            .border(1.dp, TextPrimary.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(title.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PrimaryPink, letterSpacing = 1.sp)
        content()
    }
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) PrimaryPink else SearchBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else TextSecondary
        )
    }
}

@Composable
private fun LinkRow(title: String, subtitle: String, url: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { openSystemBrowser(url) }
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            Text(subtitle, fontSize = 11.sp, color = TextMuted)
        }
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun DesktopPlayerBar(
    station: SharedStation?,
    artist: String?,
    trackTitle: String?,
    playbackState: SharedPlaybackState,
    errorKey: String?,
    isFavorite: Boolean,
    eqEnabled: Boolean,
    volume: Float,
    isMuted: Boolean,
    fftCore: com.offpolice.webradiobot.player.AudioFftCore,
    lang: SharedLanguageSetting,
    onTogglePlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenTrackActions: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onExpand: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(82.dp)
            .background(CardBg)
    ) {
        HorizontalDivider(
            color = DividerColor,
            thickness = 1.dp,
            modifier = Modifier.align(Alignment.TopCenter)
        )
        if (playbackState == SharedPlaybackState.PLAYING) {
            DesktopSpectrumVisualizer(
                isPlaying = true,
                fftCore = fftCore,
                mini = true,
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Artwork + Station/Track info (click to expand full-screen player)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = station != null, onClick = onExpand)
                    .padding(end = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StationArtwork(url = station?.favicon, size = 50.dp, cornerRadius = 10.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = station?.name ?: SharedLoc.get(lang, "select_station"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = when {
                        playbackState == SharedPlaybackState.ERROR && errorKey != null -> SharedLoc.get(lang, errorKey)
                        !artist.isNullOrBlank() && !trackTitle.isNullOrBlank() -> "$artist — $trackTitle"
                        !trackTitle.isNullOrBlank() -> trackTitle
                        playbackState == SharedPlaybackState.BUFFERING -> SharedLoc.get(lang, "buffering")
                        station != null -> SharedLoc.get(lang, "no_track_metadata")
                        else -> SharedLoc.get(lang, "tap_to_play")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = subtitle,
                            fontSize = 12.sp,
                            color = if (playbackState == SharedPlaybackState.ERROR) Color(0xFFFF6B6B) else PrimaryPink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (station != null) {
                            IconButton(onClick = onOpenTrackActions, modifier = Modifier.size(30.dp)) {
                                Icon(
                                    Icons.Default.MoreVert,
                                    contentDescription = SharedLoc.get(lang, "track_actions_title"),
                                    tint = PrimaryPink,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Transport Controls
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onPrev, enabled = station != null) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = SharedLoc.get(lang, "previous_station"), tint = TextPrimary)
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(PrimaryPink)
                        .clickable(enabled = station != null, onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    if (playbackState == SharedPlaybackState.BUFFERING) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                    } else {
                        Icon(
                            imageVector = if (playbackState == SharedPlaybackState.PLAYING) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                IconButton(onClick = onNext, enabled = station != null) {
                    Icon(Icons.Default.SkipNext, contentDescription = SharedLoc.get(lang, "next_station"), tint = TextPrimary)
                }
            }

            Spacer(Modifier.width(12.dp))

            // Right utility controls: Favorite, EQ (icon-only tint when active), Volume
            Row(
                modifier = Modifier.weight(0.9f),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleFavorite, enabled = station != null) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = null,
                        tint = if (isFavorite) PrimaryPink else TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onOpenEq) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = SharedLoc.get(lang, "eq_title"),
                        tint = if (eqEnabled) PrimaryPink else TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onToggleMute) {
                    Icon(
                        imageVector = if (isMuted || volume <= 0.01f) {
                            Icons.AutoMirrored.Filled.VolumeOff
                        } else {
                            Icons.AutoMirrored.Filled.VolumeUp
                        },
                        contentDescription = SharedLoc.get(lang, "mute"),
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Slider(
                    value = if (isMuted) 0f else volume,
                    onValueChange = onVolumeChange,
                    colors = SliderDefaults.colors(
                        thumbColor = PrimaryPink,
                        activeTrackColor = PrimaryPink,
                        inactiveTrackColor = SearchBg
                    ),
                    modifier = Modifier.width(120.dp)
                )
            }
        }
    }
}

@Composable
private fun DesktopFullScreenPlayer(
    station: SharedStation?,
    artist: String?,
    trackTitle: String?,
    playbackState: SharedPlaybackState,
    errorKey: String?,
    isFavorite: Boolean,
    eqEnabled: Boolean,
    volume: Float,
    isMuted: Boolean,
    fftCore: com.offpolice.webradiobot.player.AudioFftCore,
    lang: SharedLanguageSetting,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenTrackActions: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit
) {
    val beatPulse = remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DarkBg, CardBg, DarkBg)
                )
            )
    ) {
        DesktopSpectrumVisualizer(
            isPlaying = playbackState == SharedPlaybackState.PLAYING,
            fftCore = fftCore,
            artworkBeatPulse = beatPulse,
            mini = false,
            modifier = Modifier.fillMaxSize()
        )

        // Top bar: collapse on left, Favorite + EQ directly below on right (matching Android!)
        Row(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(CardBg.copy(alpha = 0.72f))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = SharedLoc.get(lang, "close_fullscreen"), tint = TextPrimary)
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(CardBg.copy(alpha = 0.72f))
                        .clickable(onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = null,
                        tint = if (isFavorite) PrimaryPink else TextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(CardBg.copy(alpha = 0.72f))
                        .clickable(onClick = onOpenEq),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = SharedLoc.get(lang, "eq_title"),
                        tint = if (eqEnabled) PrimaryPink else TextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 580.dp)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            StationArtwork(
                url = station?.favicon,
                size = 240.dp,
                cornerRadius = 28.dp,
                modifier = Modifier.graphicsLayer {
                    val s = 1f + beatPulse.floatValue * 0.045f
                    scaleX = s
                    scaleY = s
                }
            )

            Spacer(Modifier.height(26.dp))

            Text(
                text = station?.name ?: SharedLoc.get(lang, "select_station"),
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(8.dp))

            val trackText = when {
                playbackState == SharedPlaybackState.ERROR && errorKey != null -> SharedLoc.get(lang, errorKey)
                !artist.isNullOrBlank() && !trackTitle.isNullOrBlank() -> "$artist — $trackTitle"
                !trackTitle.isNullOrBlank() -> trackTitle
                playbackState == SharedPlaybackState.BUFFERING -> SharedLoc.get(lang, "buffering")
                else -> SharedLoc.get(lang, "no_track_metadata")
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text(
                    text = trackText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (playbackState == SharedPlaybackState.ERROR) Color(0xFFFF6B6B) else PrimaryPink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                IconButton(onClick = onOpenTrackActions) {
                    Icon(Icons.Default.MoreVert, contentDescription = SharedLoc.get(lang, "track_actions_title"), tint = PrimaryPink)
                }
            }

            Spacer(Modifier.height(28.dp))

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                IconButton(onClick = onPrev, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(34.dp))
                }
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(PrimaryPink)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    if (playbackState == SharedPlaybackState.BUFFERING) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
                    } else {
                        Icon(
                            imageVector = if (playbackState == SharedPlaybackState.PLAYING) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
                IconButton(onClick = onNext, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Default.SkipNext, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(34.dp))
                }
            }

            Spacer(Modifier.height(22.dp))

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.width(280.dp)) {
                IconButton(onClick = onToggleMute) {
                    Icon(
                        imageVector = if (isMuted || volume <= 0.01f) {
                            Icons.AutoMirrored.Filled.VolumeOff
                        } else {
                            Icons.AutoMirrored.Filled.VolumeUp
                        },
                        contentDescription = null,
                        tint = TextSecondary
                    )
                }
                Slider(
                    value = if (isMuted) 0f else volume,
                    onValueChange = onVolumeChange,
                    colors = SliderDefaults.colors(
                        thumbColor = PrimaryPink,
                        activeTrackColor = PrimaryPink,
                        inactiveTrackColor = SearchBg
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
