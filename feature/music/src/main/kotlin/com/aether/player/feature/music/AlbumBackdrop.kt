package com.aether.player.feature.music

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import com.aether.player.core.designsystem.theme.LocalIsDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class AlbumBackdrop(
    val thumbnail: ImageBitmap?,
    val ambient: Color?,
    val accent: Color?,
    val dominant: Color,
)

// Keep the highlighted line close to white or black even when the album
// accent itself would disappear into the background.
internal fun lyricHighlight(accent: Color, dark: Boolean): Color =
    if (dark) accent.copy(alpha = 0.14f).compositeOver(Color.White)
    else accent.copy(alpha = 0.21f).compositeOver(Color.Black)

internal fun lyricScrimAlpha(dominant: Color, dark: Boolean): Float {
    val brightness = dominant.luminance()
    return if (dark) 0.45f + 0.23f * brightness else 0.62f - 0.16f * brightness
}

// Keep the last result while the next cover loads. Changing the album cancels
// the previous request, so a late result cannot overwrite a newer song.
@Composable
internal fun rememberAlbumBackdrop(albumId: Long?): AlbumBackdrop? {
    val context = LocalContext.current.applicationContext
    return produceState<AlbumBackdrop?>(null, albumId, context) {
        value = if (albumId == null || albumId <= 0L) null else withContext(Dispatchers.IO) {
            val request = ImageRequest.Builder(context)
                .data("content://media/external/audio/albumart/$albumId")
                .size(128, 128)
                .precision(Precision.EXACT)
                .allowHardware(false)
                .build()
            val image = (context.imageLoader.execute(request) as? SuccessResult)?.image
                ?: return@withContext null
            // This small software bitmap belongs to Coil. Never recycle it.
            val bitmap = image.toBitmap()
            val palette = Palette.from(bitmap).generate()
            val ambient = palette.darkMutedSwatch ?: palette.darkVibrantSwatch
                ?: palette.mutedSwatch ?: palette.vibrantSwatch ?: palette.dominantSwatch
            val accent = palette.vibrantSwatch ?: palette.lightVibrantSwatch
                ?: palette.dominantSwatch ?: ambient
            AlbumBackdrop(
                thumbnail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    bitmap.asImageBitmap()
                } else {
                    blurLegacyThumbnail(context, bitmap)
                },
                ambient = ambient?.let { Color(it.rgb) },
                accent = accent?.let { Color(it.rgb) },
                // Palette may filter out an all-white or all-black cover.
                dominant = Color(palette.dominantSwatch?.rgb ?: bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)),
            )
        }
    }.value
}

// Compose blur requires Android 12. Older systems run the platform Gaussian
// once on the thumbnail, never on the full screen or the text layer.
@Suppress("DEPRECATION")
private fun blurLegacyThumbnail(context: Context, bitmap: Bitmap): ImageBitmap? = runCatching {
    val rs = android.renderscript.RenderScript.create(context)
    try {
        val input = android.renderscript.Allocation.createFromBitmap(rs, bitmap)
        val output = android.renderscript.Allocation.createTyped(rs, input.type)
        val blur = android.renderscript.ScriptIntrinsicBlur.create(rs, android.renderscript.Element.U8_4(rs))
        try {
            blur.setRadius(24f)
            blur.setInput(input)
            blur.forEach(output)
            Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
                .also { output.copyTo(it) }.asImageBitmap()
        } finally {
            blur.destroy()
            output.destroy()
            input.destroy()
        }
    } finally {
        rs.destroy()
    }
}.getOrNull()

@Composable
internal fun LyricsBackdrop(visible: Boolean, artwork: AlbumBackdrop?) {
    val colors = MaterialTheme.colorScheme
    val dark = LocalIsDarkTheme.current
    AnimatedVisibility(visible, enter = fadeIn(tween(280)), exit = fadeOut(tween(230))) {
        // A solid underlay prevents the sharp cover showing through while two
        // translucent frames crossfade. Glass controls sample this layer too.
        Crossfade(
            targetState = artwork,
            modifier = Modifier.fillMaxSize().background(colors.surface),
            animationSpec = tween(620),
            label = "lyricsArtwork",
        ) { album ->
            val base = album?.ambient ?: colors.primary
            val accent = album?.accent ?: colors.tertiary
            val scrim = lyricScrimAlpha(album?.dominant ?: base, dark)
            Box(
                Modifier.fillMaxSize().background(base).drawWithCache {
                    val wash = Brush.linearGradient(
                        colors = listOf(accent.copy(alpha = 0.72f), base.copy(alpha = 0.12f), base.copy(alpha = 0.76f)),
                        start = Offset(size.width, 0f),
                        end = Offset(0f, size.height),
                    )
                    val contrast = Brush.verticalGradient(
                        listOf(
                            colors.surface.copy(alpha = scrim + 0.05f),
                            colors.surface.copy(alpha = scrim),
                            colors.surface.copy(alpha = scrim + 0.14f),
                        ),
                    )
                    onDrawWithContent {
                        drawContent()
                        drawRect(wash)
                        drawRect(contrast)
                    }
                },
            ) {
                album?.thumbnail?.let { image ->
                    val gaussian = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(76.dp)
                    } else Modifier
                    Image(
                        bitmap = image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().then(gaussian),
                    )
                }
            }
        }
    }
}
