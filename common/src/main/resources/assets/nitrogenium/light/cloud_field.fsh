#version 330 core
uniform sampler3D nitroNoise;
in vec2 uv;
out vec4 result;

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

/** Smooth noise over n by n points that goes on at its edge. */
float wave(vec2 at, float n) {
    vec2 p = at * n, i = floor(p), f = p - i;
    f = f * f * (3.0 - 2.0 * f);
    vec2 j = mod(i + 1.0, n);
    i = mod(i, n);
    return mix(mix(hash(i + n), hash(vec2(j.x, i.y) + n), f.x), mix(hash(vec2(i.x, j.y) + n), hash(j + n), f.x), f.y);
}

// Where clouds can be at all, over 4096 by 4096 blocks; it repeats after that. Drawn once. r: for soft clouds; g: for those made of
// blocks of 16, one value for each: the part of the sky that has less.
void main() {
    float a = textureLod(nitroNoise, vec3(uv, 0.31), 0.0).r, b = textureLod(nitroNoise, vec3(uv.yx * 3.0, 0.77), 0.0).r;
    result = vec4((a * 0.5 + b * 0.5 - 0.50) / 0.34, 0.0, 0.0, 1.0);
    vec2 at = (floor(uv * 256.0) + 0.5) / 256.0;
    float v = wave(at, 12.0) * 0.36 + wave(at, 26.0) * 0.34 + wave(at, 54.0) * 0.20 + wave(at, 110.0) * 0.10;
    v = (v - 0.5) / 0.150; // now spread it evenly
    result.g = 0.5 + 0.5 * sign(v) * sqrt(1.0 - exp(-v * v * 0.6366));
}
