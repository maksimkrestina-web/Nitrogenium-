// Clouds: blocks of the sky that drift, lit like the land; or, if one wishes, soft ones (NITRO_SOFT_CLOUDS).
#ifndef NITRO_CLOUD_NOISE
#define NITRO_CLOUD_NOISE
uniform sampler3D nitroNoise;
#endif
uniform sampler2D nitroCloudField; // see cloud_field.fsh

#ifdef NITRO_SOFT_CLOUDS
const float CLOUD_REACH = 4200.0; // blocks
#else
const float CLOUD_REACH = 2700.0;
#endif
const float CLOUD_CELL = 16.0, CLOUD_STEP = 7.0, CLOUD_TALL = 4.0 * CLOUD_STEP; // a block of a cloud, how its heights go, the highest

vec2 cloudDrift() { return vec2(1.7, 0.6) * nfCamera.w; }

/** Where clouds can be at all, 0..1; p in blocks. */
float cloudField(vec2 p) {
    return sat(textureLod(nitroCloudField, p / 4096.0, 0.0).r);
}

/** How high the cloud stands in the block of the sky that holds p, in blocks; 0: none there. {@code p}: place among the clouds, moved by the wind. */
float cloudBlock(vec2 p, float cell) {
    float much = mix(0.70 * nfClouds.x, 1.1, smoothstep(0.55, 0.95, nfClouds.x)); // part of the sky they cover
    float a = textureLod(nitroCloudField, (floor(p / cell) + 0.5) * cell / 4096.0, 0.0).g - 1.0 + much;
    return a <= 0.0 ? 0.0 : min(1.0 + floor(a * 11.0), 4.0) * CLOUD_STEP;
}

/** Light on a face of a cloud. {@code h}: height of the place over the bottom, {@code tall}: that of the cloud there, {@code open}: how much sun finds it. */
vec3 cloudFace(vec3 n, float h, float tall, float open, vec3 dir) {
    float on = max(dot(n, nfLight.xyz), 0.0), c = max(dot(dir, nfLight.xyz), 0.0);
    // what the sun leaves inside comes out everywhere, most where the cloud is thin
    float inside = 0.16 + 0.20 * exp(-(tall - h) * 0.055) + 0.55 * pow(c, 6.0) * exp(-tall * 0.05);
    vec3 sky = mix(skyLight(vec3(0.0, -1.0, 0.0)) * 0.55, skyLight(vec3(0.0, 1.0, 0.0)), 0.5 + 0.5 * n.y);
    float night = smoothstep(0.04, -0.14, nfSun.y);
    return (directLight() * (on * 0.30 * open + inside * mix(0.40, 0.22, night)) + sky * (0.54 + 0.34 * h / CLOUD_TALL) * mix(1.0, 0.55, night)) * nfCloudTint.rgb;
}

/** Water in the air at p (block coordinates), h: 0 bottom .. 1 top of the layer. */
float cloudDensity(vec3 p, float h, bool fine) {
    if (h <= 0.0 || h >= 1.0) return 0.0;
    vec2 q = p.xz + cloudDrift() + vec2(h * 30.0, 0.0); // the wind is stronger at the top
    float cover = smoothstep(0.78, 1.26, cloudField(q) + nfClouds.x);
    if (cover <= 0.01) return 0.0;
    vec4 n = textureLod(nitroNoise, vec3(q.x, p.y * 1.7, q.y) / 341.3333, 0.0);
    // flat bottom, round top; where the air carries more water, clouds stand higher
    float top = 0.25 + 0.75 * cover;
    float shape = smoothstep(0.0, 0.12, h) * sat((top - h) / (0.55 * top));
    float body = n.r * 0.55 + n.g * 0.45, need = 1.0 - 0.72 * cover;
    float d = sat((body * mix(0.55, 1.0, shape) - need) / (1.0 - need)) * sat(shape * 3.0);
    if (fine && d > 0.0 && d < 0.7) {
        // edges: billows above, torn wisps below
        vec4 e = textureLod(nitroNoise, vec3(q.x + nfCamera.w * 0.7, p.y * 1.5, q.y) / 96.3765, 0.0);
        float rough = e.g * 0.5 + e.b * 0.32 + e.a * 0.18;
        rough = mix(rough, 1.0 - rough, sat(h * 5.0));
        d = sat((d - rough * 0.34) / (1.0 - rough * 0.34));
    }
    return min(d * 2.2, 1.0) * nfClouds.w;
}

/** Light of the sun inside a cloud with this much water in front: several bounces, each softer and wider. */
vec3 cloudSun(float depth, float c) {
    float light = 0.0, a = 1.0, b = 1.0, k = 1.0;
    for (int i = 0; i < 3; i++) {
        light += a * exp(-depth * b) * mix(phaseHg(c, 0.72 * k), phaseHg(c, -0.18 * k), 0.3);
        a *= 0.55;
        b *= 0.38;
        k *= 0.5;
    }
    return directLight() * light * 0.30;
}

/** One flat look at the layer, for the sky a lake mirrors: rgb and cover in a. */
vec4 cloudSketch(vec3 dir) {
    if (dir.y < 0.03 || nfClouds.w <= 0.0) return vec4(0.0);
#ifdef NITRO_SOFT_CLOUDS
    float mid = nfClouds.y + nfClouds.z * 0.32 - nfCamera.y;
#else
    float mid = nfClouds.y - nfCamera.y;
#endif
    if (mid < 4.0) return vec4(0.0);
    float t = mid / dir.y;
    vec3 p = vec3(nfCamera.x, nfCamera.y, nfCamera.z) + dir * t;
#ifdef NITRO_SOFT_CLOUDS
    float d = cloudDensity(p, 0.32, false);
    float cover = (1.0 - exp(-d * 5.0)) * (1.0 - smoothstep(0.45, 1.0, t / CLOUD_REACH));
    float edge = 1.0 - sat(d * 1.3);
    vec3 light = cloudSun(mix(3.2, 0.6, edge), dot(dir, nfLight.xyz)) + texelFetch(nitroLightTable, ivec2(7, 0), 0).rgb * 0.8;
    light *= nfCloudTint.rgb;
#else
    float tall = t < CLOUD_REACH ? cloudBlock(p.xz + cloudDrift(), CLOUD_CELL) : 0.0;
    float cover = tall > 0.0 ? 0.92 * (1.0 - smoothstep(0.35, 0.95, t / CLOUD_REACH)) : 0.0;
    vec3 light = cover > 0.0 ? cloudFace(vec3(0.0, -1.0, 0.0), 0.0, tall, 0.0, dir) : vec3(0.0);
#endif
    return vec4(mix(skyColor(dir), light, exp(-t / 2600.0)) * cover, cover);
}
