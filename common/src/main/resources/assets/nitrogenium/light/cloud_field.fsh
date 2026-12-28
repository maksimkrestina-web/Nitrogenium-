#version 330 core
uniform sampler3D nitroNoise;
in vec2 uv;
out vec4 result;
// Where clouds can be at all, over 4096 by 4096 blocks; it repeats after that. Drawn once.
void main() {
    float a = textureLod(nitroNoise, vec3(uv, 0.31), 0.0).r, b = textureLod(nitroNoise, vec3(uv.yx * 3.0, 0.77), 0.0).r;
    result = vec4((a * 0.5 + b * 0.5 - 0.50) / 0.34, 0.0, 0.0, 1.0);
}
