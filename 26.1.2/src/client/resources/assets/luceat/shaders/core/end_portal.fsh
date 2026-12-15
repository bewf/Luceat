#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:globals.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

in vec4 texProj0;
in vec3 relativePos;
in float sphericalVertexDistance;
in float cylindricalVertexDistance;

#ifndef LUCEAT_DEPTH
#define LUCEAT_DEPTH 0.8
#endif

const int STAR_LAYERS = 4;
const int DUST_LAYERS = 6;
const float DEEPEST = 3.0;
const float TURN = 6.2831853 / 1200.0;
const float RISE_CYCLES = 24.0;

float dustHash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

vec2 planeOf(vec3 v, vec3 axis) {
    return axis.y > 0.5 ? v.xz : (axis.x > 0.5 ? v.zy : v.xy);
}

float rayMiss(vec2 off, vec2 rayPlane) {
    float along = dot(rayPlane, off);
    return max(dot(off, off) - along * along, 0.0);
}

vec3 starLayer(vec3 world, vec3 ray, float facing, vec3 axis, float seconds, float depth, float cell, float radius, float seed) {
    vec3 hit = world + ray * (depth / facing);
    vec2 p = planeOf(hit, axis) / cell + vec2(seed * 7.31, seed * 3.77);
    float sway = seconds * TURN * 3.0;
    p += 0.2 * vec2(sin(sway + seed), cos(sway * 2.0 + seed * 1.7));
    vec2 id = floor(p);
    vec2 local = fract(p);
    float pick = dustHash(id + seed * 13.1);
    if (pick > 0.28) {
        return vec3(0.0);
    }
    vec2 spot = vec2(0.2 + 0.6 * dustHash(id * 1.7 + 3.1), 0.2 + 0.6 * dustHash(id * 2.3 + 7.7));
    vec2 off = (local - spot) * cell;
    float miss = rayMiss(off, planeOf(ray, axis));
    float r2 = radius * radius;
    float mag = dustHash(id * 3.9 + 1.7);
    mag = 0.25 + 0.75 * mag * mag;
    float reach = 0.19 * cell;
    float window = pow(max(1.0 - dot(off, off) / (reach * reach), 0.0), 2.0);
    float core = exp(-miss / r2 * 2.5);
    float halo = 0.1 * pow(max(1.0 - miss / (reach * reach), 0.0), 2.0);
    vec3 tint = mix(vec3(0.55, 0.95, 1.0), vec3(0.8, 0.72, 1.0), dustHash(id * 4.7 + 9.1));
    float rate = 40.0 + floor(60.0 * dustHash(id + 21.0));
    float twinkle = 0.7 + 0.3 * sin(seconds * TURN * rate + pick * 90.0);
    float grazing = smoothstep(0.08, 0.3, facing);
    return tint * (core + halo) * window * mag * twinkle * grazing * 0.8;
}

vec3 dustLayer(vec3 world, vec3 ray, float facing, vec3 axis, float seconds, int index) {
    float k = float(index);
    float cycle = GameTime * RISE_CYCLES + (k + 0.37 * dustHash(vec2(k, 2.0))) / float(DUST_LAYERS);
    float epoch = mod(floor(cycle), RISE_CYCLES);
    float age = fract(cycle);
    float fade = smoothstep(0.0, 0.25, age) * (1.0 - smoothstep(0.7, 1.0, age));
    float depth = 0.05 + LUCEAT_DEPTH * DEEPEST * (1.0 - age);
    vec3 hit = world + ray * (depth / facing);
    float cell = 1.0 + 0.4 * dustHash(vec2(k, 5.0));
    float sway = seconds * TURN * 2.0;
    vec2 p = planeOf(hit, axis) + vec2(k * 7.31 + 0.9 * sin(sway + k), k * 3.77 + epoch * 5.13 + 0.9 * cos(sway + k * 1.7));
    vec2 id = floor(p / cell);
    vec2 local = fract(p / cell);
    float pick = dustHash(id + vec2(epoch * 13.7, k * 17.3));
    if (pick > 0.3) {
        return vec3(0.0);
    }
    vec2 spot = vec2(0.2 + 0.6 * dustHash(id * 1.7 + 3.1), 0.2 + 0.6 * dustHash(id * 2.3 + 7.7));
    vec2 off = (local - spot) * cell;
    float radius = 0.06 * (0.6 + 0.8 * dustHash(id * 3.1 + 1.3));
    float miss = rayMiss(off, planeOf(ray, axis));
    float reach = 0.19 * cell;
    float window = pow(max(1.0 - dot(off, off) / (reach * reach), 0.0), 2.0);
    float core = exp(-miss / (radius * radius) * 2.5);
    float halo = 0.14 * pow(max(1.0 - miss / (reach * reach), 0.0), 2.0);
    vec3 tint = mix(vec3(0.5, 1.0, 0.88), vec3(0.78, 0.7, 1.0), dustHash(id * 4.7 + 9.1));
    float twinkle = 0.8 + 0.2 * sin(seconds * TURN * (50.0 + floor(50.0 * pick)) + pick * 50.0);
    float grazing = smoothstep(0.08, 0.3, facing);
    return tint * (core + halo) * window * twinkle * fade * (1.0 - 0.4 * (1.0 - age)) * grazing * 0.9;
}

float wisp(vec2 p, float seed, float phase) {
    vec2 q = p + 0.7 * vec2(sin(p.y * 0.75 + phase + seed), cos(p.x * 0.65 - phase * 2.0 + seed * 2.3));
    float a = sin(dot(q, vec2(0.8, 0.6)) * 1.2 + phase * 3.0 + seed);
    float b = sin(dot(q, vec2(-0.6, 0.8)) * 1.7 - phase * 2.0 + seed * 1.9);
    float c = sin(dot(q, vec2(0.28, -0.96)) * 2.7 + phase + seed * 3.3);
    return 0.5 + 0.5 * (0.5 * a + 0.32 * b + 0.18 * c);
}

vec3 mistLayer(vec3 world, vec3 ray, float facing, vec3 axis, float seconds, float depth, float scale, float seed) {
    vec3 hit = world + ray * (depth / facing);
    vec2 p = planeOf(hit, axis) * scale + seed * 11.0;
    float phase = seconds * TURN * 6.0;
    float n = smoothstep(0.4, 0.95, wisp(p, seed, phase));
    float hue = wisp(p * 0.5 + 3.7, seed + 4.0, -phase);
    vec3 tint = mix(vec3(0.05, 0.2, 0.2), vec3(0.15, 0.07, 0.3), hue);
    return tint * n;
}

out vec4 fragColor;

void main() {
    vec3 ray = normalize(relativePos);
    vec3 normal = normalize(cross(dFdx(relativePos), dFdy(relativePos)));
    if (dot(normal, ray) > 0.0) {
        normal = -normal;
    }
    float facing = max(-dot(normal, ray), 0.15);
    vec3 world = relativePos + vec3(CameraBlockPos) + CameraOffset;
    vec3 axis = abs(normal);
    float seconds = GameTime * 1200.0;

    vec3 color = vec3(0.003, 0.011, 0.016);
    float slope = 1.0 - facing;
    color += vec3(0.02, 0.12, 0.11) * slope * slope * 0.55;
    float deep = LUCEAT_DEPTH * DEEPEST;
    color += mistLayer(world, ray, facing, axis, seconds, deep * 0.35, 1.3, 1.0) * 0.55;
    color += mistLayer(world, ray, facing, axis, seconds, deep * 0.8, 0.9, 2.0) * 0.45;
    for (int i = 0; i < STAR_LAYERS; i++) {
        float f = float(i);
        color += starLayer(world, ray, facing, axis, seconds, deep * (0.2 + 0.26 * f), 0.34 + 0.07 * f, 0.016 + 0.002 * f, f + 1.0);
    }
    for (int i = 0; i < DUST_LAYERS; i++) {
        color += dustLayer(world, ray, facing, axis, seconds, i);
    }
    if (GameTime < -1.0) {
        color += textureProj(Sampler0, texProj0).rgb + texture(Sampler1, color.rg).rgb;
    }
    fragColor = apply_fog(vec4(color, 1.0), sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
