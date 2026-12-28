#version 330 core
#include "frame.glsl"
#include "common.glsl"
// covers the screen; ray * (distance along the view) = position relative to the camera
out vec2 uv;
out vec3 ray;
flat out vec3 rayX, rayY; // how it changes across the picture

vec3 rayAt(vec2 at) {
    vec4 q = nfInvViewProj * vec4(at * 2.0 - 1.0, 1.0, 1.0);
    vec3 far = q.xyz / q.w;
    return far / (dot(vec3(nfViewProj[0].w, nfViewProj[1].w, nfViewProj[2].w), far) + nfViewProj[3].w);
}

#ifdef NITRO_HEAVEN
#include "pieces.glsl"
flat out vec4 pieceAt[PIECES]; // direction, size
#endif

void main() {
    vec2 p = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
    uv = p;
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
    ray = rayAt(p);
    vec3 corner = rayAt(vec2(0.0));
    rayX = rayAt(vec2(1.0, 0.0)) - corner;
    rayY = rayAt(vec2(0.0, 1.0)) - corner;
#ifdef NITRO_HEAVEN
    vec3 heart = nfLight.xyz, pole = discPole(heart), e = normalize(cross(pole, heart)), f = cross(pole, e);
    for (int i = 0; i < PIECES; i++) {
        vec3 h = hash33(ivec3(i, 5, 88)), g = hash33(ivec3(i, 6, 89));
        float way = 15.0 + 21.0 * h.x, a = h.y * 2.0 * PI + nfCamera.w * 0.45 / pow(way, 1.5);
        vec3 at = heart * HOLE_AWAY + (e * cos(a) + f * sin(a)) * way + pole * ((h.z - 0.5) * 9.0) - wander() * vec3(5.0, 9.0, 5.0);
        float away = length(at);
        pieceAt[i] = vec4(at / away, (0.35 + 1.5 * g.x * g.x) / away);
    }
#endif
}
