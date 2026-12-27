#version 330 core
#include "frame.glsl"
#include "common.glsl"
#include "sky.glsl"
#include "shadow.glsl"
uniform sampler2D Depth;
uniform float Strength;
in vec2 uv;
in vec3 ray;
out vec4 result; // a: distance

#ifndef NITRO_SHAFT_STEPS
#define NITRO_SHAFT_STEPS 14
#endif

vec3 from[3], along[3]; // the line of sight in each of the shadow maps

float litPoint(float t) {
    for (int c = 0; c < 3; c++) {
        if (nfCascade[c].z <= 0.0) break;
        vec3 s = from[c] + along[c] * t;
        vec2 e = abs(s.xy - 0.5);
        if (max(e.x, e.y) > 0.49 || abs(s.z - 0.5) > 0.5) continue;
        return texture(nitroShadowTest, vec4(s.xy, float(c), s.z));
    }
    return smoothstep(0.3, 0.9, nfMedium.w);
}

// Beams of light between leaves, through windows and under water: the air is lit where the sun reaches it.
void main() {
    float z = texture(Depth, uv).r;
    vec3 dir = normalize(ray);
    bool wet = nfMedium.x > 0.5;
    float reach = wet ? 48.0 : min(nfRange.y * 1.1, 180.0);
    float dist = min(length(ray) * min(z, 1e4), reach);
    for (int i = 0; i < 3; i++) {
        from[i] = nfShadow[i][3].xyz;
        along[i] = mat3(nfShadow[i]) * dir;
    }
    float c = dot(dir, nfLight.xyz), sum = 0.0, noise = pixelNoise(gl_FragCoord.xy), last = 0.0;
    for (int i = 0; i < NITRO_SHAFT_STEPS; i++) {
        float k = (float(i) + noise) / float(NITRO_SHAFT_STEPS), t = dist * k * (0.35 + 0.65 * k);
        float dt = t - last;
        last = t;
        float air = wet ? exp(-t * 0.05) : exp(-max(dir.y * t + nfCamera.y - 62.0, 0.0) / 70.0);
        sum += litPoint(t) * air * dt;
    }
    float phase = wet ? 0.6 + 0.4 * phaseHg(c, 0.6) : 0.10 + 0.42 * phaseHg(c, 0.62) + 0.05 * phaseHg(c, 0.86);
    vec3 color = directLight() * (wet ? vec3(0.25, 0.75, 0.85) * 0.030 : vec3(0.0016));
    if (nfState.y > 1.5) { // the void of the End is clear: only towards its star there is something in the air
        phase = 0.012 + 0.16 * phaseHg(c, 0.66) + 0.07 * phaseHg(c, 0.88);
        color = directLight() * vec3(0.0013, 0.0014, 0.0019);
    }
    result = vec4(color * sum * phase * Strength, min(z, FAR_POINT));
}
