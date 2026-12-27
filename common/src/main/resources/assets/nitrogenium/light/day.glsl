// The sky while the sun is there, and the dusk: thin high clouds, and what each style has of its own.
#ifndef NITRO_CLOUD_NOISE
#define NITRO_CLOUD_NOISE
uniform sampler3D nitroNoise;
#endif

/** Ways to look at a point of the sky from the sun. */
struct Seen {
    vec3 dir;
    float up;      // height over the horizon as a part of the way up
    float c, r;    // cosine of the angle to the sun, the angle
    vec2 p, turn;  // place seen from the sun (right, up), the same as a direction
    float dusk;    // 0 day .. 1 dusk
    vec3 beam;     // colour of the sun, of brightness 1
    float power;   // brightness of the sky over the sun: what the lights here are measured by
};

/** Threads of ice far above the clouds. {@code form}: how long they are, how many, how torn. */
float threads(vec3 dir, float way, vec3 form) {
    float s = sin(way), c = cos(way);
    vec2 p = dir.xz / (max(dir.y, 0.0) + 0.16);
    p = vec2(p.x * c + p.y * s, p.y * c - p.x * s) + vec2(nfCamera.w * 0.0011, 3.0);
    vec4 wide = textureLod(nitroNoise, vec3(p * vec2(0.045, 0.075), 0.13), 0.0);
    float where = smoothstep(0.76 - 0.17 * form.y, 0.93 - 0.17 * form.y, wide.r);
    if (where <= 0.0) return 0.0;
    // each patch is combed by the wind; the threads bend where it turns, and it tears them
    p.y += (wide.g - 0.5) * 1.1 + (wide.b - 0.5) * 0.35;
    vec4 comb = textureLod(nitroNoise, vec3(p.x * 0.10 / form.x, p.y * 0.44, 0.71), 0.0), tuft = textureLod(nitroNoise, vec3(p.x * 0.30 / sqrt(form.x), p.y * 0.62, 0.29), 0.0);
    float fine = comb.g * 0.42 + comb.b * 0.33 + comb.a * 0.25, d = smoothstep(0.30, 0.72, fine * 0.72 + tuft.g * 0.28 + (where - 0.6) * 0.30);
    d *= mix(1.0, smoothstep(0.24, 0.60, tuft.b * 0.6 + tuft.a * 0.4), form.z);
    return where * d * smoothstep(0.02, 0.20, dir.y);
}

/** Rays that open like a fan from the sun, broken by clouds nobody sees. {@code n}: how many. */
float fan(Seen s, float n, float speed) {
    float t = nfCamera.w * speed;
    float a = noiseSlope(s.turn * n + vec2(t, 7.0)).x, b = noiseSlope(s.turn * n * 2.7 + vec2(19.0, -t * 1.6)).x;
    return smoothstep(0.30, 0.80, a * 0.65 + b * 0.35);
}

/** The colours of the rainbow, 0 red .. 1 violet. */
vec3 spectrum(float x) {
    vec3 c = vec3(1.0 - smoothstep(0.30, 0.55, x) + 0.55 * smoothstep(0.80, 0.97, x), smoothstep(0.08, 0.36, x) * (1.0 - smoothstep(0.52, 0.74, x)), smoothstep(0.48, 0.70, x));
    return c * smoothstep(0.0, 0.10, x) * smoothstep(1.0, 0.86, x);
}

/** Way round the horizon, 0..1. */
float around(vec3 dir) { return atan(dir.x, dir.z) / (2.0 * PI) + 0.5; }

/** Glittering points that stand for a moment: dust, ice, sparks. {@code fall}: how they move, in cells. */
float glitter(vec3 dir, float cells, float many, vec2 fall) {
    float all = floor(cells * 2.0 * PI);
    vec2 q = vec2(around(dir) * all, asin(clamp(dir.y, -1.0, 1.0)) * cells) + fall * nfCamera.w;
    ivec2 cell = ivec2(int(mod(floor(q.x), all)), int(floor(q.y)));
    vec3 h = hash33(ivec3(cell, 71));
    if (h.x > many) return 0.0;
    vec2 at = fract(q) - 0.25 - 0.5 * h.yz;
    float size = max(0.07, skyPoint * cells * 0.7), beat = fract(nfCamera.w * (0.12 + 0.2 * h.y) + h.z * 9.0);
    return exp(-dot(at, at) / (size * size)) * smoothstep(0.0, 0.2, beat) * smoothstep(1.0, 0.4, beat) * sq(0.07 / size);
}

/** Place seen from a direction, along the axes the sun and the moon are squares on. */
vec2 onAxes(vec3 dir, vec3 centre) { return vec2(dot(dir, nfAxis.xyz), dot(dir, cross(nfAxis.xyz, centre))); }

/** Place seen from the sun along the edges of the picture: what a lens or a chip does knows no horizon. */
vec2 onPicture(vec3 dir, vec3 sun) {
    vec4 a = nfInvViewProj * vec4(-1.0, 0.0, 1.0, 1.0), b = nfInvViewProj * vec4(1.0, 0.0, 1.0, 1.0);
    vec3 right = b.xyz / b.w - a.xyz / a.w;
    right = normalize(right - sun * dot(right, sun));
    return vec2(dot(dir, right), dot(dir, cross(sun, right)));
}

/** Dots of a printed picture: larger where there is more of the colour. */
float printed(vec2 p, float much) {
    p = mat2(0.7071, 0.7071, -0.7071, 0.7071) * p;
    float r = length(fract(p) - 0.5), w = 0.12;
    return smoothstep(w, -w, r - 0.72 * sqrt(sat(much)));
}

/** A net of light, as on the ground of a shallow sea. */
float caustics(vec2 p, float t) {
    float a = noiseSlope(p + vec2(t, t * 0.7)).x, b = noiseSlope(p * 1.31 + vec2(-t * 0.8, t * 0.5) + 11.0).x;
    float line = 1.0 - abs(a - b) * 2.0;
    return pow(max(line, 0.0), 9.0);
}

/** Birds far away: a flock in a wedge, wings beating. */
float birds(vec3 dir, float az, float up, float size, float seed) {
    float t = nfCamera.w * 0.006 + seed;
    vec2 q = vec2(mod(atan(dir.z, dir.x) - az - t + PI, 2.0 * PI) - PI, asin(clamp(dir.y, -1.0, 1.0)) - up - 0.02 * sin(t * 9.0)) / size;
    if (abs(q.x) > 6.5 || abs(q.y) > 4.0) return 0.0;
    float on = 0.0;
    for (int i = -3; i <= 3; i++) {
        float side = float(i), back = abs(side);
        vec2 b = q - vec2(-back * 1.1, side * 0.62 + 0.18 * sin(back * 2.0 + seed * 7.0));
        float x = abs(b.x) / 0.62, wing = 0.34 * sin(nfCamera.w * (3.1 + 0.2 * back) + side * 1.7);
        float y = b.y - wing * x * (1.6 - x) - 0.05;
        on = max(on, smoothstep(1.0, 0.92, x) * smoothstep(0.13 + skyPoint / size, 0.05, abs(y) + 0.05 * x));
    }
    return on;
}

/** A line an aeroplane has drawn, young and thin at its head. */
float contrail(vec3 dir, vec3 from, vec3 to, float period, float shift) {
    float len = acos(clamp(dot(from, to), -1.0, 1.0)), head = fract(nfCamera.w / period + shift) * (len * 1.7);
    vec3 n = normalize(cross(from, to)), g = cross(n, from);
    float along = atan(dot(dir, g), dot(dir, from)), off = dot(dir, n), age = head - along;
    if (along < 0.0 || along > len || age < 0.0) return 0.0;
    float wide = 0.0011 + age * 0.010, puff = noiseSlope(vec2(along * 90.0, age * 3.0 + shift * 50.0)).x;
    off += (puff - 0.5) * wide * smoothstep(0.1, 0.5, age);
    return exp(-sq(off / wide)) * smoothstep(0.0, 0.004, age) * exp(-age * 2.2) * smoothstep(0.0, 0.08, along) * smoothstep(len, len - 0.08, along) * mix(1.0, 0.45 + puff, smoothstep(0.05, 0.4, age));
}

/** What the sun has to do with a direction. */
Seen seenFrom(vec3 dir) {
    vec3 sun = nfSun.xyz;
    Seen s;
    s.dir = dir;
    s.up = asin(clamp(dir.y, 0.0, 1.0)) / (0.5 * PI);
    s.c = dot(dir, sun);
    s.r = acos(clamp(s.c, -1.0, 1.0));
    vec3 u = normalize(cross(sun, vec3(0.0, 1.0, 0.0))), v = cross(u, sun);
    s.p = vec2(dot(dir, u), dot(dir, v));
    s.turn = s.p / max(length(s.p), 1e-5);
    s.dusk = 1.0 - smoothstep(0.08, 0.36, sun.y);
    vec3 over = skyColor(normalize(vec3(sun.x, 0.05, sun.z))), light = nfSun.w > 0.5 ? directLight() : over;
    s.beam = light / max(luma(light), 1e-4);
    s.power = luma(over);
    return s;
}

/** The disc of the sun, 0..1; p: place in its square, -1..1. */
float sunDisc(vec2 p, Seen s, int style) {
    float m = max(abs(p.x), abs(p.y)), l = length(p), w = max(fwidth(m), 0.02);
    if (style == NEON) return smoothstep(1.0 + w, 1.0 - w, m) * smoothstep(0.35, 0.10, s.dusk); // at dusk it has another one
    if (style == NOON) return smoothstep(1.3 + w, 1.3 - w, l);
    if (style == CODE) { // points of a screen
        vec2 q = floor(p * 4.0) + 0.5;
        float r = length(q) / 4.0;
        vec2 f = abs(fract(p * 4.0) - 0.5);
        return step(r, 1.35) * step(max(f.x, f.y), 0.42) * (r > 0.95 ? 1.0 : 0.45);
    }
    if (style == BLOOD) { // something has begun to eat it
        float bite = length(p - vec2(0.62, 0.50) * mix(1.0, 0.55, s.dusk));
        return smoothstep(1.18 + w, 1.18 - w, l) * smoothstep(0.92 - w, 0.92 + w, bite);
    }
    if (style == CUPRUM) return smoothstep(1.2 + w, 1.2 - w, l) * mix(0.35, 1.0, smoothstep(0.78 - w, 0.78 + w, l));
    return smoothstep(1.0 + w, 1.0 - w, m);
}

/** The sky by day and at dusk. {@code c}: colour of the air there. */
vec3 daySky(vec3 c, vec3 dir, float noise) {
    int style = NITRO_LOOK;
    vec3 sun = nfSun.xyz;
    float there = smoothstep(-0.20, -0.04, sun.y) * smoothstep(-0.01, 0.05, dir.y) * (1.0 - nfState.z);
    if (there <= 0.0) return c;
    Seen s = seenFrom(dir);
    vec3 u = normalize(cross(sun, vec3(0.0, 1.0, 0.0))), v = cross(u, sun), over = skyColor(normalize(vec3(sun.x, 0.05, sun.z)));
    float t = nfCamera.w, dusk = s.dusk, day = 1.0 - dusk, high = smoothstep(-0.06, 0.02, sun.y), near = exp(-s.r * 2.2);
    vec3 was = c, warm = over / max(s.power, 1e-4);

    // ---- threads of ice: white by day, at dusk they are the last to be lit, from below
    vec3 form = vec3(2.2, 0.50, 0.55); // length, how many, how torn
    float way = 0.6, much = 1.0;
    vec3 lit = mix(warm, vec3(1.0, 0.42, 0.42), 0.45), away = vec3(0.92, 0.50, 0.68);
    if (style == WARM) { form = vec3(3.0, 0.55, 0.40); lit = vec3(1.0, 0.62, 0.22); away = vec3(1.0, 0.62, 0.42); }
    if (style == COLD) { form = vec3(1.6, 0.62, 0.65); lit = vec3(1.0, 0.70, 0.72); away = vec3(0.62, 0.72, 1.0); }
    if (style == CINEMATIC) { form = vec3(6.0, 0.62, 0.25); lit = vec3(1.0, 0.44, 0.14); away = vec3(0.30, 0.66, 0.72); }
    if (style == VIVID) { form = vec3(1.8, 0.72, 0.35); lit = vec3(1.0, 0.36, 0.30); away = vec3(0.80, 0.32, 0.95); }
    if (style == NOIR) { form = vec3(5.0, 0.78, 0.75); much = 1.5; }
    if (style == NOON) much = 0.0;
    if (style == SUMMER) { form = vec3(2.8, 0.66, 0.60); lit = vec3(1.0, 0.50, 0.44); away = vec3(0.92, 0.46, 0.82); }
    if (style == NEON) { form = vec3(4.0, 0.60, 0.20); lit = vec3(1.0, 0.36, 0.42); away = vec3(0.36, 0.40, 1.0); }
    if (style == CODE) much = 0.25;
    if (style == DUNE) { form = vec3(7.0, 0.80, 0.30); lit = vec3(0.50, 0.72, 1.0); away = vec3(0.90, 0.52, 0.30); much = 0.7; }
    if (style == BLOOD) { form = vec3(2.4, 0.66, 0.80); lit = vec3(1.0, 0.13, 0.05); away = vec3(0.55, 0.05, 0.12); }
    if (style == DEEP) much = 0.35;
    if (style == STONE) { form = vec3(1.3, 0.80, 0.85); lit = vec3(1.0, 0.78, 0.36); away = vec3(0.52, 0.86, 0.72); much = 1.3; way = 1.9; }
    if (style == OTHER) { form = vec3(3.4, 0.62, 0.50); lit = vec3(1.0, 0.58, 0.50); away = vec3(0.74, 0.62, 1.0); }
    if (style == CUPRUM) { form = vec3(5.0, 0.60, 0.45); lit = vec3(1.0, 0.50, 0.20); away = vec3(0.24, 0.80, 0.66); }
    float ice = much > 0.0 ? threads(dir, way, form) * much : 0.0;
    if (ice > 0.0) {
        float side = 0.5 + 0.5 * dot(normalize(dir.xz + 1e-5), normalize(sun.xz + 1e-5));
        vec3 white = directLight() * nfSun.w * (0.075 + 0.14 * pow(max(s.c, 0.0), 10.0)) + mix(vec3(luma(was)), was, 0.35) * 1.45;
        vec3 fire = mix(away, lit, side * side) * (s.power * (0.10 + 1.25 * pow(side, 3.0) * exp(-s.up * 2.0)) + luma(was) * 0.95) * mix(0.55, 1.0, high);
        c = mix(c, mix(white, fire, dusk), sat(ice) * mix(0.70, 0.90, dusk));
        if (ice > 1.0) c *= 1.0 + 0.3 * (ice - 1.0);
    }

    // ---- what belongs to one style only
    if (style == NEUTRAL) {
        c += s.beam * s.power * fan(s, 3.0, 0.010) * exp(-s.r * 2.6) * dusk * high * 0.45;
    } else if (style == WARM) { // dust in the light of a late hour
        c += s.beam * s.power * (0.35 * exp(-s.r * 3.2) * day + (0.25 + 0.95 * fan(s, 2.4, 0.008)) * exp(-s.r * 1.9) * dusk * high * 0.75);
        c += vec3(1.0, 0.78, 0.40) * s.power * (glitter(dir, 40.0, 0.10, vec2(0.10, 0.08)) + glitter(dir, 72.0, 0.08, vec2(-0.08, 0.13)) * 0.6) * exp(-s.r * 2.2) * 2.4;
    } else if (style == COLD) { // ice in the air: rings and false suns by day, a pillar and diamonds at dusk
        float ring = s.r - 0.384, w = 0.012;
        vec3 halo = vec3(1.0, 0.46, 0.36) * exp(-sq((ring + 0.004) / w)) + vec3(0.72, 0.90, 1.0) * exp(-max(ring, 0.0) * 16.0) * smoothstep(-0.012, 0.012, ring) * 0.75;
        float level = exp(-sq((dir.y - sun.y) / (0.026 + 0.05 * exp(-abs(ring) * 22.0)))), flat1 = length(s.p) > 0.0 ? abs(s.turn.x) : 0.0;
        c += halo * s.power * 0.55 * (0.55 + 0.45 * s.turn.y) * day;
        c += (vec3(1.0, 0.62, 0.42) * exp(-sq((ring - 0.012) / 0.013)) + vec3(0.80, 0.94, 1.0) * exp(-max(ring - 0.03, 0.0) * 13.0) * smoothstep(-0.015, 0.05, ring)) * level * step(0.8, flat1) * s.power * 2.2 * smoothstep(0.80, 0.45, sun.y);
        c += halo * exp(-sq((s.p.x) / 0.16)) * step(0.0, s.p.y) * s.power * 1.1 * day;
        float pillar = exp(-abs(s.p.x) * mix(38.0, 18.0, sat(s.p.y * 2.5))) * exp(-abs(s.p.y) * 3.0);
        c += mix(s.beam, vec3(1.0, 0.80, 0.78), 0.4) * pillar * s.power * 3.4 * dusk * step(0.0, s.c);
        c += (vec3(0.75, 0.90, 1.0) * glitter(dir, 64.0, 0.10, vec2(0.06, 0.32)) + vec3(1.0, 0.86, 0.80) * glitter(dir, 105.0, 0.09, vec2(-0.05, 0.45))) * s.power * (0.7 + 3.0 * exp(-s.r * 2.0)) * mix(0.5, 1.3, dusk);
    } else if (style == CINEMATIC) { // a wide lens draws the light out sideways
        vec2 q = abs(onPicture(dir, sun));
        float line = exp(-q.y / 0.0045) + 0.30 * exp(-q.y / 0.020);
        c += mix(vec3(0.24, 0.62, 1.0), s.beam, 0.25 * day) * line * exp(-q.x * mix(3.6, 1.7, dusk)) * s.power * mix(0.9, 2.0, dusk) * high * step(0.0, s.c);
        c += s.beam * s.power * exp(-sq((s.r - 0.30) / 0.035)) * 0.07 * day;
        c *= mix(1.0, mix(0.72, 1.0, exp(-s.up * 2.0)), dusk);
    } else if (style == VIVID) { // a double rainbow opposite the sun; mother-of-pearl round it
        float o = PI - s.r, bow = (0.742 - o) / 0.042 , two = (o - 0.880) / 0.060;
        vec3 arc = spectrum(sat(bow)) * step(0.0, bow) * step(bow, 1.0) + spectrum(sat(two)) * step(0.0, two) * step(two, 1.0) * 0.38;
        c *= 1.0 - 0.16 * smoothstep(0.75, 0.80, o) * smoothstep(0.89, 0.86, o) * high;
        c += arc * luma(was) * 1.15 * high + luma(was) * 0.10 * smoothstep(0.73, 0.40, o) * high;
        vec3 pearl = 0.5 + 0.5 * cos(6.2832 * (vec3(0.0, 0.33, 0.67) + s.r * 5.5 + ice * 1.7 + textureLod(nitroNoise, dir * 0.55, 0.0).r * 1.8));
        c = mix(c, c * (0.58 + 0.92 * pearl), sat(ice * 1.8) * exp(-s.r * mix(1.8, 1.1, dusk)) * 0.62);
    } else if (style == NOIR) { // a red filter: black sky, hard light through a blind
        c *= mix(mix(0.22, 1.0, exp(-s.up * 4.5)), 1.0, sat(ice) * 0.85);
        c += s.power * fan(s, 4.2, 0.004) * exp(-s.r * 1.5) * mix(0.55, 1.15, dusk) * high;
        float slats = smoothstep(0.30, 0.42, abs(fract(s.p.y * 15.0 - 0.1) - 0.5) + 0.02);
        c *= 1.0 - 0.62 * slats * dusk * exp(-s.r * 1.1) * high;
    } else if (style == NOON) { // printed: rays that turn, colours in steps, dots between them
        float a = atan(s.p.y, s.p.x) / (2.0 * PI), n = mix(16.0, 24.0, dusk), e = max(skyPoint / max(s.r, 0.02) * n * 0.35, 0.015);
        float ray = smoothstep(0.25 - e, 0.25 + e, abs(fract(a * n + t * 0.035) - 0.5));
        c *= 1.0 + (ray - 0.45) * mix(0.16, 0.42, dusk) * exp(-s.r * 0.55);
        float level = sat(1.0 - s.up * 1.55), step1 = level * 4.0, part = fract(step1);
        vec2 grid = vec2(atan(dir.z, dir.x) * cos(asin(clamp(dir.y, -1.0, 1.0)) * 0.8), s.up * 1.5708) * 58.0;
        vec3 ink = mix(vec3(1.0, 0.93, 0.55), vec3(1.0, 0.80, 0.24), dusk);
        c = mix(c, ink * luma(was) * mix(1.10, 1.30, dusk), printed(grid, smoothstep(0.15, 1.0, part) * 0.85) * step(0.6, step1) * mix(0.30, 0.42, dusk) * smoothstep(0.012, 0.004, skyPoint));
        c += vec3(1.0, 0.86, 0.45) * s.power * step(s.r, 0.125) * mix(0.25, 0.5, dusk);
    } else if (style == SUMMER) { // lines of aeroplanes, and the first star
        float line = contrail(dir, normalize(vec3(-0.75, 0.30, 0.60)), normalize(vec3(-0.15, 0.72, -0.68)), 210.0, 0.35) + contrail(dir, normalize(vec3(0.82, 0.24, -0.52)), normalize(vec3(0.10, 0.60, 0.80)), 330.0, 0.70)
                   + contrail(dir, normalize(vec3(-0.90, 0.16, -0.40)), normalize(vec3(-0.70, 0.44, 0.56)), 270.0, 0.10);
        c += mix(vec3(1.0) * luma(was) * 1.5, mix(lit, vec3(1.0, 0.80, 0.55), 0.5) * s.power * 1.6, dusk) * sat(line);
        for (int i = 0; i < 3; i++) { // rings of the lens, below the sun
            float far = float(i) * 0.19 + 0.26, r = 0.022 + 0.020 * float(i);
            vec3 at = normalize(sun - v * far);
            float q = length(dir - at);
            c += (i == 1 ? vec3(0.40, 0.90, 1.0) : vec3(1.0, 0.70, 0.90)) * s.power * smoothstep(r, r * 0.8, q) * (0.35 + 0.65 * smoothstep(r * 0.6, r, q)) * 0.10 * day;
        }
        vec3 star = normalize(vec3(sun.x, 0.0, sun.z) + vec3(0.0, 0.62, 0.0) + u * 0.34);
        float q = length(dir - star), x = abs(dot(dir - star, u)), y = abs(dot(dir - star, cross(u, star)));
        c += vec3(1.0, 0.96, 0.90) * s.power * dusk * (exp(-sq(q / max(0.0022, skyPoint))) * 5.0 + (exp(-x / 0.0009) * exp(-y * 90.0) + exp(-y / 0.0009) * exp(-x * 90.0)) * 1.6 + 0.00006 / (q * q + 0.00004) * 0.30);
    } else if (style == NEON) { // films of oil by day, at dusk lines of light under a large sun
        vec2 way1 = dir.xz / (dir.y + 0.55);
        vec4 film = textureLod(nitroNoise, vec3(way1 * vec2(0.13, 0.19) + vec2(t * 0.0009, 0.0), 0.21), 0.0);
        vec3 oil = 0.5 + 0.5 * cos(6.2832 * (vec3(0.0, 0.36, 0.62) + film.r * 2.2 + film.g * 0.7 + s.up));
        c = mix(c, c * (0.62 + 0.86 * oil), smoothstep(0.52, 0.78, film.r) * smoothstep(0.03, 0.40, dir.y) * 0.60 * day);
        float rows = 1.0 / (s.up + 0.035), k = abs(fract(rows * 0.75 - t * 0.05) - 0.5), w = max(skyPoint * rows * rows * 0.5, 0.02);
        c += mix(vec3(1.0, 0.18, 0.72), vec3(0.15, 0.80, 1.0), sat(s.up * 5.0)) * s.power * smoothstep(w * 2.2, 0.0, k) * min(1.0, 0.03 / w) * exp(-s.up * 9.0) * 0.9 * dusk * smoothstep(0.35, 0.05, w);
        c += vec3(1.0, 0.25, 0.60) * s.power * exp(-s.r * 3.4) * dusk * 0.5;
        // large and round, cut into bars that sink
        vec2 q = s.p / 0.165;
        float y = q.y * 0.5 + 0.5, e = max(skyPoint / 0.165, 0.008), bar = fract(y * 8.0 + t * 0.12), gap = 0.66 - y;
        float body = smoothstep(1.0 + e, 1.0 - e, length(q)) * (y > 0.66 ? 1.0 : smoothstep(gap - e * 8.0, gap + e * 8.0, bar)) * step(0.0, s.c);
        c = mix(c, mix(vec3(1.0, 0.16, 0.52), vec3(1.0, 0.78, 0.24), smoothstep(0.15, 0.85, y)) * s.power * 1.9, body * smoothstep(0.10, 0.35, dusk) * smoothstep(-0.14, -0.05, sun.y));
    } else if (style == CODE) { // signs over the horizon by day; at dusk the sky is still being put together
        if (day > 0.0) c += fallingCode(vec3(dir.x, sat(dir.y * 1.0 + 0.20), dir.z)) * s.power * day * exp(-s.up * 7.0) * 1.6;
        if (dusk > 0.0) {
            vec2 q = vec2(atan(dir.z, dir.x) - atan(sun.z, sun.x), asin(clamp(dir.y, -1.0, 1.0)));
            q.x = mod(q.x + PI, 2.0 * PI) - PI;
            float size = 0.055;
            for (int i = 0; i < 2; i++) { // large squares fall apart into small ones
                if (hash13(ivec3(ivec2(floor(q / size)), int(t * 0.35) + i)) > 0.60) break;
                size *= 0.5;
            }
            vec2 cell = floor(q / size), mid = (cell + 0.5) * size;
            float r = length(mid), h = hash13(ivec3(ivec2(cell), int(t * 0.8) * 3 + int(size * 1000.0)));
            float az = mid.x + atan(sun.z, sun.x);
            vec3 whole = skyColor(vec3(cos(az) * cos(mid.y), sin(max(mid.y, 0.01)), sin(az) * cos(mid.y)));
            float mosaic = step(h, 1.25 * exp(-r * 2.0)) * dusk;
            c = mix(c, whole * (0.72 + 0.75 * hash13(ivec3(ivec2(cell), 9))) * (h < 0.05 ? vec3(0.25, 1.4, 0.5) : vec3(1.0)), mosaic * 0.85);
            vec2 f = abs(fract(q / size) - 0.5);
            c += vec3(0.30, 1.0, 0.45) * s.power * step(0.5 - max(skyPoint / size, 0.03), max(f.x, f.y)) * mosaic * 0.16;
        }
    } else if (style == DUNE) { // two suns, and dust that crawls over the land; what sets is blue
        vec3 two = normalize(sun * cos(0.30) + u * 0.27 + v * 0.13);
        float q = length(dir - two), low = smoothstep(-0.02, 0.05, two.y);
        c += vec3(1.0, 0.72, 0.46) * s.power * (smoothstep(0.019 + skyPoint, 0.019, q) * mix(9.0, 14.0, dusk) + exp(-q * 14.0) * 0.8) * low;
        float dust = noiseSlope(vec2(dir.x + dir.z * 0.6, dir.z - dir.x * 0.6) * 3.0 + vec2(t * 0.02, s.up * 34.0 + 3.0 * noiseSlope(dir.xz * 4.0 + t * 0.015).x)).x;
        c *= 1.0 + (dust - 0.5) * 0.55 * exp(-s.up * 7.0);
        c += vec3(0.30, 0.58, 1.0) * s.power * (exp(-s.r * 4.6) * 1.05 + exp(-s.r * 13.0) * 1.4) * dusk * high;
    } else if (style == BLOOD) { // it runs down from the sun; veins come before the night
        float n = noiseSlope(vec2(s.p.x * 34.0, 5.0)).x, len = 0.05 + 0.46 * n * n, runs = noiseSlope(vec2(s.p.x * 95.0, s.p.y * 2.0 + t * 0.03)).x;
        float below = -s.p.y, drop = smoothstep(0.0, 0.03, below) * smoothstep(len, len * 0.55, below) * exp(-abs(s.p.x) * 5.5) * smoothstep(0.35, 0.65, runs) * step(0.0, s.c);
        c = mix(c, vec3(1.0, 0.05, 0.02) * s.power * 1.5, drop * mix(0.40, 0.9, dusk));
        c += vec3(1.0, 0.20, 0.10) * s.power * exp(-max(s.r - 0.06, 0.0) * mix(16.0, 7.0, dusk)) * mix(0.35, 0.9, dusk);
        c *= 1.0 - 0.50 * fan(s, 5.0, 0.006) * exp(-s.r * 1.4) * mix(0.35, 1.0, dusk) * smoothstep(0.06, 0.16, s.r);
        vec2 q = dir.xz / (dir.y + 0.4);
        vec4 torn = textureLod(nitroNoise, vec3(q * 0.35, 0.2), 0.0), small = textureLod(nitroNoise, vec3(q * 0.9, 0.6), 0.0);
        float vein = pow(max(1.0 - abs(torn.g * 0.6 + small.g * 0.25 + small.b * 0.15 - 0.48) * 3.4, 0.0), 9.0);
        c += vec3(0.9, 0.05, 0.03) * s.power * vein * mix(0.08, 0.42, dusk) * smoothstep(0.05, 0.3, s.up) * smoothstep(0.55, 0.75, torn.r);
    } else if (style == DEEP) { // seen from below: light through water, and shafts that come down from the rim
        vec2 q = dir.xz / (dir.y + 0.22);
        float net = caustics(q * 3.4, t * 0.10) + 0.6 * caustics(q * 6.1 + 7.0, t * 0.13);
        vec3 tone = mix(vec3(0.62, 1.0, 0.96), vec3(1.0, 0.80, 0.42), dusk * sat(1.4 * near + 0.35));
        c += tone * luma(was) * net * mix(0.55, 0.85, dusk) * smoothstep(0.02, 0.35, dir.y);
        vec2 way2 = normalize(q + 1e-5);
        float shaft = smoothstep(0.45, 0.85, noiseSlope(way2 * 4.5 + t * 0.012).x * 0.6 + noiseSlope(way2 * 11.0 - t * 0.016).x * 0.4);
        c += tone * luma(was) * shaft * 0.60 * smoothstep(0.0, 0.25, dir.y) * smoothstep(1.0, 0.55, dir.y);
        c += vec3(1.0, 0.84, 0.46) * s.power * (glitter(dir, 38.0, 0.07, vec2(0.05, -0.30)) + glitter(dir, 66.0, 0.06, vec2(-0.06, -0.42))) * mix(0.4, 1.9, dusk) * exp(-s.up * 1.6);
    } else if (style == STONE) { // birds over an empty world; the last ray of the sun is green
        float flock = max(birds(dir, 0.4, 0.34, 0.0105, 0.0), max(birds(dir, 2.7, 0.22, 0.0075, 2.1), birds(dir, 4.6, 0.46, 0.0060, 4.4)));
        c = mix(c, luma(was) * mix(vec3(0.10, 0.12, 0.13), vec3(0.16, 0.10, 0.08), dusk), flock * 0.85);
        float last = smoothstep(0.16, 0.02, sun.y) * smoothstep(-0.10, -0.01, sun.y);
        vec3 green = vec3(0.24, 1.0, 0.42);
        float low = exp(-abs(s.p.y - 0.055) / 0.018), beam = exp(-abs(s.p.x) / (0.004 + 0.05 * max(s.p.y, 0.0))) * exp(-max(s.p.y, 0.0) * 2.6) * step(0.0, s.p.y);
        c += green * s.power * last * step(0.0, s.c) * (low * exp(-abs(s.p.x) * 5.0) * 1.1 + beam * 1.7 + exp(-s.r * 6.0) * 0.35);
    } else if (style == OTHER) { // the ringed world is there by day too; light of another kind drifts by
        vec4 far = ball(dir, normalize(vec3(0.42, 0.46, -0.78)), 0.115, 26.0, vec3(0.95, 0.74, 0.80), vec3(0.42, 0.36, 0.72), sun, 1.0, 1.0);
        c = mix(c, was * 0.62 + far.rgb * mix(vec3(1.0), vec3(1.0, 0.72, 0.70), dusk) * s.power * mix(0.55, 0.95, dusk), far.a * mix(0.55, 0.85, dusk));
        vec4 moon2 = ball(dir, normalize(vec3(0.72, 0.62, -0.55)), 0.022, 7.0, vec3(0.72, 0.92, 0.95), vec3(0.36, 0.55, 0.66), sun, 0.0, 0.0);
        c = mix(c, was * 0.62 + moon2.rgb * s.power * 0.6, moon2.a * 0.6);
        float a = noiseSlope(vec2(dir.x * 1.8 + t * 0.010, dir.z * 1.8 + dir.y)).x, path = abs(fract(a * 3.0 + dir.y * 1.5) - 0.5);
        float flow = exp(-path * 34.0) * smoothstep(0.35, 0.75, noiseSlope(vec2(dir.x * 5.0 - t * 0.09, dir.z * 5.0)).x);
        c += mix(vec3(0.45, 0.90, 1.0), vec3(1.0, 0.66, 0.92), noiseSlope(dir.xz * 2.0 + 9.0).x) * luma(was) * flow * mix(0.65, 1.5, dusk) * smoothstep(0.03, 0.25, dir.y);
    } else if (style == FILM) { // light eats into the film; the frame was used twice
        c += vec3(1.0, 0.26, 0.07) * s.power * (exp(-s.r * 4.2) * 0.9 + exp(-sq((s.r - 0.19) / 0.05)) * 0.35) * mix(0.8, 1.4, dusk) * high;
        vec3 again = normalize(sun + u * 0.42 + v * 0.10);
        vec2 e = abs(onAxes(dir, again));
        float q = length(dir - again);
        c += vec3(1.0, 0.70, 0.40) * s.power * (smoothstep(0.056, 0.044, max(e.x, e.y)) * 1.3 + exp(-q * 7.0) * 0.4) * dusk * high;
        float leak = noiseSlope(normalize(dir.xz + 1e-5) * 1.4 + floor(t * 0.4) * 3.7).x;
        c += vec3(1.0, 0.42, 0.12) * s.power * smoothstep(0.55, 0.90, leak) * 0.35 * exp(-s.up * 2.2);
    } else if (style == NIGHTCAM) { // too much light for the chip: it runs over, up and down
        float q = abs(onPicture(dir, sun).x), smear = exp(-q / 0.010) + 0.35 * exp(-q / 0.040);
        c += s.power * smear * mix(1.2, 2.2, dusk) * step(0.0, s.c) * high;
        c += s.power * exp(-s.r * 5.0) * 1.1 * high;
        float roll = fract(s.up * 1.2 + t * 0.07), noisy = hash13(ivec3(int(s.up * 420.0), int(t * 24.0), 3));
        c *= 1.0 + 0.45 * smoothstep(0.05, 0.0, abs(roll - 0.5) - 0.02) * (noisy - 0.3) * mix(0.5, 1.0, dusk);
    } else if (style == CUPRUM) { // hammered metal, and what time does to it
        float hammered = noiseSlope(dir.xz * 26.0 / (dir.y + 0.5)).x, spread = textureLod(nitroNoise, vec3(dir.xz * 0.30 / (dir.y + 0.45), 0.6), 0.0).r + 0.18 * hammered;
        float green = smoothstep(0.52, 0.72, spread + mix(0.10, -0.05, dusk) - 0.30 * near);
        c *= 1.0 + (hammered - 0.5) * 0.10;
        c = mix(c, vec3(0.16, 1.0, 0.80) * luma(was) * 1.15, green * mix(0.42, 0.55, dusk) * smoothstep(0.05, 0.35, s.up));
        c += vec3(1.0, 0.50, 0.18) * s.power * (exp(-sq((s.r - 0.135) / 0.010)) * 0.9 + exp(-s.r * 5.0) * 0.6) * high;
        c += vec3(1.0, 0.56, 0.24) * s.power * exp(-abs(s.p.y) / 0.012) * exp(-abs(s.p.x) * 2.4) * 0.8 * dusk * step(0.0, s.c);
    }
    return mix(was, max(c, 0.0), there);
}
