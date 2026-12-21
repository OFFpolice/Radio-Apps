package com.offpolice.webradiobot.ui

import android.app.Activity
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.offpolice.webradiobot.data.ApiStation
import com.offpolice.webradiobot.data.FavoriteStation
import com.offpolice.webradiobot.data.extractTopThreeTags
import com.offpolice.webradiobot.data.isValidFaviconUrl
import com.offpolice.webradiobot.player.AudioRhythmAnalyzer
import com.offpolice.webradiobot.player.PlaybackState
import com.offpolice.webradiobot.player.RadioPlayerManager
import androidx.compose.ui.graphics.painter.Painter
import com.offpolice.webradiobot.ui.theme.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

// Full screen loaders representing loadingScreen element from user code
@Composable
fun FullScreenLoadingScreen(
    progress: Float,
    statusText: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(24.dp)
        ) {
            // Animated concentric pulsing rings
            Box(
                modifier = Modifier
                    .size(150.dp)
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                LoaderPulseAnimation()
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(PrimaryPink, SecondaryPink),
                                radius = 100f
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Radio,
                        contentDescription = "Radio Logo Icon",
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = "WebRadioBot",
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = PrimaryPink,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = stringLoc("loading_tagline"),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(32.dp))

            // Progress bar
            Box(
                modifier = Modifier
                    .width(200.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(SearchBg)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress)
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(SecondaryPink, LightPink)
                            )
                        )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = statusText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextSecondary,
                letterSpacing = 0.5.sp
            )
        }
    }
}

@Composable
fun LoaderPulseAnimation() {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse_rings")

    val pulseScale1 by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring1_scale"
    )

    val pulseOpacity1 by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring1_opacity"
    )

    val pulseScale2 by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring2_scale"
    )

    val pulseOpacity2 by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring2_opacity"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                // Ring 1
                drawCircle(
                    color = PrimaryPink.copy(alpha = pulseOpacity1),
                    radius = (size.minDimension / 2f) * pulseScale1,
                    style = Stroke(width = 2.dp.toPx())
                )
                // Staggered Ring 2 (outer)
                drawCircle(
                    color = PrimaryPink.copy(alpha = pulseOpacity2 * 0.5f),
                    radius = (size.minDimension / 2f) * pulseScale2 * 1.2f,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
    )
}

// Static pre-allocated duration ratios to prevent garbage collection spikes during animation
private val EqAnimTimes = floatArrayOf(0.4f, 0.7f, 0.5f, 0.9f, 0.3f, 0.6f, 0.5f)
private val CompactEqAnimTimes = floatArrayOf(0.3f, 0.6f, 0.4f, 0.5f)

// Dancing Equalizer bar animations
@Composable
fun EqualizerAnimation(modifier: Modifier = Modifier, count: Int = 7) {
    Row(
        modifier = modifier.height(28.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        val infiniteTransition = rememberInfiniteTransition(label = "equalizer_pulse")

        for (i in 0 until count) {
            val ratio by infiniteTransition.animateFloat(
                initialValue = 0.2f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = (1000 * EqAnimTimes[i % EqAnimTimes.size]).toInt(),
                        easing = FastOutSlowInEasing
                    ),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "eq_bar_$i"
            )

            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleY = ratio
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(SecondaryPink, LightPink)
                        )
                    )
            )
        }
    }
}

// Compact persistent track bar inside the list
@Composable
fun CompactEqualizerAnimation(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        val infiniteTransition = rememberInfiniteTransition(label = "compact_eq")

        for (i in 0 until 4) {
            val ratio by infiniteTransition.animateFloat(
                initialValue = 0.2f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = (500 * CompactEqAnimTimes[i % CompactEqAnimTimes.size]).toInt(),
                        easing = FastOutSlowInEasing
                    ),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "comp_eq_bar_$i"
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

// Scroll to top button which animates visibility with bouncy scale animation
@Composable
fun ScrollToTopButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        ) + fadeIn(animationSpec = tween(250)),
        exit = scaleOut(animationSpec = tween(200)) + fadeOut(animationSpec = tween(200)),
        modifier = modifier
    ) {
        FloatingActionButton(
            onClick = onClick,
            containerColor = SecondaryPink,
            contentColor = Color.White,
            shape = CircleShape,
            modifier = Modifier
                .size(48.dp)
                .testTag("scroll_to_top")
        ) {
            Icon(
                imageVector = Icons.Default.ArrowUpward,
                contentDescription = "Scroll to top icon",
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

// Main Top App bar
@Composable
fun AppHeader(
    activeTab: AppTab,
    viewModel: RadioViewModel,
    modifier: Modifier = Modifier
) {
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    AppHeader(
        activeTab = activeTab,
        searchQuery = searchQuery,
        onSearchChange = { viewModel.updateSearchQuery(it) },
        onSearchSubmit = { viewModel.submitSearch(it) },
        isSearchVisible = activeTab == AppTab.RADIO,
        modifier = modifier
    )
}

@Composable
fun AppHeader(
    activeTab: AppTab,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onSearchSubmit: (String) -> Unit,
    isSearchVisible: Boolean,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var localText by remember(searchQuery) { mutableStateOf(searchQuery) }

    val title = when (activeTab) {
        AppTab.RADIO -> "WebRadioBot"
        AppTab.FAVORITES -> stringLoc("tab_favorites")
        AppTab.SETTINGS -> stringLoc("tab_settings")
    }

    Column(
        modifier = modifier
            .background(CardBg)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryPink,
                    textAlign = TextAlign.Center
                )
            }

            if (isSearchVisible) {
                Spacer(modifier = Modifier.height(8.dp))
                var isFocused by remember { mutableStateOf(false) }
                val borderColor = PrimaryPink
                val borderWidth = 1.5.dp

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(SearchBg)
                        .border(borderWidth, borderColor, RoundedCornerShape(26.dp))
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            onSearchSubmit(localText)
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search Icon",
                            tint = if (isFocused) PrimaryPink else TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    BasicTextField2_Placeholder(
                        value = localText,
                        onValueChange = {
                            localText = it
                            onSearchChange(it)
                        },
                        onSearch = {
                            focusManager.clearFocus()
                            onSearchSubmit(localText)
                        },
                        placeholderText = stringLoc("search_placeholder"),
                        onFocusChanged = { isFocused = it },
                        modifier = Modifier.weight(1f)
                    )

                    if (localText.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                localText = ""
                                onSearchChange("")
                                onSearchSubmit("")
                                focusManager.clearFocus()
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear Search",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
        HorizontalDivider(thickness = 1.dp, color = DividerColor)
    }
}

// Quick fallback basic textfield placeholder implementation with ImeAction.Search
@Composable
fun BasicTextField2_Placeholder(
    value: String,
    onValueChange: (String) -> Unit,
    onSearch: () -> Unit,
    placeholderText: String,
    onFocusChanged: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) {
            Text(
                text = placeholderText,
                color = TextSecondary,
                fontSize = 16.sp
            )
        }
        androidx.compose.foundation.text.BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = TextPrimary,
                fontSize = 16.sp
            ),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Search,
                keyboardType = KeyboardType.Text
            ),
            keyboardActions = KeyboardActions(
                onSearch = {
                    onSearch()
                }
            ),
            cursorBrush = SolidColor(PrimaryPink),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focusState ->
                    onFocusChanged?.invoke(focusState.isFocused)
                }
                .testTag("search_input")
        )
    }
}

// Section title mimicking .section-title class
@Composable
fun SectionHeader(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "Section Head Icon",
            tint = SecondaryPink,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title.uppercase(),
            fontWeight = FontWeight.SemiBold,
            color = TextSecondary,
            fontSize = 14.sp,
            letterSpacing = 0.5.sp
        )
    }
}

// Pre-allocated static shapes, brushes, and modifiers to eliminate runtime allocations during scrolling
private val StationCardShape = RoundedCornerShape(16.dp)
private val StationCoverShape = RoundedCornerShape(12.dp)
private val TagChipShape = RoundedCornerShape(12.dp)

private val InactiveBorderColor = Color(0x0AFFFFFF)
private val ActiveBorderBrush = Brush.linearGradient(
    listOf(PrimaryPink.copy(alpha = 0.7f), SecondaryPink.copy(alpha = 0.35f))
)
private val InactiveBorderStroke = BorderStroke(1.dp, InactiveBorderColor)
private val ActiveBorderStroke = BorderStroke(1.dp, ActiveBorderBrush)
private val ActiveTagBg = Color(0xFF3A2A33)
private val ActiveTagTextColor = Color(0xFFE0B0C0)

// Pre-allocated static modifiers (eliminates modifier chain recreation per recomposition)
private val StationCardOuterModifier = Modifier
    .fillMaxWidth()
    .padding(vertical = 4.dp)
private val StationCardInnerPaddingModifier = Modifier
    .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 12.dp)
private val StationCoverBoxModifier = Modifier
    .size(52.dp)
    .clip(StationCoverShape)
private val StationFallbackIconModifier = Modifier.size(28.dp)
private val StationFavButtonBaseModifier = Modifier
    .size(36.dp)
    .clip(CircleShape)
private val StationFavIconModifier = Modifier.size(22.dp)
private val RowSpacerWidth12 = Modifier.width(12.dp)
private val RowSpacerWidth8 = Modifier.width(8.dp)
private val RowSpacerWidth6 = Modifier.width(6.dp)
private val ColSpacerHeight4 = Modifier.height(4.dp)
private val TagChipPaddingModifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)

// Station list item layout with high-fidelity visuals and 60/120fps scrolling optimization
@Composable
fun StationCard(
    name: String,
    faviconUrl: String?,
    tag1: String?,
    tag2: String?,
    tag3: String?,
    urlResolved: String,
    isActive: Boolean,
    isFavorite: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false
) {
    val cardBackground = if (isActive) ActiveCardBg else CardBg

    Row(
        modifier = modifier
            .then(StationCardOuterModifier)
            .background(cardBackground, StationCardShape)
            .then(
                if (isActive) Modifier.border(ActiveBorderStroke, StationCardShape) else Modifier
            )
            .clip(StationCardShape)
            .clickable(onClick = onSelect)
            .then(StationCardInnerPaddingModifier)
            .testTag("station_card_${urlResolved.hashCode()}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Cover Art Container
        Box(
            modifier = StationCoverBoxModifier.background(SearchBg),
            contentAlignment = Alignment.Center
        ) {
            val hasValidFavicon = remember(faviconUrl) { isValidFaviconUrl(faviconUrl) }
            if (hasValidFavicon) {
                val context = LocalContext.current
                val imageRequest = remember(faviconUrl) {
                    ImageRequest.Builder(context.applicationContext)
                        .data(faviconUrl)
                        .size(120)
                        .precision(Precision.INEXACT)
                        .allowHardware(true)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = imageRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Radio,
                    contentDescription = null,
                    tint = SecondaryPink,
                    modifier = StationFallbackIconModifier
                )
            }
        }

        Spacer(modifier = RowSpacerWidth12)

        // Station Details Info
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name.ifEmpty { "Radio" },
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isActive && isPlaying) {
                    Spacer(modifier = RowSpacerWidth6)
                    CompactEqualizerAnimation()
                }
            }

            Spacer(modifier = ColSpacerHeight4)

            // Badges / Tags row (Fast direct evaluation without collection allocation)
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (tag1 != null) {
                    TagChip(text = tag1, isActive = isActive)
                    if (tag2 != null) {
                        TagChip(text = tag2, isActive = isActive)
                        if (tag3 != null) {
                            TagChip(text = tag3, isActive = isActive)
                        }
                    }
                } else {
                    TagChip(text = "radio", isActive = isActive)
                }
            }
        }

        Spacer(modifier = RowSpacerWidth8)

        // Favorite Toggle button
        Box(
            modifier = StationFavButtonBaseModifier
                .clickable(onClick = onToggleFavorite)
                .testTag("fav_btn_${urlResolved.hashCode()}"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
                tint = if (isFavorite) PrimaryPink else TextSecondary,
                modifier = StationFavIconModifier
            )
        }
    }
}

// Backwards-compatible overload taking raw tags string
@Composable
fun StationCard(
    name: String,
    faviconUrl: String?,
    tags: String?,
    urlResolved: String,
    isActive: Boolean,
    isFavorite: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false
) {
    val (t1, t2, t3) = remember(tags) { extractTopThreeTags(tags) }
    StationCard(
        name = name,
        faviconUrl = faviconUrl,
        tag1 = t1,
        tag2 = t2,
        tag3 = t3,
        urlResolved = urlResolved,
        isActive = isActive,
        isFavorite = isFavorite,
        onSelect = onSelect,
        onToggleFavorite = onToggleFavorite,
        modifier = modifier,
        isPlaying = isPlaying
    )
}

@Composable
fun StationCard(
    station: ApiStation,
    isActive: Boolean,
    isFavorite: Boolean,
    isPlaying: Boolean,
    onSelect: (ApiStation) -> Unit,
    onToggleFavorite: (ApiStation) -> Unit,
    modifier: Modifier = Modifier
) {
    val (tag1, tag2, tag3) = station.topTags
    val handleSelect = remember(station.url_resolved, onSelect) {
        { onSelect(station) }
    }
    val handleToggleFav = remember(station.url_resolved, onToggleFavorite) {
        { onToggleFavorite(station) }
    }
    StationCard(
        name = station.name,
        faviconUrl = station.favicon,
        tag1 = tag1,
        tag2 = tag2,
        tag3 = tag3,
        urlResolved = station.url_resolved,
        isActive = isActive,
        isFavorite = isFavorite,
        onSelect = handleSelect,
        onToggleFavorite = handleToggleFav,
        modifier = modifier,
        isPlaying = isPlaying
    )
}

@Composable
fun StationCard(
    station: FavoriteStation,
    isActive: Boolean,
    isFavorite: Boolean,
    isPlaying: Boolean,
    onSelect: (FavoriteStation) -> Unit,
    onToggleFavorite: (FavoriteStation) -> Unit,
    modifier: Modifier = Modifier
) {
    val (tag1, tag2, tag3) = station.topTags
    val handleSelect = remember(station.urlResolved, onSelect) {
        { onSelect(station) }
    }
    val handleToggleFav = remember(station.urlResolved, onToggleFavorite) {
        { onToggleFavorite(station) }
    }
    StationCard(
        name = station.name,
        faviconUrl = station.favicon,
        tag1 = tag1,
        tag2 = tag2,
        tag3 = tag3,
        urlResolved = station.urlResolved,
        isActive = isActive,
        isFavorite = isFavorite,
        onSelect = handleSelect,
        onToggleFavorite = handleToggleFav,
        modifier = modifier,
        isPlaying = isPlaying
    )
}

@Composable
fun TagChip(text: String, isActive: Boolean) {
    Text(
        text = text,
        color = if (isActive) ActiveTagTextColor else TextSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        modifier = Modifier
            .background(
                color = if (isActive) ActiveTagBg else SearchBg,
                shape = TagChipShape
            )
            .then(TagChipPaddingModifier)
    )
}

// Universal Persistent Player control block at the bottom of the Screen
@Composable
fun PlayerBar(
    playerManager: RadioPlayerManager,
    onPlayToggle: () -> Unit,
    onOpenFullScreen: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentName by playerManager.currentName.collectAsStateWithLifecycle()
    val currentArtist by playerManager.currentArtist.collectAsStateWithLifecycle()
    val currentTrackTitle by playerManager.currentTrackTitle.collectAsStateWithLifecycle()
    val currentFavicon by playerManager.currentFavicon.collectAsStateWithLifecycle()
    val playbackState by playerManager.playbackState.collectAsStateWithLifecycle()

    PlayerBar(
        currentName = currentName,
        currentArtist = currentArtist,
        currentTrackTitle = currentTrackTitle,
        currentFavicon = currentFavicon,
        playbackState = playbackState,
        onPlayToggle = onPlayToggle,
        onOpenFullScreen = onOpenFullScreen,
        audioAnalyzer = playerManager.audioAnalyzer,
        modifier = modifier
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerBar(
    currentName: String?,
    currentArtist: String? = null,
    currentTrackTitle: String? = null,
    currentFavicon: String? = null,
    playbackState: PlaybackState,
    onPlayToggle: () -> Unit,
    onOpenFullScreen: () -> Unit = {},
    audioAnalyzer: AudioRhythmAnalyzer? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(CardBg)
            .clipToBounds()
            .clickable(onClick = onOpenFullScreen)
            .testTag("player_bar")
    ) {
        MiniPlayerBackgroundVisualizer(
            playbackState = playbackState,
            audioAnalyzer = audioAnalyzer,
            modifier = Modifier.matchParentSize()
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
        // Large Play Button
        Button(
            onClick = onPlayToggle,
            colors = ButtonDefaults.buttonColors(
                containerColor = SecondaryPink,
                contentColor = Color.White
            ),
            shape = CircleShape,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .size(42.dp)
                .testTag("play_toggle_btn")
        ) {
            val icon = when (playbackState) {
                PlaybackState.PLAYING -> Icons.Default.Pause
                else -> Icons.Default.PlayArrow
            }
            Icon(
                imageVector = icon,
                contentDescription = "Play Control Toggle",
                modifier = Modifier.size(24.dp)
            )
        }

        // Running track name (station name on top, artist + track title below)
        Column(
            modifier = Modifier
                .weight(1f)
                .testTag("playing_station_info"),
            verticalArrangement = Arrangement.Center
        ) {
            val stationNameText = currentName ?: stringLoc("select_station")
            val trackInfoText = when {
                !currentArtist.isNullOrBlank() && !currentTrackTitle.isNullOrBlank() -> "${currentArtist} — ${currentTrackTitle}"
                !currentTrackTitle.isNullOrBlank() -> currentTrackTitle
                !currentArtist.isNullOrBlank() -> currentArtist
                else -> null
            }

            Text(
                text = stationNameText,
                modifier = Modifier
                    .basicMarquee()
                    .testTag("playing_station_title"),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = TextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (!trackInfoText.isNullOrBlank()) {
                Text(
                    text = trackInfoText,
                    modifier = Modifier
                        .basicMarquee()
                        .testTag("playing_track_info"),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = PrimaryPink
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Status Area Indicator
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.wrapContentWidth()
        ) {
            val statusColor = when (playbackState) {
                PlaybackState.PLAYING -> Color(0xFF4CAF50) // Green
                PlaybackState.BUFFERING -> LightPink
                PlaybackState.PAUSED -> Color(0xFFFFA000) // Orange
                PlaybackState.ERROR -> Color(0xFFF44336) // Red
                PlaybackState.IDLE -> TextSecondary
            }

            val statusText = when (playbackState) {
                PlaybackState.PLAYING -> stringLoc("playing")
                PlaybackState.BUFFERING -> stringLoc("buffering")
                PlaybackState.PAUSED -> stringLoc("paused")
                PlaybackState.ERROR -> stringLoc("error")
                PlaybackState.IDLE -> stringLoc("idle")
            }

            val statusIcon = when (playbackState) {
                PlaybackState.PLAYING -> Icons.AutoMirrored.Filled.VolumeUp
                PlaybackState.BUFFERING -> Icons.Default.Sync
                PlaybackState.PAUSED -> Icons.Default.PauseCircle
                PlaybackState.ERROR -> Icons.Default.Error
                PlaybackState.IDLE -> Icons.Default.Circle
            }

            Icon(
                imageVector = statusIcon,
                contentDescription = "Status indicator",
                tint = statusColor,
                modifier = Modifier.size(16.dp)
            )

            Text(
                text = statusText,
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            Icon(
                imageVector = Icons.Default.KeyboardArrowUp,
                contentDescription = "Expand Player",
                tint = TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }
        }
    }
}

// Tab Switching Bottom bar
@Composable
fun AppBottomNav(
    activeTab: AppTab,
    onTabSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(
        containerColor = CardBg,
        contentColor = TextSecondary,
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier.testTag("bottom_nav")
    ) {
        NavigationBarItem(
            selected = activeTab == AppTab.RADIO,
            onClick = { onTabSelect(AppTab.RADIO) },
            icon = {
                Icon(
                    imageVector = if (activeTab == AppTab.RADIO) Icons.Filled.Radio else Icons.Outlined.Radio,
                    contentDescription = "Radio Tab icon"
                )
            },
            label = { Text(stringLoc("tab_radio")) },
            alwaysShowLabel = true,
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = PrimaryPink,
                selectedTextColor = PrimaryPink,
                unselectedIconColor = TextSecondary,
                unselectedTextColor = TextSecondary,
                indicatorColor = PrimaryPink.copy(alpha = 0.1f)
            ),
            modifier = Modifier.testTag("nav_item_radio")
        )

        NavigationBarItem(
            selected = activeTab == AppTab.FAVORITES,
            onClick = { onTabSelect(AppTab.FAVORITES) },
            icon = {
                Icon(
                    imageVector = if (activeTab == AppTab.FAVORITES) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "Favorites Tab icon"
                )
            },
            label = { Text(stringLoc("tab_favorites")) },
            alwaysShowLabel = true,
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = PrimaryPink,
                selectedTextColor = PrimaryPink,
                unselectedIconColor = TextSecondary,
                unselectedTextColor = TextSecondary,
                indicatorColor = PrimaryPink.copy(alpha = 0.1f)
            ),
            modifier = Modifier.testTag("nav_item_favorites")
        )

        NavigationBarItem(
            selected = activeTab == AppTab.SETTINGS,
            onClick = { onTabSelect(AppTab.SETTINGS) },
            icon = {
                Icon(
                    imageVector = if (activeTab == AppTab.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                    contentDescription = "Settings Tab icon"
                )
            },
            label = { Text(stringLoc("tab_settings")) },
            alwaysShowLabel = true,
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = PrimaryPink,
                selectedTextColor = PrimaryPink,
                unselectedIconColor = TextSecondary,
                unselectedTextColor = TextSecondary,
                indicatorColor = PrimaryPink.copy(alpha = 0.1f)
            ),
            modifier = Modifier.testTag("nav_item_settings")
        )
    }
}

// Clean Empty Layout
@Composable
fun EmptyPlaceholder(message: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "Empty list icon",
            tint = TextMuted,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = message,
            color = TextSecondary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
    }
}

// Individual Tab Views
@Composable
fun RadioTab(
    stations: List<ApiStation>,
    favoriteUrls: Set<String>,
    activeUrl: String?,
    playbackState: PlaybackState,
    isLoading: Boolean,
    hasMore: Boolean,
    onStationSelect: (ApiStation) -> Unit,
    onToggleFavorite: (ApiStation) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    searchQuery: String = ""
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { isScrolling ->
                if (isScrolling) {
                    focusManager.clearFocus(force = false)
                }
            }
    }

    LaunchedEffect(searchQuery) {
        if (listState.firstVisibleItemIndex > 0) {
            listState.scrollToItem(0)
        }
    }

    // Infinite scroll detection - trigger when user is near bottom
    val shouldLoadMore by remember {
        derivedStateOf {
            val totalItemsCount = listState.layoutInfo.totalItemsCount
            val lastVisibleItemIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItemsCount > 0 && lastVisibleItemIndex >= (totalItemsCount - 5)
        }
    }

    LaunchedEffect(shouldLoadMore, isLoading, stations.size) {
        if (shouldLoadMore && !isLoading && hasMore) {
            onLoadMore()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "header_all_stations", contentType = "header") {
                SectionHeader(title = stringLoc("all_stations"), icon = Icons.Default.Radio)
            }

            if (stations.isEmpty() && !isLoading) {
                item(key = "placeholder_empty", contentType = "placeholder") {
                    EmptyPlaceholder(
                        message = stringLoc("nothing_found"),
                        icon = Icons.Default.SearchOff
                    )
                }
            } else {
                items(
                    items = stations,
                    key = { it.stationuuid?.ifBlank { null } ?: it.url_resolved },
                    contentType = { "station" }
                ) { station ->
                    val isActive = activeUrl == station.url_resolved
                    val isFav = favoriteUrls.contains(station.url_resolved)
                    val isStationPlaying = isActive && (playbackState == PlaybackState.PLAYING)

                    StationCard(
                        station = station,
                        isActive = isActive,
                        isFavorite = isFav,
                        isPlaying = isStationPlaying,
                        onSelect = onStationSelect,
                        onToggleFavorite = onToggleFavorite
                    )
                }

                if (isLoading) {
                    item(key = "loading_more", contentType = "loading") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                color = PrimaryPink,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }

        // Scroll to Top FAB Button overlay
        val isScrollBtnVisible by remember {
            derivedStateOf { listState.firstVisibleItemIndex > 4 }
        }

        ScrollToTopButton(
            visible = isScrollBtnVisible,
            onClick = {
                scope.launch { listState.animateScrollToItem(0) }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 20.dp, end = 20.dp)
        )
    }
}

// ViewModel-scoped RadioTab: collects its own state internally to prevent top-level recomposition
@Composable
fun RadioTab(
    viewModel: RadioViewModel,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val stations by viewModel.stations.collectAsStateWithLifecycle()
    val favoriteUrls by viewModel.favoriteUrls.collectAsStateWithLifecycle()
    val activeUrl by viewModel.playerManager.currentUrl.collectAsStateWithLifecycle()
    val playbackState by viewModel.playerManager.playbackState.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val hasMore by viewModel.hasMore.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()

    val onStationSelect: (ApiStation) -> Unit = remember(viewModel) {
        { station -> viewModel.selectStation(station.url_resolved, station.name, station.favicon) }
    }
    val onToggleFavorite: (ApiStation) -> Unit = remember(viewModel) {
        { station -> viewModel.toggleFavorite(station.url_resolved, station.name, station.favicon, station.tags) }
    }
    val onLoadMore: () -> Unit = remember(viewModel) {
        { viewModel.fetchStations(reset = false) }
    }

    val focusManager = LocalFocusManager.current
    if (searchQuery.isNotEmpty()) {
        androidx.activity.compose.BackHandler {
            focusManager.clearFocus()
            viewModel.clearSearch()
        }
    }

    RadioTab(
        stations = stations,
        favoriteUrls = favoriteUrls,
        activeUrl = activeUrl,
        playbackState = playbackState,
        isLoading = isLoading,
        hasMore = hasMore,
        onStationSelect = onStationSelect,
        onToggleFavorite = onToggleFavorite,
        onLoadMore = onLoadMore,
        modifier = modifier,
        listState = listState,
        searchQuery = searchQuery
    )
}

// Backwards-compatible overload taking favorites List directly
@Composable
fun RadioTab(
    stations: List<ApiStation>,
    favorites: List<FavoriteStation>,
    activeUrl: String?,
    playbackState: PlaybackState,
    isLoading: Boolean,
    hasMore: Boolean,
    onStationSelect: (ApiStation) -> Unit,
    onToggleFavorite: (ApiStation) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    searchQuery: String = ""
) {
    val favoriteUrls = remember(favorites) {
        favorites.mapTo(HashSet(favorites.size)) { it.urlResolved }
    }
    RadioTab(
        stations = stations,
        favoriteUrls = favoriteUrls,
        activeUrl = activeUrl,
        playbackState = playbackState,
        isLoading = isLoading,
        hasMore = hasMore,
        onStationSelect = onStationSelect,
        onToggleFavorite = onToggleFavorite,
        onLoadMore = onLoadMore,
        modifier = modifier,
        listState = listState,
        searchQuery = searchQuery
    )
}

// ViewModel-scoped FavoritesTab: collects its own state internally
@Composable
fun FavoritesTab(
    viewModel: RadioViewModel,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val activeUrl by viewModel.playerManager.currentUrl.collectAsStateWithLifecycle()
    val playbackState by viewModel.playerManager.playbackState.collectAsStateWithLifecycle()

    val onStationSelect: (FavoriteStation) -> Unit = remember(viewModel) {
        { station -> viewModel.selectStation(station.urlResolved, station.name, station.favicon) }
    }
    val onToggleFavorite: (FavoriteStation) -> Unit = remember(viewModel) {
        { station -> viewModel.toggleFavorite(station.urlResolved, station.name, station.favicon, station.tags) }
    }

    FavoritesTab(
        favorites = favorites,
        activeUrl = activeUrl,
        playbackState = playbackState,
        onStationSelect = onStationSelect,
        onToggleFavorite = onToggleFavorite,
        modifier = modifier,
        listState = listState
    )
}

@Composable
fun FavoritesTab(
    favorites: List<FavoriteStation>,
    activeUrl: String?,
    playbackState: PlaybackState,
    onStationSelect: (FavoriteStation) -> Unit,
    onToggleFavorite: (FavoriteStation) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { isScrolling ->
                if (isScrolling) {
                    focusManager.clearFocus(force = false)
                }
            }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (favorites.isEmpty()) {
            EmptyPlaceholder(
                message = stringLoc("empty_favorites"),
                icon = Icons.Outlined.FavoriteBorder
            )
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = favorites,
                    key = { it.urlResolved },
                    contentType = { "station" }
                ) { station ->
                    val isActive = activeUrl == station.urlResolved
                    val isStationPlaying = isActive && (playbackState == PlaybackState.PLAYING)

                    StationCard(
                        station = station,
                        isActive = isActive,
                        isFavorite = true,
                        isPlaying = isStationPlaying,
                        onSelect = onStationSelect,
                        onToggleFavorite = onToggleFavorite
                    )
                }
            }

            // Scroll to Top FAB Button overlay
            val isScrollBtnVisible by remember {
                derivedStateOf { listState.firstVisibleItemIndex > 4 }
            }

            ScrollToTopButton(
                visible = isScrollBtnVisible,
                onClick = {
                    scope.launch { listState.animateScrollToItem(0) }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 20.dp, end = 20.dp)
            )
        }
    }
}

@Composable
fun <T> SettingsOptionCard(
    title: String,
    options: List<Triple<T, String, String?>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardBg)
            .border(1.dp, TextPrimary.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = PrimaryPink,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        options.forEach { (option, label, subtitle) ->
            val isSelected = option == selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) PrimaryPink.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { onSelect(option) }
                    .padding(vertical = 12.dp, horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = isSelected,
                    onClick = { onSelect(option) },
                    colors = RadioButtonDefaults.colors(
                        selectedColor = PrimaryPink,
                        unselectedColor = TextSecondary
                    )
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = TextPrimary
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LanguageSelectorRow(
    selected: AppLanguageSetting,
    options: List<Triple<AppLanguageSetting, String, String?>>,
    onClick: () -> Unit
) {
    val currentOption = options.find { it.first == selected }
    val currentLabel = currentOption?.let { stringLoc(it.second) } ?: ""

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardBg)
            .border(1.dp, TextPrimary.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = stringLoc("setting_language"),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = PrimaryPink
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = currentLabel,
                fontSize = 14.sp,
                color = TextSecondary
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open language selection screen",
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun LanguageScreen(
    selected: AppLanguageSetting,
    options: List<Triple<AppLanguageSetting, String, String?>>,
    onSelect: (AppLanguageSetting) -> Unit,
    onBack: () -> Unit
) {
    BackHandler {
        onBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Custom Header Bar matching Android standards & screenshot
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardBg)
                .statusBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = PrimaryPink,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable { onBack() }
                        .testTag("language_back_button")
                )
                Text(
                    text = stringLoc("setting_language"),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryPink,
                    textAlign = TextAlign.Center
                )
            }
            HorizontalDivider(thickness = 1.dp, color = DividerColor)
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(CardBg)
                        .border(1.dp, TextPrimary.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                        .padding(8.dp)
                ) {
                    options.forEach { (option, labelKey, hintKey) ->
                        val isSelected = option == selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) PrimaryPink.copy(alpha = 0.12f) else Color.Transparent)
                                .clickable { onSelect(option) }
                                .padding(vertical = 16.dp, horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { onSelect(option) },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = PrimaryPink,
                                    unselectedColor = TextSecondary
                                ),
                                modifier = Modifier.testTag("radio_lang_${option.name}")
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringLoc(labelKey),
                                    fontSize = 16.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = TextPrimary
                                )
                                if (hintKey != null) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringLoc(hintKey),
                                        fontSize = 12.sp,
                                        color = TextMuted
                                    )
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
fun SocialLinkRow(
    title: String,
    handle: String,
    icon: ImageVector,
    url: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(PrimaryPink.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = PrimaryPink,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Text(
                text = handle,
                fontSize = 12.sp,
                color = TextSecondary
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.Launch,
            contentDescription = "Open Link",
            tint = TextMuted,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
fun SettingsTab(
    viewModel: RadioViewModel,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val themeSetting by viewModel.themeSetting.collectAsStateWithLifecycle()
    val languageSetting by viewModel.languageSetting.collectAsStateWithLifecycle()
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    var activeLegalDoc by remember { mutableStateOf<LegalDocumentType?>(null) }

    val languageOptions = remember {
        listOf(
            Triple(AppLanguageSetting.AUTO, "language_auto", "language_default_hint"),
            Triple(AppLanguageSetting.EN, "language_en", null),
            Triple(AppLanguageSetting.RU, "language_ru", null),
            Triple(AppLanguageSetting.UK, "language_uk", null),
            Triple(AppLanguageSetting.JA, "language_ja", null),
            Triple(AppLanguageSetting.KO, "language_ko", null),
            Triple(AppLanguageSetting.ZH_CN, "language_zh_cn", null),
            Triple(AppLanguageSetting.ZH_TW, "language_zh_tw", null)
        )
    }

    val themeOptions = remember {
        listOf(
            Triple(AppThemeSetting.SYSTEM, "theme_system", "theme_default_hint"),
            Triple(AppThemeSetting.LIGHT, "theme_light", null),
            Triple(AppThemeSetting.DARK, "theme_dark", null)
        )
    }

    val currentLang = LocalLanguageSetting.current
    val localizedThemeOptions = remember(themeOptions, currentLang) {
        themeOptions.map { (opt, labelKey, hintKey) ->
            Triple(opt, Loc.get(labelKey, currentLang), hintKey?.let { Loc.get(it, currentLang) })
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // Language settings
        item(key = "settings_language", contentType = "settings_item") {
            LanguageSelectorRow(
                selected = languageSetting,
                options = languageOptions,
                onClick = { viewModel.showLanguageScreen(true) }
            )
        }

        // Theme settings
        item(key = "settings_theme", contentType = "settings_item") {
            SettingsOptionCard(
                title = stringLoc("setting_theme"),
                options = localizedThemeOptions,
                selected = themeSetting,
                onSelect = { viewModel.setThemeSetting(it) }
            )
        }

        // GitHub Updates button
        item(key = "settings_updates", contentType = "settings_item") {
            val updateState by viewModel.updateState.collectAsStateWithLifecycle()
            SettingsUpdateSection(
                updateState = updateState,
                onCheckForUpdates = { viewModel.checkForUpdates(isManual = true) }
            )
        }

        // Legal documents (Privacy Policy & Terms of Use)
        item(key = "settings_legal", contentType = "settings_item") {
            SettingsLegalCard(
                onOpenPrivacyPolicy = { activeLegalDoc = LegalDocumentType.PRIVACY_POLICY },
                onOpenTermsOfUse = { activeLegalDoc = LegalDocumentType.TERMS_OF_USE }
            )
        }

        // About section
        item(key = "settings_about", contentType = "settings_item") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardBg)
                    .border(1.dp, TextPrimary.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Large About Icon Header
                Icon(
                    imageVector = Icons.Default.Radio,
                    contentDescription = null,
                    tint = SecondaryPink,
                    modifier = Modifier
                        .size(56.dp)
                        .padding(bottom = 8.dp)
                )

                Text(
                    text = "WebRadioBot",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringLoc("about_text"),
                    color = TextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Follow Author title
                Text(
                    text = stringLoc("socials_heading").uppercase(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryPink,
                    letterSpacing = 1.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )

                // Social platforms list
                SocialLinkRow(
                    title = "Telegram",
                    handle = "@OFFpolice",
                    icon = SocialIcons.Telegram,
                    url = "https://t.me/OFFpolice"
                ) {
                    uriHandler.openUri("https://t.me/OFFpolice")
                }

                SocialLinkRow(
                    title = "X (Twitter)",
                    handle = "@OFFpolice2077",
                    icon = SocialIcons.X,
                    url = "https://x.com/OFFpolice2077"
                ) {
                    uriHandler.openUri("https://x.com/OFFpolice2077")
                }

                SocialLinkRow(
                    title = "Instagram",
                    handle = "@offpolice2077",
                    icon = SocialIcons.Instagram,
                    url = "https://www.instagram.com/offpolice2077"
                ) {
                    uriHandler.openUri("https://www.instagram.com/offpolice2077")
                }

                SocialLinkRow(
                    title = "WebRadioBot",
                    handle = "t.me/Web_radio_bot/app",
                    icon = SocialIcons.Telegram,
                    url = "https://t.me/Web_radio_bot/app"
                ) {
                    uriHandler.openUri("https://t.me/Web_radio_bot/app")
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Dev API URL element
                Text(
                    text = stringLoc("link_dev_api"),
                    color = PrimaryPink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { uriHandler.openUri("https://api.radio-browser.info/") }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                val versionText = remember(viewModel, currentLang) {
                    val cleanVersion = viewModel.updateManager.currentVersionName.trim().trimStart('v', 'V')
                    Loc.get("version_info", currentLang).replace("%s", cleanVersion)
                }

                Text(
                    text = versionText,
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    activeLegalDoc?.let { docType ->
        LegalDocumentSheet(
            type = docType,
            onDismiss = { activeLegalDoc = null }
        )
    }
}
