package com.aether.player.feature.music

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import com.aether.player.core.designsystem.theme.LocalIsDarkTheme
import com.aether.player.core.designsystem.theme.isLiquidGlassStyle
import com.aether.player.core.designsystem.theme.isRefractiveGlass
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

// Both pages share one sampled background. Only this layer changes focus;
// neither the text nor glass controls are part of the blur input.
@Composable
internal fun PlayerBackdrop(lyrics: Boolean, artwork: AlbumBackdrop?) {
    val colors = MaterialTheme.colorScheme
    val dark = LocalIsDarkTheme.current
    val glass = isLiquidGlassStyle
    val liquid = isRefractiveGlass
    val mix by animateFloatAsState(if (lyrics) 1f else 0f, tween(430), label = "lyricsDepth")
    Crossfade(
        targetState = artwork,
        modifier = Modifier.fillMaxSize().background(colors.surface),
        animationSpec = tween(620),
        label = "albumAtmosphere",
    ) { album ->
        val base = album?.ambient ?: colors.primary
        val accent = album?.accent ?: colors.tertiary
        val scrim = lyricScrimAlpha(album?.dominant ?: base, dark)
        Box(
            Modifier.fillMaxSize().background(base).drawWithCache {
                val wash = Brush.linearGradient(
                    colors = listOf(accent.copy(alpha = 0.68f), base.copy(alpha = 0.10f), base.copy(alpha = 0.72f)),
                    start = Offset(size.width, 0f),
                    end = Offset(0f, size.height),
                )
                // The centre is covered by the artwork in portrait. Protect
                // both halves in landscape, where the title sits beside it.
                val floor = if (glass) scrim.coerceAtLeast(0.56f) else 0.86f
                // Interpolate one mask. Two translucent masks stacked halfway
                // through the transition create an unwanted flash of album colour.
                val centre = if (glass && size.height > size.width) 0.24f else floor
                fun shade(cover: Float, lyrics: Float) = colors.surface.copy(alpha = lerp(cover, lyrics, mix))
                val mask = Brush.verticalGradient(
                    0f to shade(floor + 0.06f, scrim + 0.08f),
                    0.30f to shade(centre, scrim + 0.032f),
                    0.56f to shade(floor, scrim),
                    1f to shade((floor + 0.14f).coerceAtMost(1f), scrim + 0.12f),
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(wash)
                    drawRect(mask)
                }
            },
        ) {
            album?.thumbnail?.let { image ->
                // Blur a quarter-size layer, then enlarge it behind the UI.
                // The thumbnail is only 128 px. Cover art and type stay native.
                val reduction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 4f else 1f
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.align(Alignment.Center).fillMaxSize(1f / reduction).graphicsLayer {
                        alpha = if (glass) 1f else mix
                        // Cover fractional pixels at the edges after integer measurement.
                        scaleX = reduction * (1.01f + 0.12f * mix)
                        scaleY = scaleX
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val initial = if (liquid) 22f else 42f
                            val radius = lerp(initial, 76f, mix).dp.toPx() / reduction
                            renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                        }
                    },
                )
            }
        }
    }
}
