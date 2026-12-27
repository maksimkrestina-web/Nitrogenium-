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

vec3 galaxyBand(vec3 d, Manner m) {
    vec3 side = cross(Pole, Core);
    float bend = fbm(d * 1.7 + 11.0, 4), fine = fbm(d * 7.0 + 3.0, 5);
    float lat = asin(clamp(dot(d, Pole), -1.0, 1.0)) + bend * 0.10, lon = atan(dot(d, side), dot(d, Core));
    float mid = exp(-lon * lon / 0.38), wide = mix(0.115, 0.215, mid);
    float a = lat / wide;
    float band = exp(-pow(abs(a), 1.5)) * (0.34 + 0.16 * cos(lon)) + mid * exp(-a * a * 1.9) * 0.95;
    band *= 0.72 + 0.75 * fine + 0.35 * bend;
    // dust lies in the plane: it swallows blue before red
    float ridge = ridges(d * 3.1 + vec3(bend, fine, -bend) * 0.55, 5), grains = fbm(d * 15.0 + 5.0, 4);
    float lane = smoothstep(0.40, 0.95, ridge + 0.30 * exp(-sq(lat * 14.0 + bend * 2.0)) + grains * 0.22) * exp(-sq(lat / (wide * 0.85)));
    vec3 through = exp(-lane * m.dust * vec3(1.7, 2.3, 3.2));
    vec3 c = mix(m.arm, m.core, sat(mid * 1.1 * exp(-a * a * 0.6) + 0.10)) * max(band, 0.0);
    c *= through;
    // stars too many to tell apart
    float crowd = noise3(d * 70.0) * 0.45 + noise3(d.zxy * 122.0 + 7.0) * 0.55;
    c *= 1.0 + 1.5 * max(crowd, 0.0) * sat(band * 1.5);
    // clouds of gas along the plane
    float where = exp(-sq(lat / (wide * 1.15)));
    float g1 = smoothstep(0.20, 0.62, fbm(d * 4.3 + 21.0, 5) + 0.10), g2 = smoothstep(0.22, 0.66, fbm(d * 3.4 - 17.0, 5) + 0.06);
    c += (m.near * g1 * g1 + m.other * g2 * g2 * 0.7) * where * m.clouds * 0.75 * mix(vec3(1.0), through, 0.7);
    return c * m.light;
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
vec3 nebulae(vec3 d, Manner m) {
    vec3 q = d * 2.1 + 0.9 * vec3(fbm(d * 2.0 + 41.0, 4), fbm(d * 2.0 - 23.0, 4), fbm(d * 2.0 + 77.0, 4));
    float a = smoothstep(0.10, 0.62, fbm(q, 6)), b = smoothstep(0.12, 0.62, fbm(q * 1.25 + 9.0, 6));
    float net = pow(max(ridges(q * 2.2 + 2.0, 5), 0.0), 3.0);
    return m.near * a * a * (0.6 + 1.6 * net) + m.other * b * b * (0.6 + 1.4 * net) + mix(m.near, m.other, 0.5) * a * b * net * 2.0;
}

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

/**
 * The star that is left of a world burst long ago: shells of its gas, one in the other, threads and knots
 * that point away from it, and a web of light through the void.
 */
vec3 end(vec3 d) {
    vec3 u = normalize(cross(Heart, vec3(0.0, 1.0, 0.0))), v = cross(u, Heart);
    float r = acos(clamp(dot(d, Heart), -1.0, 1.0)), t = atan(dot(d, v), dot(d, u));
    float slow = fbm(d * 2.2 + 3.0, 5), quick = fbm(d * 9.0 - 6.0, 6);
    // the void
    vec3 q = d * 1.6 + 0.5 * vec3(slow, fbm(d * 2.2 + 31.0, 4), fbm(d * 2.2 - 19.0, 4));
    float web = pow(max(ridges(q * 1.7, 6), 0.0), 7.0), mist = max(0.35 + 0.9 * fbm(q * 0.9 + 8.0, 5), 0.0);
    vec3 c = vec3(0.060, 0.026, 0.115) * mist * mist + vec3(0.30, 0.16, 0.62) * web * 0.55 * mist;
    c += vec3(0.05, 0.28, 0.30) * pow(max(fbm(q * 1.4 - 21.0, 5) + 0.15, 0.0), 2.5) * 0.9;
    // shells, drawn out along one axis
    float along = cos(2.0 * (t - 0.62)), s = r / (1.0 + 0.30 * along) * (1.0 + 0.34 * slow + 0.10 * quick);
    vec3 dirs = vec3(cos(t), sin(t), 0.0);
    float rays = noise3(dirs * 13.0 + vec3(0.0, 0.0, r * 2.2)) * 0.6 + noise3(dirs * 34.0 + vec3(0.0, 0.0, r * 3.0 + 5.0)) * 0.4;
    float threads = max(ridges(d * 7.0 + slow * 1.3, 5), 0.0);
    float k1 = exp(-sq((s - 0.155) / 0.020)), k2 = exp(-sq((s - 0.255) / 0.040)), k3 = exp(-sq((s - 0.42) / 0.075)), k4 = exp(-sq((s - 0.66) / 0.13));
    float in1 = smoothstep(0.165, 0.05, s), in2 = smoothstep(0.30, 0.12, s), in3 = smoothstep(0.52, 0.2, s);
    c += vec3(0.34, 0.92, 1.00) * (k1 * (0.35 + 1.9 * threads * threads + 0.5 * max(rays, 0.0)) + in1 * 0.20);
    c += vec3(0.16, 0.62, 0.95) * (k2 * (0.35 + 1.2 * threads * threads + 0.8 * rays) + in2 * 0.13);
    c += vec3(0.62, 0.20, 1.00) * (k3 * (0.20 + 1.5 * threads * threads + 1.3 * max(rays, 0.0)) + in3 * 0.10);
    c += vec3(1.00, 0.16, 0.62) * (k4 * (0.04 + 1.0 * pow(threads, 3.0) + 0.7 * sq(max(rays, 0.0)) * 2.0));
    // knots with tails between the second and the third shell
    float knots = smoothstep(0.25, 0.75, noise3(vec3(dirs.xy * 21.0, r * 9.0))) * smoothstep(0.22, 0.30, s) * smoothstep(0.55, 0.36, s);
    c += vec3(0.95, 0.55, 0.85) * knots * 0.35;
    c += vec3(0.40, 0.16, 0.75) * exp(-r * 2.6) * 0.32;
    // dark dust before it
    float veil = smoothstep(0.42, 1.0, ridges(d * 3.0 - 9.0 + quick * 0.25, 6) + slow * 0.35);
    c *= 1.0 - 0.72 * veil * smoothstep(0.10, 0.30, r);
    return max(c, 0.0);
}

void main() {
    vec3 d = directionAt(gl_FragCoord.xy / Size);
    if (Place == 1) result = vec4(end(d) * 0.16, 0.0);
    else result = vec4(night(d) * 0.060, lines(d));
}
