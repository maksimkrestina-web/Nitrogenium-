// Bodies in space, built of blocks: moons, worlds, splinters. Each is a grid of cells that a ray walks through, so it has a side in the
// light and one in the dark, turns, throws shadows and is seen from another place when the player goes there.

#include "pieces.glsl"

/** Direction in which the picture looks, in the space of the stars that are counted. Set before anything here is called. */
vec3 skyAhead = vec3(0.0, 0.0, 1.0);

mat3 turned(vec3 axis, float a) {
    float s = sin(a), c = cos(a), k = 1.0 - c;
    return mat3(axis.x * axis.x * k + c, axis.x * axis.y * k + axis.z * s, axis.x * axis.z * k - axis.y * s,
                axis.x * axis.y * k - axis.z * s, axis.y * axis.y * k + c, axis.y * axis.z * k + axis.x * s,
                axis.x * axis.z * k + axis.y * s, axis.y * axis.z * k - axis.x * s, axis.z * axis.z * k + c);
}

const int ROCK = 0, GAS = 1, BROKEN = 2, WIRE = 3, METAL = 4, ISLAND = 5;

struct Body {
    vec3 at;      // direction to its middle
    float size;   // seen from here: half its width, radians
    float cells;  // the same in blocks
    int kind;
    vec3 light, dark; // its two colours
    vec3 pole;    // axis it turns around
    float speed;
    float ring;   // 0 none
};

/** Whether there is a block; q: its middle, in blocks from the middle of the body. */
bool isThere(vec3 q, Body b, float seed) {
    float r = length(q), R = b.cells;
    if (r > R + 0.4) return false;
    if (b.kind == GAS || b.kind == WIRE) return true;
    vec3 n = q / max(r, 0.5);
    if (b.kind == ISLAND) { // a flat top, roots below
        float n1 = noiseSlope(q.xz * 0.45 + seed * 17.0).x, wide = length(q.xz) / R;
        float top = 0.30 * R + 1.6 * (noiseSlope(q.xz * 0.3 + seed * 5.0).x - 0.5), below = -R * (1.0 - wide * wide * 1.2) * (0.35 + 0.95 * n1);
        return wide < 0.80 + 0.28 * n1 && q.y < top && q.y > below;
    }
    if (r > R - 1.6) { // holes that others have made
        float hole = noiseSlope(n.xy * 3.1 + n.z * 2.3 + seed).x;
        if (hole > 0.66 && r > R - 1.1) return false;
    }
    if (b.kind == BROKEN) { // a piece has come off, and cracks run from there
        vec3 bite = normalize(vec3(0.62, 0.50, 0.60));
        float in1 = dot(q, bite) / R, rough = noiseSlope(q.xy * 0.33 + q.z * 0.21).x;
        if (in1 > 0.42 + 0.34 * rough) return false;
        if (abs(dot(n, normalize(vec3(0.7, -0.6, 0.35))) + 0.35 * (rough - 0.5)) < 0.055 && r > R * 0.55) return false;
    }
    return true;
}

/** Colour of the block there, 0 dark .. 1 light. */
float shadeOf(vec3 q, Body b, float seed) {
    vec3 n = normalize(q);
    float grain = hash13(ivec3(floor(q)) + 40);
    if (b.kind == GAS) {
        float wave = noiseSlope(vec2(n.y * 5.0 + 3.0, atan(n.x, n.z) * 1.1 + seed)).x, bands = noiseSlope(vec2(n.y * 11.0 + wave * 1.1 + 30.0, 2.5)).x;
        vec2 spot = vec2(atan(n.x, n.z) - 0.6, (n.y + 0.34) * 2.4);
        return sat(mix(smoothstep(0.22, 0.78, bands), 1.0, smoothstep(0.42, 0.20, length(spot))) + (grain - 0.5) * 0.16);
    }
    if (b.kind == ISLAND) return q.y > 0.30 * b.cells - 1.6 ? 0.92 + 0.08 * grain : 0.25 + 0.5 * grain;
    float seas = noiseSlope(n.xz * 1.9 + n.y * 1.3 + seed + 7.0).x * 0.7 + noiseSlope(n.yx * 4.3 - n.z * 2.0 + seed).x * 0.3;
    return sat(smoothstep(0.62, 0.40, seas) * 0.85 + 0.15 + (grain - 0.5) * 0.22);
}

/** How much of the ring lies at this distance from the middle (in radii of the body). */
float ringAt(float r) {
    if (r < 1.42 || r > 2.34) return 0.0;
    float gap = smoothstep(0.02, 0.05, abs(r - 1.90)) * (0.45 + 0.55 * smoothstep(0.0, 0.03, abs(r - 2.17)));
    return gap * (0.35 + 0.65 * noiseSlope(vec2(r * 23.0, 4.0)).x) * smoothstep(1.42, 1.50, r) * smoothstep(2.34, 2.28, r);
}

/** Light of a body and what it hides (a). {@code sun}: where its light comes from. */
vec4 bodySeen(vec3 dir, Body b, vec3 sun, float seed) {
    float reach = b.ring > 0.0 ? 2.36 : b.kind == BROKEN ? 1.7 : 1.08, away = 1.0 / b.size;
    // in units of its radius: the eye is at o
    vec3 o = -b.at * away + wander() * b.size * away * 0.35;
    float mid = -dot(o, dir), off2 = dot(o, o) - mid * mid;
    if (mid < 0.0 || off2 > reach * reach) return vec4(0.0);
    // into the space of the body, where its axis is y
    vec3 up = b.pole, u = normalize(cross(up, b.at)), w = cross(u, up);
    mat3 to = transpose(mat3(u, up, w));
    float turn1 = b.speed * nfCamera.w + seed * 1.3, s = sin(turn1), c = cos(turn1);
    mat3 spin = mat3(c, 0.0, s, 0.0, 1.0, 0.0, -s, 0.0, c) * to;
    float R = b.cells;
    vec3 d = spin * dir, e = spin * (o + dir * mid) * R, l = spin * sun; // e: the nearest point to the middle, in blocks
    d += step(abs(d), vec3(1e-5)) * 1e-5;
    vec4 seen = vec4(0.0);
    float hit = 1e9;
    float inner2 = sq(R + 0.9) - off2 * R * R;
    if (inner2 > 0.0) {
        float t = -sqrt(inner2);
        vec3 p = e + d * t, cell = floor(p), way = sign(d), inv = 1.0 / d, next = (cell + 0.5 + 0.5 * way - p) * inv, n = -way * step(next.yzx, vec3(0.0));
        n = -way * vec3(greaterThanEqual(abs(p), max(abs(p.yzx), abs(p.zxy))));
        float go = 0.0, end = 2.0 * sqrt(inner2);
        for (int i = 0; i < 64 && go < end; i++) {
            if (isThere(cell + 0.5, b, seed)) {
                hit = t + go;
                break;
            }
            vec3 m = step(next, min(next.yzx, next.zxy));
            go = min(next.x, min(next.y, next.z));
            next += m * abs(inv);
            cell += m * way;
            n = -m * way;
        }
        if (hit < 1e8) {
            vec3 q = cell + 0.5, round1 = normalize(q), at = e + d * hit, f = at - cell;
            float a = shadeOf(q, b, seed), over = dot(round1, l), flat1 = max(dot(normalize(n), l), 0.0);
            float lit = b.kind == ISLAND ? 0.10 + 0.90 * flat1 : smoothstep(-0.10, 0.30, over) * (0.40 + 0.75 * flat1);
            if (b.kind == BROKEN && length(q) < R * 0.80) a = 0.5 * a;
            // the ring throws its shadow
            if (b.ring > 0.0 && l.y * q.y < 0.0) {
                vec3 z = q - l * (q.y / l.y);
                lit *= 1.0 - 0.75 * ringAt(length(z) / R);
            }
            vec3 colour = mix(b.dark, b.light, a);
            vec2 g = abs(n.x) > 0.5 ? f.yz : abs(n.y) > 0.5 ? f.xz : f.xy;
            float edge = max(abs(g.x - 0.5), abs(g.y - 0.5)), wide = clamp(skyPoint / b.size * R, 0.02, 0.5);
            if (b.kind == WIRE) seen = vec4(mix(b.dark, b.light, sat(round1.y * 0.5 + 0.5)) * (0.05 + smoothstep(0.44 - wide, 0.46, edge) * mix(1.3, 0.4, wide * 2.0) * (0.35 + 0.65 * sat(1.0 - dot(round1, -d))) + 0.30 * lit), 1.0);
            else {
                float seam = 1.0 - 0.22 * smoothstep(0.40, 0.5, edge) * (1.0 - wide * 2.0); // blocks stand apart a little when they are near
                seen = vec4(colour * (lit * seam + 0.012), 1.0);
                if (b.kind == GAS) seen.rgb += b.light * pow(1.0 - sat(-dot(round1, d)), 3.0) * smoothstep(-0.3, 0.4, over) * 0.35;
            }
        }
    }
    if (b.ring > 0.0) {
        // blocks of ice in a layer one block thick
        float t0 = (-0.5 - e.y) / d.y, t1 = (0.5 - e.y) / d.y, t = min(t0, t1), end = max(t0, t1);
        if (t < hit) {
            vec3 p = e + d * (t + 1e-3);
            vec2 cell = floor(p.xz), way = sign(d.xz), inv = abs(1.0 / d.xz), next = (cell + 0.5 + 0.5 * way - p.xz) / d.xz;
            float go = 0.0, far = min(end, hit) - t, cover = 0.0;
            vec3 light = vec3(0.0);
            bool side = false;
            for (int i = 0; i < 9 && go < far && cover < 0.95; i++) {
                float r = length(cell + 0.5) / R, much = ringAt(r);
                if (much > 0.0) {
                    float h = hash13(ivec3(ivec2(cell), 77)), on = step(h, much * 0.80);
                    vec3 q = vec3(cell.x + 0.5, 0.0, cell.y + 0.5);
                    float in1 = dot(q, l), shadow = in1 < 0.0 && dot(q, q) - in1 * in1 < R * R ? 0.05 : 1.0;
                    vec3 ice = mix(mix(b.light, vec3(1.0, 0.96, 0.92), 0.55), b.dark, h * 0.6) * shadow * (side ? 0.45 : 0.80) * (0.55 + 0.45 * abs(l.y) + 0.25 * h);
                    float a = on * 0.96 + (1.0 - on) * much * 0.10;
                    light += ice * a * (1.0 - cover);
                    cover += a * (1.0 - cover);
                }
                side = true;
                if (next.x < next.y) { go = next.x; next.x += inv.x; cell.x += way.x; }
                else { go = next.y; next.y += inv.y; cell.y += way.y; }
            }
            seen = vec4(light + seen.rgb * (1.0 - cover), max(seen.a, cover));
        }
    }
    if (b.kind == BROKEN) { // the pieces that came off drift beside it
        for (int i = 0; i < 7 && seen.a < 0.5; i++) {
            vec3 h = hash33(ivec3(i, 9, 31)), m = (normalize(vec3(0.62, 0.50, 0.60)) * (1.02 + 0.42 * h.x) + (h - 0.5) * 0.75) * R;
            float half1 = R * (0.045 + 0.10 * h.y * h.z), turn = nfCamera.w * (0.05 + 0.1 * h.z) + h.x * 6.0;
            mat3 rot = turned(normalize(h - 0.45), turn);
            vec3 ro = rot * (e - m), rd = rot * d, inv = 1.0 / rd, a0 = (-half1 - ro) * inv, a1 = (half1 - ro) * inv, lo = min(a0, a1), hi = max(a0, a1);
            float t = max(lo.x, max(lo.y, lo.z));
            if (t < min(hi.x, min(hi.y, hi.z))) {
                vec3 n = -sign(rd) * step(vec3(t), lo);
                seen = vec4(mix(b.dark, b.light, 0.3 + 0.5 * h.z) * (0.02 + max(dot(n, rot * l), 0.0)), 1.0);
            }
        }
    }
    return seen;
}
