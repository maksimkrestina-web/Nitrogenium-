// The sky while the sun is there. It is the air's, clean; only one style has another world standing in it.

/** The sky by day and at dusk. {@code c}: colour of the air there. */
vec3 daySky(vec3 c, vec3 dir) {
    if (NITRO_LOOK != OTHER) return c;
    float there = smoothstep(-0.20, -0.04, nfSun.y) * smoothstep(0.0, 0.10, dir.y) * (1.0 - nfState.z), dusk = 1.0 - smoothstep(0.08, 0.36, nfSun.y);
    if (there <= 0.0) return c;
    vec4 far = bodies(dir, nfSun.xyz);
    float power = luma(skyColor(normalize(vec3(nfSun.x, 0.05, nfSun.z))));
    // pale behind the air, but there
    return c + (far.rgb * mix(vec3(1.0), vec3(1.0, 0.72, 0.70), dusk) * power * mix(0.50, 0.85, dusk) - c * far.a * mix(0.12, 0.45, dusk)) * there;
}

/** The bow a low sun draws on falling rain, on the other side of the sky: seen only while it rains and the sun shines all the same. */
vec3 rainbow(vec3 dir) {
    float o = acos(clamp(-dot(dir, nfSun.xyz), -1.0, 1.0)), x = (0.742 - o) / 0.040, y = (o - 0.880) / 0.058;
    float up = smoothstep(-0.02, 0.10, dir.y) * smoothstep(0.02, 0.12, nfSun.y) * (1.0 - nfState.z);
    if (up <= 0.0) return vec3(0.0);
    vec3 c = vec3(0.0);
    for (int i = 0; i < 2; i++) {
        float t = i == 0 ? x : y;
        if (t < 0.0 || t > 1.0) continue;
        vec3 s = vec3(1.0 - smoothstep(0.30, 0.55, t) + 0.55 * smoothstep(0.80, 0.97, t), smoothstep(0.08, 0.36, t) * (1.0 - smoothstep(0.52, 0.74, t)), smoothstep(0.48, 0.70, t));
        c += s * smoothstep(0.0, 0.14, t) * smoothstep(1.0, 0.84, t) * (i == 0 ? 0.85 : 0.28);
    }
    return (c + 0.09 * smoothstep(0.75, 0.55, o) * smoothstep(0.2, 0.6, o)) * up;
}
