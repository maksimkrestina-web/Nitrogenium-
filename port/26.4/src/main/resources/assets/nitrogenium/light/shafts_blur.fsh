#version 330 core
#include "frame.glsl"
#include "common.glsl"
uniform sampler2D Shafts; // a: distance
in vec2 uv;
out vec4 result;
// The beams are noisy: nine neighbours at a similar distance are averaged, at half size.
void main() {
    ivec2 px = ivec2(gl_FragCoord.xy), top = textureSize(Shafts, 0) - 1;
    float z = texelFetch(Shafts, px, 0).a, k = 1.0 / (0.08 * z + 0.3), weight = 0.0;
    vec3 sum = vec3(0.0);
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        vec4 c = texelFetch(Shafts, clamp(px + ivec2(x, y), ivec2(0), top), 0);
        float w = exp(-abs(c.a - z) * k) + 1e-3;
        sum += c.rgb * w;
        weight += w;
    }
    result = vec4(sum / weight, z);
}
