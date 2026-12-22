package com.aether.player.core.designsystem.component

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared real-time backdrop capture state powering Apple iOS 26-style AGSL GPU optical lens
 * refraction, prismatic chromatic dispersion, and Fresnel specular caustics on Android 13+ (API 33+).
 */
@Stable
class AetherBackdropState(
    val layer: GraphicsLayer,
) {
    var originInRoot by mutableStateOf(Offset.Zero)
    var hasRecorded by mutableStateOf(false)
}

val LocalBackdropState = compositionLocalOf<AetherBackdropState?> { null }

@Composable
fun rememberAetherBackdropState(): AetherBackdropState {
    val graphicsLayer = rememberGraphicsLayer()
    return remember(graphicsLayer) { AetherBackdropState(graphicsLayer) }
}

/**
 * Marks a container as the live optical backdrop source for sibling Apple Liquid Glass overlays.
 * Must NEVER wrap the glass overlays themselves (must be a sibling layer underneath).
 */
fun Modifier.aetherBackdropSource(state: AetherBackdropState): Modifier = this
    .onGloballyPositioned { coords ->
        state.originInRoot = coords.positionInRoot()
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

/**
 * Apple iOS 26 Liquid Glass AGSL fragment shader:
 * 1. Exact rounded-rectangle Signed Distance Field (SDF) and analytic surface normal.
 * 2. Physical convex bezel refraction warping live scrolling content around curved glass edges.
 * 3. Subtle prismatic RGB chromatic dispersion along the steep curved rim.
 * 4. Optical vibrancy (color saturation boost) & crystal clarity lift.
 * 5. Angle-dependent dual-arc Fresnel specular rim caustics + top curved dome sheen + interactive touch bloom.
 */
internal const val APPLE_LIQUID_GLASS_AGSL = """
uniform shader content;
uniform float2 resolution;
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
    float r = clamp(cornerRadius, 1.0, min(halfSize.x, halfSize.y));
    float2 p = fragCoord - halfSize;

    float sdf = sdRoundedBox(p, halfSize, r);
    float distFromEdge = max(-sdf, 0.0);

    // Analytic SDF gradient for smooth outward normal across edges and rounded corners
    float eps = 1.25;
    float gx = sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r);
    float gy = sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r);
    float2 grad = float2(gx, gy);
    float2 normal2D = grad / max(length(grad), 0.0001);

    // Convex liquid-glass bezel curvature (steep near rim, smoothly flat across center)
    float edgeT = clamp(distFromEdge / max(bezelWidth, 1.0), 0.0, 1.0);
    float domeSlope = pow(max(1.0 - edgeT, 0.0001), 2.15);

    // Optical refraction: bends background inward around curved edges + subtle central lens magnification
    float2 edgeWarp = -normal2D * domeSlope * refractionStrength;
    float2 lensMagnify = -p * (0.036 * (1.0 - domeSlope * 0.55));
    float2 baseCoord = fragCoord + edgeWarp + lensMagnify;

    // Subtle prismatic RGB chromatic dispersion concentrated along curved rim
    float2 disp = -normal2D * domeSlope * dispersionStrength;
    float2 maxCoord = max(resolution - float2(1.0), float2(1.0));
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

    // Subtle luminous frost tint
    color = mix(color, tintColor.rgb, tintColor.a);

    // Soft internal top glass dome illumination & bottom counter-reflection
    float yNorm = clamp(fragCoord.y / max(resolution.y, 1.0), 0.0, 1.0);
    float topDome = pow(max(1.0 - yNorm, 0.0001), 2.8) * (isDark > 0.5 ? 0.13 : 0.22);
    float bottomBounce = pow(max(yNorm, 0.0001), 3.2) * (isDark > 0.5 ? 0.05 : 0.09);
    color += float3(topDome + bottomBounce);

    // Apple iOS 26 signature dual-arc Fresnel specular rim caustics (top-left + counter bottom-right)
    float outerRimMask = smoothstep(3.2, 0.0, distFromEdge);
    float innerBevelGlow = smoothstep(bezelWidth * 0.55, 0.0, distFromEdge) * 0.10;
    float2 lightDir1 = float2(-0.6223, -0.7828);
    float2 lightDir2 = float2(0.6223, 0.7828);
    float specArc1 = pow(max(dot(normal2D, lightDir1), 0.0001), 1.85);
    float specArc2 = pow(max(dot(normal2D, lightDir2), 0.0001), 2.15) * 0.62;
    float ambientRim = isDark > 0.5 ? 0.22 : 0.48;
    float fresnelRim = outerRimMask * (ambientRim + (specArc1 + specArc2) * (isDark > 0.5 ? 0.88 : 1.05)) * rimIntensity;

    // Subtle cool-white prismatic highlight on bright rim arcs
    float3 rimColor = float3(1.0, 1.0, 1.0) + float3(-0.04, 0.01, 0.06) * specArc2;
    color += rimColor * (fresnelRim + innerBevelGlow * (isDark > 0.5 ? 0.55 : 0.85));

    // In Light Mode, add subtle optical edge depth along lower/counter bezel so crystal glass
    // retains crisp physical thickness over bright light surfaces
    if (isDark <= 0.5) {
        float edgeDepthMask = smoothstep(bezelWidth * 0.42, 0.0, distFromEdge) * (0.35 + specArc2 * 0.65);
        color -= float3(0.055, 0.048, 0.032) * edgeDepthMask;
    }

    // Interactive touch point liquid light bloom
    if (touchGlow > 0.005) {
        float touchRadius = max(min(resolution.x, resolution.y) * 0.85, 64.0);
        float dTouch = length(fragCoord - touchPos) / touchRadius;
        float bloom = exp(-dTouch * dTouch * 2.4) * touchGlow * (isDark > 0.5 ? 0.26 : 0.38);
        color += float3(bloom);
    }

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
    backdropState: AetherBackdropState,
    modifier: Modifier = Modifier,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

    val density = LocalDensity.current
    val shader = remember {
        runCatching { RuntimeShader(APPLE_LIQUID_GLASS_AGSL) }.getOrNull()
    } ?: return

    var myOrigin by remember { mutableStateOf(Offset.Zero) }
    var mySize by remember { mutableStateOf(Size.Zero) }

    val cornerPx = with(density) { cornerRadiusDp.toPx() }
    val blurPx = with(density) { blurRadiusDp.toPx() }
    val bezelPx = with(density) { bezelWidthDp.toPx() }
    val refractionPx = with(density) { refractionStrengthDp.toPx() }
    val dispersionPx = with(density) { dispersionStrengthDp.toPx() }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                myOrigin = coords.positionInRoot()
                mySize = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
            }
            .graphicsLayer {
                clip = true
                this.shape = shape
                if (mySize.width >= 2f && mySize.height >= 2f) {
                    shader.setFloatUniform("resolution", mySize.width, mySize.height)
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
                    val finalEffect = if (blurPx > 0.5f) {
                        val blurEffect = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                        RenderEffect.createChainEffect(lensEffect, blurEffect)
                    } else {
                        lensEffect
                    }
                    renderEffect = finalEffect.asComposeRenderEffect()
                }
            }
            .drawBehind {
                // Always fill the opaque theme canvas first so transparent backdrop areas
                // never sample as premultiplied black (0, 0, 0, 0) in Light Mode.
                drawRect(color = backdropColor)
                if (backdropState.hasRecorded) {
                    val dx = backdropState.originInRoot.x - myOrigin.x
                    val dy = backdropState.originInRoot.y - myOrigin.y
                    translate(left = dx, top = dy) {
                        drawLayer(backdropState.layer)
                    }
                }
            },
    )
}

/**
 * Container rendering authentic Apple iOS 26 Liquid Glass:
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

    // Apple iOS 26 Clear Liquid Glass parameters: lighter blur so refracted colors & lens warping shine!
    val blurDp = when (intensity) {
        AetherGlassIntensity.SUBTLE -> 6.dp
        AetherGlassIntensity.REGULAR -> 8.dp
        AetherGlassIntensity.PROMINENT -> 9.dp
        AetherGlassIntensity.DARK_OVERLAY -> 10.dp
    }
    val bezelDp = when (intensity) {
        AetherGlassIntensity.SUBTLE -> 14.dp
        AetherGlassIntensity.REGULAR -> 18.dp
        AetherGlassIntensity.PROMINENT -> 21.dp
        AetherGlassIntensity.DARK_OVERLAY -> 18.dp
    }
    val refractionDp = when (intensity) {
        AetherGlassIntensity.SUBTLE -> 14.dp
        AetherGlassIntensity.REGULAR -> 18.dp
        AetherGlassIntensity.PROMINENT -> 22.dp
        AetherGlassIntensity.DARK_OVERLAY -> 16.dp
    }
    val dispersionDp = when (intensity) {
        AetherGlassIntensity.SUBTLE -> 2.4.dp
        AetherGlassIntensity.REGULAR -> 3.2.dp
        AetherGlassIntensity.PROMINENT -> 4.0.dp
        AetherGlassIntensity.DARK_OVERLAY -> 2.8.dp
    }
    val resolvedTint = when (intensity) {
        AetherGlassIntensity.DARK_OVERLAY -> Color(0xFF10131A).copy(alpha = 0.34f)
        AetherGlassIntensity.PROMINENT -> if (isDark) {
            (tintColor ?: Color(0xFF141820)).copy(alpha = if (tintColor != null) 0.20f else 0.24f)
        } else {
            (tintColor ?: Color(0xFFFCFDFF)).copy(alpha = if (tintColor != null) 0.24f else 0.42f)
        }
        AetherGlassIntensity.REGULAR -> if (isDark) {
            (tintColor ?: Color(0xFF141820)).copy(alpha = if (tintColor != null) 0.16f else 0.18f)
        } else {
            (tintColor ?: Color(0xFFFCFDFF)).copy(alpha = if (tintColor != null) 0.20f else 0.34f)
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
        AetherGlassIntensity.PROMINENT -> 12.dp
        AetherGlassIntensity.REGULAR -> 8.dp
        AetherGlassIntensity.SUBTLE -> 4.dp
        AetherGlassIntensity.DARK_OVERLAY -> 10.dp
    }
    val shadowColor = if (effectiveIsDark) {
        Color.Black.copy(alpha = 0.55f)
    } else {
        Color(0xFF0F172A).copy(alpha = 0.16f)
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                clip = false,
                ambientColor = shadowColor,
                spotColor = shadowColor,
            )
            .then(
                if (!effectiveIsDark) {
                    Modifier.border(
                        width = 0.85.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.96f),
                                Color(0xFF64748B).copy(alpha = 0.16f),
                                Color(0xFF94A3B8).copy(alpha = 0.24f),
                            ),
                        ),
                        shape = shape,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        AppleLiquidGlassBackdropLayer(
            shape = shape,
            cornerRadiusDp = cornerRadius,
            blurRadiusDp = blurDp,
            bezelWidthDp = bezelDp,
            refractionStrengthDp = refractionDp,
            dispersionStrengthDp = dispersionDp,
            vibrancy = if (effectiveIsDark) 1.24f else 1.18f,
            tintColor = resolvedTint,
            rimIntensity = rimIntensity,
            isDark = effectiveIsDark,
            backdropColor = backdropColor,
            touchPos = touchPos,
            touchGlow = touchGlow,
            backdropState = activeBackdrop!!,
            modifier = Modifier.matchParentSize(),
        )
        val glassContentColor = if (effectiveIsDark) Color.White else MaterialTheme.colorScheme.onSurface
        CompositionLocalProvider(LocalContentColor provides glassContentColor) {
            content()
        }
    }
}
