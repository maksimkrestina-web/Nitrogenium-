// The air (or water, or lava) between the eye and a point: rgb the light it adds, a what is left of the light behind.

/** Light that water of this colour takes away per block, and gives back from the sky. */
vec3 waterDim(vec3 tint) {
    return (0.035 - log(clamp(tint, 0.04, 0.97)) * 0.085) * mix(1.8, 0.45, nfWater.y);
}

vec3 waterGlow(vec3 tint, float sky) {
    return tint * (skyLight(vec3(0.0, 1.0, 0.0)) * 0.2 + directLight() * 0.09 * max(nfLight.y, 0.0)) * sky * sky + vec3(0.0006, 0.0012, 0.0016);
}

/** How much of the mist on the ground lies on this way: rgb its light, a what gets through. */
vec4 groundMist(vec3 dir, float dist) {
    if (nfBody.z <= 0.0 || NITRO_PLACE > 0.5) return vec4(0.0, 0.0, 0.0, 1.0);
    float high = nfBody.w, up = max(nfCamera.y - 61.0, 0.0) / high, rise = dir.y / high;
    float path = abs(rise * dist) < 1e-3 ? dist : (1.0 - exp(-rise * dist)) / rise;
    float thick = nfBody.z * exp(-up) * max(path, 0.0);
    if (nfStream.w > 0.0) { // it drifts in banks
        float seen = min(min(dist, 260.0), 1.6 / nfBody.z) * 0.8;
        vec2 p = nfCamera.xz + dir.xz * seen - nfCamera.w * vec2(0.55, 0.2);
        thick *= mix(1.0, 0.25 + 1.6 * noiseSlope(p * 0.021).x, nfStream.w);
        if (nfStorm.z > 0.0) { // a storm tears it
            vec2 r = nfCamera.xz + dir.xz * seen - nfStorm.xy * nfCamera.w * 0.8;
            float a = noiseSlope(r * 0.045 + dir.y * 2.0).x, b = noiseSlope(r * 0.13 + dir.y * 5.0 + 9.0).x;
            thick *= mix(1.0, 0.35 + 1.0 * a + 0.55 * b, nfStorm.z);
        }
    }
    float left = exp(-min(thick, 6.0)) , c = dot(dir, nfLight.xyz);
    vec3 light = texelFetch(nitroLightTable, ivec2(7, 0), 0).rgb * 0.95 + nfFlash.rgb * 0.35 + directLight() * (0.045 + 0.05 * phaseHg(c, 0.6)) * max(nfLight.y + 0.15, 0.0);
    return vec4(light * (1.0 - left) * mix(0.03, 1.0, sat(nfMedium.w * 1.4)), left);
}

/** Dust in the air shines round the sun. */
vec3 sunCourt(vec3 dir) {
    float c = dot(dir, nfLight.xyz);
    return directLight() * nfCloudLook.w * (0.030 * phaseHg(c, 0.72) + 0.012 * phaseHg(c, 0.90)) * (nfSun.w > 0.5 ? 1.0 : 0.10) * (1.0 - nfState.z);
}

vec4 haze(vec3 rel) {
    float dist = length(rel);
    vec3 dir = rel / max(dist, 1e-4);
    if (nfMedium.x > 0.5) {
        if (nfMedium.x < 1.5) { // under water: colours go one by one, red first
            vec3 tint = nfFogColor.rgb / max(max(nfFogColor.r, max(nfFogColor.g, nfFogColor.b)), 1e-3);
            tint = mix(tint, vec3(0.25, 0.62, 0.8), 0.5);
            vec3 left = exp(-dist * waterDim(tint) * 0.55);
            vec3 glow = waterGlow(tint, max(nfMedium.w, 0.25)) * 0.8 * (1.0 + 1.5 * max(0.0, dir.y));
            return vec4(glow * (1.0 - left), dot(left, vec3(0.3, 0.4, 0.3)));
        }
        float thick = sat((dist - nfMedium.y) / max(nfMedium.z - nfMedium.y, 0.01));
        return vec4(nfFogColor.rgb * thick, 1.0 - thick);
    }
    if (NITRO_PLACE > 0.5 && NITRO_PLACE < 1.5) return ashAir(dir, dist); // the Nether
    if (NITRO_PLACE > 0.5) { // the End and worlds without a sky
        float d = dist / max(nfRange.x, 1.0);
        float left = exp(-d * d * 2.2 - d * 0.35) * (1.0 - smoothstep(0.85, 1.0, d));
#ifdef NITRO_HEAVEN
        // far islands melt into the clouds behind them
        if (NITRO_PLACE > 1.5 && NITRO_PLACE < 2.5) return vec4((heavenGlow(dir, 40.0) * 0.85 + vec3(0.0022, 0.0014, 0.0038)) * (1.0 - left), left);
#endif
        return vec4(nfFogColor.rgb * (1.0 - left), left);
    }
    // haze is thicker near the ground (sea level) and thins out upwards
    float scale = 1.0 / 90.0, height = max(nfCamera.y - 62.0, -4.0);
    float rise = dir.y * scale;
    float path = abs(rise * dist) < 1e-3 ? dist : (1.0 - exp(-rise * dist)) / rise;
    float left = exp(-nfRange.z * exp(-height * scale) * max(path, 0.0));
    vec3 color = dir.y < 0.0 ? farColor(vec3(dir.x, dir.y * 0.5, dir.z)) : skyColor(vec3(dir.x, dir.y * 0.6 + 0.015, dir.z));
    // in a cave the air is not lit by the sky
    color *= mix(0.03, 1.0, sat(nfMedium.w * 1.4));
    // the edge of the loaded world melts into the sky behind it
    float edge = nfRange.w * smoothstep(0.62, 0.985, length(rel.xz) / nfRange.x);
#ifdef NITRO_HEAVEN
    color = deepNight(color, dir);
    vec3 far = deepNight(farColor(dir), dir) * mix(0.03, 1.0, sat(nfMedium.w * 1.4));
#else
    vec3 far = farColor(dir) * mix(0.03, 1.0, sat(nfMedium.w * 1.4));
#endif
    if (nfCloudLook.w > 0.0) color += sunCourt(dir) * mix(0.03, 1.0, sat(nfMedium.w * 1.4));
    vec4 air = vec4(mix(color * (1.0 - left), far, edge), left * (1.0 - edge)), mist = groundMist(dir, mix(dist, max(dist, 700.0), edge)); // at the edge as thick as before the sky
    return vec4(air.rgb * mix(1.0, mist.a, mix(0.7, 1.0, edge)) + mist.rgb, air.a * mist.a);
}
