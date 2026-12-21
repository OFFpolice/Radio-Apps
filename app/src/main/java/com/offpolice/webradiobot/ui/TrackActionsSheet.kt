package com.offpolice.webradiobot.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.offpolice.webradiobot.R
import com.offpolice.webradiobot.ui.theme.CardBg
import com.offpolice.webradiobot.ui.theme.DividerColor
import com.offpolice.webradiobot.ui.theme.PrimaryPink
import com.offpolice.webradiobot.ui.theme.SearchBg
import com.offpolice.webradiobot.ui.theme.TextPrimary
import com.offpolice.webradiobot.ui.theme.TextSecondary

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val ActionItemShape = RoundedCornerShape(16.dp)
private val AppIconShape = RoundedCornerShape(10.dp)

private const val PKG_GOOGLE = "com.google.android.googlequicksearchbox"
private const val PKG_YOUTUBE = "com.google.android.youtube"
private const val PKG_YOUTUBE_MUSIC = "com.google.android.apps.youtube.music"

@Composable
private fun rememberInstalledAppIcon(packageName: String): ImageBitmap? {
    val context = LocalContext.current
    return remember(packageName) {
        try {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            drawable.toBitmap(width = 96, height = 96).asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackActionsSheet(
    query: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val copiedMsg = stringLoc("action_copied")
    val openErrorMsg = stringLoc("action_open_error")

    val googleIcon = rememberInstalledAppIcon(PKG_GOOGLE)
    val youtubeIcon = rememberInstalledAppIcon(PKG_YOUTUBE)
    val ytMusicIcon = rememberInstalledAppIcon(PKG_YOUTUBE_MUSIC)

    fun openExternalSearch(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, openErrorMsg, Toast.LENGTH_SHORT).show()
        }
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetShape,
        containerColor = CardBg,
        contentColor = TextPrimary,
        modifier = Modifier.testTag("track_actions_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(PrimaryPink.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = PrimaryPink,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringLoc("track_actions_title"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextSecondary,
                        maxLines = 1
                    )
                    Text(
                        text = query,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = DividerColor)
            Spacer(modifier = Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TrackVectorActionRow(
                    icon = Icons.Default.ContentCopy,
                    label = stringLoc("action_copy"),
                    accentColor = PrimaryPink,
                    testTag = "track_action_copy",
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("track_query", query))
                        Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                )

                val encoded = Uri.encode(query)

                TrackAppActionRow(
                    label = stringLoc("action_search_google"),
                    installedIcon = googleIcon,
                    fallbackDrawableRes = R.drawable.ic_brand_google,
                    testTag = "track_action_google",
                    onClick = {
                        openExternalSearch("https://www.google.com/search?q=$encoded")
                    }
                )

                TrackAppActionRow(
                    label = stringLoc("action_search_youtube"),
                    installedIcon = youtubeIcon,
                    fallbackDrawableRes = R.drawable.ic_brand_youtube,
                    testTag = "track_action_youtube",
                    onClick = {
                        openExternalSearch("https://www.youtube.com/results?search_query=$encoded")
                    }
                )

                TrackAppActionRow(
                    label = stringLoc("action_search_yt_music"),
                    installedIcon = ytMusicIcon,
                    fallbackDrawableRes = R.drawable.ic_brand_youtube_music,
                    testTag = "track_action_yt_music",
                    onClick = {
                        openExternalSearch("https://music.youtube.com/search?q=$encoded")
                    }
                )
            }
        }
    }
}

@Composable
private fun TrackVectorActionRow(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ActionItemShape)
            .background(SearchBg.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(AppIconShape)
                .background(accentColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TrackAppActionRow(
    label: String,
    installedIcon: ImageBitmap?,
    @DrawableRes fallbackDrawableRes: Int,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ActionItemShape)
            .background(SearchBg.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (installedIcon != null) {
            Image(
                bitmap = installedIcon,
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(36.dp)
                    .clip(AppIconShape)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(AppIconShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = fallbackDrawableRes),
                    contentDescription = label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
