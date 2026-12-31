#version 330 core
#include "frame.glsl"
#include "common.glsl"
uniform sampler2D Depth;     // of the world, along the view, blocks
uniform sampler2D HandDepth; // the depth buffer after the hand: nearer than the end is the hand
uniform vec4 Tint;
in vec2 q;
flat in vec4 color;
flat in vec3 form;
in float far;
out vec4 result;             // rgb already times a; what shines by itself hides less

/** Points of a sign, five by seven; {@code n}: which. */
float signAt(vec2 p, float n) {
    ivec2 cell = ivec2(floor((p * 0.5 + 0.5) * vec2(5.0, 7.0)));
    if (cell.x > 3 || cell.y > 5) return 0.0;
    int which = int(n * 4096.0), x = cell.x > 1 && (which & 1) == 0 ? 3 - cell.x : cell.x;
    return step(0.46, hash13(ivec3(which, x, cell.y)));
}

void main() {
    ivec2 size = textureSize(Depth, 0), at = clamp(ivec2(gl_FragCoord.xy / nfPicture.yz * vec2(size)), ivec2(0), size - 1);
    if (far > texelFetch(Depth, at, 0).r + 0.05 || fromBuffer(texelFetch(HandDepth, at, 0).r) < 1.0) discard;
    float kind = form.x, a = color.a, shine = 0.0;
    vec3 c = color.rgb;
    if (kind < 0.5) { // water: brighter at its head
        a *= (1.0 - q.x * q.x) * smoothstep(-1.0, -0.4, -q.y) * mix(0.45, 1.0, 0.5 + 0.5 * q.y);
        shine = 0.35;
    } else if (kind < 1.5) { // flakes: soft, some of them small stars
        float r = length(q), s = max(abs(q.x), abs(q.y));
        a *= form.y > 0.72 ? smoothstep(1.0, 0.5, s) * max(step(abs(q.x), 0.34), step(abs(q.y), 0.34)) : smoothstep(1.0, 0.35, r);
    } else if (kind < 2.5) { // dust
        a *= sq(1.0 - q.x * q.x) * sq(1.0 - q.y * q.y);
    } else if (kind < 3.5) { // ash: torn squares
        a *= step(max(abs(q.x), abs(q.y)), 0.8) * step(abs(q.x) + abs(q.y), 1.25 + 0.3 * form.y);
    } else if (kind < 4.5) { // a petal or a leaf: a lens with a vein
        float w = 0.62 * (1.0 - q.y * q.y) * (1.0 + 0.25 * q.y);
        a *= smoothstep(w, w - 0.18, abs(q.x));
        c *= mix(0.80, 1.12, 0.5 + 0.5 * q.y) * (1.0 - 0.25 * smoothstep(0.10, 0.0, abs(q.x)));
    } else if (kind < 5.5) {
        a *= signAt(q, form.y);
        shine = 0.6;
    } else if (kind < 6.5) { // a drop with a line round it and a spot of light
        vec2 p = vec2(q.x, q.y) * 1.25;
        float w = p.y > -0.35 ? 0.62 * sq(max(1.0 - (p.y + 0.35) / 1.45, 0.0)) + 0.16 * max(1.0 - (p.y + 0.35) / 1.45, 0.0) : sqrt(max(0.61 - sq(p.y + 0.35), 0.0));
        float in1 = w - abs(p.x) * 0.95;
        if (in1 < 0.0) discard;
        c = in1 < 0.17 ? vec3(0.05, 0.06, 0.12) : length(p - vec2(-0.22, -0.35)) < 0.17 ? vec3(1.0) : c;
    } else if (kind < 7.5) { // a light: core and halo
        float r = length(q);
        a *= smoothstep(0.42, 0.18, r) + 0.45 * sq(max(1.0 - r, 0.0));
        shine = 0.85;
        c = mix(c, vec3(1.0), 0.55 * smoothstep(0.35, 0.05, r));
    } else { // a ring on the ground
        float r = length(q), w = 0.16 + 0.12 * (1.0 - form.y);
        a *= smoothstep(w, 0.0, abs(r - 0.82));
        shine = 0.3;
    }
    if (a < 0.004) discard;
    a = min(a, 1.0);
    result = vec4(c * a, a * (1.0 - shine));
}
