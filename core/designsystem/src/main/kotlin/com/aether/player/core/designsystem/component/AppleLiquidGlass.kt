package com.aether.player.core.designsystem.component

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aether.player.core.designsystem.theme.isRefractiveGlass

/**
 * Shared real-time backdrop capture state powering Apple iOS 26-style AGSL GPU optical lens
 * refraction, prismatic chromatic dispersion, and Fresnel specular caustics on Android 13+ (API 33+).
 */
@Stable
class AetherBackdropState(
    val layer: GraphicsLayer,
    val overArtwork: Boolean = false,
) {
    // Popups and their source have distinct roots. Screen coordinates keep the
    // sampled region aligned across those windows.
    var originOnScreen by mutableStateOf(Offset.Zero)
    var hasRecorded by mutableStateOf(false)
}

val LocalBackdropState = compositionLocalOf<AetherBackdropState?> { null }

@Composable
fun rememberAetherBackdropState(overArtwork: Boolean = false): AetherBackdropState {
    val graphicsLayer = rememberGraphicsLayer()
    return remember(graphicsLayer, overArtwork) { AetherBackdropState(graphicsLayer, overArtwork) }
}

/**
 * Marks a container as the live optical backdrop source for sibling Apple Liquid Glass overlays.
 * Must NEVER wrap the glass overlays themselves (must be a sibling layer underneath).
 */
fun Modifier.aetherBackdropSource(state: AetherBackdropState): Modifier = this
    .onGloballyPositioned { coords ->
        state.originOnScreen = coords.positionOnScreen()
    }
    .drawWithContent {
        if (size.width >= 1f && size.height >= 1f) {
            state.layer.record {
                this@drawWithContent.drawContent()
            }
            state.hasRecorded = true
            drawLayer(state.layer)
        } else {
            drawContent()
        }
    }

// Retain the original diffuse treatment for the separate Acrylic preference.
private const val ACRYLIC_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float marginPx;
uniform float cornerRadius;
uniform float bezelWidth;
uniform float refractionStrength;
uniform float dispersionStrength;
uniform float vibrancy;
uniform float4 tintColor;
uniform float rimIntensity;
uniform float2 touchPos;
uniform float touchGlow;
uniform float isDark;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    float2 halfSize = resolution * 0.5;
    float2 local = fragCoord - float2(marginPx);
    float r = clamp(cornerRadius, 1.0, min(halfSize.x, halfSize.y));
    float2 p = local - halfSize;

    float sdf = sdRoundedBox(p, halfSize, r);
    float distFromEdge = max(-sdf, 0.0);

    // Analytic SDF gradient for smooth outward normal across edges and rounded corners
    float eps = 1.25;
    float gx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
    float gy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
    float2 grad = float2(gx, gy);
    float2 normal2D = grad / max(length(grad), 0.0001);

    // Bend only the narrow bevel. A flat center keeps scrolling text registered.
    float band = min(bezelWidth, r * 0.78);
    float edgeT = clamp(distFromEdge / max(band, 1.0), 0.0, 1.0);
    float domeSlope = (1.0 - edgeT) * (1.0 - edgeT);
    float2 baseCoord = fragCoord - normal2D * domeSlope * min(refractionStrength, band * 0.42);

    // Subtle prismatic RGB chromatic dispersion concentrated along curved rim
    float2 disp = -normal2D * domeSlope * dispersionStrength;
    float2 maxCoord = max(resolution + float2(2.0 * marginPx - 1.0), float2(1.0));
    float2 coordR = clamp(baseCoord + disp * 1.18, float2(1.0), maxCoord);
    float2 coordG = clamp(baseCoord,               float2(1.0), maxCoord);
    float2 coordB = clamp(baseCoord - disp * 1.18, float2(1.0), maxCoord);

    float3 color = float3(
        float(content.eval(coordR).r),
        float(content.eval(coordG).g),
        float(content.eval(coordB).b)
    );

    // Optical glass vibrancy boost so underlying covers glow like crystal rather than muddy gray
    float luma = dot(color, float3(0.2126, 0.7152, 0.0722));
    color = clamp(mix(float3(luma), color, vibrancy), float3(0.0), float3(1.0));

    // Compensate only where the sampled background competes with foreground text.
    float contrast = isDark > 0.5 ? smoothstep(0.28, 0.91, luma) : 1.0 - smoothstep(0.09, 0.72, luma);
    color = mix(color, tintColor.rgb, tintColor.a);
    float3 neutral = isDark > 0.5 ? float3(0.055) : float3(0.99);
    color = mix(color, neutral, contrast * (isDark > 0.5 ? 0.52 : 0.48));

    // Directional reflection on the lip, with a shallow shadow just inside it.
    float lip = max(1.0, bezelWidth * 0.084);
    float rim = 1.0 - smoothstep(0.0, lip, distFromEdge);
    float shade = smoothstep(0.0, lip, distFromEdge)
        * (1.0 - smoothstep(lip, 2.8 * lip, distFromEdge));
    float light = dot(normal2D, float2(-0.56, -0.8285));
    float glint = pow(max(light, 0.0), 4.0) + 0.48 * pow(max(-light, 0.0), 5.0);
    color *= 1.0 - shade * (0.025 + 0.075 * luma) * (0.72 - 0.28 * light);
    float reflection = rim * rimIntensity * (0.09 + glint * 0.70);
    if (touchGlow > 0.005) {
        float distanceRatio = length(local - touchPos) / max(min(resolution.x, resolution.y), 1.0);
        reflection += exp(-distanceRatio * distanceRatio * 3.0) * touchGlow * (0.055 + rim * 0.24);
    }

    color = mix(color, float3(1.0), clamp(reflection, 0.0, 1.0));

    float3 clamped = clamp(color, float3(0.0), float3(1.0));
    return half4(half(clamped.r), half(clamped.g), half(clamped.b), half(1.0));
}
"""

/**
 * Renders the GPU-accelerated Apple Liquid Glass optical backdrop layer behind foreground content.
 * Runs true AGSL lens refraction + chromatic dispersion + Fresnel specular on Android 13+ (API 33+)
 * when a sibling [AetherBackdropState] is provided.
 */
@Composable
internal fun AppleLiquidGlassBackdropLayer(
    shape: Shape,
    cornerRadiusDp: Dp,
    blurRadiusDp: Dp,
    bezelWidthDp: Dp,
    refractionStrengthDp: Dp,
    dispersionStrengthDp: Dp,
    vibrancy: Float,
    tintColor: Color,
    rimIntensity: Float,
    isDark: Boolean,
    backdropColor: Color,
    touchPos: Offset,
    touchGlow: Float,
    selector: Rect,
    backdropState: AetherBackdropState,
    modifier: Modifier = Modifier,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

    val density = LocalDensity.current
    val liquid = isRefractiveGlass
    val shader = remember(liquid) {
        runCatching { RuntimeShader(if (liquid) LIQUID_LENS_AGSL else ACRYLIC_AGSL) }
            .onFailure { android.util.Log.w("AetherGlass", "Using fallback material", it) }
            .getOrNull()
    }
    if (shader == null) {
        Box(modifier.liquidGlassSurface(shape = shape, tintColor = tintColor, useDynamicBackdrop = true))
        return
    }

    var myOrigin by remember { mutableStateOf(Offset.Zero) }

    val cornerPx = with(density) { cornerRadiusDp.toPx() }
    val blurPx = with(density) { blurRadiusDp.toPx() }
    val bezelPx = with(density) { bezelWidthDp.toPx() }
    val refractionPx = with(density) { refractionStrengthDp.toPx() }
    val dispersionPx = with(density) { dispersionStrengthDp.toPx() }
    // Reserve enough pixels for the maximum touch excursion and blur kernel.
    val margin = if (liquid) kotlin.math.ceil(refractionPx * 1.18f + blurPx * 2f).toInt() else 0
    val prefilter = remember(blurPx) {
        if (blurPx > 0f) RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP) else null
    }

    Box(
        modifier = modifier
            .clip(shape)
            .onGloballyPositioned { coords ->
                myOrigin = coords.positionOnScreen()
            }
            .layout { measurable, bounds ->
                // matchParentSize fixes both dimensions during layout. During a
                // menu's intrinsic pass the maximum can be Infinity. This purely
                // decorative layer must contribute no intrinsic size of its own.
                val width = bounds.minWidth
                val height = bounds.minHeight
                val child = measurable.measure(Constraints.fixed(width + 2 * margin, height + 2 * margin))
                layout(width, height) { child.place(-margin, -margin) }
            }
            .graphicsLayer {
                shader.setFloatUniform("marginPx", margin.toFloat())
                val visibleWidth = size.width - 2f * margin
                val visibleHeight = size.height - 2f * margin
                if (visibleWidth >= 2f && visibleHeight >= 2f) {
                    if (liquid) {
                        shader.setFloatUniform("artwork", if (backdropState.overArtwork) 1f else 0f)
                        shader.setFloatUniform("canvasColor", backdropColor.red, backdropColor.green, backdropColor.blue)
                        shader.setFloatUniform("selector", selector.center.x, selector.center.y,
                            selector.width * 0.5f, selector.height * 0.5f)
                    }
                    shader.setFloatUniform("resolution", visibleWidth, visibleHeight)
                    shader.setFloatUniform("cornerRadius", cornerPx)
                    shader.setFloatUniform("bezelWidth", bezelPx)
                    shader.setFloatUniform("refractionStrength", refractionPx)
                    shader.setFloatUniform("dispersionStrength", dispersionPx)
                    shader.setFloatUniform("vibrancy", vibrancy)
                    shader.setFloatUniform(
                        "tintColor",
                        tintColor.red,
                        tintColor.green,
                        tintColor.blue,
                        tintColor.alpha,
                    )
                    shader.setFloatUniform("rimIntensity", rimIntensity)
                    shader.setFloatUniform("touchPos", touchPos.x, touchPos.y)
                    shader.setFloatUniform("touchGlow", touchGlow)
                    shader.setFloatUniform("isDark", if (isDark) 1f else 0f)

                    val lensEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")
                    // A chained blur expands the filter bounds on some GPUs. An
                    // inner prefilter keeps the lens origin aligned with the clip.
                    renderEffect = if (liquid || prefilter == null) lensEffect.asComposeRenderEffect()
                    else RenderEffect.createChainEffect(lensEffect, prefilter).asComposeRenderEffect()
                } else {
                    renderEffect = null
                }
            }
            .then(
                if (liquid && prefilter != null) Modifier.graphicsLayer {
                    renderEffect = prefilter.asComposeRenderEffect()
                } else Modifier,
            )
            .drawBehind {
                // Always fill the opaque theme canvas first so transparent backdrop areas
                // never sample as premultiplied black (0, 0, 0, 0) in Light Mode.
                drawRect(color = backdropColor)
                if (backdropState.hasRecorded) {
                    val dx = backdropState.originOnScreen.x - myOrigin.x + margin
                    val dy = backdropState.originOnScreen.y - myOrigin.y + margin
                    translate(left = dx, top = dy) {
                        drawLayer(backdropState.layer)
                    }
                }
            },
    )
}

/**
 * Live glass surface and its older-device fallback:
 * - On Android 13+ (API 33+) with a live sibling [AetherBackdropState]: executes GPU AGSL convex
 *   refraction + chromatic dispersion + Fresnel specular rim directly on live scrolling pixels!
 * - On Android 8-12 (API 26-32) or when no sibling backdrop exists: seamlessly falls back to
 *   [liquidGlassSurface] (Haze real-time blur / frosted glass).
 */
@Composable
fun AppleLiquidGlassBox(
    shape: Shape,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    intensity: AetherGlassIntensity = AetherGlassIntensity.PROMINENT,
    tintColor: Color? = null,
    useDynamicBackdrop: Boolean = true,
    touchPos: Offset = Offset.Zero,
    touchGlow: Float = 0f,
    selector: Rect = Rect.Zero,
    backdropState: AetherBackdropState? = LocalBackdropState.current,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = com.aether.player.core.designsystem.theme.LocalIsDarkTheme.current
    val activeBackdrop = if (useDynamicBackdrop) backdropState else null
    val canUseAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && activeBackdrop != null

    if (!canUseAgsl) {
        Box(
            modifier = modifier.liquidGlassSurface(
                shape = shape,
                intensity = intensity,
                tintColor = tintColor,
                useDynamicBackdrop = useDynamicBackdrop,
            ),
            content = content,
        )
        return
    }

    val liquid = isRefractiveGlass
    // Album art is already softened by the player. Only prefilter list glyphs
    // slightly before the lens distorts them. Acrylic retains its own blur.
    val blurDp = if (liquid) {
        if (activeBackdrop?.overArtwork == true) 0.dp else 1.2.dp
    } else when (intensity) {
        AetherGlassIntensity.SUBTLE -> 6.dp
        AetherGlassIntensity.REGULAR -> 9.dp
        AetherGlassIntensity.PROMINENT -> 11.dp
        AetherGlassIntensity.DARK_OVERLAY -> 10.dp
    }
    val bezelDp = if (liquid) (cornerRadius * 0.42f).coerceIn(6.dp, 14.dp) else when (intensity) {
        AetherGlassIntensity.SUBTLE -> 6.dp
        AetherGlassIntensity.REGULAR -> 8.dp
        AetherGlassIntensity.PROMINENT -> 10.dp
        AetherGlassIntensity.DARK_OVERLAY -> 8.dp
    }
    val refractionDp = bezelDp * (if (liquid) 1.35f else 0.40f)
    val dispersionDp = bezelDp * 0.035f
    val resolvedTint = when (intensity) {
        AetherGlassIntensity.DARK_OVERLAY -> Color(0xFF10131A).copy(alpha = 0.34f)
        AetherGlassIntensity.PROMINENT -> if (isDark) {
            (tintColor ?: Color(0xFF141820)).copy(alpha = if (tintColor != null) 0.20f else 0.24f)
        } else {
            (tintColor ?: Color(0xFFFCFDFF)).copy(alpha = if (tintColor != null) 0.20f else 0.29f)
        }
        AetherGlassIntensity.REGULAR -> if (isDark) {
            (tintColor ?: Color(0xFF141820)).copy(alpha = if (tintColor != null) 0.16f else 0.18f)
        } else {
            (tintColor ?: Color(0xFFFCFDFF)).copy(alpha = if (tintColor != null) 0.18f else 0.24f)
        }
        AetherGlassIntensity.SUBTLE -> if (isDark) {
            (tintColor ?: Color(0xFF141820)).copy(alpha = 0.14f)
        } else {
            (tintColor ?: Color(0xFFFCFDFF)).copy(alpha = 0.26f)
        }
    }
    val effectiveIsDark = isDark || intensity == AetherGlassIntensity.DARK_OVERLAY
    val backdropColor = if (intensity == AetherGlassIntensity.DARK_OVERLAY) {
        Color(0xFF10131A)
    } else {
        MaterialTheme.colorScheme.background
    }
    val rimIntensity = when (intensity) {
        AetherGlassIntensity.PROMINENT -> 1.05f
        AetherGlassIntensity.REGULAR -> 0.92f
        AetherGlassIntensity.SUBTLE -> 0.80f
        AetherGlassIntensity.DARK_OVERLAY -> 0.88f
    }

    val shadowElevation = when (intensity) {
        AetherGlassIntensity.PROMINENT -> 7.dp
        AetherGlassIntensity.REGULAR -> 5.dp
        AetherGlassIntensity.SUBTLE -> 3.dp
        AetherGlassIntensity.DARK_OVERLAY -> 10.dp
    }
    val shadowColor = if (effectiveIsDark) {
        Color.Black.copy(alpha = 0.55f)
    } else {
        Color(0xFF0F172A).copy(alpha = if (liquid) 0.32f else 0.16f)
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = if (liquid) shadowElevation * 1.4f else shadowElevation,
                shape = shape,
                clip = false,
                ambientColor = shadowColor,
                spotColor = shadowColor,
            ),
    ) {
        AppleLiquidGlassBackdropLayer(
            shape = shape,
            cornerRadiusDp = cornerRadius,
            blurRadiusDp = blurDp,
            bezelWidthDp = bezelDp,
            refractionStrengthDp = refractionDp,
            dispersionStrengthDp = dispersionDp,
            vibrancy = if (liquid) 1.24f else if (effectiveIsDark) 1.10f else 1.06f,
            tintColor = if (liquid) resolvedTint.copy(alpha = resolvedTint.alpha * 0.80f) else resolvedTint,
            rimIntensity = rimIntensity,
            isDark = effectiveIsDark,
            backdropColor = backdropColor,
            touchPos = touchPos,
            touchGlow = touchGlow,
            selector = selector,
            backdropState = activeBackdrop!!,
            modifier = Modifier.matchParentSize(),
        )
        val glassContentColor = if (effectiveIsDark) Color.White else MaterialTheme.colorScheme.onSurface
        CompositionLocalProvider(LocalContentColor provides glassContentColor) {
            content()
        }
    }
}
