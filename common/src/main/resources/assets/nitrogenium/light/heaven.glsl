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

uniform sampler2D Moon; // the game's own picture of it, or that of a resource pack: eight phases, four in a row

/** The moon as everybody knows it, but it shines: the air round it is lit. */
vec3 moon(vec3 dir) {
    vec3 m = -nfSun.xyz;
    if (dot(dir, m) < 0.7) return vec3(0.0);
    vec2 p = onSquare(dir, m, 0.2);
    float phase = nfState.w, full = 0.12 + 0.88 * abs(4.0 - phase) / 4.0;
    vec3 tint = vec3(0.74, 0.94, 1.10) * (1.0 + vec3(nfCascade[0].w, nfCascade[1].w, nfCascade[2].w)), light = vec3(0.0);
    if (max(abs(p.x), abs(p.y)) < 1.0) {
        vec2 q = vec2(0.5 - 0.5 * p.x, 0.5 + 0.5 * p.y);
        ivec2 size = textureSize(Moon, 0) / ivec2(4, 2), at = clamp(ivec2(q * vec2(size)), ivec2(0), size - 1);
        vec4 t = texelFetch(Moon, at + size * ivec2(int(mod(phase, 4.0)), int(phase / 4.0)), 0);
        light = toLinear(t.rgb) * t.a * 0.46;
    }
    float far = length(p) * 5.0; // in half widths of the moon itself
    return (light + full * (0.060 * exp(-max(far - 1.0, 0.0) * 1.35) + 0.016 * exp(-far * 0.33)) * smoothstep(5.0, 3.0, length(p)) * smoothstep(0.23, 0.27, max(abs(p.x), abs(p.y)))) * tint; // its dark side stays dark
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
        if (NITRO_PLACE < 1.5) return ashAir(dir, 1e4).rgb;
        return nfFogColor.rgb;
    }
    vec3 c = farColor(dir);
#ifdef NITRO_HEAVEN
    c = deepNight(c, dir);
#endif
    c += nfFlash.rgb * (0.06 + 0.45 * pow(max(dot(dir, normalize(vec3(cos(nfFlash.w), 0.25, sin(nfFlash.w)))), 0.0), 5.0));
    float above = smoothstep(-0.012, 0.012, dir.y), clear = 1.0 - nfState.z;
    if (above <= 0.0) return c;
#ifdef NITRO_HEAVEN
    c = daySky(c, dir);
#endif
    vec3 air = texelFetch(nitroLightTable, ivec2(6, 0), 0).rgb;
    vec3 far = vec3(0.0);
    float night = smoothstep(0.02, -0.16, nfSun.y);
    if (night > 0.0) {
#ifdef NITRO_HEAVEN
        vec4 body = nightBodies(dir);
        vec2 m = onSquare(dir, -nfSun.xyz, 0.05);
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
        float m = max(abs(p.x), abs(p.y)), disc = 1.0 - smoothstep(0.97, 1.03, m);
        far += air / max(luma(air), 0.02) * mix(2.0, 42.0, smoothstep(0.0, 0.25, nfSun.y)) * disc;
    }
    return c + far * above * clear;
}
