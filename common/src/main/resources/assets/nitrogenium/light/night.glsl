// The far sky, sharp and moving: stars, figures, galaxies and what each style has of its own; and the star of the End.
uniform sampler2D nitroStars; // bright stars by place: xy in the cell, z: brightness, w: heat (Constellations.java)

/** Size of a point of the picture on the sky. Set before anything here is called. */
float skyPoint = 0.001;

// number of the style; a program made for one style knows it already
#ifndef NITRO_LOOK
#define NITRO_LOOK int(nfNight.x + 0.5)
#endif
const int NEUTRAL = 0, WARM = 1, COLD = 2, CINEMATIC = 3, VIVID = 4, NOIR = 5, NOON = 6, SUMMER = 7, NEON = 8, CODE = 9, DUNE = 10, BLOOD = 11,
          DEEP = 12, STONE = 13, OTHER = 14, FILM = 15, NIGHTCAM = 16, CUPRUM = 17;

/** The picture of the far lights, read without the corners of its points. */
vec4 heavenMap(vec3 d) {
    vec2 size = vec2(textureSize(nitroHeaven, 0)), p = heavenUv(d) * size - 0.5, i = floor(p), f = p - i;
    vec2 w0 = (1.0 - f) * (1.0 - f) * (1.0 - f) / 6.0, w1 = (4.0 - 6.0 * f * f + 3.0 * f * f * f) / 6.0;
    vec2 w3 = f * f * f / 6.0, w2 = 1.0 - w0 - w1 - w3;
    vec2 a = w0 + w1, b = w2 + w3, ta = (i - 0.5 + w1 / a) / size, tb = (i + 1.5 + w3 / b) / size;
    return (textureLod(nitroHeaven, ta, 0.0) * a.x + textureLod(nitroHeaven, vec2(tb.x, ta.y), 0.0) * b.x) * a.y
         + (textureLod(nitroHeaven, vec2(ta.x, tb.y), 0.0) * a.x + textureLod(nitroHeaven, tb, 0.0) * b.x) * b.y;
}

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
    vec3 star = fromFace((floor(at) + 0.18 + 0.64 * q.xy) / cells, face);
    float size = max(0.00055, skyPoint * 0.62), far = length(d - star) / size;
    if (far > 3.0) return vec3(0.0);
    // the smaller a star is than a point of the picture, the paler it gets
    float power = bright * (0.12 + pow(r.y, 5.0) * 1.6) * sq(0.0011 / max(size, 0.0011));
    float twinkle = 1.0 + 0.28 * sin(nfCamera.w * (2.0 + 5.0 * q.z) + r.z * 40.0);
    return starColor(r.z, style) * exp(-far * far) * power * twinkle;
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
        vec3 star = fromFace((cell + s.xy) / 16.0, face), off = d - star;
        float far = length(off);
        if (far > 0.045) continue;
        float beat = s.w * 91.0, near = 1.0 - smoothstep(0.012, 0.045, far);
        // low over the horizon the air makes them dance
        float twinkle = 1.0 + mix(0.38, 0.10, up) * sin(nfCamera.w * (5.0 + fract(beat) * 6.0) + beat * 7.0) * sin(nfCamera.w * 2.3 + beat);
        float size = max(0.00075, skyPoint * 0.75), k = far / size;
        float core = exp(-k * k) * 1.9 * sq(0.0012 / max(size, 0.0012));
        float halo = 0.0000065 / (far * far + 0.0000080) * near;
        vec3 side = normalize(cross(star, vec3(0.0, 1.0, 0.13)));
        vec2 q = abs(vec2(dot(off, side), dot(off, cross(side, star))));
        float rays = 0.0;
        if (style == CINEMATIC) { // drawn out sideways, as by a wide lens
            rays = exp(-q.y / max(0.00045, skyPoint * 0.45)) * exp(-q.x * 95.0) * 0.9;
        } else if (style == NOON) { // four points, drawn
            float r = s.z * 0.010 + 0.0028, e = sqrt(q.x / r) + sqrt(q.y / r);
            float w = skyPoint / r * 1.6;
            core = 0.0;
            halo *= 0.6;
            rays = (1.0 - smoothstep(1.0 - w, 1.0 + w, e)) * 1.6 / max(s.z, 0.25);
        } else if (style == FILM) { // light creeps through the film: a ring around every star
            rays = exp(-sq((far - 0.0085) / 0.0018)) * 0.10;
            halo *= 2.2;
        } else if (style == SUMMER || style == OTHER) {
            float r = 0.0022 + 0.010 * s.z, w = max(0.0004, skyPoint * 0.5);
            rays = (exp(-q.x / w) * exp(-q.y / r * 2.4) + exp(-q.y / w) * exp(-q.x / r * 2.4)) * 0.55;
        } else if (style == NEON) {
            float ring = 0.004 + 0.003 * s.z;
            rays = exp(-sq((far - ring) / max(0.0005, skyPoint * 0.6))) * 0.5;
        }
        light += mix(starColor(s.w, style), vec3(1.0), core * 0.5) * (core * 1.5 + halo * 0.34 + rays) * s.z * twinkle;
    }
    return light;
}

/** The film stayed open for a night: every star has drawn a piece of its circle. */
vec3 trails(vec3 dir) {
    vec3 k = nfAxis.xyz, u = normalize(cross(k, vec3(1.0, 0.0, 0.0))), v = cross(k, u);
    float away = acos(clamp(dot(dir, k), -1.0, 1.0)), turn = atan(dot(dir, v), dot(dir, u)) / (2.0 * PI) + nfAxis.w / (2.0 * PI);
    vec3 light = vec3(0.0);
    for (int layer = 0; layer < 2; layer++) {
        float rings = layer == 0 ? 190.0 : 430.0, r = away * rings, ring = floor(r);
        float parts = max(1.0, floor(sin(away) * (layer == 0 ? 9.0 : 14.0))), t = fract(turn + hash13(ivec3(int(ring), layer, 3))) * parts;
        vec3 h = hash33(ivec3(int(ring), int(floor(t)), 40 + layer));
        float a = fract(t), len = 0.35 + 0.5 * h.x;
        float on = smoothstep(0.0, 0.02, a) * smoothstep(len, len - 0.03, a) * step(h.z, layer == 0 ? 0.55 : 0.38);
        float wide = max(0.0009, skyPoint * 0.7) * rings, line = exp(-sq((r - ring - 0.5) / wide)) * min(1.0, 0.0013 * rings / wide);
        light += vec3(1.0, 0.98, 0.94) * on * line * (0.05 + pow(h.y, 5.0) * 0.9) * (layer == 0 ? 0.55 : 0.22) * (0.55 + 0.45 * a / len);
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

/** A line of light that crosses the sky now and then. {@code every}: seconds between two. */
vec3 meteors(vec3 dir, float every, int most) {
    vec3 light = vec3(0.0);
    for (int i = 0; i < most; i++) {
        float t = nfCamera.w / every + float(i) * 0.37, n = floor(t), age = fract(t) * every;
        vec3 h = hash33(ivec3(int(n), i, 77)), g = hash33(ivec3(int(n), i, 78));
        float lasts = 0.5 + 0.7 * h.z;
        if (age > lasts) continue;
        float az = h.x * 2.0 * PI, y = 0.35 + 0.55 * h.y;
        vec3 from = vec3(cos(az) * sqrt(1.0 - y * y), y, sin(az) * sqrt(1.0 - y * y));
        float way = g.x * 2.0 * PI;
        vec3 u = normalize(cross(from, vec3(0.0, 1.0, 0.0))), go = normalize(u * cos(way) - abs(cross(u, from)) * vec3(0.0, 0.7, 0.0) + cross(u, from) * sin(way) * 0.5);
        go = normalize(go - from * dot(go, from));
        float run = age / lasts * (0.25 + 0.30 * g.y), trail = 0.05 + 0.16 * g.z;
        vec3 side = cross(from, go);
        float along = atan(dot(dir, go), dot(dir, from)), off = abs(dot(dir, side)), back = run - along;
        if (back < -0.01 || back > trail || off > 0.02) continue;
        float thin = max(0.0009, skyPoint * 0.8) * (1.0 - 0.6 * back / trail);
        float on = exp(-sq(off / thin)) * smoothstep(-0.003, 0.0, back) * pow(1.0 - max(back, 0.0) / trail, 2.0);
        float life = smoothstep(0.0, 0.12, age / lasts) * smoothstep(1.0, 0.7, age / lasts);
        light += mix(vec3(1.0, 0.95, 0.85), vec3(0.45, 1.0, 0.85), sat(back / trail * 1.6)) * on * life * (0.9 + 1.6 * g.y);
    }
    return light;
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

/** Signs that fall down the sky in columns. */
vec3 fallingCode(vec3 dir) {
    const float COLUMNS = 210.0;
    float lat = asin(clamp(dir.y, -1.0, 1.0)), az = atan(dir.z, dir.x) / (2.0 * PI) + 0.5;
    vec2 p = vec2(az * COLUMNS, lat / (0.5 * PI) * 78.0);
    int column = int(floor(p.x));
    vec3 h = hash33(ivec3(column, 5, 11));
    if (h.x > 0.62) return vec3(0.0);
    float speed = 3.0 + 7.0 * h.y, length1 = 14.0 + 26.0 * h.z, span = length1 + 30.0 + 60.0 * h.x;
    float row = floor(p.y), head = mod(row + nfCamera.w * speed + h.y * 311.0, span);
    if (head > length1) return vec3(0.0);
    vec2 f = fract(p);
    ivec2 dot1 = ivec2(floor(f * vec2(5.0, 7.0)));
    if (dot1.x > 3 || dot1.y > 5) return vec3(0.0);
    int sign1 = int(floor(nfCamera.w * (0.6 + 2.0 * hash13(ivec3(column, int(row), 9)))));
    int mirrored = dot1.x > 1 && (column & 1) == 0 ? 3 - dot1.x : dot1.x;
    float on = step(0.52, hash13(ivec3(column * 64 + mirrored, int(row) * 16 + dot1.y, sign1)));
    float fresh = exp(-head * 0.16), first = step(head, 1.0);
    return mix(vec3(0.08, 0.85, 0.28), vec3(0.75, 1.0, 0.82), first) * on * (fresh * 0.55 + first * 0.6) * smoothstep(0.06, 0.35, dir.y) * smoothstep(1.35, 1.0, lat);
}

/** A ball in the sky, in square points like everything here. rgb: its light, a: what it covers. {@code sun}: where its light comes from. */
vec4 ball(vec3 dir, vec3 centre, float size, float points, vec3 light1, vec3 dark, vec3 sun, float stripes, float ring) {
    if (dot(dir, centre) < 1.0 - 4.0 * size * size) return vec4(0.0);
    vec3 u = normalize(cross(centre, vec3(0.0, 1.0, 0.0))), v = cross(u, centre);
    vec2 p = vec2(dot(dir, u), dot(dir, v)) / size;
    p = (floor(p * points) + 0.5) / points;
    float r2 = dot(p, p);
    vec4 c = vec4(0.0);
    vec3 s = vec3(dot(sun, u), dot(sun, v), -dot(sun, centre));
    float tilt = 0.42;
    vec2 q = vec2(p.x * cos(tilt) + p.y * sin(tilt), p.y * cos(tilt) - p.x * sin(tilt));
    if (r2 < 1.0) {
        vec3 n = vec3(p, sqrt(1.0 - r2));
        float lit = smoothstep(-0.08, 0.35, dot(n, s));
        float lat = q.y * 1.02, wave = noiseSlope(vec2(q.x * 2.2 + 7.0, lat * 9.0 + points)).x;
        float band = mix(noiseSlope(p * 4.0 + 13.0).x, 0.5 + 0.5 * sin(lat * 17.0 + wave * 2.6), stripes);
        // the ring throws its shadow
        float shade = ring > 0.0 ? 1.0 - 0.6 * smoothstep(0.05, 0.0, abs(q.y + 0.17 - q.x * 0.05) - 0.05) : 1.0;
        c = vec4(mix(dark, light1, band) * (0.05 + lit) * shade * (0.75 + 0.25 * n.z), 1.0);
    }
    if (ring > 0.0) {
        vec2 e = vec2(q.x, q.y / 0.26);
        float r = length(e);
        if (r > 1.35 && r < 2.25 && (q.y < 0.0 || r2 >= 1.0)) {
            float gap = smoothstep(0.03, 0.05, abs(r - 1.86)), grain = 0.35 + 0.65 * hash13(ivec3(int(r * 26.0), 3, 8));
            float behind = r2 < 1.0 ? 1.0 : 1.0 - 0.8 * step(length(p - normalize(s.xy + 1e-4) * dot(p, normalize(s.xy + 1e-4))), 0.9) * step(dot(p, s.xy), 0.0);
            float a = gap * grain * smoothstep(1.35, 1.45, r) * smoothstep(2.25, 2.1, r);
            vec3 ice = mix(light1, vec3(1.0, 0.95, 0.9), 0.5) * behind;
            c = vec4(mix(c.rgb, ice * 0.9, a * 0.85), max(c.a, a * 0.85));
        }
    }
    return c;
}

/** A traveller with two tails that part. */
vec3 comet(vec3 d, vec3 head, vec3 to) {
    vec3 side = normalize(cross(head, to));
    float along = atan(dot(d, to), dot(d, head)), off = dot(d, side);
    if (along < -0.06 || along > 0.85) return vec3(0.0);
    float x = max(along, 0.0), n = noiseSlope(vec2(x * 9.0 - nfCamera.w * 0.05, off * 40.0)).x;
    float w1 = 0.0035 + x * 0.045, a1 = off - x * x * 0.10, w2 = 0.004 + x * 0.10, a2 = off + x * x * 0.42;
    float t1 = exp(-sq(a1 / w1)) * exp(-x * 4.2) * 0.0035 / (w1 * 0.7 + 0.0015), t2 = exp(-sq(a2 / w2)) * exp(-x * 4.8) * 0.004 / (w2 * 0.6 + 0.002);
    float r = length(vec2(along, off)), start = smoothstep(-0.004, 0.012, along);
    float threads = 0.6 + 0.8 * noiseSlope(vec2(a1 / w1 * 3.0, x * 3.0 + 5.0)).x;
    vec3 c = vec3(0.30, 0.62, 1.0) * t1 * threads * start * 1.5 + vec3(1.0, 0.72, 0.66) * t2 * (0.5 + n) * start * 1.4;
    c += vec3(0.85, 1.0, 0.98) * (0.00005 / (r * r + 0.00003) * 0.42 + exp(-r * 95.0) * 0.45);
    return c;
}

/** Lights that are not stars. */
vec3 satellites(vec3 dir) {
    vec3 light = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        vec3 h = hash33(ivec3(i, 21, 4));
        float t = nfCamera.w * (0.010 + 0.008 * h.x) + h.y * 6.0;
        vec3 n = normalize(vec3(h.x - 0.5, 0.35 * h.z, h.y - 0.5)), u = normalize(cross(n, vec3(0.0, 1.0, 0.0))), at = u * cos(t) + cross(n, u) * sin(t);
        if (i == 3) { // this one has no path
            float w = nfCamera.w * 0.11;
            at = normalize(vec3(sin(w) * 0.8 + sin(w * 2.7) * 0.25, 0.95 + 0.25 * sin(w * 1.7), cos(w * 0.8) * 0.8 + cos(w * 3.1) * 0.2));
        }
        float far = length(dir - at) / max(0.0011, skyPoint * 0.8);
        float blink = i == 3 ? step(0.12, fract(nfCamera.w * 0.23)) : 0.75;
        light += vec3(1.0) * exp(-far * far) * blink;
    }
    return light;
}

/**
 * All of the night behind the clouds, as light of its own.
 *
 * @param middle where the picture looks: there the figures show their lines
 */
vec3 nightSky(vec3 dir, vec3 middle, float noise) {
    int style = NITRO_LOOK, face;
    vec3 d = amongStars(dir);
    vec4 far = heavenMap(d);
    vec2 p = onFace(d, face);
    float up = smoothstep(0.0, 0.5, dir.y), glow = luma(far.rgb);
    vec3 light = far.rgb;
    if (style == NOIR) {
        light += trails(dir);
    } else {
        float more = style == STONE ? 1.7 : style == NIGHTCAM ? 2.6 : style == NEON || style == CODE || style == NOON ? 0.55 : 1.0;
        float crowd = sat(glow * 30.0);
        light += starLayer(d, p, face, 46.0, 1, 0.20 * more, 0.75, style);
        light += starLayer(d, p, face, 100.0, 2, (0.10 + 0.30 * crowd) * more, 0.42, style);
        if (nfNight.z > 0.5) light += starLayer(d, p, face, 190.0, 3, (0.05 + 0.45 * crowd) * more, 0.22, style);
        // through a spyglass there are always more
        float closer = smoothstep(0.0009, 0.0004, skyPoint);
        if (closer > 0.0) light += (starLayer(d, p, face, 370.0, 4, 0.10 + 0.5 * crowd, 0.20, style) + starLayer(d, p, face, 800.0, 5, 0.06 + 0.5 * crowd, 0.12, style)) * closer;
        light += brightStars(d, p, face, up, style);
        light += farGalaxy(d, normalize(vec3(0.939, -0.218, -0.265)), style == CINEMATIC ? 0.20 : 0.085, 0.6, 0.38, vec3(1.0, 0.82, 0.60), vec3(0.52, 0.66, 1.0)) * 0.10;
        light += farGalaxy(d, normalize(vec3(-0.196, -0.011, -0.981)), 0.055, 2.1, 0.80, vec3(1.0, 0.86, 0.70), vec3(0.60, 0.70, 1.0)) * 0.075;
        light += farGalaxy(d, normalize(vec3(0.20, 0.72, -0.66)), 0.060, 1.2, 0.22, vec3(1.0, 0.74, 0.50), vec3(0.75, 0.70, 0.90)) * 0.08;
    }
    // figures
    float look = smoothstep(0.965, 0.992, dot(dir, middle)), always = style == STONE ? 0.55 : style == NEON ? 0.5 : 0.0;
    vec3 thread = style == STONE ? vec3(0.62, 1.0, 0.72) : starColor(0.62, style);
    float run = 1.0;
    if (style == NEON) { // light runs along them
        thread = mix(vec3(1.0, 0.20, 0.75), vec3(0.15, 0.85, 1.0), noiseSlope(d.xy * 3.0 + d.z).x);
        run = 0.6 + 2.4 * pow(0.5 + 0.5 * sin(dot(d, vec3(23.0, 17.0, 29.0)) - nfCamera.w * 2.2), 8.0);
    }
    if (style != NOIR) light += thread * far.a * max(always, look * 0.42) * run * 0.10;

    // and what belongs to one style only
    if (style == COLD) light += aurora(dir, noise) * 0.105;
    if (style == SUMMER) {
        light += comet(d, vec3(-0.8475, -0.5113, -0.1461), normalize(vec3(-0.181, -0.887, -0.425) - vec3(-0.8475, -0.5113, -0.1461) * 0.669)) * 0.55;
        light += meteors(dir, 4.6, 3);
    } else {
        light += meteors(dir, 23.0, 1);
    }
    if (style == CODE) light += fallingCode(dir) * 0.16;
    if (style == NIGHTCAM) light += satellites(dir) * 0.9;
    if (style == WARM) light += (farGalaxy(d, normalize(vec3(-0.347, -0.402, -0.847)), 0.045, 0.0, 1.0, vec3(1.0, 0.70, 0.36), vec3(1.0, 0.6, 0.3))) * 0.2;
    return light;
}

/** Bodies that hide the stars behind them: moons and worlds of a style. */
vec4 nightBodies(vec3 dir) {
    int style = NITRO_LOOK;
    if (style == OTHER) {
        vec4 a = ball(dir, normalize(vec3(0.42, 0.46, -0.78)), 0.115, 26.0, vec3(0.95, 0.74, 0.80), vec3(0.42, 0.36, 0.72), normalize(vec3(-0.55, 0.50, 0.62)), 1.0, 1.0);
        vec4 b = ball(dir, normalize(vec3(0.72, 0.62, -0.55)), 0.022, 7.0, vec3(0.72, 0.92, 0.95), vec3(0.36, 0.55, 0.66), normalize(vec3(-0.55, 0.50, 0.62)), 0.0, 0.0);
        return vec4(a.rgb * 0.24 + b.rgb * 0.30 * (1.0 - a.a), max(a.a, b.a));
    }
    if (style == DUNE) {
        // two companions of the moon, on ways of their own
        vec3 m = -nfSun.xyz, k = nfAxis.xyz, s = cross(k, m);
        vec3 one = normalize(m * cos(0.42) + s * sin(0.42) + k * 0.16), two = normalize(m * cos(0.62) - s * sin(0.62) - k * 0.22);
        vec3 from = normalize(vec3(-0.5, 0.35, 0.6));
        vec4 a = ball(dir, one, 0.080, 14.0, vec3(1.0, 0.80, 0.55), vec3(0.62, 0.42, 0.26), from, 0.0, 0.0);
        vec4 b = ball(dir, two, 0.044, 9.0, vec3(0.86, 0.90, 1.0), vec3(0.42, 0.46, 0.58), from, 0.0, 0.0);
        return vec4(a.rgb * 0.55 + b.rgb * 0.5 * (1.0 - a.a), max(a.a, b.a));
    }
    return vec4(0.0);
}

// ---------------------------------------------------------------- the End

/** Direction of the light that sweeps out of the star, seen from here. */
vec3 beamOf(float time) {
    float a = time * 0.42;
    vec3 heart = nfLight.xyz, u = normalize(cross(heart, vec3(0.0, 1.0, 0.0))), v = cross(u, heart);
    vec3 pole = normalize(v * 0.80 + u * 0.42 + heart * 0.18), s = normalize(cross(pole, heart)), t = cross(pole, s);
    return normalize(pole * 0.62 + (s * cos(a) + t * sin(a)) * 0.78);
}

/** Splinters of the world that was there, in rings around the star. */
vec4 splinters(vec3 d, vec3 heart, float noise) {
    vec3 u = normalize(cross(heart, vec3(0.0, 1.0, 0.0))), v = cross(u, heart);
    vec3 n = normalize(v * 0.93 - u * 0.30 + heart * 0.30);
    float slope = dot(d, n);
    if (abs(slope) < 1e-4) return vec4(0.0);
    float t = dot(heart, n) / slope;
    if (t <= 0.05) return vec4(0.0);
    vec3 e = normalize(cross(n, heart)), f = cross(n, e), p = d * t - heart;
    vec2 q = vec2(dot(p, e), dot(p, f));
    float r = length(q);
    if (r < 0.30 || r > 0.80) return vec4(0.0);
    float turn = atan(q.y, q.x) / (2.0 * PI), point = skyPoint * t / max(abs(slope), 0.15);
    vec3 light = vec3(0.0);
    float cover = 0.0;
    for (int layer = 0; layer < 2; layer++) {
        float wide = layer == 0 ? 0.026 : 0.011, ring = floor(r / wide), mid = (ring + 0.5) * wide, count = floor(2.0 * PI * mid / wide);
        float a = fract(turn + nfCamera.w * 0.0011 / pow(mid, 1.5) + hash13(ivec3(int(ring), layer, 6))) * count;
        vec3 h = hash33(ivec3(int(ring), int(floor(a)), 60 + layer)), g = hash33(ivec3(int(ring), int(floor(a)), 70 + layer));
        float many = smoothstep(0.30, 0.42, mid) * smoothstep(0.80, 0.60, mid) * (1.0 - 0.85 * smoothstep(0.030, 0.0, abs(mid - 0.53)));
        if (h.x > many * (layer == 0 ? 0.34 : 0.55)) continue;
        vec2 c = vec2(fract(a) - 0.5, r / wide - ring - 0.5);
        float w = g.x * 6.28 + nfCamera.w * (g.y - 0.5) * 0.5;
        c = vec2(c.x * cos(w) + c.y * sin(w), c.y * cos(w) - c.x * sin(w));
        float size = 0.10 + 0.20 * h.y * h.y, edge = clamp(point / wide, 0.02, 0.5);
        vec3 stone = mix(vec3(0.84, 0.86, 0.62), vec3(0.50, 0.36, 0.62), step(0.72, g.z));
        // blocks: a dark side to us, a bright one to the star
        vec2 back = c - vec2(0.75, 0.55) * size;
        float face1 = 1.0 - smoothstep(size - edge * 0.5, size + edge * 0.5, max(abs(c.x), abs(c.y))), face2 = 1.0 - smoothstep(size - edge * 0.5, size + edge * 0.5, max(abs(back.x), abs(back.y)));
        float power = 0.042 / (mid * mid + 0.05);
        light = mix(light, stone * power, face2);
        light = mix(light, stone * power * vec3(0.20, 0.18, 0.30), face1);
        cover = max(cover, max(face1, face2));
    }
    float dust = smoothstep(0.30, 0.42, r) * smoothstep(0.80, 0.55, r) * (0.55 + 0.45 * sin(r * 90.0) * sin(r * 37.0));
    light += vec3(0.42, 0.46, 0.80) * dust * 0.030 * (1.0 - cover);
    return vec4(light, cover * 0.95);
}

/** The star of the End: a light no larger than a point that turns its beams over the islands, in the clouds of what it has destroyed. */
vec3 endSky(vec3 dir, float noise) {
    vec3 heart = nfLight.xyz;
    float c = clamp(dot(dir, heart), -1.0, 1.0), r = acos(c);
    // the clouds go on flying apart
    vec3 out1 = normalize(dir - heart * c + 1e-5);
    float t = nfCamera.w / 46.0, a = fract(t), b = fract(t + 0.5), far = 0.055 * smoothstep(0.0, 0.25, r) * smoothstep(2.4, 0.6, r);
    vec3 one = heavenMap(normalize(dir - out1 * (a - 0.5) * far)).rgb, two = heavenMap(normalize(dir - out1 * (b - 0.5) * far)).rgb;
    vec3 light = mix(one, two, abs(2.0 * a - 1.0));
    int face;
    vec2 p = onFace(dir, face);
    float veil = exp(-luma(light) * 14.0);
    light += (starLayer(dir, p, face, 46.0, 8, 0.10, 0.55, NEUTRAL) + starLayer(dir, p, face, 110.0, 9, 0.14, 0.30, COLD)) * vec3(0.92, 0.84, 1.0) * veil;
    light *= nfNight.y;

    vec4 parts = splinters(dir, heart, noise);
    light = light * (1.0 - parts.a) + parts.rgb * nfNight.y;

    // beams: how near the line of sight comes to them, in the space around the star
    vec3 beam = beamOf(nfCamera.w);
    float e = dot(dir, beam), k = 1.0 - e * e;
    float along = (e * c - dot(beam, heart)) / max(k, 1e-4), at = clamp(along, -3.0, 3.0); // along the beam, from the star
    vec3 q = heart + beam * at;
    float eye = max(dot(q, dir), 0.0), off = length(q - dir * eye), s = abs(at);
    float wide = 0.0030 + s * 0.022;
    float ray = exp(-sq(off / wide)) * 0.0060 / (wide + 0.0035) * exp(-s * 2.6) + exp(-off / (wide * 2.6)) * 0.055 * exp(-s * 2.8);
    light += mix(vec3(0.80, 0.95, 1.0), vec3(0.42, 0.55, 1.0), sat(s * 1.2)) * ray * step(0.0, eye) * (1.0 - parts.a * 0.6) * (0.85 + 0.3 * noiseSlope(vec2(s * 14.0 - nfCamera.w * 1.7, 3.0)).x);

    // the star
    float beat = 0.8 + 0.5 * nfNight.w;
    vec3 u = normalize(cross(heart, vec3(0.0, 1.0, 0.0))), v = cross(u, heart);
    vec2 turn = normalize(vec2(dot(dir, u), dot(dir, v)) + 1e-6);
    float needles = pow(noiseSlope(turn * 5.0 + vec2(40.0, nfCamera.w * 0.20)).x, 3.0) + pow(noiseSlope(turn * 13.0 + vec2(nfCamera.w * -0.31, 9.0)).x, 3.0) * 0.6;
    light += vec3(0.80, 0.93, 1.0) * beat * (0.00024 / (r * r + 0.000012) + exp(-r * 26.0) * 0.34 + needles * exp(-r * 17.0) * 0.55);
    return light;
}
