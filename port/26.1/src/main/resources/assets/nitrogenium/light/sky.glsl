// Reading the tables the sky passes make: the sky in every direction, and the light it gives.
uniform sampler2D nitroSkyView;    // the sky around the eye
uniform sampler2D nitroLightTable; // 0..5: light from the sky on a face looking to +X -X +Y -Y +Z -Z,
                                   // 6: direct light, 7: average of the sky, 8: exposure of the last frame

/** Table position of a view direction; the sun lies at x = 0. Rows are densest at the horizon. */
vec2 skyViewUv(vec3 dir) {
    vec2 s = nfSun.xz;
    float ls = dot(s, s), ld = dot(dir.xz, dir.xz);
    float c = ls > 1e-6 && ld > 1e-8 ? clamp(dot(s, dir.xz) / sqrt(ls * ld), -1.0, 1.0) : 1.0;
    float lat = asin(clamp(dir.y, -1.0, 1.0)) / (0.5 * PI);
    float v = 0.5 + 0.5 * sign(lat) * sqrt(abs(lat));
    // half a texel in from the edges: the azimuth is mirrored, not repeated
    return vec2(0.5 / 128.0 + acos(c) / PI * (1.0 - 1.0 / 128.0), v);
}

/** Sky without sun, stars and clouds. Below the horizon the horizon goes on: the world's edge fades into it. */
vec3 skyColor(vec3 dir) {
    dir.y = max(dir.y, 0.004);
    return texture(nitroSkyView, skyViewUv(normalize(dir))).rgb;
}

/**
 * What stands where nothing is drawn any more: over the horizon the sky, under it land and sea too far away to tell apart. They are darker
 * than the air over them and get darker the steeper one looks, so there is no line and the edge of the world does not stand before a wall.
 */
vec3 farColor(vec3 dir) {
    if (dir.y >= 0.004) return skyColor(dir);
    float down = -dir.y;
    vec3 rim = skyColor(dir), all = texelFetch(nitroLightTable, ivec2(7, 0), 0).rgb;
    // the light over the setting sun does not go on below
    rim = mix(rim, min(rim, all * 1.3), smoothstep(0.0, 0.16, down));
    vec3 deep = mix(rim, all, 0.65) * vec3(0.33, 0.42, 0.50);
    return mix(rim, deep, 1.0 - exp(-down * 5.5));
}

/** Light from the whole sky on a surface with normal n, as the brightness of a white one. */
vec3 skyLight(vec3 n) {
    vec3 q = n * n;
    return texelFetch(nitroLightTable, ivec2(n.x > 0.0 ? 0 : 1, 0), 0).rgb * q.x
         + texelFetch(nitroLightTable, ivec2(n.y > 0.0 ? 2 : 3, 0), 0).rgb * q.y
         + texelFetch(nitroLightTable, ivec2(n.z > 0.0 ? 4 : 5, 0), 0).rgb * q.z;
}

/** A colour of the screen as light that comes out as this colour again: labels, outlines, overlays. */
vec3 asShown(vec3 c) {
    c = toLinear(clamp(c, 0.0, 1.0));
    return c / (1.0 - 0.88 * c) / texelFetch(nitroLightTable, ivec2(8, 0), 0).r;
}

/** Colour of the sun (or moon) light at the ground, after the air. */
vec3 directLight() {
    return texelFetch(nitroLightTable, ivec2(6, 0), 0).rgb;
}

#ifdef NITRO_HEAVEN
uniform sampler2D nitroHeaven; // the far lights of the night, or of the End, in every direction (heaven_map.fsh); a: lines between stars

/** Share of the picture that repeats what lies behind its edge. */
const float HEAVEN_EDGE = 0.0166;

/** Place in that picture: the sphere is folded into a square. */
vec2 heavenUv(vec3 d) {
    d /= abs(d.x) + abs(d.y) + abs(d.z);
    vec2 p = d.y >= 0.0 ? d.xz : (1.0 - abs(d.zx)) * vec2(d.x < 0.0 ? -1.0 : 1.0, d.z < 0.0 ? -1.0 : 1.0);
    return (p * 0.5 + 0.5) * (1.0 - 2.0 * HEAVEN_EDGE) + HEAVEN_EDGE;
}

/** The sky turns around the pole: a direction in the world as one among the stars. */
vec3 amongStars(vec3 dir) {
    float s = sin(nfAxis.w), c = cos(nfAxis.w);
    vec3 k = nfAxis.xyz;
    return dir * c + cross(k, dir) * s + k * dot(k, dir) * (1.0 - c);
}

/** And back. */
vec3 amongStars1(vec3 d) {
    float s = -sin(nfAxis.w), c = cos(nfAxis.w);
    vec3 k = nfAxis.xyz;
    return d * c + cross(k, d) * s + k * dot(k, d) * (1.0 - c);
}

/** How much of the night is there. */
float nightShare() { return smoothstep(0.02, -0.16, nfSun.y) * (1.0 - nfState.z); }

/** High up the night is deeper than the light it gives. */
vec3 deepNight(vec3 c, vec3 dir) { return c * mix(1.0, mix(0.56, 0.36, smoothstep(0.0, 0.55, dir.y)), nightShare()); }

/** Only the wide lights, for water, haze and for the light they give. {@code points}: how fine, across the whole picture. */
vec3 heavenGlow(vec3 dir, float points) {
    float lod = max(log2(float(textureSize(nitroHeaven, 0).x) / points), 0.0);
    return textureLod(nitroHeaven, heavenUv(NITRO_PLACE > 1.5 ? dir : amongStars(dir)), lod).rgb * nfNight.y;
}
#endif
