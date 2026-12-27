#version 330 core
#include "frame.glsl"
#include "common.glsl"
uniform sampler2D Corners; // r: light left, g: distance
uniform vec2 Texel;        // of it
in vec2 uv;
out vec4 result;
// Smooths the noise of the corner pass without crossing edges. A read between two things has a distance neither of them has and does not count.
void main() {
    float z = texelFetch(Corners, ivec2(gl_FragCoord.xy), 0).g, k = 1.0 / (0.03 * z + 0.05), sum = 0.0, weight = 0.0;
    for (int y = -1; y <= 2; y++) for (int x = -1; x <= 2; x++) {
        vec2 c = textureLod(Corners, uv + (vec2(x, y) - 0.5) * Texel, 0.0).rg;
        float w = exp(-abs(c.g - z) * k) + 1e-4;
        sum += c.r * w;
        weight += w;
    }
    result = vec4(sum / weight, z, 0.0, 1.0);
}
