#version 330 core
#include "frame.glsl"
#include "common.glsl"
#include "sky.glsl"
#include "grade.glsl"
// What falls out of the sky. Every drop has a place of its own in a box that repeats around the player: one walks past it, it hides behind
// a tree, and it ends at a roof. Nothing is stored; a drop is known by its number.
uniform sampler2D Heights;  // the land around, 64 by 64 columns: r height, g 0 nothing falls there, 1 rain, 2 snow (Rainfall.java)
uniform sampler2D Exposure;
uniform float Time;         // seconds, 0 to 64: everything here repeats after that
uniform vec4 Main;          // kind, blocks per second, length or size, width
uniform vec4 More;          // how thick, light of its own, how it sways, 1: in the desert as well, 2: this is the Nether
uniform vec4 Tint;          // rgb, w: part of them that is something else
uniform vec4 Other;         // of those: kind, blocks per second, size, how thick
uniform vec4 OtherTint;     // rgb, light of their own
uniform vec4 Snow;          // blocks per second, size, how it sways, how thick; 0 no size: snow is like the rest
uniform vec4 SnowTint;      // rgb, first number that is snow
uniform vec2 Splash;        // first number of the splashes on the ground, how large they are
out vec2 q;
flat out vec4 color;
flat out vec3 form;         // kind, a number of its own, how it turns
out float far;

const float BOX = 32.0, HIGH = 24.0, LONG = 64.0;
const int COLUMN = 14; // signs in a column

/** The land under a place around the camera. */
vec2 land(vec2 rel) { return texelFetch(Heights, ivec2(mod(floor(rel + nfCamera.xz), 64.0)), 0).rg; }

/** A speed that has gone round the box a whole number of times when the time begins again. */
vec3 whole(vec3 v) {
    vec3 unit = vec3(BOX, HIGH, BOX) / LONG;
    return round(v / unit) * unit;
}

float wave(float often, float shift) { return sin(6.2831853 * (floor(often) * Time / LONG + shift)); }

void none() {
    gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    color = vec4(0.0);
    form = vec3(0.0);
    far = 0.0;
    q = vec2(0.0);
}

void main() {
    int id = gl_VertexID / 6, c = gl_VertexID % 6;
    vec2 k = vec2(c == 1 || c == 2 || c == 4 ? 1.0 : -1.0, c == 2 || c == 4 || c == 5 ? 1.0 : -1.0);
    vec3 right = normalize(vec3(nfViewProj[0].x, nfViewProj[1].x, nfViewProj[2].x)), row = vec3(nfViewProj[0].y, nfViewProj[1].y, nfViewProj[2].y);
    vec3 up = normalize(row);
    float point = 2.0 / (length(row) * nfPicture.z); // size of a point of the screen one block away
    float amount = nfStorm.w;
    vec3 eye = nfCamera.xyz, rel, at;
    vec4 clip;

    if (float(id) >= Splash.x) { // a ring where a drop has met the ground
        const float LIFE = 0.32;
        float t = Time / LIFE + hash13(ivec3(id, 5, 1)), n = mod(floor(t), LONG / LIFE), e = fract(t);
        vec3 h = hash33(ivec3(id, int(n), 17));
        rel = vec3(0.0);
        rel.xz = mod(h.xz * BOX - eye.xz, BOX) - 0.5 * BOX;
        vec2 l = land(rel.xz);
        float away = length(vec3(rel.x, l.x - eye.y, rel.z));
        if (l.y < 0.5 || l.y > 1.5 || h.y > amount || away > 15.0) { none(); return; }
        rel.y = l.x + 0.02 - eye.y;
        at = rel + vec3(k.x, 0.0, k.y) * Splash.y * (0.25 + 0.75 * e);
        q = k;
        form = vec3(9.0, e, 0.0);
        vec3 lit = (texelFetch(nitroLightTable, ivec2(2, 0), 0).rgb * 0.6 + directLight() * 0.10) * mix(vec3(1.0), Tint.rgb, 0.7);
        float b;
        color = vec4(developed(lit * texelFetch(Exposure, ivec2(0), 0).r * Grade.x, b), (1.0 - e) * 0.55 * smoothstep(15.0, 8.0, away));
        color.rgb = mix(color.rgb, Tint.rgb, sat(More.y) * 0.8);
        clip = nfViewProj * vec4(at, 1.0);
        clip.xy -= 2.0 * nfJitter.xy * clip.w;
        gl_Position = vec4(clip.xy, 0.0, clip.w);
        far = clip.w;
        return;
    }

    vec3 h = hash33(ivec3(id, 3, 7)), g = hash33(ivec3(id, 11, 5));
    bool snow = float(id) >= SnowTint.w, side = !snow && g.z < Tint.w;
    float kind = snow ? 1.0 : side ? Other.x : Main.x, speed = snow ? Snow.x : side ? Other.y : Main.y, size = snow ? Snow.y : side ? Other.z : Main.z;
    float thick = snow ? Snow.w : side ? Other.w : More.x, glow = snow ? 0.0 : side ? OtherTint.w : More.y, sway = snow ? Snow.z : kind > 0.5 && (kind < 4.5 || kind > 6.5) ? max(More.z, 0.4) : 0.0;
    vec3 tint = snow ? SnowTint.rgb : side ? OtherTint.rgb : Tint.rgb;
    float number = fract(float(id) * 0.6180340), trail = 1.0;
    if (kind > 4.5 && kind < 5.5) { // signs stand in columns: one head, and what it leaves
        int col = id / COLUMN, r = id % COLUMN;
        h = hash33(ivec3(col, 3, 7));
        g = vec3(hash33(ivec3(col, 11, 5)).xy, g.z);
        number = fract(float(col) * 0.6180340);
        h.y += float(r) * size * 1.25 / HIGH;
        trail = r == 0 ? 2.0 : exp(-float(r) * 0.24);
    }
    if (number > amount) { none(); return; }

    float slow = kind < 0.5 || kind > 5.5 && kind < 6.5 ? 0.85 + 0.3 * g.x : 0.65 + 0.7 * g.x;
    vec2 wind = nfStorm.xy * (kind < 0.5 ? 1.0 : 0.75 + 0.5 * g.y);
    vec3 v = whole(vec3(wind.x, -speed * slow, wind.y));
    vec3 way = v * Time;
    if (length(wind) > 6.0) way.xz += normalize(wind) * (wave(9.0, 0.0) + 0.5 * wave(23.0, 0.3)) * 1.6; // it comes in gusts
    way += sway * vec3(wave(18.0 + 30.0 * g.x, g.y), 0.35 * wave(25.0 + 30.0 * g.y, g.x), wave(16.0 + 28.0 * g.z, g.x + 0.3)) * 0.55;
    vec3 box = vec3(BOX, HIGH, BOX);
    rel = mod(h * box + way - eye, box) - 0.5 * box;
    bool below = More.w > 1.5; // under the great roof no other counts
    vec2 l = below ? vec2(-99.0, 1.0) : land(rel.xz);
    bool here = snow ? l.y > 1.5 : l.y > 0.5 && (l.y < 1.5 || Snow.y <= 0.0) || More.w > 0.5;
    if (!here || rel.y + eye.y < l.x + 0.05) { none(); return; }

    // sparks go out on their way up
    if (below && kind > 6.5 && fract(number * 7.13) > 0.22 + 0.78 * exp(-max(rel.y + eye.y - FIRE_SEA, 0.0) / 26.0)) { none(); return; }

    float dist = length(rel);
    vec3 look = rel / max(dist, 1e-3);
    float least = 0.62 * point * dist;
    float run = length(v);
    bool blown = kind > 0.5 && kind < 1.5 && run > 8.0; // flakes in a storm are drawn out, as the eye sees them
    if (kind < 0.5 || kind > 1.5 && kind < 2.5 || blown) { // streaks lie along their way
        vec3 along = normalize(v), over = cross(along, look);
        float o = length(over);
        over = o > 1e-3 ? over / o : right;
        float len = (blown ? size + run * 0.011 : size * (0.65 + 0.7 * g.y)) * 0.5, want = (blown ? size * 0.7 : Main.w) * 0.5 * (0.7 + 0.6 * g.x), wide = max(want, least);
        thick *= want / wide;
        // the lower end does not go into the ground
        float low = k.y < 0.0 ? 0.0 : 1.0;
        at = rel + along * len * k.y + over * wide * k.x;
        at.y = max(at.y, l.x - eye.y);
        form = vec3(blown ? 2.0 : kind, g.x, 0.0);
    } else {
        float want = size * (kind > 4.5 && kind < 5.5 ? 0.5 : 0.35 + 0.4 * g.x), wide = max(want, least * 1.2), turn = 0.0, flip = 1.0;
        thick *= min(1.0, sq(want / wide) * 1.4);
        if (kind > 2.5 && kind < 4.5) { // petals, leaves and ash turn over as they fall
            turn = 6.2831853 * (floor(8.0 + 30.0 * g.x) * Time / LONG + g.y) * (g.z > 0.5 ? 1.0 : -1.0);
            flip = 0.25 + 0.75 * abs(wave(20.0 + 40.0 * g.y, g.z));
        }
        vec2 p = k * vec2(1.0, flip);
        p = vec2(p.x * cos(turn) - p.y * sin(turn), p.x * sin(turn) + p.y * cos(turn));
        if (kind > 5.5 && kind < 6.5) p = k * vec2(Main.w / size, 1.0) * 1.4;
        vec3 high = kind > 4.5 && kind < 6.5 ? normalize(vec3(0.0, 1.0, 0.0) - look * look.y) : up, side3 = kind > 4.5 && kind < 6.5 ? normalize(cross(look, high)) : right;
        at = rel + (side3 * p.x + high * p.y) * wide;
        form = vec3(kind, kind > 4.5 && kind < 5.5 ? hash13(ivec3(id, int(Time * (0.5 + 1.5 * g.x)), 9)) : g.x, trail);
    }
    q = k;

    // ---- its light
    float cosine = dot(look, nfLight.xyz);
    if (kind > 1.5 && kind < 2.5) tint *= 0.45 + 1.15 * g.z; // light and dark grains
    vec3 lit = tint * (texelFetch(nitroLightTable, ivec2(2, 0), 0).rgb * (kind < 0.5 ? mix(1.7, 0.62, smoothstep(-0.12, 0.10, nfSun.y)) : 0.90) + directLight() * (kind < 0.5 ? 0.05 + 0.10 * phaseHg(cosine, 0.72) : 0.16 + 0.06 * phaseHg(cosine, 0.6)));
    if (below) lit = tint * ashLight(vec3(0.0, -0.3, 0.0), rel.y + eye.y) * 1.3;
    if (kind > 0.5 && kind < 1.5) lit *= 1.7; // snow is the brightest thing under a grey sky
    float b;
    vec3 shown = developed(lit * texelFetch(Exposure, ivec2(0), 0).r * Grade.x, b), own = mix(tint, vec3(luma(tint)) * Mono.rgb, Mono.w);
    if (kind > 4.5 && kind < 5.5) own = mix(own * min(trail, 1.0), vec3(0.85, 1.0, 0.90), step(1.5, trail) * 0.7);
    if (kind > 6.5) own *= 0.55 + 0.45 * wave(14.0 + 30.0 * g.x, g.y);
    // what a lamp beside the eye shines on (night camera)
    shown = mix(shown, own, sat(glow));
    // near ones would only be blots, far ones go into the mist
    thick *= smoothstep(0.5, 1.8, dist) * smoothstep(0.5 * BOX, 0.36 * BOX, dist) * (below ? 1.0 : exp(-dist * nfBody.z * 0.8));
    if (kind > 4.5 && kind < 5.5) thick *= min(trail, 1.0) * smoothstep(2.5, 5.0, dist);
    color = vec4(shown, thick);

    clip = nfViewProj * vec4(at, 1.0);
    clip.xy -= 2.0 * nfJitter.xy * clip.w;
    gl_Position = vec4(clip.xy, 0.0, clip.w);
    if (clip.w < 0.05) none();
    far = clip.w;
}
