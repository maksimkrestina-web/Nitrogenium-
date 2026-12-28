// How light becomes the colours of the screen: the same for the picture and for what is drawn over it.
uniform vec4 Grade;   // exposure, contrast, saturation, warmth
uniform vec4 Tones;   // tint of the shadows rgb, its strength
uniform vec4 Lights;  // tint of the highlights rgb, its strength
uniform vec4 Mono;    // everything in one colour rgb, how much of it

/** Contrast curve with a soft shoulder (T. Lottes, "Advanced Techniques and Optimization of HDR Color Pipelines"). */
float curve(float x) {
    const float A = 1.32, D = 0.985, WHITE = 9.0, IN = 0.20, OUT = 0.205;
    float b = (-pow(IN, A) + pow(WHITE, A) * OUT) / ((pow(WHITE, A * D) - pow(IN, A * D)) * OUT);
    float c = (pow(WHITE, A * D) * pow(IN, A) - pow(WHITE, A) * pow(IN, A * D) * OUT) / ((pow(WHITE, A * D) - pow(IN, A * D)) * OUT);
    x = min(max(x, 0.0), WHITE);
    float z = pow(x, A);
    return z / (pow(z, D) * b + c);
}

/** {@code c}: light after the exposure; {@code l}: how bright it is before the colours of the style. */
vec3 developed(vec3 c, out float l) {
    // warmth: a shift between red and blue that keeps the brightness
    vec3 warm = vec3(1.0 + 0.16 * Grade.w, 1.0 + 0.01 * Grade.w, 1.0 - 0.20 * Grade.w);
    c *= warm / luma(warm);

    // the curve works on the brightest channel, so colours keep their hue, and very bright light turns white
    float peak = max(c.r, max(c.g, c.b));
    if (peak > 1e-6) {
        vec3 ratio = c / peak;
        float t = curve(peak);
        ratio = pow(ratio, vec3(1.0 / 1.08));
        ratio = mix(ratio, vec3(1.0), pow(t, 5.0) * 0.85);
        vec3 each = vec3(curve(c.r), curve(c.g), curve(c.b));
        c = mix(ratio * t, each, 0.45);
    }
    l = luma(c);
    c = max(mix(vec3(l), c, Grade.z), 0.0);
    c = mix(c, c * Tones.rgb * 2.0, Tones.w * (1.0 - smoothstep(0.0, 0.35, l)));
    c = mix(c, c * Lights.rgb * 2.0, Lights.w * smoothstep(0.15, 0.8, l));
    c = mix(c, luma(c) * Mono.rgb, Mono.w);
    c = toDisplay(sat(c));
    return c;
}
