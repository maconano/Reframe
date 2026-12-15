package com.reframe.player.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.reframe.player.data.ThumbnailLoader
import com.reframe.player.data.model.VideoItem
import kotlin.math.abs

/**
 * Decodes a video frame asynchronously and cross-fades it in over a warm tonal placeholder.
 * [initialBitmap] lets callers show an already cached frame on the very first composition.
 */
@Composable
fun VideoThumbnail(
    item: VideoItem,
    loader: ThumbnailLoader,
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    contentDescription: String? = item.title,
) {
    val bitmap by produceState<Bitmap?>(
        initialValue = loader.peek(item.key),
        key1 = item.key,
    ) {
        if (value == null) {
            value = loader.load(item)
        }
    }
    val image: ImageBitmap? = bitmap?.asImageBitmap()

    Box(
        modifier = modifier
            .then(if (shape != null) Modifier.clip(shape) else Modifier)
            .background(placeholderBrush(item.key))
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Movie,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.34f),
                modifier = Modifier.fillMaxSize(0.28f),
            )
        }
    }
}

private val placeholderBrushes = listOf(
    listOf(Color(0xFF3B4A6B), Color(0xFF1E2438)),
    listOf(Color(0xFF6B3A2E), Color(0xFF2E1A1A)),
    listOf(Color(0xFF24504B), Color(0xFF102624)),
    listOf(Color(0xFF5B4A6B), Color(0xFF231C2E)),
    listOf(Color(0xFF6B5A2E), Color(0xFF2B2412)),
    listOf(Color(0xFF2E4F6B), Color(0xFF13202B)),
)

private fun placeholderBrush(key: String): Brush {
    val index = abs(key.hashCode()) % placeholderBrushes.size
    val colors = placeholderBrushes[index]
    return Brush.linearGradient(colors)
}
