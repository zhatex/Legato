package com.music.spotui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myspoti.engine.R
import com.music.spotui.ui.icons.filled.Close
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.AppMuted
import com.music.spotui.ui.theme.AppText

private val FilterChipShape = RoundedCornerShape(20.dp)

/** The filter chips over the Classic playlist page, above the mini player. */
@Composable
fun ClassicPlaylistFilterBar(
    chips: List<String>,
    selected: Set<String>,
    loading: Boolean,
    onToggle: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterBar(
        chips = chips,
        selected = selected,
        loading = loading,
        onToggle = onToggle,
        onClose = onClose,
        modifier = modifier,
        chipBackground = AppText.copy(alpha = 0.12f),
        chipSelectedBackground = AppAccent,
        chipText = AppText,
        chipSelectedText = Color.Black,
        closeBackground = AppText.copy(alpha = 0.14f),
        closeTint = AppText,
        messageColor = AppMuted,
    )
}

/** The same chips in the Immersive look, floating above the bottom bar. */
@Composable
fun ImmersivePlaylistFilterBar(
    chips: List<String>,
    selected: Set<String>,
    loading: Boolean,
    onToggle: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterBar(
        chips = chips,
        selected = selected,
        loading = loading,
        onToggle = onToggle,
        onClose = onClose,
        modifier = modifier,
        chipBackground = Immersive.Raised,
        chipSelectedBackground = Immersive.Text,
        chipText = Immersive.Text,
        chipSelectedText = Immersive.Page,
        closeBackground = Immersive.Raised,
        closeTint = Immersive.Text,
        messageColor = Immersive.TextSecondary,
    )
}

@Composable
private fun FilterBar(
    chips: List<String>,
    selected: Set<String>,
    loading: Boolean,
    onToggle: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
    chipBackground: Color,
    chipSelectedBackground: Color,
    chipText: Color,
    chipSelectedText: Color,
    closeBackground: Color,
    closeTint: Color,
    messageColor: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(closeBackground)
                .clickable(onClick = onClose),
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = stringResource(R.string.playlist_filter_close),
                tint = closeTint,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        when {
            loading && chips.isEmpty() -> {
                CircularProgressIndicator(
                    color = chipSelectedBackground,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.playlist_filter_loading),
                    color = messageColor,
                    fontSize = 14.sp,
                )
            }
            chips.isEmpty() -> {
                Text(
                    stringResource(R.string.playlist_filter_unavailable),
                    color = messageColor,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            else -> LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                items(chips, key = { it }) { chip ->
                    val on = chip in selected
                    Box(
                        modifier = Modifier
                            .clip(FilterChipShape)
                            .background(if (on) chipSelectedBackground else chipBackground)
                            .clickable { onToggle(chip) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = chip,
                            color = if (on) chipSelectedText else chipText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
