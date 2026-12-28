// Sun, moon and stars.
#ifdef NITRO_HEAVEN
#include "night.glsl"
#include "day.glsl"
#endif

/** Square of the sun or the moon around a direction: position in it, -1..1 inside. */
vec2 onSquare(vec3 dir, vec3 centre, float size) {
    vec3 side = cross(nfAxis.xyz, centre);
    return vec2(dot(dir, nfAxis.xyz), dot(dir, side)) / size;
}

vec3 stars(vec3 dir) {
    // turn with the sky
    float a = nfAxis.w;
    vec3 k = nfAxis.xyz;
    vec3 d = dir * cos(a) + cross(k, dir) * sin(a) + k * dot(k, dir) * (1.0 - cos(a));
    vec3 light = vec3(0.0);
    for (int layer = 0; layer < 2; layer++) {
        float grid = layer == 0 ? 90.0 : 170.0;
        vec3 q = d * grid;
        ivec3 cell = ivec3(floor(q));
        vec3 r = hash33(cell + layer * 511);
        if (r.x > (layer == 0 ? 0.030 : 0.035)) continue;
        vec3 at = normalize(vec3(cell) + 0.25 + 0.5 * hash33(cell + 91));
        float size = 0.0011 + 0.0007 * r.y;
        float on = smoothstep(size, size * 0.35, length(d - at));
        float twinkle = 0.8 + 0.2 * sin(nfCamera.w * (2.0 + 4.0 * r.z) + r.y * 40.0);
        vec3 tint = mix(vec3(1.0, 0.82, 0.62), vec3(0.72, 0.84, 1.0), r.z);
        light += tint * on * twinkle * (layer == 0 ? 0.55 : 0.2) * (0.35 + 2.0 * r.y * r.y);
    }
    return light;
}

vec3 moon(vec3 dir) {
    vec3 m = -nfSun.xyz;
    if (dot(dir, m) < 0.9) return vec3(0.0);
    vec2 p = onSquare(dir, m, 0.062);
#ifdef NITRO_HEAVEN
    int style = NITRO_LOOK;
    if (style == BLOOD) { // it stands before something brighter: a black disc in a burning wreath
        vec2 q = (floor(p * 6.0) + 0.5) / 6.0;
        float r = length(q);
        vec2 a = q / r;
        if (r < 1.0) return vec3(0.0);
        float flame = 0.55 + 0.9 * noiseSlope(a * 2.6 + 9.0 - nfCamera.w * 0.05).x * noiseSlope(a * 6.0 + vec2(-5.0, nfCamera.w * 0.07)).x;
        return vec3(1.0, 0.16, 0.05) * nfNight.y * (0.95 * exp(-(r - 1.0) * 5.5) + 0.42 * flame * exp(-(r - 1.0) * 1.5)) * smoothstep(5.2, 2.5, r) + vec3(1.0, 0.62, 0.36) * 0.8 * step(r, 1.17);
    }
#endif
#ifdef NITRO_HEAVEN
    if (style != NEON) { // a body of its own, and the light falls on it from where this night has it
        float phase1 = nfState.w * 2.0 * PI / 8.0;
        vec3 tint = vec3(1.0, 0.98, 0.92) * (1.0 + vec3(nfCascade[0].w, nfCascade[1].w, nfCascade[2].w)), from = normalize(-m * cos(phase1) + nfAxis.xyz * sin(phase1) + cross(nfAxis.xyz, m) * 0.18);
        return bodySeen(dir, Body(m, 0.066, 12.0, ROCK, tint, tint * 0.42, nfAxis.xyz, 0.0, 0.0), from, 2.0).rgb * 1.15;
    }
#endif
    if (max(abs(p.x), abs(p.y)) > 1.0) return vec3(0.0);
    vec2 cell = floor((p * 0.5 + 0.5) * 12.0);
    vec2 q = (cell + 0.5) / 6.0 - 1.0;
#ifdef NITRO_HEAVEN
    if (style == NEON) { // cut into bars, violet above and warm below
        float y = p.x * 0.5 + 0.5;
        if (length(p) > 1.0 || y < 0.55 && fract(y * 11.0) < 0.62 - y) return vec3(0.0);
        return mix(vec3(1.0, 0.62, 0.20), vec3(1.0, 0.16, 0.78), smoothstep(0.15, 0.85, y)) * 0.95;
    }
#endif
    // the shadow line of this night
    float phase = nfState.w * 2.0 * PI / 8.0, turn = cos(phase);
    float side = phase < PI ? q.x : -q.x;
    float lit = nfState.w < 0.5 ? 1.0 : (nfState.w == 4.0 ? 0.0 : step(-turn * sqrt(max(0.0, 1.0 - q.y * q.y * 0.6)), side));
    float n = noiseSlope(cell * 0.36 + 3.7).x;
    float seas = mix(1.0, 0.62, smoothstep(0.45, 0.62, n)) * (0.92 + 0.08 * hash13(ivec3(cell, 5)));
    return vec3(1.0, 0.98, 0.92) * (1.0 + vec3(nfCascade[0].w, nfCascade[1].w, nfCascade[2].w)) * seas * (0.02 + lit) * 1.1;
}

/** Everything behind the clouds. {@code noise}: another number for every pixel. */
vec3 heaven(vec3 dir, float noise) {
    if (NITRO_PLACE > 0.5) {
        if (NITRO_PLACE > 1.5 && NITRO_PLACE < 2.5) { // the End
#ifdef NITRO_HEAVEN
            return endSky(dir, noise);
#else
            // a dim violet mist with far lights
            float a = noiseSlope(dir.xz * 3.1 + dir.y * 2.0).x, b = noiseSlope(dir.zy * 6.3 - dir.x * 3.0).x;
            return vec3(0.020, 0.012, 0.034) * (0.5 + 1.6 * a * b) + stars(dir) * 0.35;
#endif
        }
        return nfFogColor.rgb;
    }
    vec3 c = skyColor(dir);
#ifdef NITRO_HEAVEN
    c = deepNight(c, dir);
#endif
    float above = smoothstep(-0.012, 0.012, dir.y), clear = 1.0 - nfState.z;
    if (above <= 0.0) return c;
#ifdef NITRO_HEAVEN
    c = daySky(c, dir, noise);
#endif
    vec3 air = texelFetch(nitroLightTable, ivec2(6, 0), 0).rgb;
    vec3 far = vec3(0.0);
    float night = smoothstep(0.02, -0.16, nfSun.y);
    if (night > 0.0) {
#ifdef NITRO_HEAVEN
        vec4 body = nightBodies(dir);
        vec2 m = onSquare(dir, -nfSun.xyz, 0.062);
        // nothing shines through the dark side of the moon
        float hidden = dot(dir, -nfSun.xyz) > 0.9 && length(m) < 1.06 ? 1.0 : 0.0;
        vec4 q = nfInvViewProj * vec4(0.0, 0.0, 1.0, 1.0);
        if (body.a < 1.0 && hidden < 0.5) far += nightSky(dir, normalize(q.xyz / q.w), noise) * nfNight.y * night * (1.0 - body.a) * smoothstep(-0.02, 0.22, dir.y);
        far += body.rgb * night * smoothstep(0.0, 0.10, dir.y);
#else
        far += stars(dir) * night * smoothstep(0.0, 0.25, dir.y);
#endif
        far += moon(dir) * smoothstep(0.0, 0.12, -nfSun.y);
    }
    float toSun = dot(dir, nfSun.xyz);
    if (toSun > 0.95 && nfSun.w > 0.5) {
        vec2 p = onSquare(dir, nfSun.xyz, 0.05);
#ifdef NITRO_HEAVEN
        float disc = sunDisc(p, seenFrom(dir), NITRO_LOOK);
#else
        float m = max(abs(p.x), abs(p.y)), soft = max(fwidth(m), 0.02), disc = 1.0 - smoothstep(1.0 - soft, 1.0 + soft, m);
#endif
        far += air / max(luma(air), 0.02) * mix(2.0, 42.0, smoothstep(0.0, 0.25, nfSun.y)) * disc;
    }
    return c + far * above * clear;
}
