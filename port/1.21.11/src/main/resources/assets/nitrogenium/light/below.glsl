// The Nether: a sea of fire below, smoke under the roof, and between them air that has the colour of the land one stands in.
const float FIRE_SEA = 31.0, ROOF = 118.0;

/** The land's colour in the air, with that of the style in it. */
vec3 ashColor() {
    float l = luma(nfFogColor.rgb);
    return mix(nfFogColor.rgb, nfAsh.rgb * (l * 0.8 + 0.010), nfAsh.w);
}

/** How far one sees there. */
float ashRange() { return max(min(nfMedium.z * 1.3, nfRange.x), 1.0); }

/** The air on this way: rgb its light, a what gets through. Where nothing is drawn any more the same air goes on. */
vec4 ashAir(vec3 dir, float dist) {
    float range = ashRange(), edge = smoothstep(0.80, 1.0, dist / nfRange.x), y = nfCamera.y;
    dist = min(dist, nfRange.x);
    float d = dist / range;
    // the air itself, everywhere the same
    float even = (d * d * 1.5 + d * 0.35) * nfSmoke.x;
    // the glow over the lava, thinner with every block up
    float rise = dir.y / nfFire.w, path = abs(rise * dist) < 1e-3 ? dist : (1.0 - exp(-rise * dist)) / rise;
    float hot = exp(-max(y - FIRE_SEA, 0.0) / nfFire.w) * max(path, 0.0) * 0.013;
    // the smoke that hangs under the roof
    float fall = -dir.y / 17.0;
    path = abs(fall * dist) < 1e-3 ? dist : (1.0 - exp(-fall * dist)) / fall;
    float smoke = min(exp(min(y - ROOF, 0.0) / 17.0) * max(path, 0.0) * 0.060, 6.0) * nfSmoke.y;
    if (nfSmoke.z > 0.0) { // both drift in banks
        float seen = min(dist, 70.0) * 0.8, t = nfCamera.w;
        vec2 p = nfCamera.xz + dir.xz * seen;
        float a = noiseSlope(p * 0.030 + vec2(t * 0.021, -t * 0.013) + dir.y * 1.7).x, b = noiseSlope(p * 0.085 - vec2(t * 0.030, t * 0.024) + dir.y * 4.0).x;
        float bank = 0.65 * a + 0.35 * b;
        hot *= mix(1.0, 0.25 + 1.5 * bank, nfSmoke.z);
        smoke *= mix(1.0, 0.10 + 1.8 * bank, nfSmoke.z);
        even *= mix(1.0, 0.75 + 0.5 * bank, nfSmoke.z);
    }
    float all = max(even + hot + smoke, 1e-5), left = exp(-min(all, 20.0)) * (1.0 - edge);
    vec3 land = ashColor(), light = (land * even + (nfFire.rgb + land * 0.5) * hot + land * vec3(0.22, 0.20, 0.20) * smoke) / all;
    return vec4(light * (1.0 - left), left);
}

/** Light that comes from nowhere in particular, on a surface with normal n at this height: more of it from below, where the fire is. */
vec3 ashLight(vec3 n, float y) {
    vec3 land = ashColor();
    vec3 even = (land * 0.5 + vec3(luma(land)) * 0.6 + 0.045) * (n.y * 0.16 + 0.88);
    float near = exp(-max(y - FIRE_SEA, 0.0) / (nfFire.w * 1.6));
    return even + nfFire.rgb * nfSmoke.w * near * (0.5 - 0.5 * n.y) * (0.35 + 0.65 * smoothstep(0.35, -0.6, n.y));
}

/** How the lava glows here: a skin that cools and tears, slowly on its way. {@code bright}: of the texture. */
vec3 lavaGlow(vec3 rel, vec3 n, float bright) {
    vec3 q = floor((rel + nfCamera.xyz) * 16.0 + 0.001) / 16.0; // in the grain of the texture
    vec2 p = abs(n.y) > 0.5 ? q.xz : vec2(q.x + q.z, q.y * 1.4 + nfCamera.w * 0.55);
    float t = nfCamera.w, crust = nfLava.w;
    vec3 tint = nfLava.rgb;
    if (NITRO_PLACE < 0.5 || NITRO_PLACE > 1.5) { // a pool elsewhere is small: finer plates, and it glows more evenly
        p *= 1.9;
        crust *= 0.55;
        tint = mix(vec3(1.25), tint, 0.35);
    }
    vec3 w = noiseSlope(p * 0.055 + vec2(t * 0.010, -t * 0.007));
    float a = noiseSlope(p * 0.13 + (w.x - 0.5) * 1.9 + vec2(-t * 0.016, t * 0.012)).x, b = noiseSlope(p * 0.41 + a * 1.3 + t * 0.03).x;
    float tear = 1.0 - abs(2.0 * a - 1.0); // bright where two plates part
    float hot = sat(tear * tear * tear * 1.05 + (b - 0.5) * 0.45 + (w.x - 0.46) * 1.0);
    hot = mix(0.62, hot, sat(crust)) * max(crust, 1.0);
    // cooled it is red and dark, where it is torn yellow and bright
    vec3 c = mix(vec3(0.40, 0.20, 0.10), vec3(1.75, 3.5, 1.5), sat(hot * hot * 0.9 + hot * 0.1));
    return tint * c * (0.30 + 1.0 * smoothstep(0.40, 0.98, bright));
}
