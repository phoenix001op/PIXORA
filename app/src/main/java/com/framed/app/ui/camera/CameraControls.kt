package com.framed.app.ui.camera

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framed.app.data.camera.ZoomStop
import com.framed.app.ui.theme.FramedAmber
import com.framed.app.ui.theme.FramedBlack
import com.framed.app.ui.theme.FramedGrey
import com.framed.app.ui.theme.FramedOnAmber
import com.framed.app.ui.theme.FramedOutline
import com.framed.app.ui.theme.FramedSurface
import com.framed.app.ui.theme.FramedWhite

/** Outlined chip at the top-left of the viewfinder: composition ratio over the file format. Tap to change ratio. */
@Composable
fun RatioChip(
    ratio: String,
    format: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier
            .clip(shape)
            .border(1.dp, FramedWhite.copy(alpha = 0.28f), shape)
            .clickable(enabled = enabled, onClickLabel = "Change aspect ratio", onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(ratio, color = FramedAmber, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Text(format, color = FramedGrey, fontSize = 9.sp, letterSpacing = 1.sp)
    }
}

@Composable
fun TopIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = FramedWhite,
    enabled: Boolean = true,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(icon, contentDescription = description, tint = if (enabled) tint else tint.copy(alpha = 0.35f))
    }
}

/** Large white ring shutter. The inner disc shrinks and shows a spinner while a photo is being saved. */
@Composable
fun ShutterButton(
    enabled: Boolean,
    busy: Boolean,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val inner by animateDpAsState(if (busy) 50.dp else 62.dp, label = "shutter")
    val alpha = if (enabled || busy) 1f else 0.4f
    Box(
        modifier
            .size(80.dp)
            .semantics { contentDescription = description }
            .border(3.dp, FramedWhite.copy(alpha = alpha), CircleShape)
            .clip(CircleShape)
            .clickable(enabled = enabled && !busy, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(inner).background(FramedWhite.copy(alpha = alpha), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = FramedBlack, strokeWidth = 2.dp)
        }
    }
}

/** Rounded-square gallery shortcut showing the last photo taken in this session. */
@Composable
fun ThumbnailButton(
    thumbnail: ImageBitmap?,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .size(52.dp)
            .clip(shape)
            .background(FramedSurface)
            .border(1.5.dp, FramedWhite.copy(alpha = 0.55f), shape)
            .clickable(onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail,
                contentDescription = description,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(Icons.Outlined.PhotoLibrary, contentDescription = description, tint = FramedGrey)
        }
    }
}

/**
 * The sparkle button: switches the on-device composition assistant (face and object outlines, tap-to-track and
 * framing hints) on or off. [supported] is false on cameras that cannot run detection; it then looks dimmed and
 * the screen explains why when tapped.
 */
@Composable
fun AssistButton(
    active: Boolean,
    supported: Boolean,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val filled = active && supported
    Box(
        modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(if (filled) FramedAmber else FramedSurface, CircleShape)
            .border(1.5.dp, if (supported) FramedAmber else FramedOutline, CircleShape)
            .clickable(onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.AutoAwesome,
            contentDescription = description,
            tint = when {
                !supported -> FramedGrey.copy(alpha = 0.5f)
                active -> FramedOnAmber
                else -> FramedAmber
            },
        )
    }
}

/** Row of zoom buttons built from the camera's real zoom range (see ZoomStops). */
@Composable
fun ZoomPills(
    stops: List<ZoomStop>,
    onSelect: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        stops.forEach { stop ->
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (stop.selected) Color(0x66000000) else Color.Transparent, CircleShape)
                    .border(1.dp, if (stop.selected) FramedAmber else Color.Transparent, CircleShape)
                    .clickable(enabled = !stop.custom, onClickLabel = "Zoom ${stop.label}") { onSelect(stop.ratio) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stop.label,
                    color = if (stop.selected) FramedAmber else FramedWhite.copy(alpha = 0.75f),
                    fontSize = 12.sp,
                    fontWeight = if (stop.selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}
