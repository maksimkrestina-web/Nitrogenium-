#version 330 core
#include "frame.glsl"
#include "common.glsl"
uniform sampler2D Shafts; // half size, a: distance
uniform sampler2D Depth;
uniform vec2 HalfTexel;
in vec2 uv;
out vec4 result;
// Adds the beams to the picture.
void main() {
    float z = min(texelFetch(Depth, ivec2(gl_FragCoord.xy), 0).r, FAR_POINT), k = 1.0 / (0.08 * z + 0.3), weight = 0.0;
    vec2 p = uv / HalfTexel - 0.5, f = fract(p);
    ivec2 base = ivec2(floor(p)), top = textureSize(Shafts, 0) - 1;
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        ivec2 o = ivec2(i & 1, i >> 1);
        vec4 c = texelFetch(Shafts, clamp(base + o, ivec2(0), top), 0);
        vec2 w2 = mix(1.0 - f, f, vec2(o));
        float w = w2.x * w2.y * exp(-abs(c.a - z) * k) + 1e-4;
        sum += c.rgb * w;
        weight += w;
    }
    result = vec4(sum / weight, 0.0);
}
