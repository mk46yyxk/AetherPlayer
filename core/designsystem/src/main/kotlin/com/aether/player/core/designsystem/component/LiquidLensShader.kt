package com.aether.player.core.designsystem.component

// The shader runs on the padded live backdrop only. Foreground icons and labels
// are composed afterwards and never pass through the displacement field.
internal const val LIQUID_LENS_AGSL = """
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
uniform float artwork;
uniform float3 canvasColor;
uniform float4 selector; // center.xy and half extents.zw in the visible surface

// Rounded box distance and its unit outward normal. The flat sections of the
// capsule have constant normals, so there is no seam across its midline.
float3 surface(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - halfSize + radius;
    float2 v = max(q, float2(0.0));
    float len = length(v);
    float2 n = len > 0.001 ? v / max(len, 0.001)
        : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    return float3(n * sign(p), len + min(max(q.x, q.y), 0.0) - radius);
}

float3 sampleScene(float2 uv) {
    return float3(content.eval(uv).rgb);
}

half4 main(float2 fragCoord) {
    float2 pos = fragCoord - float2(marginPx);
    float2 halfSize = resolution * 0.5;
    float2 p = pos - halfSize;
    float r = min(cornerRadius, min(halfSize.x, halfSize.y));
    float3 geom = surface(p, halfSize, r);
    float d = -geom.z;
    if (d < -1.0) return half4(0.0);
    d = max(d, 0.0);
    float2 n = geom.xy;
    float band = max(1.0, min(bezelWidth, r * 0.78));
    float u = clamp(d / band, 0.0, 1.0);
    float slope = 1.0 - u;
    float z = sqrt(max(0.0, 1.0 - slope * slope));
    // A rounded lip compresses a strip of the outside scene. Just inside it
    // the gradient changes sign, folding that strip into a narrow reflection.
    float2 delta = (pos - touchPos) / max(band * 3.2, 1.0);
    float direct = touchGlow * exp(-dot(delta, delta));
    float fold = 0.78 * (1.0 - smoothstep(0.0, 0.29, u)) - 4.5 * u * slope * slope;
    float2 uv = fragCoord + n * fold * refractionStrength * (1.0 + 0.16 * direct);
    uv -= p * (0.010 + 0.008 * direct) * z;
    float selLight = 0.0;
    float selShadow = 0.0;
    float selBody = 0.0;
    if (selector.z > 0.0) {
        float2 q = pos - selector.xy;
        float sr = min(selector.z, selector.w);
        float3 key = surface(q, selector.zw, sr);
        float depth = -key.z;
        float lift = smoothstep(0.0, 0.85, touchGlow);
        float inside = smoothstep(-0.8, 0.8, depth);
        float nearEdge = 1.0 - smoothstep(0.0, sr * 0.38, abs(depth));
        // The moving lens is part of the same field, not a second blurred panel.
        uv -= inside * lift * (q * 0.14 + key.xy * nearEdge * sr * 0.27);
        float facing = dot(key.xy, float2(-0.55, -0.835));
        float spec = pow(abs(facing), 4.0);
        float line = 1.0 - smoothstep(0.0, max(1.0, sr * 0.049), abs(depth));
        selLight = (0.10 + 0.90 * lift) * line * (0.19 + 0.67 * spec);
        selShadow = lift * nearEdge * (1.0 - inside) * (0.043 - facing * 0.029);
        selBody = inside * lift;
    }

    // Fade dispersion all the way to zero before skipping its two extra taps.
    float3 scene = sampleScene(uv);
    if (u < 0.52) {
        float2 prism = n * dispersionStrength * slope * slope * (1.0 - smoothstep(0.22, 0.52, u));
        scene.r = sampleScene(uv + prism).r;
        scene.b = sampleScene(uv - prism).b;
    }
    float3 luma = float3(0.2126, 0.7152, 0.0722);
    float gray = dot(scene, luma);
    float3 chroma = scene - float3(gray);

    // A soft knee keeps a gradient continuous as it crosses the label's
    // contrast threshold. Outside the knee the original limits still apply.
    float gap = isDark > 0.5 ? gray - 0.36 : 0.59 - gray;
    float knee = 0.06;
    float ramp = clamp(gap + knee, 0.0, 2.0 * knee);
    float correction = max(gap - knee, 0.0) + ramp * ramp / (4.0 * knee);
    float3 color = scene + correction * (isDark > 0.5 ? -0.90 : 0.90);
    color = mix(color, tintColor.rgb, tintColor.a * 0.11);
    float2 lightDir = float2(-0.48, -0.877);
    if (artwork > 0.5) {
        // Use one exposure across the whole button. The bevel changes the
        // sampled position, chroma and lighting, never the underlying tint.
        color += (vibrancy - 1.0) * chroma * slope * slope;
        // Spread the light across round controls and pills. Screen-space
        // coordinates stay continuous where the nearest edge changes.
        float roundness = r / min(halfSize.x, halfSize.y);
        float tilt = dot(p / halfSize, lightDir);
        color += 0.039 * tilt * smoothstep(0.76, 1.0, roundness);
    } else {
        // Suppress high-contrast list ink towards the actual canvas, even on
        // OLED black. Keep a trace of the unmasked scene at the outer lip.
        float contrast = abs(dot(color - canvasColor, luma));
        float neutral = 1.0 - smoothstep(0.065, 0.245, length(chroma));
        color = mix(color, canvasColor, neutral * contrast / (contrast + 0.080));
        if (u < 1.0) {
            float3 base = isDark > 0.5 ? float3(0.132, 0.139, 0.154) : float3(0.994, 0.996, 1.0);
            float ink = 1.0 - smoothstep(0.03, 0.22, length(chroma));
            float3 rim = mix(float3(gray) + vibrancy * chroma, base, 0.12 + 0.40 * ink - 0.07 * selBody);
            rim = mix(rim, tintColor.rgb, tintColor.a * 0.38);
            float limit = isDark > 0.5 ? smoothstep(0.29, 0.78, gray)
                                        : 1.0 - smoothstep(0.08, 0.70, gray);
            rim = mix(rim, base, limit * 0.13);
            color = mix(color, rim, slope * slope);
        }
    }
    color *= 1.0 - selShadow;

    // Grazing highlights, with a distinct upper-left and lower-right glint.
    float px = max(1.1, bezelWidth * 0.066);
    float lip = 1.0 - smoothstep(0.0, px * 1.12, d);
    float facing = dot(n, lightDir);
    float glint = pow(abs(facing), 5.0);
    float edge = 1.0 - smoothstep(0.0, px * 2.9, d);
    // A second peak inside a small button reads as a concentric ring.
    float caustic = slope * slope * glint;
    float reflection = lip * (0.11 + glint * (0.56 + 0.21 * facing))
                     + caustic * (0.05 + 0.08 * direct);
    reflection += direct * (0.05 + 0.32 * edge) + selLight;
    color *= 1.0 - edge * (1.0 - lip) * (0.075 - 0.044 * facing);
    // Fade directional lighting before the nearest edge changes on the flat face.
    reflection += artwork * (0.070 * slope * slope + 0.12 * lip) * (0.5 + 0.5 * facing);
    // A small caustic along the arc keeps its silhouette readable on black.
    reflection += (0.07 + 0.105 * glint) * edge * (1.0 - gray);
    color = mix(color, float3(1.0), clamp(reflection * rimIntensity, 0.0, 1.0));
    return half4(half3(clamp(color, float3(0.0), float3(1.0))), 1.0);
}
"""
