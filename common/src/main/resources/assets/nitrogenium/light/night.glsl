// The far sky, sharp and moving: stars, figures, galaxies and what each style has of its own; and the star of the End.
#ifndef NITRO_CLOUD_NOISE
#define NITRO_CLOUD_NOISE
uniform sampler3D nitroNoise;
#endif
uniform sampler2D nitroStars; // bright stars by place: xy in the cell, z: brightness, w: heat (Constellations.java)

/** Size of a point of the picture on the sky. Set before anything here is called. */
float skyPoint = 0.001;
#include "bodies.glsl"
/** Sideways and upwards on the picture, among the stars. */
vec3 skyRight = vec3(1.0, 0.0, 0.0), skyUp = vec3(0.0, 1.0, 0.0);
/** How many points of the far sky lie along a quarter of its circle: as large as those of the sun and the moon. */
const float SKY_DOTS = 128.0;

/** A small way on the sphere as the picture shows it: wide pictures draw stars out towards their edges, and stars are points. */
vec3 onGlass(vec3 off, vec3 at) {
    float c = max(dot(at, skyAhead), 0.25);
    return off / c - at * (dot(off, skyAhead) / (c * c));
}

/** How much of a square of this half size covers a point of the picture; squares smaller than that get pale. */
float onStar(vec3 off, float half1) {
    vec2 q = abs(vec2(dot(off, skyRight), dot(off, skyUp)));
    q = clamp((half1 - q) / skyPoint + 0.5, 0.0, 1.0) * min(1.0, 2.0 * half1 / skyPoint);
    return q.x * q.y;
}

// number of the style; a program made for one style knows it already
#ifndef NITRO_LOOK
#define NITRO_LOOK int(nfNight.x + 0.5)
#endif
const int NEUTRAL = 0, WARM = 1, COLD = 2, CINEMATIC = 3, VIVID = 4, NOIR = 5, NOON = 6, SUMMER = 7, NEON = 8, CODE = 9, DUNE = 10, BLOOD = 11,
          DEEP = 12, STONE = 13, OTHER = 14, FILM = 15, NIGHTCAM = 16, CUPRUM = 17;

// ---- the sphere as six faces, so that stars can be counted by cells

vec2 onFace(vec3 d, out int face) {
    vec3 a = abs(d);
    vec2 p;
    if (a.x >= a.y && a.x >= a.z) { face = d.x > 0.0 ? 0 : 1; p = d.yz / a.x; }
    else if (a.y >= a.z) { face = d.y > 0.0 ? 2 : 3; p = d.zx / a.y; }
    else { face = d.z > 0.0 ? 4 : 5; p = d.xy / a.z; }
    return atan(p) * (2.0 / PI) + 0.5;
}

vec3 fromFace(vec2 p, int face) {
    p = tan((p - 0.5) * (0.5 * PI));
    float s = (face & 1) == 0 ? 1.0 : -1.0;
    return normalize(face < 2 ? vec3(s, p) : face < 4 ? vec3(p.y, s, p.x) : vec3(p, s));
}

/** The far lights, drawn with points like everything else up here: a few tones, and where two meet they are mixed point by point. */
vec3 heavenDots(vec2 p, int face, float tones) {
    vec2 cell = floor(p * SKY_DOTS);
    vec3 c = textureLod(nitroHeaven, heavenUv(fromFace((cell + 0.5) / SKY_DOTS, face)), 0.0).rgb;
    float l = luma(c), h = hash13(ivec3(ivec2(cell), face)), k = sqrt(l * 9.0) * tones, tone = floor(k + h) / tones;
    return c * (tone * tone / 9.0) / max(l, 1e-5) * nfNight.y;
}

/** Colour of a star by its heat, 0 red .. 1 blue. */
vec3 heatColor(float h) {
    vec3 c = h < 0.45 ? mix(vec3(1.0, 0.52, 0.26), vec3(1.0, 0.93, 0.82), h / 0.45) : mix(vec3(1.0, 0.93, 0.82), vec3(0.52, 0.70, 1.0), (h - 0.45) / 0.55);
    return c;
}

/** What a style makes of the colour of a star. */
vec3 starColor(float h, int style) {
    vec3 c = heatColor(h);
    if (style == WARM) return mix(c, vec3(1.0, 0.78, 0.46), 0.6);
    if (style == COLD) return mix(c, vec3(0.66, 0.88, 1.0), 0.6);
    if (style == NOIR || style == NIGHTCAM) return vec3(1.0);
    if (style == NOON) return h < 0.34 ? vec3(1.0, 0.84, 0.22) : h < 0.67 ? vec3(1.0, 0.50, 0.78) : vec3(0.45, 0.92, 1.0);
    if (style == NEON) return h < 0.5 ? vec3(1.0, 0.30, 0.80) : vec3(0.25, 0.85, 1.0);
    if (style == CODE) return vec3(0.45, 1.0, 0.55);
    if (style == BLOOD) return mix(vec3(1.0, 0.16, 0.08), vec3(1.0, 0.62, 0.42), h * h);
    if (style == CUPRUM) return h < 0.4 ? vec3(1.0, 0.56, 0.30) : vec3(0.42, 0.95, 0.84);
    return c;
}

/** One layer of small stars: at most one in a cell. */
vec3 starLayer(vec3 d, vec2 p, int face, float cells, int seed, float many, float bright, int style) {
    vec2 at = p * cells;
    ivec3 cell = ivec3(ivec2(floor(at)), face * 16 + seed);
    vec3 r = hash33(cell);
    if (r.x > many) return vec3(0.0);
    vec3 q = hash33(cell + ivec3(7919, 104, 3));
    vec3 star = fromFace((floor(at) + 0.25 + 0.5 * q.xy) / cells, face);
    float strong = r.y * r.y * r.y, on = onStar(onGlass(d - star, star), bright * (0.0016 + 0.0016 * strong));
    if (on <= 0.0) return vec3(0.0);
    float twinkle = 1.0 + 0.30 * sin(nfCamera.w * (1.5 + 3.0 * q.z) + r.z * 40.0);
    return starColor(r.z, style) * on * bright * (0.22 + 0.85 * strong) * twinkle;
}

/** Bright stars, among them those of the figures. */
vec3 brightStars(vec3 d, vec2 p, int face, float up, int style) {
    vec3 light = vec3(0.0);
    vec2 at = p * 16.0, base = floor(at - 0.5);
    for (int i = 0; i < 4; i++) {
        vec2 cell = base + vec2(i & 1, i >> 1);
        if (cell.x < 0.0 || cell.y < 0.0 || cell.x > 15.0 || cell.y > 15.0) continue;
        vec4 s = texelFetch(nitroStars, ivec2(int(cell.x) + face * 16, int(cell.y)), 0);
        if (s.z <= 0.0) continue;
        vec2 away = at - cell - s.xy;
        if (dot(away, away) > 0.075) continue;
        vec3 star = fromFace((cell + s.xy) / 16.0, face), off = d - star;
        if (dot(off, off) > 0.002) continue;
        off = onGlass(off, star);
        float far = length(off);
        if (far > 0.024) continue;
        float beat = s.w * 91.0, near = 1.0 - smoothstep(0.006, 0.024, far);
        // low over the horizon the air makes them dance
        float twinkle = 1.0 + mix(0.38, 0.10, up) * sin(nfCamera.w * (5.0 + fract(beat) * 6.0) + beat * 7.0) * sin(nfCamera.w * 2.3 + beat);
        float core = onStar(off, 0.0021 + 0.0022 * s.z) * 1.1;
        float halo = 0.0000042 / (far * far + 0.0000120) * near;
        light += mix(starColor(s.w, style), vec3(1.0), core * 0.5) * (core * 1.5 + halo * 0.34) * s.z * twinkle;
    }
    return light;
}

/** An island of stars far away, seen at a slant. */
vec3 farGalaxy(vec3 d, vec3 centre, float size, float spin, float slant, vec3 middle, vec3 arms) {
    float near = dot(d, centre);
    if (near < 1.0 - 0.6 * size * size) return vec3(0.0);
    vec3 u = normalize(cross(centre, vec3(0.3, 1.0, 0.2))), v = cross(centre, u);
    vec2 p = vec2(dot(d, u), dot(d, v)) / (near * size);
    p = vec2(p.x * cos(spin) + p.y * sin(spin), (p.y * cos(spin) - p.x * sin(spin)) / slant);
    float r = length(p);
    if (r > 1.0) return vec3(0.0);
    float a = atan(p.y, p.x), turn = a * 2.0 - log(r + 0.06) * 4.6;
    float n = noiseSlope(p * 7.0 + 20.0).x * 0.6 + noiseSlope(p * 17.0 + 50.0).x * 0.4;
    float arm = pow(0.5 + 0.5 * cos(turn + n * 1.5), 1.6), lane = pow(0.5 + 0.5 * cos(turn + 1.3 + n), 6.0);
    float fall = exp(-r * 3.4) * smoothstep(1.0, 0.55, r);
    vec3 c = arms * (0.12 + arm * (0.55 + 0.9 * n)) * fall * 1.6 + middle * (exp(-r * r * 70.0) * 1.5 + exp(-r * 9.0) * 0.7);
    c *= 1.0 - 0.65 * lane * smoothstep(0.06, 0.2, r) * (0.4 + n);
    float knots = smoothstep(0.74, 0.92, noiseSlope(p * 26.0).x) * arm * fall;
    return c + vec3(1.0, 0.35, 0.5) * knots * 1.4;
}

// ---- what single styles have

/** Curtains of light in the upper air, over the pole. */
vec3 aurora(vec3 dir, float noise) {
    if (dir.y < 0.03) return vec3(0.0);
    int steps = nfNight.z > 0.5 ? 22 : 12;
    float t = nfCamera.w * 0.020;
    vec3 light = vec3(0.0);
    vec2 middle = dir.xz / (dir.y + 0.06) * 0.55;
    if (length(middle) > 3.4) return light;
    float place = 0.16 + 0.84 * smoothstep(0.30, 0.66, noiseSlope(middle * 0.50 - t * 0.6 + 31.0).x);
    for (int i = 0; i < steps; i++) {
        float h = (float(i) + noise) / float(steps), high = 1.0 + 0.85 * h;
        vec2 p = dir.xz / (dir.y + 0.06) * high * 0.42;
        float far = length(p);
        if (far > 2.6) continue;
        // curtains hang side by side and drift; each is folded many times
        float row = p.y * 0.62 + 1.25 * noiseSlope(p * vec2(0.62, 0.40) + vec2(t, -t * 0.6)).x + 0.30 * noiseSlope(p * 2.1 + vec2(-t * 2.0, t)).x;
        float d = (fract(row) - 0.5) * 7.5, fold = exp(-d * d * (d > 0.0 ? 1.0 : 7.0));
        if (fold < 0.01) continue;
        float w = p.x + p.y * 0.35 + 0.25 * noiseSlope(p * 1.7 + 4.0).x;
        float stripe = 0.22 + 0.95 * noiseSlope(vec2(w * 13.0, t * 14.0)).x * (0.35 + noiseSlope(vec2(w * 37.0, t * 9.0 + 7.0)).x);
        float fade = exp(-h * 3.0) * smoothstep(0.0, 0.07, h) * smoothstep(2.6, 0.9, far);
        vec3 c = mix(vec3(0.10, 1.0, 0.52), vec3(0.42, 0.22, 1.0), smoothstep(0.12, 0.75, h));
        c = mix(vec3(0.9, 0.25, 0.55), c, smoothstep(0.0, 0.09, h));
        light += c * fold * stripe * place * fade;
    }
    return light * (4.6 / float(steps)) * smoothstep(0.03, 0.20, dir.y);
}

/** All of the night behind the clouds, as light of its own. */
vec3 nightSky(vec3 dir, float noise) {
    int style = NITRO_LOOK, face;
    // the turn of the sky, once for all three
    float s1 = sin(nfAxis.w), c1 = cos(nfAxis.w);
    vec3 k = nfAxis.xyz, side = k * s1;
    mat3 turn = mat3(c1) + (1.0 - c1) * outerProduct(k, k) + mat3(0.0, side.z, -side.y, -side.z, 0.0, side.x, side.y, -side.x, 0.0);
    vec3 d = turn * dir;
    skyAhead = turn * worldAhead;
    skyRight = turn * worldRight;
    skyUp = cross(skyRight, skyAhead);
    vec2 p = onFace(d, face);
    vec3 far = heavenDots(p, face, 6.0), light = far * 0.26;
    float up = smoothstep(0.0, 0.5, dir.y);
    float more = style == STONE ? 1.5 : style == NIGHTCAM ? 1.8 : style == NEON || style == CODE || style == NOIR ? 0.55 : 1.0;
    float crowd = sat(luma(far) * 22.0);
    light += starLayer(d, p, face, 30.0, 1, 0.26 * more, 1.0, style);
    // the band of the galaxy is a crowd of small stars first of all
    light += starLayer(d, p, face, 74.0, 2, (0.05 + 0.55 * crowd) * more, 0.66, style);
    if (nfNight.z > 0.5) light += starLayer(d, p, face, 128.0, 3, (0.02 + 0.62 * crowd) * more, 0.46, style);
    light += brightStars(d, p, face, up, style);
    vec3 e = fromFace((floor(p * 300.0) + 0.5) / 300.0, face); // an island of stars, far away: finer points
    light += farGalaxy(e, normalize(vec3(0.939, -0.218, -0.265)), 0.075, 0.6, 0.38, vec3(1.0, 0.82, 0.60), vec3(0.52, 0.66, 1.0)) * 0.08;
    if (style == CUPRUM) light += starColor(0.62, style) * textureLod(nitroHeaven, heavenUv(d), 0.0).a * nfNight.y * smoothstep(0.965, 0.992, dot(dir, worldAhead)) * 0.042; // somebody stands there

    if (style == COLD) light += aurora(dir, noise) * 0.105;
    return light;
}

/** The other world of the one style that has one: its light, and in a what it hides. {@code sun}: where its light comes from. */
vec4 bodies(vec3 dir, vec3 sun) {
    const vec3 AT = vec3(0.4207, 0.4608, -0.7814);
    if (dot(dir, AT) < 0.6) return vec4(0.0);
    return ringedWorld(onDots(dir, AT, 0.0095), AT, 0.125, normalize(vec3(0.34, 0.86, 0.38)), sun);
}

/** The same by night: something under the horizon still shines on them. */
vec4 nightBodies(vec3 dir) {
    if (NITRO_LOOK != OTHER) return vec4(0.0);
    vec4 b = bodies(dir, normalize(vec3(-0.55, 0.50, 0.62)));
    return vec4(b.rgb * 0.40, b.a);
}

#include "hole.glsl"
