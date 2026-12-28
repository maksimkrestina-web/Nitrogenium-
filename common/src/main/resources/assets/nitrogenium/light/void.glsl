// The space around the hole of the End.
const float HOLE_AWAY = 34.0; // in radii of the hole

/** Where the player stands in it. Coordinates come back after 8192 blocks, so this does too. */
vec3 eyeAtHole(vec3 heart) {
    vec3 a = nfCamera.xyz * (2.0 * PI / 8192.0);
    return -heart * HOLE_AWAY + vec3(sin(a.x) * 6.0, clamp((nfCamera.y - 80.0) / 60.0, -1.5, 5.0), sin(a.z) * 6.0);
}

/** Axis of the disc, seen from here a little from above. */
vec3 discPole(vec3 heart) {
    vec3 u = normalize(cross(heart, vec3(0.0, 1.0, 0.0))), v = cross(u, heart);
    return normalize(v * 0.92 + u * 0.27 - heart * 0.27);
}

/** Size of the points the hole and its gas are drawn with, on the glass of the picture. */
const float VOID_DOT = 0.0078;

/**
 * The hole is a thing in the sky, not a landscape: it keeps its form wherever in the picture it stands, and is made of points.
 * w: 0 where the picture does not reach it. {@code ahead}: where the picture looks.
 */
vec4 voidDots(vec3 dir, vec3 heart, vec3 ahead) {
    float c = dot(heart, ahead), e = dot(dir, ahead);
    if (c < 0.2 || e < 0.05) return vec4(dir, 0.0);
    vec3 up = normalize(vec3(0.0, 1.0, 0.0) - heart * heart.y), v = normalize(up * c - heart * dot(up, ahead)), off = dir / e - heart / c;
    vec2 q = (floor(vec2(dot(off, cross(v, ahead)), dot(off, v)) / VOID_DOT) + 0.5) * VOID_DOT;
    return vec4(normalize(heart + cross(up, heart) * q.x + up * q.y), 1.0);
}
