package com.stoicstrides.exercitium.ui.glass

/** What both kinds of glass share: looking through to the page's background, bent and split a little at the edges. */
private const val SEEING = """
uniform shader sharp;
uniform shader soft;
uniform float dp;
uniform float2 at;
uniform float dark;
uniform float2 sun;

// Never so small that it could underflow, which can draw a hairline on some renderers.
float fall(float x) { return exp(max(x, -30.0)); }

half3 through(float2 p, float2 bend, float frost) {
    half3 k = half3(sharp.eval(p + at - bend * 0.92).r, sharp.eval(p + at - bend).g, sharp.eval(p + at - bend * 1.08).b);
    return mix(k, soft.eval(p + at - bend).rgb, half(frost));
}
// A little noise, so that soft light doesn't show steps.
half grain(float2 p) { return half((fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 160.0); }
"""

/** One flat piece with a rounded edge. The same recipe as the glass in Filex, with a pressed state and solid metal added. */
internal const val PIECE = SEEING + """
uniform float2 size;
uniform float bow;
uniform float frost;
uniform float solid;
uniform float press;
uniform float shade;
uniform float amount;
uniform float4 tint;

// How far outside the edge a point is. Corners start gently, except on a circle, which stays one.
float outside(float2 p, float e) {
    float2 q = abs(p - size * 0.5) - size * 0.5 + bow;
    float2 m = max(q, 0.0);
    return pow(pow(m.x, e) + pow(m.y, e), 1.0 / e) + min(max(q.x, q.y), 0.0) - bow;
}

half4 main(float2 p) {
    // Well inside a piece it's flat, and there's nothing to bend. That's most of a large panel, so it's done the quick way.
    float2 side = size * 0.5 - abs(p - size * 0.5);
    if (solid < 0.5 && min(side.x, side.y) > max(min(mix(16.0, 26.0, press) * dp, min(size.x, size.y) * 0.5), bow) + dp) {
        half3 f = frost > 0.99 ? soft.eval(p + at).rgb : mix(sharp.eval(p + at).rgb, soft.eval(p + at).rgb, half(frost));
        f = mix(half3(dot(f, half3(0.3, 0.59, 0.11))), f, 1.25);
        f = mix(f, half3(tint.rgb), half(amount)) + half(mix(0.02, 0.05, dark) * (1.0 - p.y / size.y) + press * 0.10);
        return half4(clamp(f + grain(p), half3(0.0), half3(1.0)), 1.0);
    }
    float e = bow >= min(size.x, size.y) * 0.5 - 0.6 ? 2.0 : 2.4;
    float d = outside(p, e);
    float s = max(outside(p - float2(0.0, 4.0 * dp), e), 0.0) / (min(11.0 * dp, size.y * 0.5) * max(shade, 0.1) + dp);
    half under = half(mix(0.15, 0.40, dark) * min(shade, 1.0) * fall(-s * s * 2.0) * (1.0 - 0.45 * press));
    if (d > 1.0) return half4(0.0, 0.0, 0.0, under);
    float2 q = abs(p - size * 0.5) - size * 0.5 + bow;
    float2 n = q.x > 0.0 && q.y > 0.0 ? normalize(pow(q, float2(e - 1.0))) : q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0);
    n *= sign(p - size * 0.5 + 0.001);
    // Flat in the middle and curved at the edge. Pressing it flattens the curve and spreads the bend inwards.
    float curve = min(mix(16.0, 26.0, press) * dp, min(size.x, size.y) * 0.5);
    float h = clamp(1.0 + d / curve, 0.001, 1.0);
    float round = sqrt(max(1.0 - h * h, 0.0));
    float2 bend = n * (1.0 - round) * curve * 1.9;
    float along = dot(n, sun);
    half3 k;
    if (solid > 0.5) {
        k = half3(tint.rgb) * half(0.60 + 0.40 * round) + half3(tint.rgb) * half(max(along, 0.0) * h * 0.36 - max(-along, 0.0) * h * h * 0.32);
        float2 g = (p - size * float2(0.36, 0.28)) / (min(size.x, size.y) * 0.24);
        k += half(0.42 * fall(-dot(g, g)));
    } else {
        k = through(p, bend, frost);
        half grey = dot(k, half3(0.3, 0.59, 0.11));
        k = mix(half3(grey), k, half(1.25 + 0.5 * h * h));
        k += (k - half3(grey) * 0.5) * half(mix(-0.04, 0.4, dark) * h * h * h * (1.0 - amount));
        k = mix(k, half3(tint.rgb), half(amount));
        k += half(mix(0.02, 0.05, dark) * (1.0 - p.y / size.y));
        // Light gathered along the far side, in the glass's own colour.
        k += mix(half3(tint.rgb), half3(1.0), 0.5) * half(max(-along, 0.0) * pow(h, 5.0) * mix(0.07, 0.16, dark));
        k += half(press * 0.10 * round);
    }
    float lit = along > 0.0 ? along * along : along * along * 0.6;
    float l = (d + 0.9 * dp) / (0.75 * dp);
    k += half(fall(-l * l) * (0.10 + 0.66 * lit) * mix(1.0, 0.8, dark) * (solid > 0.5 ? 0.6 : 1.0));
    k += half(fall(d / (min(5.0 * dp, curve * 0.5))) * lit * mix(0.10, 0.15, dark));
    // On something light, it's the thin dark line around it that shows where it ends.
    k -= half((1.0 - dark) * fall(-d * d / (0.5 * dp * dp)) * 0.18);
    half cover = half(clamp(0.5 - d, 0.0, 1.0));
    k = clamp(k + grain(p), half3(0.0), half3(1.0));
    return half4(k * cover, cover + under * (1.0 - cover));
}
"""

/** The timer: a hollow tube, filled part of the way round with something that glows. */
internal const val TUBE = SEEING + """
uniform float2 mid;
uniform float2 ring;
uniform float4 fill;
uniform float time;
uniform float4 warm;
uniform float4 below;

float hash(float n) { return fract(sin(n * 12.9898) * 43758.5453); }

half3 poured(half3 c, float u, float side, float an, float into) {
    float round = sqrt(max(1.0 - u * u, 0.0));
    half3 k = c * half(0.52 + 0.55 * round + 0.35 * side) + c * half(0.25 * smoothstep(-6.0 * dp, 0.0, into));
    return k + c * half(0.11 * sin(an * 62.8319 - time * 1.3 + sin(an * 25.1327 + time) * 2.0) * round);
}

half4 main(float2 p) {
    float R = ring.x, w = ring.y;
    float2 q = p - mid;
    float len = length(q);
    float2 dir = q / max(len, 0.01);
    float td = abs(len - R) - w;
    float2 n = dir * sign(len - R + 0.001);
    float sd = max(abs(length(q - float2(0.0, 5.0 * dp)) - R) - w, 0.0) / (9.0 * dp);
    float a = td > 0.0 ? mix(0.13, 0.34, dark) * fall(-sd * sd * 2.0) : 0.0;

    float an = atan(q.x, -q.y) / 6.2831853;
    if (an < 0.0) an += 1.0;
    float f = fill.x;
    float end = f * 6.2831853;
    // The end of it rocks, and sends a ripple back along the top.
    float behind = (f - an) * 6.2831853 * R;
    float room = w - 3.2 * dp;
    float lip = room - abs(fill.z) * 1.6 * dp * (1.0 + sin(behind / (5.0 * dp) + time * 9.0)) * fall(-max(behind, 0.0) / (46.0 * dp));
    if (an > 0.5 + 0.5 * f) lip = room;
    float tilt = fill.z * (len - R) * 0.5 / R;
    float at_ = an - tilt / 6.2831853;
    float ld = (at_ < f ? abs(len - R) : min(length(q - float2(0.0, -R)), length(q - float2(sin(end), -cos(end)) * R))) - lip;
    if (f < 0.002) ld = 99.0 * dp;
    if (f > 0.998) ld = abs(len - R) - room;

    half3 glow = half3(warm.rgb) * half(fall(-max(ld, 0.0) / (26.0 * dp)) * (0.10 + 0.26 * fill.w) * mix(0.5, 1.0, dark) * step(0.002, f) * smoothstep(33.0 * dp, 8.0 * dp, td));
    if (td > 0.7) {
        half ga = max(glow.r, max(glow.g, glow.b));
        return half4(glow, half(a) * (1.0 - ga) + ga);
    }
    float h = clamp(1.0 + td / w, 0.001, 1.0);
    half3 k = through(p, n * (1.0 - sqrt(max(1.0 - h * h, 0.0))) * w * 1.9, 0.0);
    half grey = dot(k, half3(0.3, 0.59, 0.11));
    k = mix(half3(grey), k, half(1.25 + 0.5 * h * h));
    k += (k - half3(grey) * 0.5) * half(mix(-0.04, 0.4, dark) * h * h);
    k += half((1.0 - dark) * 0.10) + glow;
    float u = clamp((len - R) / room, -1.0, 1.0);
    float side = dot(dir * u, sun);
    if (fill.y > 0.5) k = mix(k, poured(half3(below.rgb), u, side, an, abs(len - R) - room), half(clamp(0.5 - (abs(len - R) - room), 0.0, 1.0)));
    if (ld < 1.0) {
        half3 liq = poured(half3(warm.rgb), u, side, an, ld);
        for (int i = 0; i < 11; i++) {
            float b = float(i);
            float bf = fract(hash(b) + time * (0.006 + 0.012 * hash(b + 9.0)));
            float ba = bf * 6.2831853;
            float br = R + (hash(b + 3.0) - 0.5) * room * 1.1;
            float bd = (length(q - float2(sin(ba), -cos(ba)) * br) - (1.1 + 2.2 * hash(b + 5.0)) * dp) / dp;
            if (bf < f - 0.012) liq += mix(half3(warm.rgb), half3(1.0), 0.7) * half(fall(-bd * bd * 2.2) * 0.55 + smoothstep(0.6, -0.6, bd) * 0.12);
        }
        k = mix(k, liq, half(clamp(0.5 - ld, 0.0, 1.0)));
    }
    float along = dot(n, sun);
    float lit = along > 0.0 ? along * along : along * along * 0.6;
    float l = (td + 0.9 * dp) / (0.75 * dp);
    k += half(fall(-l * l) * (0.12 + 0.70 * lit) * mix(1.0, 0.8, dark));
    k += half(fall(td / (4.0 * dp)) * lit * 0.16);
    // The long gleam that shows it's a tube.
    float gl = dot(dir, sun);
    float gx = (len - R - w * 0.42 * sign(gl)) / (1.8 * dp);
    k += half(fall(-gx * gx) * pow(max(abs(gl), 0.001), 2.2) * (gl > 0.0 ? 0.75 : 0.32));
    k -= half((1.0 - dark) * fall(-td * td / (0.5 * dp * dp)) * 0.18);
    half cover = half(clamp(0.5 - td, 0.0, 1.0));
    k = clamp(k + grain(p), half3(0.0), half3(1.0));
    return half4(k * cover, cover + half(a) * (1.0 - cover));
}
"""
