#version 330 core
#include "frame.glsl"
#include "common.glsl"
#include "sky.glsl"
#include "clouds.glsl"
uniform sampler2D Depth; // distance along the view, blocks
in vec2 uv;
out vec4 result;         // rgb light of the clouds, a light that gets through

#ifndef NITRO_CLOUD_STEPS
#define NITRO_CLOUD_STEPS 28
#endif
#ifndef NITRO_CLOUD_WALK
#define NITRO_CLOUD_WALK 72
#endif

#ifndef NITRO_SOFT_CLOUDS
// Every ray walks from block to block of the sky. What it meets is a body with faces, not a picture: one can fly round it.
void main() {
    vec3 at = unproject(uv, 1.0), dir = normalize(at);
    float lo = nfClouds.y - nfCamera.y, hi = lo + CLOUD_TALL;
    if (abs(dir.y) < 1e-4) dir.y = 1e-4;
    float a = lo / dir.y, b = hi / dir.y, from = max(min(a, b), 0.0), to = max(a, b);
    vec3 ahead = normalize(unproject(vec2(0.5), 1.0));
    to = min(min(to, CLOUD_REACH), texture(Depth, uv).r / max(dot(dir, ahead), 0.05));
    result = vec4(0.0, 0.0, 0.0, 1.0);
    if (to <= from) return;
    vec2 eye = nfCamera.xz + cloudDrift(), go = dir.xz, inv = 1.0 / mix(go, vec2(1e-5), lessThan(abs(go), vec2(1e-5)));
    float t = from, hit = -1.0, way = 0.0, tall = 0.0, cell = 0.0;
    vec3 n = vec3(0.0, dir.y > 0.0 ? -1.0 : 1.0, 0.0), face = n;
    for (int i = 0; i < NITRO_CLOUD_WALK; i++) {
        cell = CLOUD_CELL * (t < 700.0 ? 1.0 : t < 1500.0 ? 2.0 : 4.0); // far away blocks go together
        vec2 p = (eye + go * (t + 0.01)) / cell, i0 = floor(p), wall = (mix(i0, i0 + 1.0, greaterThan(go, vec2(0.0))) * cell - eye) * inv;
        float next = min(max(min(wall.x, wall.y), t + 0.02), to), h = cloudBlock((i0 + 0.5) * cell, cell);
        if (h > 0.0) {
            // the part of the way that lies between the bottom and the top of this one
            float c = lo / dir.y, d = (lo + h) / dir.y, in0 = max(min(c, d), t), out0 = min(max(c, d), next);
            if (out0 > in0) {
                if (hit < 0.0) {
                    hit = in0;
                    tall = h;
                    if (in0 <= t && t > from) n = face;
                }
                way += out0 - max(in0, 5.0);
                if (way > 34.0) break;
            }
        }
        if (next >= to) break;
        face = wall.x < wall.y ? vec3(-sign(go.x), 0.0, 0.0) : vec3(0.0, 0.0, -sign(go.y));
        t = next;
    }
    if (hit < 0.0 || way <= 0.0) return;
    vec3 p = vec3(eye.x, nfCamera.y, eye.y) + dir * hit;
    float h = clamp(p.y - nfClouds.y, 0.0, tall), open = 1.0;
    // blocks nearer to the sun stand in the way of its light
    for (int i = 0; i < 2; i++) {
        vec3 q = p + n * 0.5 + nfLight.xyz * (i == 0 ? 9.0 : 22.0);
        open -= smoothstep(-2.0, 5.0, cloudBlock(q.xz, CLOUD_CELL) - (q.y - nfClouds.y)) * (i == 0 ? 0.45 : 0.30);
    }
    vec3 light = cloudFace(n, h, tall, open, dir);
    // under a closed cover all of it is one grey, as bright as the air before it
    light = mix(light, skyColor(vec3(dir.x, abs(dir.y) * 0.4 + 0.05, dir.z)) * 0.92, 0.75 * nfState.z);
    // corners are thin
    float cover = 1.0 - exp(-way * 0.28), fade = exp(-hit / 1900.0), gone = 1.0 - smoothstep(0.42, 0.96, hit / CLOUD_REACH);
    cover *= gone;
    result = vec4(mix(skyColor(dir), light, fade) * cover, 1.0 - cover);
}
#else
void main() {
    vec3 at = unproject(uv, 1.0), dir = normalize(at);
    float lo = nfClouds.y - nfCamera.y, hi = lo + nfClouds.z;
    float a = lo / dir.y, b = hi / dir.y;
    float from = max(min(a, b), 0.0), to = max(a, b);
    if (abs(dir.y) < 1e-4) {
        from = 0.0;
        to = lo < 0.0 && hi > 0.0 ? CLOUD_REACH : -1.0;
    }
    vec3 ahead = normalize(unproject(vec2(0.5), 1.0));
    float solid = texture(Depth, uv).r / max(dot(dir, ahead), 0.05);
    to = min(min(to, CLOUD_REACH), solid);
    result = vec4(0.0, 0.0, 0.0, 1.0);
    if (to <= from) return;
    // a short way through the layer needs fewer steps than a grazing one
    int steps = int(mix(float(NITRO_CLOUD_STEPS) * 0.6, float(NITRO_CLOUD_STEPS) * 1.35, sat((to - from) / 1400.0)));
    float dt = (to - from) / float(steps), t = from + dt * pixelNoise(gl_FragCoord.xy);
    vec3 light = vec3(0.0), eye = nfCamera.xyz;
    float through = 1.0, c = dot(dir, nfLight.xyz), seen = 0.0, weight = 0.0;
    vec3 above = skyLight(vec3(0.0, 1.0, 0.0)), below = skyLight(vec3(0.0, -1.0, 0.0));
    for (int i = 0; i < steps; i++, t += dt) {
        vec3 p = eye + dir * t;
        float h = (p.y - nfClouds.y) / nfClouds.z;
        float d = cloudDensity(p, h, t < 2400.0);
        if (d <= 0.003) continue;
        // towards the sun: steps grow, the first ones give the relief
        float depth = 0.0, len = nfClouds.z * 0.045;
        vec3 q = p;
        for (int k = 0; k < 5; k++) {
            q += nfLight.xyz * len;
            depth += cloudDensity(q, (q.y - nfClouds.y) / nfClouds.z, k < 2) * len;
            len *= 1.75;
        }
        depth *= 0.085;
        // thin edges facing the sun are darker than theory says: light needs some depth to turn back
        float powder = 1.0 - 0.55 * exp(-d * 5.0 - depth * 1.5) * sat(0.7 - c);
        vec3 gain = cloudSun(depth, c) * powder + (above * (0.35 + 0.5 * h) + below * 0.35 * (1.0 - h)) * 0.75;
        float step = exp(-d * dt * 0.085);
        light += gain * nfCloudTint.rgb * through * (1.0 - step);
        weight += through * (1.0 - step);
        seen += t * through * (1.0 - step);
        through *= step;
        if (through < 0.015) {
            through = 0.0;
            break;
        }
    }
    // far clouds sink into the haze
    if (weight > 0.0) {
        float far = seen / weight, keep = exp(-far / 2900.0) * (1.0 - smoothstep(0.7, 1.0, far / CLOUD_REACH));
        light = mix(skyColor(dir) * weight, light, keep);
        // clouds dissolve completely at the end of their reach
        float gone = smoothstep(0.62, 1.0, far / CLOUD_REACH);
        light *= 1.0 - gone;
        through = mix(through, 1.0, gone);
    }
    result = vec4(light, through);
}
#endif
