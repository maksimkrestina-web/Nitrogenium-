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

/** The clouds over this point, from the points of their picture that lie as far away. */
vec4 cloudsHere(float z) {
    ivec2 size = textureSize(Clouds, 0);
    vec2 p = uv * vec2(size) - 0.5, f = fract(p);
    ivec2 base = ivec2(floor(p));
    vec4 sum = vec4(0.0);
    float all = 0.0;
    for (int i = 0; i < 4; i++) {
        ivec2 o = ivec2(i & 1, i >> 1), q = clamp(base + o, ivec2(0), size - 1);
        float dz = abs(min(texture(Depth, (vec2(q) + 0.5) / vec2(size)).r, FAR_POINT) - z) / (0.05 * z + 0.1);
        vec2 w2 = mix(1.0 - f, f, vec2(o));
        float w = w2.x * w2.y / (1.0 + dz * dz * 30.0) + 1e-5;
        sum += texelFetch(Clouds, q, 0) * w;
        all += w;
    }
    return sum / all;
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
    vec4 cl = vec4(0.0, 0.0, 0.0, 1.0);
#if defined(NITRO_CLOUDS) || defined(NITRO_HEAVEN)
    bool cloudy = nfMedium.x < 0.5 && textureSize(Clouds, 0).x > 1; // a single point: no clouds here
    if (cloudy) {
        cl = textureSize(Clouds, 0) == textureSize(Corners, 0) ? texelFetch(Clouds, round4[0], 0) * part4.x + texelFetch(Clouds, round4[1], 0) * part4.y
                + texelFetch(Clouds, round4[2], 0) * part4.z + texelFetch(Clouds, round4[3], 0) * part4.w : cloudsHere(min(z, FAR_POINT));
    }
#endif
    if (z > 5e5) {
        // things without depth (a glowing beam) lie on the sky already
        vec3 dir = normalize(ray);
        light = vec3(0.0);
        if (cl.a > 0.01) light = heaven(dir, pixelNoise(gl_FragCoord.xy)); // nobody sees what a thick cloud hides
        if (NITRO_PLACE < 0.5 && nfMedium.x < 0.5 && nfCloudLook.w * (nfSun.w + 0.10) > 0.05) light += sunCourt(dir) * smoothstep(-0.25, 0.05, dir.y);
        light = light * (1.0 - sat(c.a)) + max(c.rgb, 0.0);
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
    if (cloudy) {
        light = light * cl.a + cl.rgb;
    }
#endif
#ifdef NITRO_HEAVEN
    // a bow stands in the rain, before the clouds and before what is far away
    if (NITRO_LOOK == SUMMER && nfStorm.w > 0.0 && NITRO_PLACE < 0.5 && nfMedium.x < 0.5) {
        vec3 d = normalize(ray);
        light += rainbow(d) * luma(skyColor(vec3(d.x, max(d.y, 0.08), d.z))) * nfStorm.w * smoothstep(30.0, 170.0, z);
    }
#endif
    // the mist stands before the sky and the clouds, but not twice before the land
    if (z > 5e5 && nfMedium.x < 0.5) {
        vec4 m = groundMist(normalize(ray), 700.0);
        light = light * m.a + m.rgb;
    }
    // ink where one thing ends and another begins: planes have no bend in 1 / distance
    float inked = NITRO_PLACE > 0.5 && NITRO_PLACE < 1.5 ? 95.0 : 180.0; // not through the thick air of the Nether
    if (nfPicture.w > 0.0 && z < inked) {
        float a = 1.0 / z, x = texelFetch(Depth, px + ivec2(1, 0), 0).r, y = texelFetch(Depth, px - ivec2(1, 0), 0).r, u = texelFetch(Depth, px + ivec2(0, 1), 0).r, v = texelFetch(Depth, px - ivec2(0, 1), 0).r;
        float bend = max(abs(1.0 / x + 1.0 / y - 2.0 * a), abs(1.0 / u + 1.0 / v - 2.0 * a)) * z;
        light *= 1.0 - 0.86 * smoothstep(0.035, 0.12, bend) * smoothstep(inked, inked * 0.33, z) * nfPicture.w;
    }
    result = vec4(min(light, vec3(6e4)), 1.0);
}
