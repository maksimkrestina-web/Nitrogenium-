#version 330 core
#include "frame.glsl"
// covers the screen; ray * (distance along the view) = position relative to the camera
out vec2 uv;
out vec3 ray;
flat out vec3 rayX, rayY; // how it changes across the picture

vec3 rayAt(vec2 at) {
    vec4 q = nfInvViewProj * vec4(at * 2.0 - 1.0, 1.0, 1.0);
    vec3 far = q.xyz / q.w;
    return far / (dot(vec3(nfViewProj[0].w, nfViewProj[1].w, nfViewProj[2].w), far) + nfViewProj[3].w);
}

void main() {
    vec2 p = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
    uv = p;
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
    ray = rayAt(p);
    vec3 corner = rayAt(vec2(0.0));
    rayX = rayAt(vec2(1.0, 0.0)) - corner;
    rayY = rayAt(vec2(0.0, 1.0)) - corner;
}
