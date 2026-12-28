#version 330 core
#include "space.glsl"
// Everything in the far sky that is wide and stands still, in every direction: the band of the galaxy with its dust,
// nebulae, or what surrounds the star of the End. Drawn once for each style, a tile per frame, and only read after that.
uniform float Size;     // of the whole picture, in points
uniform int Style;      // number of the style (LightSettings.Look)
uniform int Place;      // 0 the night, 1 the End
uniform vec3 Heart;     // direction to the star of the End
uniform vec3 Core;      // centre of the galaxy, among the stars
uniform vec3 Pole;      // its pole
uniform vec3 Zenith;    // what is overhead at midnight
uniform sampler2D Stars; // from row 16 on: lines between stars, two ends each (Constellations.java)
uniform int Lines;
out vec4 result;

const float HEAVEN_EDGE = 0.0166;

vec3 directionAt(vec2 uv) {
    vec2 p = (uv - HEAVEN_EDGE) / (1.0 - 2.0 * HEAVEN_EDGE) * 2.0 - 1.0;
    // behind the edge the other half goes on
    if (abs(p.x) > 1.0) p = vec2(sign(p.x) * 2.0 - p.x, -p.y);
    if (abs(p.y) > 1.0) p = vec2(-p.x, sign(p.y) * 2.0 - p.y);
    vec3 d = vec3(p.x, 1.0 - abs(p.x) - abs(p.y), p.y);
    if (d.y < 0.0) d.xz = (1.0 - abs(d.zx)) * vec2(d.x < 0.0 ? -1.0 : 1.0, d.z < 0.0 ? -1.0 : 1.0);
    return normalize(d);
}

struct Manner {
    vec3 core, arm, near, other; // the middle of the galaxy, its arms, two kinds of nebulae
    float light, dust, clouds;   // of the band; how much of the nebulae
};

Manner manner() {
    Manner m = Manner(vec3(1.0, 0.80, 0.56), vec3(0.62, 0.74, 1.0), vec3(1.0, 0.30, 0.42), vec3(0.30, 0.62, 1.0), 1.0, 1.0, 0.45);
    if (Style == 1) m = Manner(vec3(1.0, 0.66, 0.32), vec3(1.0, 0.84, 0.62), vec3(1.0, 0.42, 0.18), vec3(1.0, 0.72, 0.30), 1.1, 0.9, 0.6);
    if (Style == 2) m = Manner(vec3(0.78, 0.92, 1.0), vec3(0.42, 0.68, 1.0), vec3(0.20, 0.55, 1.0), vec3(0.20, 0.95, 0.85), 0.8, 0.9, 0.3);
    if (Style == 3) m = Manner(vec3(1.0, 0.60, 0.30), vec3(0.22, 0.62, 0.78), vec3(1.0, 0.48, 0.20), vec3(0.12, 0.62, 0.72), 1.1, 1.3, 0.8);
    if (Style == 4) m = Manner(vec3(1.0, 0.78, 0.45), vec3(0.50, 0.66, 1.0), vec3(1.0, 0.18, 0.62), vec3(0.10, 0.85, 0.80), 1.1, 1.0, 2.2);
    if (Style == 5) m = Manner(vec3(1.0), vec3(0.8), vec3(0.8), vec3(0.6), 0.75, 1.8, 0.2);
    if (Style == 6) m = Manner(vec3(1.0, 0.86, 0.25), vec3(0.92, 0.30, 0.85), vec3(1.0, 0.35, 0.65), vec3(0.35, 0.85, 1.0), 1.5, 0.5, 0.4);
    if (Style == 7) m = Manner(vec3(1.0, 0.80, 0.90), vec3(0.36, 0.58, 1.0), vec3(0.55, 0.42, 1.0), vec3(0.20, 0.72, 1.0), 1.7, 0.8, 1.0);
    if (Style == 8) m = Manner(vec3(1.0, 0.28, 0.82), vec3(0.28, 0.42, 1.0), vec3(1.0, 0.12, 0.68), vec3(0.08, 0.85, 1.0), 1.2, 1.0, 1.7);
    if (Style == 9) m = Manner(vec3(0.62, 1.0, 0.66), vec3(0.14, 0.78, 0.36), vec3(0.10, 0.90, 0.35), vec3(0.30, 0.80, 0.55), 0.9, 1.0, 0.5);
    if (Style == 10) m = Manner(vec3(1.0, 0.76, 0.50), vec3(0.86, 0.68, 0.60), vec3(0.95, 0.50, 0.25), vec3(0.55, 0.60, 0.85), 1.2, 1.9, 0.4);
    if (Style == 11) m = Manner(vec3(1.0, 0.30, 0.14), vec3(0.75, 0.08, 0.06), vec3(1.0, 0.06, 0.04), vec3(0.60, 0.02, 0.10), 1.0, 1.6, 1.4);
    if (Style == 12) m = Manner(vec3(0.75, 1.0, 0.92), vec3(0.22, 0.62, 0.95), vec3(0.50, 0.25, 1.0), vec3(0.12, 0.90, 0.75), 1.2, 0.9, 0.9);
    if (Style == 13) m = Manner(vec3(1.0, 0.86, 0.62), vec3(0.66, 0.82, 1.0), vec3(1.0, 0.36, 0.44), vec3(0.30, 0.90, 0.60), 1.9, 1.1, 0.8);
    if (Style == 14) m = Manner(vec3(1.0, 0.82, 0.92), vec3(0.62, 0.56, 1.0), vec3(1.0, 0.52, 0.80), vec3(0.42, 0.80, 1.0), 1.2, 0.8, 1.3);
    if (Style == 15) m = Manner(vec3(1.0, 0.92, 0.78), vec3(0.86, 0.86, 0.86), vec3(0.9), vec3(0.7), 1.0, 1.3, 0.2);
    if (Style == 16) m = Manner(vec3(1.0), vec3(0.9), vec3(0.9), vec3(0.8), 1.2, 1.1, 0.4);
    if (Style == 17) m = Manner(vec3(1.0, 0.56, 0.30), vec3(0.16, 0.74, 0.64), vec3(1.0, 0.44, 0.18), vec3(0.10, 0.85, 0.66), 1.2, 1.2, 1.1);
    return m;
}

// ---------------------------------------------------------------- the night

/**
 * The galaxy from inside, as it is: a disc of stars with arms, a bulge in the middle, and clouds of dust and gas in its plane. The way
 * through it is walked from here outwards, so near clouds are large and hide what is behind them. Lengths in thousands of light years / 3.
 */
vec3 galaxyBand(vec3 d, Manner m) {
    vec3 side = cross(Pole, Core), v = vec3(dot(d, Core), dot(d, side), dot(d, Pole));
    vec3 light = vec3(0.0), through = vec3(1.0);
    float high = smoothstep(0.62, 0.22, abs(v.z)); // out of the plane there is little of it
    if (high <= 0.0) return light;
    const int STEPS = 44;
    float before = 0.0, shift = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);
    for (int i = 0; i < STEPS; i++) {
        float k = (float(i) + 0.25 + 0.5 * shift) / float(STEPS), t = 0.10 + 15.5 * k * k, dt = t - before;
        before = t;
        vec3 p = v * t + vec3(-8.0, 0.0, 0.035); // the middle of the galaxy is the origin
        if (abs(p.z) > 2.2) break;
        float R = length(p.xy), turn = atan(p.y, p.x) * 2.0 + log(R + 0.3) * 6.2;
        float arm = pow(0.5 + 0.5 * cos(turn + 1.1), 1.7);
        // clouds in space, not on the sky
        float big = noise3(p * vec3(0.95, 0.95, 1.6) + 7.0), mid = fbm(p * vec3(2.3, 2.3, 4.2) + big, 4);
        float disc = exp(-R / 3.1) * exp(-abs(p.z) / (0.11 + 0.014 * R)) * (0.55 + 1.15 * arm) * (1.0 + 0.9 * mid);
        float bulge = exp(-dot(p * vec3(1.0, 1.0, 1.45), p * vec3(1.0, 1.0, 1.45)) / 2.6);
        vec3 glow = m.arm * max(disc, 0.0) * 6.4 + m.core * (bulge * 1.9 + max(disc, 0.0) * 1.5 * smoothstep(6.0, 1.5, R));
        // dust: a thin layer, torn into clouds and threads
        float layer = exp(-abs(p.z + 0.16 * big + 0.05 * mid) / (0.085 + 0.05 * max(big, 0.0))), threads = 1.0 - 2.4 * abs(noise3(p * vec3(2.6, 2.6, 5.0) + mid * 1.4));
        float dust = layer * (0.25 + 2.1 * smoothstep(0.02, 0.50, mid + 0.42 * threads - 0.10 + 0.20 * arm)) * smoothstep(0.5, 2.0, R) * m.dust;
        // gas that shines by itself where stars are born
        float born = layer * smoothstep(0.30, 0.62, fbm(p * vec3(2.7, 2.7, 4.0) - 13.0, 3) + 0.14 * arm) * smoothstep(14.0, 5.0, R);
        glow += (m.near * born * 1.5 + m.other * layer * smoothstep(0.34, 0.66, fbm(p * vec3(2.1, 2.1, 3.0) + 29.0, 3)) * 0.8) * m.clouds;
        light += glow * through * dt * 0.30;
        through *= exp(-dust * dt * vec3(1.35, 1.95, 2.8));
        if (through.r < 0.02) break;
    }
    // stars too many to tell apart
    float crowd = noise3(d * 110.0) * 0.30 + noise3(d.zxy * 190.0 + 7.0) * 0.40 + noise3(d.yzx * 330.0) * 0.45;
    light *= 1.0 + 0.8 * crowd * smoothstep(0.02, 0.25, luma(light));
    return max(light, 0.0) * m.light * 1.35 * high;
}

/** Light out of a cloud of gas that has a depth: lamps inside it, and a near side that is dark before them. */
vec3 gasCloud(vec3 d, vec3 from, vec3 one, vec3 two, float much) {
    vec3 light = vec3(0.0);
    float through = 1.0, shift = fract(sin(dot(gl_FragCoord.xy, vec2(39.346, 11.135))) * 24634.6345);
    const int STEPS = 26;
    for (int i = 0; i < STEPS; i++) {
        float t = 0.55 + 3.4 * (float(i) + 0.3 + 0.4 * shift) / float(STEPS);
        vec3 p = d * t + from;
        float big = noise3(p * 0.62 + 3.0), form = fbm(p * 1.25 + big * 1.4, 4), rib = 1.0 - 2.2 * abs(noise3(p * 2.6 + form * 1.6));
        float dens = smoothstep(0.10 - much, 0.62 - much * 0.6, form + 0.28 * rib * smoothstep(-0.2, 0.3, form));
        if (dens <= 0.003) continue;
        // where lamps are near
        float lamp = smoothstep(0.02, 0.48, noise3(p * 0.85 - 11.0)), kind = smoothstep(-0.22, 0.26, noise3(p * 0.55 + 23.0));
        float edge = fbm((p + 0.16) * 1.25 + big * 1.4, 3), relief = clamp(0.55 + (form - edge) * 2.6, 0.12, 1.6);
        float step1 = exp(-dens * 0.42);
        light += mix(one, two, kind) * (0.05 + 1.5 * lamp * lamp) * relief * through * (1.0 - step1);
        through *= step1;
        if (through < 0.03) break;
    }
    return light;
}

/** Seen from above, as from the bottom of a whirl: the arms run down around the zenith. */
vec3 whirl(vec3 d, Manner m) {
    vec3 u = normalize(cross(Zenith, vec3(0.31, 0.2, 0.93))), v = cross(Zenith, u);
    float r = acos(clamp(dot(d, Zenith), -1.0, 1.0)), t = atan(dot(d, v), dot(d, u));
    float bend = fbm(d * 2.3 + 5.0, 5), fine = fbm(d * 8.0, 5);
    float turn = t * 2.0 + log(r + 0.05) * 5.2 + bend * 1.6;
    float arm = pow(0.5 + 0.5 * cos(turn), 2.2), lane = pow(0.5 + 0.5 * cos(turn + 1.25), 5.0);
    float fall = exp(-r * 1.9) * smoothstep(1.9, 1.0, r);
    vec3 c = m.arm * arm * fall * (1.7 + 2.6 * fine) + m.core * (exp(-r * 7.0) * 2.4 + exp(-r * r * 60.0) * 2.0);
    c *= exp(-lane * smoothstep(0.05, 0.3, r) * (1.0 + 1.5 * max(ridges(d * 6.0, 4), 0.0)) * vec3(1.2, 1.0, 0.8));
    float g = smoothstep(0.15, 0.6, fbm(d * 5.0 + 31.0, 5) + 0.12);
    c += mix(m.near, m.other, 0.5 + 0.5 * sin(t * 2.0 + r * 5.0)) * g * arm * fall * 2.2;
    float crowd = max(noise3(d * 105.0), 0.0);
    return max(c * (1.0 + crowd * 1.6), 0.0) * m.light * 0.9;
}

/** Clouds of gas away from the band. */
vec3 nebulae(vec3 d, Manner m) { return gasCloud(d, vec3(2.0, -1.0, 4.0), m.near, m.other, 0.10) * 2.2; }

vec3 night(vec3 d) {
    Manner m = manner();
    vec3 c = Style == 12 ? whirl(d, m) : galaxyBand(d, m);
    if (Style == 4) c += nebulae(d, m) * 0.42;
    if (Style == 8) c += nebulae(d, m) * 0.30;
    if (Style == 14) c += nebulae(d, m) * 0.20;
    if (Style == 1) { // the band glows into the whole sky, as dust does in the light of a near star
        float lat = asin(clamp(dot(d, Pole), -1.0, 1.0));
        c += m.arm * exp(-abs(lat) * 2.6) * 0.10;
    }
    if (Style == 11) { // the sky is cracked
        float bend = fbm(d * 2.6, 5);
        float vein = pow(max(ridges(d * 1.9 + bend * 0.5, 6), 0.0), 9.0);
        c += vec3(1.0, 0.07, 0.03) * vein * (0.9 + bend) * 2.6;
    }
    if (Style == 13) c += vec3(0.10, 0.30, 0.16) * (0.35 + 0.8 * max(fbm(d * 1.3, 4), 0.0)) * 0.10;
    if (Style == 6) { // drawn with a few flat colours
        float l = max(luma(c), 1e-4), n = 5.0, k = pow(l / 1.2, 0.5) * n;
        k = floor(k) + smoothstep(0.35, 0.65, fract(k));
        c *= pow(k / n, 2.0) * 1.2 / l;
    }
    return max(c, 0.0);
}

/** Lines of the figures: how much of one is here. */
float lines(vec3 d) {
    float on = 0.0, thin = max(0.0021, 1.9 / Size);
    for (int i = 0; i < Lines; i++) {
        ivec2 at = ivec2(i * 2 % 96, 16 + i * 2 / 96);
        vec3 a = texelFetch(Stars, at, 0).xyz, b = texelFetch(Stars, at + ivec2(1, 0), 0).xyz, ab = b - a, m = (a + b) * 0.5;
        if (dot(d, m) < 0.9) continue;
        vec3 p = d / dot(d, normalize(cross(ab, cross(a, b)))) * length(cross(a, b)) / length(ab);
        float t = clamp(dot(p - a, ab) / dot(ab, ab), 0.0, 1.0), len = length(ab);
        float far = length(p - a - ab * t);
        // they do not touch the stars
        float free = smoothstep(0.012, 0.020, t * len) * smoothstep(0.012, 0.020, (1.0 - t) * len);
        on = max(on, free * exp(-sq(far / thin)));
    }
    return on;
}

// ---------------------------------------------------------------- the End

/** Behind the hole: gas very far away, the light of it already old, and other galaxies as grains. */
vec3 end(vec3 d) {
    vec3 c = gasCloud(d, vec3(-3.0, 7.0, 1.0), vec3(0.16, 0.06, 0.34), vec3(0.03, 0.17, 0.22), 0.02) * 0.95 + vec3(0.0035, 0.0020, 0.0070);
    float crowd = noise3(d * 90.0) * 0.5 + noise3(d.zxy * 170.0) * 0.5;
    return max(c * (1.0 + 0.8 * crowd), 0.0);
}

void main() {
    vec3 d = directionAt(gl_FragCoord.xy / Size);
    if (Place == 1) result = vec4(end(d) * 0.16, 0.0);
    else result = vec4(night(d) * 0.060, lines(d));
}
