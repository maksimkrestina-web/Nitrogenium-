#version 330

layout(std140) uniform Cuprum {
    mat4 Back;  // from the screen to places relative to the camera
    vec4 Feet;  // where he stands, relative to the camera; how tall he is
    vec4 Way;   // how much of him is there, whether one sees his face, seconds, how far he has come apart
    vec4 Size;  // of the picture; from a depth to its place between -1 and 1: times z, plus w
    vec4 Spot;  // a light far away: its place on the screen, its strength, its size in points
    vec4 More;  // depth where no hand is
};

uniform sampler2D World; // depth of the world
uniform sampler2D Hand;  // depth of the hand

in vec2 at;

out vec4 color;

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }

/** How much of a point as wide as w lies in a box. */
float box(vec2 p, vec2 lo, vec2 hi, vec2 w) {
    vec2 a = clamp((p - lo) / w + 0.5, 0.0, 1.0) * clamp((hi - p) / w + 0.5, 0.0, 1.0);
    return a.x * a.y;
}

/** A crystal of snow; p from -1 to 1. */
float snow(vec2 p, float w) {
    float r = length(p), a = atan(p.x, p.y), arm = 1.04719755;
    a = abs(mod(a + arm * 0.5, arm) - arm * 0.5);
    vec2 q = r * vec2(sin(a), cos(a));
    float d = max(q.x, q.y - 0.95);
    for (float k = 0.4; k < 0.8; k += 0.28) {
        vec2 b = q - vec2(0.0, k), way = vec2(0.7071);
        d = min(d, length(b - way * clamp(dot(b, way), 0.0, 0.3)));
    }
    return 1.0 - smoothstep(0.07, 0.07 + max(w, 0.05), d);
}

void main() {
    vec4 sum = vec4(0.0);
    if (Way.x > 0.0) {
        vec4 far = Back * vec4(at * 2.0 - 1.0, 0.9, 1.0);
        vec3 ray = normalize(far.xyz / far.w);
        // a sheet that stands upright and always faces the camera
        vec2 n = normalize(Feet.xz);
        float t = dot(Feet.xz, n) / dot(ray.xz, n);
        vec3 p = ray * t - Feet.xyz;
        vec2 q = vec2(dot(p.xz, vec2(-n.y, n.x)), p.y) * 32.0 / Feet.w; // 32 squares tall, as a player
        vec2 w = max(fwidth(q), vec2(0.02));
        if (t > 0.0 && abs(q.x) < 30.0 && q.y > -2.0 && q.y < 74.0) {
            float d = textureLod(World, at, 0.0).r;
            vec4 s = Back * vec4(vec3(at * 2.0 - 1.0, d * Size.z + Size.w), 1.0);
            float behind = s.w == 0.0 ? 1e9 : length(s.xyz / s.w), seen = smoothstep(-0.9, -0.3, behind - t);
            float gone = Way.w;
            // thinner than a player, and his arms are too long
            float body = max(max(box(q, vec2(-3.6, 0.0), vec2(-0.2, 13.0), w), box(q, vec2(0.2, 0.0), vec2(3.6, 13.0), w)), max(box(q, vec2(-3.6, 12.0), vec2(3.6, 24.0), w), box(q, vec2(-3.6, 23.0), vec2(3.6, 31.6), w)));
            body = max(body, max(box(q, vec2(-6.4, 8.0), vec2(-3.0, 23.6), w), box(q, vec2(3.0, 8.0), vec2(6.4, 23.6), w)));
            vec2 cell = floor(q);
            if (gone > 0.0) body *= step(gone * 1.35, hash(cell) * 0.6 + (32.0 - q.y) / 32.0 * 0.7 + 0.05);
            vec3 c = vec3(0.022, 0.019, 0.022);
            sum = vec4(c, 1.0) * body * 0.95;
            if (Way.y > 0.0) {
                float glow = snow((q - vec2(0.0, 27.9)) / 3.2, w.x / 3.2) * Way.y * (1.0 - smoothstep(0.1, 0.5, gone));
                vec3 metal = mix(vec3(0.95, 0.52, 0.30), vec3(0.45, 0.92, 0.80), 0.5 + 0.5 * sin(Way.z * 1.7 + q.x * 0.5));
                sum = mix(sum, vec4(metal, 1.0), glow);
            }
            // what he was flies up as snow
            if (gone > 0.0) for (float i = 0.0; i < 48.0; i++) {
                float a = hash(vec2(i, 3.1)), b = hash(vec2(7.7, i)), e = hash(vec2(i * 1.7, 19.3)), h = 1.0 - a;
                float up = clamp(gone * 1.7 - h * 0.55 - e * 0.15, 0.0, 1.0), size = 0.55 + 0.6 * e;
                vec2 f = vec2((b - 0.5) * 11.0 + sin(up * 5.0 + i * 2.4) * 5.0 * up + (e - 0.4) * 9.0 * up, a * 32.0 + up * (14.0 + 16.0 * b));
                float k = snow((q - f) / size, w.x / size) * smoothstep(0.0, 0.1, up) * (1.0 - smoothstep(0.5, 1.0, up));
                sum = mix(sum, vec4(mix(vec3(0.92, 0.97, 1.0), vec3(0.95, 0.60, 0.38), step(0.72, e)), 1.0), k);
            }
            sum *= seen * Way.x;
        }
    }
    if (Spot.z > 0.0) {
        float r = length((at - Spot.xy) * Size.xy) / Spot.w;
        if (r < 14.0) {
            float a = exp(-r * r * 0.9) + 0.16 * exp(-r * 0.55) * (1.0 - smoothstep(8.0, 14.0, r));
            // adds to what is there: no fourth number
            sum.rgb += mix(vec3(1.0, 0.55, 0.22), vec3(1.0, 0.86, 0.62), exp(-r * r)) * a * Spot.z;
        }
    }
    if (abs(textureLod(Hand, at, 0.0).r - More.x) > 1e-5) sum = vec4(0.0);
    if (sum.r + sum.g + sum.b + sum.a < 0.002) discard;
    color = sum;
}
