// Noise in space, for what is drawn once and kept.
const float PI = 3.14159265359;

float sat(float x) { return clamp(x, 0.0, 1.0); }
float sq(float x) { return x * x; }
float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

vec3 slopeAt(ivec3 p) {
    uvec3 v = uvec3(p) * 1664525u + 1013904223u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    v ^= v >> 16u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    return vec3(v & 0xffffu) / 32767.5 - 1.0;
}

/** Smooth noise, about -0.7..0.7. */
float noise3(vec3 p) {
    vec3 c = floor(p), f = p - c, u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    ivec3 i = ivec3(c);
    float a = dot(slopeAt(i), f), b = dot(slopeAt(i + ivec3(1, 0, 0)), f - vec3(1, 0, 0));
    float d = dot(slopeAt(i + ivec3(0, 1, 0)), f - vec3(0, 1, 0)), e = dot(slopeAt(i + ivec3(1, 1, 0)), f - vec3(1, 1, 0));
    float g = dot(slopeAt(i + ivec3(0, 0, 1)), f - vec3(0, 0, 1)), h = dot(slopeAt(i + ivec3(1, 0, 1)), f - vec3(1, 0, 1));
    float k = dot(slopeAt(i + ivec3(0, 1, 1)), f - vec3(0, 1, 1)), l = dot(slopeAt(i + ivec3(1, 1, 1)), f - vec3(1, 1, 1));
    return mix(mix(mix(a, b, u.x), mix(d, e, u.x), u.y), mix(mix(g, h, u.x), mix(k, l, u.x), u.y), u.z);
}

/** Several sizes of it on top of each other, about -0.8..0.8. */
float fbm(vec3 p, int octaves) {
    float sum = 0.0, high = 0.62;
    for (int i = 0; i < octaves; i++) {
        sum += noise3(p) * high;
        p = p.yzx * 2.03 + 1.7;
        high *= 0.52;
    }
    return sum * 1.25;
}

/** Threads: 1 on them, below 0.5 between. */
float ridges(vec3 p, int octaves) {
    float sum = 0.0, high = 0.5, carry = 1.0;
    for (int i = 0; i < octaves; i++) {
        float n = 1.0 - abs(noise3(p)) * 2.1;
        n *= n;
        sum += n * high * carry;
        carry = clamp(n * 1.4, 0.0, 1.0);
        p = p.zxy * 2.07 + 3.1;
        high *= 0.5;
    }
    return sum;
}
