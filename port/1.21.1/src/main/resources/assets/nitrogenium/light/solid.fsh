#version 330 core
#include "frame.glsl"
#include "common.glsl"
#include "sky.glsl"
#include "haze.glsl"
#include "heaven.glsl"
uniform sampler2D Color;   // the lit solid world; a: how much of its light is direct
uniform sampler2D Depth;
uniform sampler2D Corners; // half size; g: distance
uniform sampler2D Clouds;  // half size
uniform vec2 HalfTexel;
in vec2 uv;
in vec3 ray;
flat in vec3 rayX, rayY;
out vec4 result;

ivec2 round4[4]; // the half-size points round this pixel
vec4 part4;      // and how much of each it takes: neighbours at another depth do not count
float open1 = 1.0;

void lookRound(float z) {
    vec2 p = uv / HalfTexel - 0.5, f = fract(p);
    ivec2 base = ivec2(floor(p)), top = ivec2(1.0 / HalfTexel + 0.5) - 1;
    for (int i = 0; i < 4; i++) round4[i] = clamp(base + ivec2(i & 1, i >> 1), ivec2(0), top);
    vec4 far, open = vec4(1.0);
#ifdef NITRO_CORNERS
    if (nfLook.w > 0.0) { // they know how far away they are
        for (int i = 0; i < 4; i++) {
            vec2 c = texelFetch(Corners, round4[i], 0).rg;
            open[i] = c.r;
            far[i] = c.g;
        }
    } else
#endif
    for (int i = 0; i < 4; i++) far[i] = min(texture(Depth, (vec2(round4[i]) + 0.5) * HalfTexel).r, FAR_POINT);
    z = min(z, FAR_POINT);
    vec4 dz = abs(far - z) / (0.05 * z + 0.1);
    part4 = vec4((1.0 - f.x) * (1.0 - f.y), f.x * (1.0 - f.y), (1.0 - f.x) * f.y, f.x * f.y) / (1.0 + dz * dz * 30.0) + 1e-5;
    part4 /= part4.x + part4.y + part4.z + part4.w;
    open1 = dot(open, part4);
}

// The solid world is finished here: corners, sky, clouds and the air in between.
void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
    vec4 c = texelFetch(Color, px, 0);
    float z = texelFetch(Depth, px, 0).r;
    vec3 rel = ray * z, light;
#if defined(NITRO_CORNERS) || defined(NITRO_CLOUDS) || defined(NITRO_HEAVEN)
    lookRound(z);
#endif
    vec4 mid = nfInvViewProj * vec4(0.0, 0.0, 1.0, 1.0);
    worldAhead = normalize(mid.xyz / mid.w);
    worldRight = normalize(rayX);
#ifdef NITRO_HEAVEN
    skyPoint = max(length(rayY) * nfScreen.w, 1e-5);
#endif
    if (z > 5e5) {
        // things without depth (a glowing beam) lie on the sky already
        light = heaven(normalize(ray), pixelNoise(gl_FragCoord.xy)) * (1.0 - sat(c.a)) + max(c.rgb, 0.0);
        if (nfMedium.x > 0.5) {
            vec4 h = haze(normalize(ray) * nfRange.x);
            light = light * h.a + h.rgb;
        }
    } else {
        light = max(c.rgb, 0.0);
#ifdef NITRO_CORNERS
        light *= mix(mix(1.0, open1, nfLook.w), 1.0, sat(c.a) * 0.8);
#endif
        vec4 h = haze(rel);
        light = light * h.a + h.rgb;
    }
#if defined(NITRO_CLOUDS) || defined(NITRO_HEAVEN)
    if (nfMedium.x < 0.5 && textureSize(Clouds, 0).x > 1) { // a single point: no clouds here
        vec4 cl;
        if (textureSize(Clouds, 0) == textureSize(Color, 0)) cl = texelFetch(Clouds, px, 0); // blocks of clouds are drawn sharp
        else cl = texelFetch(Clouds, round4[0], 0) * part4.x + texelFetch(Clouds, round4[1], 0) * part4.y
                + texelFetch(Clouds, round4[2], 0) * part4.z + texelFetch(Clouds, round4[3], 0) * part4.w;
        light = light * cl.a + cl.rgb;
    }
#endif
    result = vec4(min(light, vec3(6e4)), 1.0);
}
