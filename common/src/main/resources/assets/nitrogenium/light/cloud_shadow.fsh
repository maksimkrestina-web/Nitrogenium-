#version 330 core
#include "frame.glsl"
#include "common.glsl"
#include "sky.glsl"
#include "clouds.glsl"
in vec2 uv;
out vec4 result;

// Light left for the land below, seen along the sun's rays; the ground is at height 64.
void main() {
    vec2 ground = nfCamera.xz + (uv - 0.5) * 1024.0;
    vec2 lean = nfLight.xz / max(nfLight.y, 0.12);
    float d = 0.0;
#ifndef NITRO_SOFT_CLOUDS
    // blocks throw the shadow of blocks, a little soft at its edge
    vec2 q = ground + lean * (nfClouds.y + 8.0 - 64.0) + cloudDrift();
    for (int i = 0; i < 4; i++) d += min(cloudBlock(q + vec2(i & 1, i >> 1) * 5.0 - 2.5, CLOUD_CELL), 14.0);
    result = vec4(exp(-d * 0.030), 0.0, 0.0, 1.0);
#else
    for (int i = 0; i < 4; i++) {
        float h = 0.12 + 0.2 * float(i), y = nfClouds.y + nfClouds.z * h;
        vec2 at = ground + lean * (y - 64.0);
        d += cloudDensity(vec3(at.x, y, at.y), h, false);
    }
    result = vec4(exp(-d * nfClouds.z * 0.018), 0.0, 0.0, 1.0);
#endif
}
