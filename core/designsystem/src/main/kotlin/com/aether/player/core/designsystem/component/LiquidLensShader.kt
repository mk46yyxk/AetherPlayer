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
    float core = smoothstep(0.22, 0.90, u);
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

    // The input is prefiltered once. Keep the lip crisp and diffuse fine
    // lettering under the central reading area without flattening cover art.
    float3 scene = sampleScene(uv);
    if (u < 0.52) {
        float2 prism = n * dispersionStrength * slope * slope;
        scene.r = sampleScene(uv + prism).r;
        scene.b = sampleScene(uv - prism).b;
    }
    if (core > 0.001 && artwork < 0.5) {
        float saturation = max(scene.r, max(scene.g, scene.b)) - min(scene.r, min(scene.g, scene.b));
        float2 a = float2(0.32, 0.14) * band;
        float2 b = float2(-a.y, a.x);
        float3 neighbors = sampleScene(uv + a) + sampleScene(uv - a)
                         + sampleScene(uv + b) + sampleScene(uv - b);
        scene = mix(scene, neighbors * 0.25, core * (0.78 - 0.46 * smoothstep(0.06, 0.32, saturation)));
    }
    float gray = dot(scene, float3(0.2126, 0.7152, 0.0722));
    float3 chroma = scene - float3(gray);
    float ink = 1.0 - smoothstep(0.03, 0.22, length(chroma));
    float3 color = float3(gray) + vibrancy * chroma;

    // Compress luminance contrast more than chroma. Dark glass must remain
    // visible over a black OLED canvas as well as over bright artwork.
    float3 base = isDark > 0.5 ? float3(0.132, 0.139, 0.154) : float3(0.994, 0.996, 1.0);
    float veil = mix(0.12, 0.34, core) + ink * (0.40 + core * 0.15);
    // Artwork is already softened and has no underlying list text to suppress.
    if (artwork > 0.5) veil = 0.14 + 0.11 * core;
    color = mix(color, base, veil - 0.07 * selBody);
    color = mix(color, tintColor.rgb, tintColor.a * 0.38);
    float limit = isDark > 0.5 ? smoothstep(0.29, 0.78, gray)
                                : 1.0 - smoothstep(0.08, 0.70, gray);
    color = mix(color, base, limit * (0.13 + 0.34 * core));
    color *= 1.0 - selShadow;

    // Grazing highlights, with a distinct upper-left and lower-right glint.
    float px = max(1.1, bezelWidth * 0.066);
    float lip = 1.0 - smoothstep(0.0, px * 1.12, d);
    float facing = dot(n, float2(-0.48, -0.877));
    float glint = pow(abs(facing), 5.0);
    float edge = 1.0 - smoothstep(0.0, px * 2.9, d);
    float caustic = (1.0 - smoothstep(0.0, 0.20, abs(u - 0.24))) * glint;
    float reflection = lip * (0.11 + glint * (0.56 + 0.21 * facing))
                     + caustic * (0.05 + 0.08 * direct);
    reflection += direct * (0.05 + 0.32 * edge) + selLight;
    color *= 1.0 - edge * (1.0 - lip) * (0.075 - 0.044 * facing);
    // Fade directional lighting before the nearest edge changes on the flat face.
    reflection += artwork * (0.055 * slope + 0.12 * lip) * (0.5 + 0.5 * facing);
    // A small caustic along the arc keeps its silhouette readable on black.
    reflection += (0.07 + 0.105 * glint) * edge * (1.0 - gray);
    color = mix(color, float3(1.0), clamp(reflection * rimIntensity, 0.0, 1.0));
    return half4(half3(clamp(color, float3(0.0), float3(1.0))), 1.0);
}
"""
