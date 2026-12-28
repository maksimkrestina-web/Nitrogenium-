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
