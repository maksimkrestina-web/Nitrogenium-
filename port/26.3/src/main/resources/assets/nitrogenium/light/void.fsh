#version 330 core
#include "frame.glsl"
#include "common.glsl"
#include "void.glsl"
uniform sampler3D nitroNoise;
uniform sampler2D Depth;
in vec2 uv;
in vec3 ray;
out vec4 result; // light of the gas, a: what gets through

#ifndef NITRO_VOID_STEPS
#define NITRO_VOID_STEPS 9
#endif

const float FLOOR = 2.0; // half as thick is the sheet of gas

/** Gas at a place, 0..1; y: which kind. It runs into the hole in arms, the inside faster. */
vec2 gasAt(vec3 p, vec3 e, vec3 f, vec3 pole, bool rough) {
    float x = dot(p, e), z = dot(p, f), y = dot(p, pole), r = length(vec2(x, z));
    if (r < 9.0 || r > 27.0) return vec2(0.0);
    // wound up: farther in it has turned farther
    float a = 2.35 * log(r) - nfCamera.w * 0.0120, s = sin(a), c = cos(a);
    vec2 w = vec2(x * c - z * s, x * s + z * c), way = w / r;
    vec4 wide = textureLod(nitroNoise, vec3(w.x * 0.034, y * 0.05 + 0.4, w.y * 0.034) + 0.21, 0.0);
    vec4 mid = vec4(0.58), fine = vec4(0.52);
    if (!rough) {
        vec3 q = vec3(x * 0.115, y * 0.16, z * 0.115) + wide.gbr * 0.30;
        mid = textureLod(nitroNoise, q, 0.0);
        fine = textureLod(nitroNoise, q * 3.3 + mid.gbr * 0.25, 0.0);
    }
    // two arms and a weaker pair between them
    float arm = 0.62 * way.x * way.x + 0.38 * sq(way.x * way.y * 2.0);
    float high = abs(y + (wide.g - 0.5) * 3.0) / (FLOOR * (0.45 + 0.6 * wide.b));
    float d = arm * 0.52 + (mid.r - 0.5) * 0.85 + (wide.r - 0.5) * 0.75 + (fine.r - 0.5) * 0.42 + (fine.g - 0.5) * 0.26 - high * high * 0.40;
    d = smoothstep(0.10, 0.52, d) * smoothstep(9.0, 13.0, r) * smoothstep(27.0, 15.0, r);
    return vec2(d, wide.b * 0.55 + mid.a * 0.45);
}

// The gas that is still on its way into the hole: a whirl round it. It is walked through layer by layer, so
// what is near passes before what is far, and dark clouds stand before bright ones.
void main() {
    result = vec4(0.0, 0.0, 0.0, 1.0);
    if (texture(Depth, uv).r < 5e5) return;
    vec4 mid4 = nfInvViewProj * vec4(0.0, 0.0, 1.0, 1.0);
    vec3 heart = nfLight.xyz;
    vec4 dot4 = voidDots(normalize(ray), heart, normalize(mid4.xyz / mid4.w));
    if (dot4.w < 0.5) return;
    vec3 dir = dot4.xyz, pole = discPole(heart), e = normalize(cross(pole, heart)), f = cross(pole, e), o = eyeAtHole(heart);
    float over = dot(o, pole), down = dot(dir, pole);
    if (abs(down) < 1e-4) down = 1e-4;
    float t0 = (-FLOOR - over) / down, t1 = (FLOOR - over) / down, from = max(min(t0, t1), 0.5), to = max(t0, t1);
    // only where the ray is over the whirl
    vec3 flat1 = dir - pole * down, o1 = o - pole * over;
    float aa = max(dot(flat1, flat1), 1e-6), bb = dot(flat1, o1), cc = dot(o1, o1) - 27.0 * 27.0, root = bb * bb - aa * cc;
    if (root <= 0.0) return;
    root = sqrt(root);
    from = max(from, (-bb - root) / aa);
    to = min(to, (-bb + root) / aa);
    if (to <= from) return;
    float mid = -dot(o, dir), off = sqrt(max(dot(o, o) - mid * mid, 0.0)), past = smoothstep(9.0, 17.0, off);
    if (off < 9.0) to = min(to, mid); // behind the hole nothing is where it seems
    if (to <= from) return;
    float noise = pixelNoise(gl_FragCoord.xy), through = 1.0, dt = (to - from) / float(NITRO_VOID_STEPS), t = from + dt * noise;
    vec3 light = vec3(0.0);
    for (int i = 0; i < NITRO_VOID_STEPS && through > 0.03; i++, t += dt) {
        vec3 p = o + dir * t;
        vec2 g = gasAt(p, e, f, pole, false);
        if (t > mid) g.x *= past;
        if (g.x <= 0.004) continue;
        float r2 = dot(p, p), r = sqrt(r2);
        vec3 in1 = -p / r;
        // less gas on the way to the light: this side is lit
        float ahead = gasAt(p + in1 * 1.8, e, f, pole, true).x, lit = exp(-ahead * 1.6) * (0.45 + 1.1 * sat(g.x - ahead + 0.25));
        float phase = 0.60 + 1.5 * pow(max(dot(dir, in1), 0.0), 5.0);
        vec3 hot = mix(vec3(0.34, 0.12, 1.0), vec3(1.0, 0.40, 0.88), smoothstep(24.0, 11.0, r));
        vec3 own = mix(vec3(0.018, 0.125, 0.150), vec3(0.190, 0.040, 0.185), smoothstep(0.44, 0.62, g.y)) * smoothstep(28.0, 16.0, r);
        vec3 glow = hot * lit * phase * 130.0 / (r2 + 40.0) + own * (0.12 + 1.5 * lit);
        float step1 = exp(-g.x * dt * 0.55);
        light += glow * through * (1.0 - step1);
        through *= step1;
    }
    result = vec4(light * 0.115, through);
}
