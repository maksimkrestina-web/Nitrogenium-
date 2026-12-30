// Clouds: a layer of real volume between two heights.
#ifndef NITRO_CLOUD_NOISE
#define NITRO_CLOUD_NOISE
uniform sampler3D nitroNoise;
#endif
uniform sampler2D nitroCloudField; // see cloud_field.fsh

const float CLOUD_REACH = 4200.0; // blocks

vec2 cloudDrift() { return vec2(1.7, 0.6) * nfCamera.w; }

/** Where clouds can be at all, 0..1; p in blocks. */
float cloudField(vec2 p) { // p: already in the measure of the style
    return sat(textureLod(nitroCloudField, p / 4096.0, 0.0).r);
}

/** Water in the air at p (block coordinates), h: 0 bottom .. 1 top of the layer. */
float cloudDensity(vec3 p, float h, bool fine) {
    if (h <= 0.0 || h >= 1.0) return 0.0;
    float torn = nfCloudForm.z, towers = nfCloudForm.w;
    vec2 q = (p.xz + cloudDrift() + vec2(h * 30.0 * (1.0 + torn), 0.0)) * nfCloudForm.xy; // the wind is stronger at the top
    float cover = smoothstep(0.78, 1.26, cloudField(q) + nfClouds.x);
    if (cover <= 0.01) return 0.0;
    vec4 n = textureLod(nitroNoise, vec3(q.x, p.y * mix(1.7, 1.15, towers), q.y) / 341.3333, 0.0);
    // flat bottom, round top; where the air carries more water, clouds stand higher: a little, or as towers
    float top = mix(0.25 + 0.75 * cover, 0.10 + 0.90 * cover * cover * sat(0.35 + 1.5 * (n.r - 0.42)), towers);
    float shape = smoothstep(0.0, 0.12, h) * sat((top - h) / (0.55 * top));
    float body = n.r * 0.55 + n.g * 0.45, need = 1.0 - 0.72 * cover;
    float d = sat((body * mix(0.55, 1.0, shape) - need) / (1.0 - need)) * sat(shape * 3.0);
    if (fine && d > 0.0 && d < 0.7) {
        // edges: billows above, torn wisps below
        vec4 e = textureLod(nitroNoise, vec3(p.x + cloudDrift().x + nfCamera.w * 0.7, p.y * 1.5, p.z + cloudDrift().y) / 96.3765, 0.0);
        float rough = e.g * 0.5 + e.b * 0.32 + e.a * 0.18;
        rough = mix(rough, 1.0 - rough, sat(h * 5.0));
        float away = min(rough * 0.34 * torn, 0.75);
        d = sat((d - away) / (1.0 - away));
    }
    d = mix(min(d * 2.2, 1.0), smoothstep(0.10, 0.22, d), nfCloudLook.y); // a drawn one has an edge
    return d * nfClouds.w;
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
    float mid = nfClouds.y + nfClouds.z * 0.32 - nfCamera.y;
    if (mid < 4.0) return vec4(0.0);
    float t = mid / dir.y;
    vec3 p = vec3(nfCamera.x, nfCamera.y, nfCamera.z) + dir * t;
    float d = cloudDensity(p, 0.32, false);
    float cover = (1.0 - exp(-d * 5.0)) * (1.0 - smoothstep(0.45, 1.0, t / CLOUD_REACH));
    float edge = 1.0 - sat(d * 1.3);
    vec3 light = cloudSun(mix(3.2, 0.6, edge), dot(dir, nfLight.xyz)) + texelFetch(nitroLightTable, ivec2(7, 0), 0).rgb * 0.8;
    light *= nfCloudTint.rgb;
    return vec4(mix(skyColor(dir), light, exp(-t / 2600.0)) * cover, cover);
}
