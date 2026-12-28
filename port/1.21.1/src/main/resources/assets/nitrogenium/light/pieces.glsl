#ifndef NITRO_PIECES
#define NITRO_PIECES
// Where the things around the hole of the End are; for both halves of the program that draws the sky.
const int PIECES = 10;
const float HOLE_AWAY = 34.0;

/** Where the player has moved, in the space between the bodies: small, and it comes back after 8192 blocks as the coordinates do. */
vec3 wander() {
    vec3 a = nfCamera.xyz * (2.0 * PI / 8192.0);
    return vec3(sin(a.x), clamp((nfCamera.y - 80.0) / 1300.0, -0.3, 0.3), sin(a.z));
}

/** Axis of the disc, seen from here a little from above. */
vec3 discPole(vec3 heart) {
    vec3 u = normalize(cross(heart, vec3(0.0, 1.0, 0.0))), v = cross(u, heart);
    return normalize(v * 0.93 + u * 0.32 - heart * 0.20);
}
#endif
