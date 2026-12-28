// Bodies in space: a moon with its craters, a world of gas with rings. Every ray that meets one is followed to its surface, so it has
// a relief, a side in the light and one in the dark, and is sharp however closely one looks.

/** Direction in which the picture looks, in the space of the stars that are counted. Set before anything here is called. */
vec3 skyAhead = vec3(0.0, 0.0, 1.0);

/** Smooth noise in space, 0..1. */
float grain3(vec3 p) {
    vec3 c = floor(p), f = p - c;
    ivec3 i = ivec3(c);
    f = f * f * (3.0 - 2.0 * f);
    float a = mix(hash13(i), hash13(i + ivec3(1, 0, 0)), f.x), b = mix(hash13(i + ivec3(0, 1, 0)), hash13(i + ivec3(1, 1, 0)), f.x);
    float d = mix(hash13(i + ivec3(0, 0, 1)), hash13(i + ivec3(1, 0, 1)), f.x), e = mix(hash13(i + ivec3(0, 1, 1)), hash13(i + ivec3(1, 1, 1)), f.x);
    return mix(mix(a, b, f.y), mix(d, e, f.y), f.z);
}

float grains(vec3 p, int octaves) {
    float sum = 0.0, high = 0.5, all = 0.0;
    for (int i = 0; i < octaves; i++) {
        sum += grain3(p) * high;
        all += high;
        p = p.yzx * 2.03 + 5.1;
        high *= 0.5;
    }
    return sum / all;
}

/** Craters of one size: xyz the slope they give the ground, w how bright their dust is. */
vec4 craters(vec3 n, float many, float deep, int seed) {
    vec3 p = n * many, base = floor(p - 0.5);
    vec4 all = vec4(0.0);
    for (int i = 0; i < 8; i++) {
        vec3 cell = base + vec3(i & 1, i >> 1 & 1, i >> 2);
        vec3 h = hash33(ivec3(cell) + seed), g = hash33(ivec3(cell) + seed + 57);
        if (g.x < 0.35) continue;
        vec3 mid = normalize(cell + 0.2 + 0.6 * h) * many, off = p - mid;
        float size = 0.14 + 0.34 * g.y * g.y, r = length(off) / size;
        if (r > 2.2) continue;
        // a bowl, a rim round it, and what was thrown out
        float slope = r < 1.0 ? smoothstep(0.15, 0.85, r) * smoothstep(1.02, 0.86, r) * 1.6 : -0.9 * smoothstep(0.98, 1.08, r) * exp(-(r - 1.0) * 3.4);
        all.xyz += off / max(length(off), 1e-4) * slope * deep * (0.5 + 0.5 * g.z);
        all.w += (r < 1.0 ? -0.05 : 0.16 * exp(-(r - 1.0) * 2.6)) * step(0.55, g.z) + 0.045 * smoothstep(0.98, 0.9, r) * smoothstep(0.80, 0.9, r);
    }
    return all;
}

/** Where a ray meets a ball: xyz its place on it (length 1), w: how near the ray comes to the middle, in radii. */
vec4 onBall(vec3 dir, vec3 at, float size) {
    float c = dot(dir, at);
    vec3 side = (dir - at * c) / max(size, 1e-4);
    float r = length(side);
    return vec4(side - at * sqrt(max(1.0 - r * r, 0.0)), c > 0.0 ? r : 9.0);
}

/** A moon of stone. {@code sun}: where its light comes from. a: what it hides. */
vec4 stoneMoon(vec3 dir, vec3 at, float size, vec3 sun, vec3 tint, float seed) {
    vec4 b = onBall(dir, at, size);
    float soft = clamp(skyPoint / size, 0.002, 0.2);
    if (b.w > 1.0 + soft) return vec4(0.0);
    // its axes, always the same side towards us
    vec3 u = normalize(cross(at, nfAxis.xyz + vec3(0.0013, 0.0, 0.0))), v = cross(u, at), n = b.xyz, q = vec3(dot(n, u), dot(n, v), dot(n, at)) + seed;
    vec3 m = q - seed;
    float seas = grains(q * 1.55 + 3.0, 4) + 0.16 * (grains(q * 6.0, 3) - 0.5), dark = smoothstep(0.50, 0.58, seas);
    vec4 k = craters(m, 3.2, 0.42 * (1.0 - 0.6 * dark), int(seed) + 11) + craters(m, 8.0, 0.40 * (1.0 - 0.5 * dark), int(seed) + 23);
    if (skyPoint < size * 0.03) k += craters(m, 21.0, 0.34, int(seed) + 41);
    if (skyPoint < size * 0.010) k += craters(m, 55.0, 0.28, int(seed) + 67);
    // two young ones whose dust has flown over half of it
    float young = 0.0;
    for (int i = 0; i < 2; i++) {
        vec3 c = normalize(i == 0 ? vec3(0.22, -0.72, -0.66) : vec3(-0.52, 0.18, -0.84)), o = m - c * dot(m, c);
        float far = acos(clamp(dot(m, c), -1.0, 1.0)), a = atan(dot(o, cross(c, vec3(0.0, 1.0, 0.0))), o.y);
        float ray = pow(noiseSlope(vec2(a * (i == 0 ? 5.5 : 4.0) + 20.0, float(i) * 7.0)).x, 2.2) * (0.6 + 0.8 * noiseSlope(vec2(a * 19.0 + 60.0, far * 9.0)).x);
        young += (exp(-far * 3.0) * ray * 0.55 + exp(-far * far * 420.0) * 0.45) * (i == 0 ? 1.0 : 0.7);
    }
    vec3 up = normalize(n + (u * k.x + v * k.y + at * k.z));
    float rough = 0.90 + 0.20 * grains(q * 17.0, 3);
    float ground = mix(0.62, 0.22, dark) * rough + k.w + young * 0.42;
    // dust throws light back to where it comes from: a full moon is a flat disc
    float in1 = dot(up, sun), out1 = max(dot(up, -dir), 0.05), low = smoothstep(-0.03, 0.09, dot(n, sun));
    float lit = low * max(in1, 0.0) / (max(in1, 0.0) + out1) * 1.7;
    return vec4(tint * ground * (lit + 0.010), 1.0 - smoothstep(1.0 - soft, 1.0 + soft, b.w));
}

/** How much of the ring lies at this distance from the middle, in radii of the world. */
float ringAt(float r, float fine) {
    if (r < 1.24 || r > 2.34) return 0.0;
    float wide = noiseSlope(vec2(r * 9.0, 4.0)).x, lines = mix(0.5, noiseSlope(vec2(r * 46.0, 8.0)).x, sat(1.0 - fine * 30.0)), hair = mix(0.5, noiseSlope(vec2(r * 170.0, 2.0)).x, sat(1.0 - fine * 110.0));
    float a = 0.18 + 0.55 * smoothstep(1.48, 1.56, r) + 0.20 * wide;
    a *= 0.55 + 0.55 * lines + 0.25 * (hair - 0.5);
    a *= 1.0 - 0.93 * smoothstep(0.045, 0.030, abs(r - 1.985)); // the gap a moon has swept
    a *= 1.0 - 0.8 * smoothstep(0.010, 0.005, abs(r - 2.235));
    return sat(a * smoothstep(1.24, 1.34, r) * smoothstep(2.34, 2.31, r));
}

/** A world of gas with its rings. */
vec4 ringedWorld(vec3 dir, vec3 at, float size, vec3 pole, vec3 sun) {
    vec4 b = onBall(dir, at, size);
    if (b.w > 2.5) return vec4(0.0);
    float soft = clamp(skyPoint / size, 0.002, 0.2);
    vec4 seen = vec4(0.0);
    vec3 u = normalize(cross(pole, at)), w = cross(u, pole);
    if (b.w < 1.0 + soft) {
        vec3 n = b.xyz;
        float lat = dot(n, pole), lon = atan(dot(n, u), dot(n, w)) + nfCamera.w * 0.004;
        // bands that rub against each other
        vec3 q = vec3(cos(lon), sin(lon), 0.0) * sqrt(max(1.0 - lat * lat, 0.0));
        float curl = grains(vec3(q.xy * 3.0, lat * 13.0), 4) - 0.5, small = grains(vec3(q.xy * 9.0, lat * 46.0 + curl * 5.0), 3) - 0.5;
        float y = lat + curl * 0.045 + small * 0.012;
        float band = noiseSlope(vec2(y * 7.5 + 40.0, 3.0)).x * 0.65 + noiseSlope(vec2(y * 21.0 + 11.0, 6.0)).x * 0.35;
        vec3 c = mix(vec3(0.36, 0.27, 0.52), vec3(0.93, 0.80, 0.74), smoothstep(0.28, 0.62, band));
        c = mix(c, vec3(0.86, 0.52, 0.50), smoothstep(0.55, 0.80, noiseSlope(vec2(y * 12.0 + 70.0, 1.0)).x) * 0.55);
        c *= 0.90 + 0.45 * small;
        c = mix(c, vec3(0.42, 0.50, 0.78), smoothstep(0.62, 0.95, abs(lat)) * 0.6);
        // a storm
        vec2 eye = vec2((mod(lon - 2.2 + PI, 2.0 * PI) - PI) * 0.9, (lat + 0.36) * 2.1);
        float e = length(eye);
        c = mix(c, vec3(0.98, 0.72, 0.62) * (0.8 + 0.3 * sin(e * 60.0 + atan(eye.y, eye.x) * 2.0)), smoothstep(0.17, 0.12, e) * 0.85);
        float day = dot(n, sun), edge = max(dot(n, -dir), 0.0);
        float lit = smoothstep(-0.10, 0.22, day) * (0.25 + 0.75 * max(day, 0.0)) * (0.35 + 0.65 * pow(edge, 0.45));
        // the ring throws its shadow
        float down = dot(sun, pole);
        if (lat * down < 0.0) {
            vec3 z = n - sun * (lat / down);
            lit *= 1.0 - 0.80 * ringAt(length(z), 0.02);
        }
        vec3 air = vec3(0.56, 0.62, 1.0) * pow(1.0 - edge, 3.0) * smoothstep(-0.25, 0.35, day) * 0.55;
        seen = vec4(c * (lit + 0.004) + air, 1.0 - smoothstep(1.0 - soft, 1.0 + soft, b.w));
        seen.rgb *= seen.a;
    }
    // its breath of air, outside of the edge
    if (b.w > 1.0) seen.rgb += vec3(0.50, 0.58, 1.0) * exp(-(b.w - 1.0) * 55.0) * 0.16 * smoothstep(-0.3, 0.5, dot(b.xyz, sun)) * (1.0 - seen.a);
    // the ring: a sheet without thickness
    float slant = dot(dir, pole), t = dot(at, pole) / (abs(slant) < 1e-4 ? 1e-4 : slant);
    if (t > 0.0) {
        vec3 p = (dir * t - at) / size;
        float r = length(p), a = ringAt(r, soft * 1.5 / max(abs(slant), 0.1));
        bool behind = b.w < 1.0 && dot(p, at) > b.w * 0.0 + dot(b.xyz, at);
        if (a > 0.0 && !behind) {
            float along = dot(p, sun), off = sqrt(max(dot(p, p) - along * along, 0.0)), shadow = along < 0.0 ? smoothstep(0.97, 1.03, off) : 1.0;
            // ice shines on, grains in front of the light glow
            vec3 ice = mix(vec3(0.78, 0.66, 0.66), vec3(0.96, 0.90, 0.84), noiseSlope(vec2(r * 14.0, 9.0)).x) * (0.62 + 0.5 * pow(max(dot(dir, sun), 0.0), 6.0)) * (0.02 + shadow);
            seen.rgb = seen.rgb * (1.0 - a) + ice * a;
            seen.a = seen.a * (1.0 - a) + a;
        }
    }
    return seen;
}
