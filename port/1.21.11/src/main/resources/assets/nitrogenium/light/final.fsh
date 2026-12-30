#version 330 core
#include "frame.glsl"
#include "common.glsl"
#include "grade.glsl"
uniform sampler2D Picture;
uniform sampler2D Glow;
uniform sampler2D Exposure;
uniform vec4 Lens;    // glow, vignette, sharpness, grain
uniform vec2 Size;    // of the picture
uniform float Film;   // light that creeps into the film round what is bright: red
uniform float Scan;   // lines of an old screen
in vec2 uv;
out vec4 result;

vec3 at(ivec2 p) { return texelFetch(Picture, clamp(p, ivec2(0), ivec2(Size) - 1), 0).rgb; }
vec3 squeeze(vec3 c) { return c / (1.0 + max(c.r, max(c.g, c.b))); }

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
    vec3 c = at(px);
    if (Lens.z > 0.0) {
        // sharpen where the neighbourhood leaves room for it
        vec3 n = squeeze(at(px + ivec2(0, 1))), s = squeeze(at(px - ivec2(0, 1))), e = squeeze(at(px + ivec2(1, 0))), w = squeeze(at(px - ivec2(1, 0))), m = squeeze(c);
        vec3 lo = min(m, min(min(n, s), min(e, w))), hi = max(m, max(max(n, s), max(e, w)));
        vec3 amount = sqrt(sat(min(lo, 1.0 - hi) / max(hi, 1e-4))) * -0.2 * Lens.z;
        vec3 q = sat((m + (n + s + e + w) * amount) / (1.0 + 4.0 * amount));
        c = q / max(1.0 - max(q.r, max(q.g, q.b)), 1e-3);
    }
    vec3 glow = textureLod(Glow, uv, 0.0).rgb;
    c = mix(c, glow, 0.13 * Lens.x);
    c += max(glow - c * 0.6, 0.0) * vec3(1.0, 0.24, 0.08) * 0.16 * Film;
    c *= texelFetch(Exposure, ivec2(0), 0).r * Grade.x;
    vec2 v = (uv - 0.5) * vec2(1.0, Size.y / Size.x * 1.25);
    c *= 1.0 - Lens.y * smoothstep(0.12, 0.75, dot(v, v) * 1.9);
    float l;
    c = developed(c, l);
    if (Scan > 0.0) c *= 1.0 - Scan * (0.5 - 0.5 * cos(6.2831853 * float(px.y) / max(3.0, floor(Size.y / 270.0 + 0.5))));
    c = sat((c - 0.42) * Grade.y + 0.42);
    float grain = hash13(ivec3(px, int(nfJitter.z)));
    c += (grain - 0.5) * Lens.w * 0.10 * (1.0 - l);
    // half a step of noise hides the steps of an 8-bit screen
    c += (hash13(ivec3(px, int(nfJitter.z) + 77)) - 0.5) / 255.0;
    result = vec4(c, 1.0);
}
