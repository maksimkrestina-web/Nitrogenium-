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
    return normalize(v * 0.93 + u * 0.32 - heart * 0.20);
}
