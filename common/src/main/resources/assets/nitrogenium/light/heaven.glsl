// Sun, moon and stars.

/** Direction in which the picture looks and the one to its right, in the world. Set before anything here is called. */
vec3 worldAhead = vec3(0.0, 0.0, 1.0), worldRight = vec3(1.0, 0.0, 0.0);

/**
 * Place of a direction round a thing in the sky, on the glass of the picture. A wide view draws what is near its edges out, and a square
 * that becomes a slab there looks painted on; measured like this it keeps its form wherever it is. {@code up}: what is above for the thing.
 */
vec2 onGlass(vec3 dir, vec3 at, vec3 up) {
    float c = dot(at, worldAhead), e = dot(dir, worldAhead);
    if (c < 0.2 || e < 0.05) return vec2(99.0);
    vec3 v = normalize(up * c - at * dot(up, worldAhead)), off = dir / e - at / c;
    return vec2(dot(off, cross(v, worldAhead)), dot(off, v));
}

/** The direction that stands for one: things in the sky are made of points of this size. {@code grain}: their size. */
vec3 onDots(vec3 dir, vec3 at, float grain) {
    vec3 up = normalize(vec3(0.0, 1.0, 0.0) - at * at.y);
    vec2 q = onGlass(dir, at, up);
    if (q.x > 50.0) return -at;
    if (grain > 0.0) q = (floor(q / grain) + 0.5) * grain;
    return normalize(at + cross(up, at) * q.x + up * q.y);
}
#ifdef NITRO_HEAVEN
#include "night.glsl"
#include "day.glsl"
#endif

/** Square of the sun or the moon around a direction: position in it, -1..1 inside. */
vec2 onSquare(vec3 dir, vec3 centre, float size) {
    return onGlass(dir, centre, nfAxis.xyz).yx * vec2(1.0, -1.0) / size;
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

/** The moon: a square of 16 by 16 points with its craters, and the shadow line of this night. */
vec3 moon(vec3 dir) {
    vec3 m = -nfSun.xyz;
    if (dot(dir, m) < 0.8) return vec3(0.0);
    vec2 p = onSquare(dir, m, 0.066);
#ifdef NITRO_HEAVEN
    int style = NITRO_LOOK;
    if (style == BLOOD) { // it stands before something brighter: a black square in a burning wreath
        vec2 q = (floor(p * 6.0) + 0.5) / 6.0;
        float r = max(abs(q.x), abs(q.y));
        if (r < 1.0) return vec3(0.0);
        float l = mix(r, length(q), 0.75), beat = floor(nfCamera.w * 2.0) * 0.21;
        float flame = 0.45 + 1.1 * noiseSlope(q * 0.9 + vec2(9.0 - beat, beat * 0.6)).x;
        return vec3(1.0, 0.16, 0.05) * nfNight.y * (0.95 * exp(-(l - 1.0) * 4.0) + 0.42 * exp(-(l - 1.0) * 1.3)) * flame * smoothstep(4.6, 2.4, l) + vec3(1.0, 0.55, 0.30) * step(r, 1.17) * 0.9;
    }
#endif
    if (max(abs(p.x), abs(p.y)) > 1.0) return vec3(0.0);
    ivec2 cell = ivec2(floor((p * 0.5 + 0.5) * 16.0));
    vec2 q = (vec2(cell) + 0.5) / 8.0 - 1.0;
#ifdef NITRO_HEAVEN
    if (style == NEON) { // cut into bars, violet above and warm below
        float y = q.x * 0.5 + 0.5;
        if (length(q) > 1.02 || y < 0.55 && fract(y * 8.0) < 0.62 - y) return vec3(0.0);
        return mix(vec3(1.0, 0.62, 0.20), vec3(1.0, 0.16, 0.78), smoothstep(0.15, 0.85, y)) * 0.95;
    }
#endif
    // the shadow line of this night
    float phase = nfState.w * 2.0 * PI / 8.0, turn = cos(phase), side = phase < PI ? q.x : -q.x;
    float lit = nfState.w < 0.5 ? 1.0 : (nfState.w == 4.0 ? 0.0 : step(-turn * sqrt(max(0.0, 1.0 - q.y * q.y * 0.6)), side));
    // seas in two tones, craters with a bright rim towards the light
    float sea = noiseSlope(vec2(cell) * 0.27 + 3.7).x, tone = sea > 0.58 ? 0.60 : sea > 0.50 ? 0.76 : 0.96;
    const vec3 HOLES[5] = vec3[5](vec3(4.0, 11.0, 2.0), vec3(11.0, 4.0, 1.5), vec3(12.0, 12.0, 1.0), vec3(3.0, 4.0, 1.0), vec3(8.0, 8.0, 1.0));
    for (int i = 0; i < 5; i++) {
        vec2 o = vec2(cell) + 0.5 - HOLES[i].xy;
        float r = max(abs(o.x), abs(o.y)) + 0.35 * min(abs(o.x), abs(o.y));
        if (r < HOLES[i].z) tone = o.x + o.y > 0.0 ? 0.70 : 0.52;
        else if (r < HOLES[i].z + 0.9 && o.x + o.y > 0.0) tone = 1.10;
    }
    tone *= 0.96 + 0.08 * hash13(ivec3(cell, 5));
    return vec3(1.0, 0.98, 0.92) * (1.0 + vec3(nfCascade[0].w, nfCascade[1].w, nfCascade[2].w)) * tone * tone * (0.035 + lit) * 0.27;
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
    vec3 c = farColor(dir);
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
        vec2 m = onSquare(dir, -nfSun.xyz, 0.066);
        // nothing shines through the dark side of the moon
        float hidden = dot(dir, -nfSun.xyz) > 0.8 && max(abs(m.x), abs(m.y)) < 1.0 ? 1.0 : 0.0;
        if (body.a < 1.0 && hidden < 0.5) far += nightSky(dir, noise) * night * (1.0 - body.a) * smoothstep(-0.02, 0.22, dir.y);
        far += body.rgb * night * smoothstep(0.0, 0.10, dir.y);
#else
        far += stars(dir) * night * smoothstep(0.0, 0.25, dir.y);
#endif
        far += moon(dir) * smoothstep(0.0, 0.12, -nfSun.y);
    }
    float toSun = dot(dir, nfSun.xyz);
    if (toSun > 0.8 && nfSun.w > 0.5) {
        vec2 p = onSquare(dir, nfSun.xyz, 0.05);
#ifdef NITRO_HEAVEN
        float disc = sunDisc(p, seenFrom(dir), NITRO_LOOK);
#else
        float m = max(abs(p.x), abs(p.y)), soft = 0.03, disc = 1.0 - smoothstep(1.0 - soft, 1.0 + soft, m);
#endif
        far += air / max(luma(air), 0.02) * mix(2.0, 42.0, smoothstep(0.0, 0.25, nfSun.y)) * disc;
    }
    return c + far * above * clear;
}
