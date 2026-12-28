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
    vec4 n1 = textureLod(nitroNoise, s - vec3((t1 - 0.5) * speed * 3.0, floor(t) * 0.37, 0.0), 0.0);
    vec4 n2 = textureLod(nitroNoise, s - vec3((t2 - 0.5) * speed * 3.0, floor(t + 0.5) * 0.37 + 0.5, 0.0), 0.0), n = mix(n1, n2, way);
    float body = n.r * 0.34 + n.g * 0.32 + n.b * 0.21 + n.a * 0.13;
    float x = (r - DISC_IN) / (DISC_OUT - DISC_IN), rim = smoothstep(0.0, 0.05, x) * smoothstep(1.0, 0.45, x);
    // lanes with nothing in them
    float lanes = 0.45 + 0.55 * noiseSlope(vec2(r * 3.3, 9.0)).x, much = smoothstep(0.40, 0.66, body + 0.10 * (1.0 - x) - 0.05 * abs(layer)) * rim * (0.35 + 0.9 * lanes);
    if (much <= 0.0) return vec4(0.0);
    float heat = pow(DISC_IN / r, 1.15) * (0.45 + 1.0 * smoothstep(0.35, 0.75, body));
    vec3 c = mix(vec3(0.05, 0.22, 0.30), vec3(0.42, 0.13, 0.86), smoothstep(0.06, 0.26, heat));
    c = mix(c, vec3(0.98, 0.42, 0.92), smoothstep(0.24, 0.55, heat));
    c = mix(c, vec3(1.0, 0.92, 0.98), smoothstep(0.55, 1.05, heat));
    // what comes towards us is brighter
    vec3 run = normalize(cross(pole, p)) * 0.62 / sqrt(max(r - 0.9, 0.5));
    float shift = 1.0 / max(1.0 + dot(run, go), 0.25);
    float slant = clamp(0.32 / max(abs(dot(go, pole)), 0.08), 0.6, 2.4), hide = 1.0 - exp(-much * slant * 1.15);
    return vec4(c * (0.12 + 2.7 * heat * heat) * pow(shift, 3.2) * hide, hide * 0.92);
}

/** The disc and the hole; {@code dir} becomes the direction the light has come from before it was bent, a: what is left of it. */
vec4 holeSeen(inout vec3 dir, vec3 heart, float noise) {
    vec3 o = eyeAtHole(heart);
    float mid = -dot(o, dir), off2 = dot(o, o) - mid * mid, off = sqrt(max(off2, 1e-4));
    if (mid <= 0.0) return vec4(0.0, 0.0, 0.0, 1.0);
    vec3 side = (o + dir * mid) / off;
    // far from it the bend is known
    vec3 easy = normalize(dir - side * 2.0 / max(off, 2.0) * smoothstep(34.0, 13.0, off));
    if (off > HOLE_REACH - 1.0) {
        dir = easy;
        return vec4(0.0, 0.0, 0.0, 1.0);
    }
    vec3 pole = discPole(heart), e = normalize(cross(pole, heart)), f = cross(pole, e);
    vec3 p = o + dir * (mid - sqrt(HOLE_REACH * HOLE_REACH - off2)), v = dir;
    vec3 h = cross(p, v);
    float turn = 1.5 * dot(h, h), left = 1.0, high = dot(p, pole);
    vec3 light = vec3(0.0);
    bool gone = false;
    int steps = nfNight.z > 0.5 ? 56 : 40;
    for (int i = 0; i < steps; i++) {
        float r2 = dot(p, p), r = sqrt(r2);
        if (r < 1.02) {
            gone = true;
            break;
        }
        if (r > HOLE_REACH + 0.2) break;
        float dt = r * (nfNight.z > 0.5 ? 0.14 : 0.19) * mix(0.55, 1.0, sat((r - 1.5) * 0.4));
        v -= p * (turn / (r2 * r2 * r)) * dt;
        vec3 q = p + v * dt;
        float now = dot(q, pole);
        // the disc is a stack of thin layers, thicker outside
        if (min(high, now) < 0.62 && max(high, now) > -0.62) {
            float thick = 0.030 + 0.026 * min(r, 12.0);
            for (int k = 0; k < 3; k++) {
                float layer = now > high ? float(k) - 1.0 : 1.0 - float(k), y = layer * thick, a = high - y, b = now - y;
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
    vec3 bent = normalize(v);
    dir = normalize(mix(bent, easy, smoothstep(HOLE_REACH - 4.0, HOLE_REACH - 1.0, off)));
    return vec4(light, gone ? 0.0 : left);
}

/** The sky of the End as one knows it: dark points of stone and mist, and clouds of colour far behind them. */
vec3 endDots(vec2 p, int face) {
    vec2 cell = floor(p * 96.0);
    float h = hash13(ivec3(ivec2(cell), face + 40)), wide = noiseSlope(cell * 0.13 + float(face) * 17.0).x;
    float tone = floor((0.55 * h + 0.75 * wide) * 5.0) / 5.0;
    return mix(vec3(0.0024, 0.0016, 0.0048), vec3(0.0078, 0.0050, 0.0130), tone) * (0.45 + 0.75 * tone);
}

/** All of the sky of the End. */
vec3 endSky(vec3 dir, float noise) {
    vec3 heart = nfLight.xyz;
    skyAhead = worldAhead;
    skyRight = worldRight;
    skyUp = cross(skyRight, skyAhead);
    vec4 dots = voidDots(dir, heart, worldAhead);
    vec3 from = dots.xyz, seen = from;
    vec4 hole = dots.w > 0.5 ? holeSeen(from, heart, noise) : vec4(0.0, 0.0, 0.0, 1.0);
    vec3 light = vec3(0.0);
    if (hole.a > 0.0) {
        from = normalize(dir + (from - seen)); // the same bend for what lies behind
        int face;
        vec2 p = onFace(from, face);
        light = endDots(p, face) + heavenDots(p, face, 5.0) * 0.55;
        light += (starLayer(from, p, face, 26.0, 8, 0.20, 0.9, NEUTRAL) + starLayer(from, p, face, 70.0, 9, 0.16, 0.55, COLD)) * vec3(0.92, 0.84, 1.0) * 0.8;
        light *= hole.a;
    }
    float r = acos(clamp(dot(dir, heart), -1.0, 1.0));
    light += hole.rgb * 0.30 + vec3(0.62, 0.30, 0.95) * exp(-r * 7.0) * 0.010 * hole.a;
    return light;
}
