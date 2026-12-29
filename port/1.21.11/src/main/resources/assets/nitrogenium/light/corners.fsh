#version 330 core
#include "frame.glsl"
#include "common.glsl"
uniform sampler2D Depth;
in vec2 uv;
in vec3 ray;
flat in vec3 rayX, rayY;
out vec4 result; // r: light left, g: distance of the point it belongs to

#ifndef NITRO_CORNER_TAPS
#define NITRO_CORNER_TAPS 12
#endif

/** Place of the point {@code o} away on the picture. */
vec3 at(vec2 o) { return (ray + rayX * o.x + rayY * o.y) * texture(Depth, uv + o).r; }

// Light from the sky that does not get into corners, folds and under things: ambient occlusion.
void main() {
    float z = texture(Depth, uv).r;
    if (z > 400.0) {
        result = vec4(1.0, min(z, FAR_POINT), 0.0, 1.0);
        return;
    }
    vec3 p = ray * z;
    vec2 px = nfScreen.zw;
    vec3 r = at(vec2(px.x, 0.0)) - p, l = p - at(vec2(-px.x, 0.0));
    vec3 u = at(vec2(0.0, px.y)) - p, d = p - at(vec2(0.0, -px.y));
    vec3 n = cross(dot(r, r) < dot(l, l) ? r : l, dot(u, u) < dot(d, d) ? u : d);
    n = normalize(n);
    if (dot(n, p) > 0.0) n = -n;
    const float REACH = 1.6;
    float pixels = clamp(REACH * nfScreen.y * 0.7 / z, 6.0, 0.22 * nfScreen.y);
    float noise = pixelNoise(gl_FragCoord.xy), dark = 0.0;
    p += n * 0.004 * z * 0.5;
    vec2 way = vec2(cos(noise * 2.0 * PI), sin(noise * 2.0 * PI));
    for (int i = 0; i < NITRO_CORNER_TAPS; i++) {
        // denser near the point
        vec3 v = at(way * px * (pixels * (float(i) + 0.5) / float(NITRO_CORNER_TAPS))) - p;
        way = DISK_STEP * way;
        float d2 = dot(v, v), rise = dot(v, n) / sqrt(d2 + 1e-4);
        dark += max(0.0, rise - 0.08) * sat(1.0 - d2 / (REACH * REACH));
    }
    dark = dark / float(NITRO_CORNER_TAPS) * 2.6;
    result = vec4(pow(sat(1.0 - dark), 1.25), z, 0.0, 1.0);
}
