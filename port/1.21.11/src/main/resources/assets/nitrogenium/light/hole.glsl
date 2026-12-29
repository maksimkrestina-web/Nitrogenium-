// What stands in the sky of the End: a hole that has eaten the world that was there. Light bends around it, so the far side of
// the disc of dust stands over it like a bow. Every ray is followed on its real way; lengths are in radii of the hole.

#include "void.glsl"
const float DISC_IN = 2.7, DISC_OUT = 12.5, HOLE_REACH = 14.5;

/** Dust and light of the disc where a ray goes through one of its layers. a: what it hides. */
vec4 discAt(vec3 p, vec3 go, vec3 pole, vec3 e, vec3 f, float layer) {
    vec2 q = vec2(dot(p, e), dot(p, f));
    float r = length(q);
    if (r < DISC_IN || r > DISC_OUT) return vec4(0.0);
    // the inside goes round faster: two pictures take turns so that nothing is wound up for ever
    float a = atan(q.y, q.x) / (2.0 * PI), speed = 1.9 / pow(r, 1.5), t = nfCamera.w / 24.0;
    float t1 = fract(t), t2 = fract(t + 0.5), way = abs(2.0 * t1 - 1.0);
    vec3 s = vec3(a * 3.0, r * 0.155, layer * 0.19 + 0.13);
    // threads the turning has drawn out
    float thread = textureLod(nitroNoise, vec3(a * 2.0 - nfCamera.w * 0.011, r * 0.62 + layer * 0.3, 0.83), 0.0).g * 0.6 + textureLod(nitroNoise, vec3(a * 3.0 - nfCamera.w * 0.017, r * 1.9 + layer * 0.4, 0.31), 0.0).b * 0.4;
    vec4 n1 = textureLod(nitroNoise, s - vec3((t1 - 0.5) * speed * 3.0, floor(t) * 0.37, 0.0), 0.0);
    vec4 n2 = textureLod(nitroNoise, s - vec3((t2 - 0.5) * speed * 3.0, floor(t + 0.5) * 0.37 + 0.5, 0.0), 0.0), n = mix(n1, n2, way);
    float body = (n.r * 0.34 + n.g * 0.32 + n.b * 0.21 + n.a * 0.13) * (0.62 + 0.72 * thread);
    float x = (r - DISC_IN) / (DISC_OUT - DISC_IN), rim = smoothstep(0.0, 0.05, x) * smoothstep(1.0, 0.45, x);
    // lanes with nothing in them
    float lanes = 0.45 + 0.55 * noiseSlope(vec2(r * 3.3, 9.0)).x, much = smoothstep(0.40, 0.66, body + 0.10 * (1.0 - x) - 0.05 * abs(layer)) * rim * (0.35 + 0.9 * lanes);
    if (much <= 0.0) return vec4(0.0);
    float heat = pow(DISC_IN / r, 1.15) * (0.45 + 1.0 * smoothstep(0.35, 0.75, body));
    vec3 c = mix(vec3(0.05, 0.22, 0.30), vec3(0.42, 0.13, 0.86), smoothstep(0.06, 0.26, heat));
    c = mix(c, vec3(0.98, 0.42, 0.92), smoothstep(0.24, 0.55, heat));
    c = mix(c, vec3(1.0, 0.78, 0.66), smoothstep(0.50, 0.80, heat)); // gold before it goes white
    c = mix(c, vec3(1.0, 0.95, 0.92), smoothstep(0.80, 1.15, heat));
    // what comes towards us is brighter
    vec3 run = normalize(cross(pole, p)) * 0.62 / sqrt(max(r - 0.9, 0.5));
    float shift = 1.0 / max(1.0 + dot(run, go), 0.25);
    float slant = clamp(0.32 / max(abs(dot(go, pole)), 0.08), 0.6, 2.4), hide = 1.0 - exp(-much * slant * 1.15);
    return vec4(c * (0.12 + 2.7 * heat * heat) * pow(shift, 3.2) * hide, hide * 0.92);
}

/** Rays that pass closer than this are followed step by step; the others are two straight pieces with a bend between them. */
const float HOLE_CLOSE = 6.4;

/** The disc and the hole; {@code dir} becomes the direction the light has come from before it was bent, a: what is left of it. */
vec4 holeSeen(inout vec3 dir, vec3 heart, float noise) {
    vec3 o = eyeAtHole(heart);
    float mid = -dot(o, dir), off2 = dot(o, o) - mid * mid, off = sqrt(max(off2, 1e-4));
    if (mid <= 0.0) return vec4(0.0, 0.0, 0.0, 1.0);
    vec3 side = (o + dir * mid) / off;
    // far from it the bend is known
    vec3 easy = normalize(dir - side * (2.0 / max(off, 2.0) + 2.9 / max(off * off, 4.0)) * smoothstep(24.0, 9.0, off));
    if (off > HOLE_REACH - 1.0) {
        dir = easy;
        return vec4(0.0, 0.0, 0.0, 1.0);
    }
    vec3 pole = discPole(heart), e = normalize(cross(pole, heart)), f = cross(pole, e), light = vec3(0.0), go = dir;
    float left = 1.0;
    if (off > HOLE_CLOSE) {
        vec3 near = o + dir * mid;
        for (int k = 0; k < 6; k++) { // three layers on the way there, three on the way on
            bool on = k > 2;
            vec3 from = on ? near : o, way = on ? easy : dir;
            float down = dot(way, pole), rise = down > 0.0 ? 1.0 : -1.0, layer = rise * (float(on ? k - 3 : k) - 1.0), y = layer * (0.030 + 0.026 * min(off, 12.0));
            if (abs(down) < 1e-5) continue;
            float t = (y - dot(from, pole)) / down;
            if (t < 0.0 || !on && t > mid) continue;
            vec4 d = discAt(from + way * t, way, pole, e, f, layer);
            light += d.rgb * left;
            left *= 1.0 - d.a * 0.72;
        }
        dir = easy;
        return vec4(light, left);
    }
    vec3 p = o + dir * (mid - sqrt(HOLE_REACH * HOLE_REACH - off2)), v = dir;
    vec3 h = cross(p, v);
    float turn = 1.5 * dot(h, h), high = dot(p, pole);
    bool gone = false;
    int steps = nfNight.z > 0.5 ? 72 : 46;
    for (int i = 0; i < steps; i++) {
        float r2 = dot(p, p), r = sqrt(r2);
        if (r < 1.02) {
            gone = true;
            break;
        }
        if (r > HOLE_REACH + 0.2) break;
        float dt = r * (nfNight.z > 0.5 ? 0.11 : 0.17) * mix(0.55, 1.0, sat((r - 1.5) * 0.4));
        v -= p * (turn / (r2 * r2 * r)) * dt;
        vec3 q = p + v * dt;
        float now = dot(q, pole);
        // the disc is a stack of thin layers, thicker outside
        if (min(high, now) < 0.62 && max(high, now) > -0.62) {
            float thick = 0.030 + 0.026 * min(r, 12.0), next = 0.030 + 0.026 * min(length(q), 12.0);
            for (int k = 0; k < 3; k++) {
                float layer = now > high ? float(k) - 1.0 : 1.0 - float(k), a = high - layer * thick, b = now - layer * next;
                if (a * b > 0.0) continue;
                vec4 d = discAt(mix(p, q, a / (a - b)), v, pole, e, f, layer);
                light += d.rgb * left;
                left *= 1.0 - d.a * 0.72;
            }
        }
        high = now;
        p = q;
        if (left < 0.02) break;
    }
    dir = normalize(mix(normalize(v), easy, smoothstep(HOLE_CLOSE - 1.6, HOLE_CLOSE, off)));
    return vec4(light, gone ? 0.0 : left);
}

/** Two rays of light that leave along its axis: what the hole could not swallow. {@code dir}: as one looks, not bent. */
vec3 jets(vec3 dir, vec3 heart) {
    vec3 o = eyeAtHole(heart), pole = discPole(heart);
    float c = dot(dir, pole), down = 1.0 - c * c, a = dot(o, pole), b = dot(o, dir);
    if (down < 1e-3) return vec3(0.0);
    float t = (c * a - b) / down, s = (a - c * b) / down;
    if (t <= 0.0) return vec3(0.0);
    float far = length(o + dir * t - pole * s), up = abs(s), wide = 0.16 + 0.055 * up;
    if (far > wide * 5.0) return vec3(0.0);
    float run = noiseSlope(vec2(up * 0.55 - nfCamera.w * 0.9, sign(s) * 9.0)).x * 0.6 + noiseSlope(vec2(up * 1.7 - nfCamera.w * 1.9, sign(s) * 5.0 + far / wide)).x * 0.4;
    float core = exp(-sq(far / wide) * 2.4), coat = exp(-far / wide * 1.5);
    return (vec3(0.62, 0.74, 1.0) * core * (0.35 + 1.1 * run) + vec3(0.42, 0.22, 1.0) * coat * 0.34) * exp(-up * 0.115) * smoothstep(2.4, 4.6, up);
}

/** The picture of the far lights, read without the corners of its points. */
vec3 heavenMap(vec3 d) {
    if (skyPoint > 0.0012) return textureLod(nitroHeaven, heavenUv(d), 0.0).rgb * nfNight.y; // unless one looks closely they cannot be seen
    vec2 size = vec2(textureSize(nitroHeaven, 0)), p = heavenUv(d) * size - 0.5, i = floor(p), f = p - i;
    vec2 w0 = (1.0 - f) * (1.0 - f) * (1.0 - f) / 6.0, w1 = (4.0 - 6.0 * f * f + 3.0 * f * f * f) / 6.0;
    vec2 w3 = f * f * f / 6.0, w2 = 1.0 - w0 - w1 - w3;
    vec2 a = w0 + w1, b = w2 + w3, ta = (i - 0.5 + w1 / a) / size, tb = (i + 1.5 + w3 / b) / size;
    return nfNight.y * ((textureLod(nitroHeaven, ta, 0.0).rgb * a.x + textureLod(nitroHeaven, vec2(tb.x, ta.y), 0.0).rgb * b.x) * a.y
         + (textureLod(nitroHeaven, vec2(ta.x, tb.y), 0.0).rgb * a.x + textureLod(nitroHeaven, tb, 0.0).rgb * b.x) * b.y);
}

/** All of the sky of the End. */
vec3 endSky(vec3 dir, float noise) {
    vec3 heart = nfLight.xyz, from = dir;
    skyAhead = worldAhead;
    skyRight = worldRight;
    skyUp = cross(skyRight, skyAhead);
    vec4 hole = holeSeen(from, heart, noise);
    vec3 light = vec3(0.0);
    if (hole.a > 0.0) {
        light = heavenMap(from) * 0.9;
        int face;
        vec2 p = onFace(from, face);
        float veil = exp(-luma(light) * 9.0);
        light += (starLayer(from, p, face, 34.0, 8, 0.24, 1.0, NEUTRAL) + starLayer(from, p, face, 84.0, 9, 0.30, 0.62, COLD)) * vec3(0.94, 0.88, 1.0) * veil * 0.9;
        light *= hole.a;
    }
    float r = acos(clamp(dot(dir, heart), -1.0, 1.0)), c = dot(heart, worldAhead);
    light += hole.rgb * 0.34 + jets(dir, heart) * 0.075 * mix(0.25, 1.0, hole.a);
    // its light in the eye: a court, and a thin line across
    light += vec3(0.62, 0.32, 0.95) * (exp(-r * 6.5) * 0.013 + exp(-r * 2.6) * 0.0045) * mix(0.35, 1.0, hole.a);
    if (c > 0.2) {
        vec2 q = abs(onGlass(dir, heart, normalize(vec3(0.0, 1.0, 0.0) - heart * heart.y)));
        light += vec3(0.60, 0.50, 1.0) * exp(-q.y / 0.0045) * exp(-q.x * 2.6) * 0.022;
    }
    return light;
}
