// What stands in the sky of the End: a hole that has eaten the world that was there. Light bends around it, so the far side of
// the disc of dust stands over it like a bow. Every ray is followed on its real way; lengths are in radii of the hole.

#include "pieces.glsl"
flat in vec4 pieceAt[PIECES];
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
    return vec4(c * (0.12 + 3.6 * heat * heat) * pow(shift, 3.2) * hide, hide * 0.92);
}

/** The disc and the hole; {@code dir} becomes the direction the light has come from before it was bent, a: what is left of it. */
vec4 holeSeen(inout vec3 dir, vec3 heart, float noise) {
    vec3 o = -heart * HOLE_AWAY + wander() * vec3(2.6, 6.0, 2.6);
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
    int steps = nfNight.z > 0.5 ? 72 : 44;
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

const vec3 STONE_LIGHT = vec3(0.88, 0.88, 0.62), STONE_DARK = vec3(0.34, 0.28, 0.40);

/** Pieces of the world that was, on their way round. Where they are is found out once for the whole picture (solid.vsh). */
vec4 pieces(vec3 dir, vec3 heart) {
    vec4 all = vec4(0.0);
    float nearest = 1e9;
    for (int i = 0; i < PIECES; i++) {
        vec4 piece = pieceAt[i];
        if (dot(dir, piece.xyz) < 1.0 - piece.w * piece.w * 0.62) continue;
        vec3 h = hash33(ivec3(i, 5, 88)), g = hash33(ivec3(i, 6, 89));
        float away = (0.35 + 1.5 * g.x * g.x) / piece.w;
        if (away > nearest) continue;
        Body b = Body(piece.xyz, piece.w, 4.0 + 5.0 * g.x, ISLAND, STONE_LIGHT, STONE_DARK, normalize(vec3(0.0, 1.0, 0.0) + (g - 0.5) * 1.1), 0.02 + 0.03 * (g.y - 0.5), 0.0);
        vec4 s = bodySeen(dir, b, normalize(heart * HOLE_AWAY - piece.xyz * away), h.z * 9.0);
        if (s.a > 0.5) {
            nearest = away;
            all = vec4(s.rgb * vec3(1.0, 0.76, 1.0) * (0.16 + 62.0 / sq(15.0 + 21.0 * h.x)), 1.0);
        }
    }
    return all;
}

/** All of the sky of the End. */
vec3 endSky(vec3 dir, float noise) {
    vec3 heart = nfLight.xyz, from = dir;
    vec4 stone = pieces(dir, heart);
    if (stone.a > 0.5) return stone.rgb * nfNight.y;
    vec4 hole = holeSeen(from, heart, noise);
    vec3 light = vec3(0.0);
    if (hole.a > 0.0) {
        light = heavenMap(from).rgb;
        int face;
        vec2 p = onFace(from, face);
        float veil = exp(-luma(light) * 9.0);
        light += (starLayer(from, p, face, 46.0, 8, 0.16, 0.60, NEUTRAL) + starLayer(from, p, face, 110.0, 9, 0.22, 0.34, COLD)) * vec3(0.92, 0.84, 1.0) * veil;
        light *= hole.a;
    }
    float r = acos(clamp(dot(dir, heart), -1.0, 1.0));
    light += hole.rgb * 0.30 + vec3(0.62, 0.30, 0.95) * (exp(-r * 6.5) * 0.020 + exp(-r * 2.2) * 0.008) * hole.a;
    return light * nfNight.y;
}
