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

const int DUST_LAYERS = 7;
const float DEEPEST = 3.0;
const float RISE = 0.035;

float dustHash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

vec3 dustLayer(vec3 world, vec3 ray, float facing, vec3 axis, float seconds, int index) {
    float k = float(index);
    float cycle = seconds * RISE + (k + 0.37 * dustHash(vec2(k, 2.0))) / float(DUST_LAYERS);
    float epoch = floor(cycle);
    float age = fract(cycle);
    float fade = smoothstep(0.0, 0.22, age) * (1.0 - smoothstep(0.72, 1.0, age));
    float depth = 0.05 + LUCEAT_DEPTH * DEEPEST * (1.0 - age);
    vec3 hit = world + ray * (depth / facing);
    vec2 plane = axis.y > 0.5 ? hit.xz : (axis.x > 0.5 ? hit.zy : hit.xy);
    float cell = 0.85 + 0.6 * dustHash(vec2(k, 5.0));
    vec2 p = plane + vec2(k * 7.31 + 1.3 * sin(seconds * 0.06 + k), k * 3.77 + epoch * 5.13 + 1.1 * cos(seconds * 0.05 + k * 1.7));
    vec2 id = floor(p / cell);
    vec2 local = fract(p / cell);
    float pick = dustHash(id + vec2(epoch * 13.7, k * 17.3));
    if (pick < 0.82) {
        return vec3(0.0);
    }
    vec2 spot = vec2(0.2 + 0.6 * dustHash(id * 1.7 + 3.1), 0.2 + 0.6 * dustHash(id * 2.3 + 7.7));
    spot += 0.1 * vec2(sin(seconds * 0.5 + pick * 40.0), cos(seconds * 0.4 + pick * 30.0));
    float radius = 0.05 * (0.6 + 0.8 * dustHash(id * 3.1 + 1.3)) * mix(1.0, 0.6, 1.0 - age);
    vec2 off = (local - spot) * cell;
    float distSq = dot(off, off);
    float core = exp(-distSq / (radius * radius) * 2.5);
    float halo = 0.12 * exp(-distSq / (radius * radius * 12.0));
    vec3 tint = mix(vec3(0.5, 1.0, 0.88), vec3(0.78, 0.7, 1.0), dustHash(id * 4.7 + 9.1));
    float twinkle = 0.8 + 0.2 * sin(seconds * (0.6 + 1.2 * pick) + pick * 50.0);
    return tint * (core + halo) * twinkle * fade * (1.0 - 0.5 * (1.0 - age)) * 0.9;
}

float mistNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = dustHash(i);
    float b = dustHash(i + vec2(1.0, 0.0));
    float c = dustHash(i + vec2(0.0, 1.0));
    float d = dustHash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

vec3 mistLayer(vec3 world, vec3 ray, float facing, vec3 axis, float seconds, float depth, float scale, float speed, float seed) {
    vec3 hit = world + ray * (depth / facing);
    vec2 plane = axis.y > 0.5 ? hit.xz : (axis.x > 0.5 ? hit.zy : hit.xy);
    vec2 drift = vec2(cos(seed * 2.1), sin(seed * 1.3)) * seconds * speed;
    float n = mistNoise(plane * scale + drift + seed * 11.0);
    n = smoothstep(0.35, 0.95, n);
    vec3 tint = mix(vec3(0.02, 0.1, 0.1), vec3(0.07, 0.04, 0.14), mistNoise(plane * scale * 0.5 - drift + seed * 5.0));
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
    color += mistLayer(world, ray, facing, axis, seconds, deep * 0.35, 0.55, 0.012, 1.0) * 0.55;
    color += mistLayer(world, ray, facing, axis, seconds, deep * 0.8, 0.4, 0.008, 2.0) * 0.45;
    for (int i = 0; i < DUST_LAYERS; i++) {
        color += dustLayer(world, ray, facing, axis, seconds, i);
    }
    if (GameTime < -1.0) {
        color += textureProj(Sampler0, texProj0).rgb + texture(Sampler1, color.rg).rgb;
    }
    fragColor = apply_fog(vec4(color, 1.0), sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
