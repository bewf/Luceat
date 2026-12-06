#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:matrix.glsl>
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

const vec3[] COLORS = vec3[](
    vec3(0.022087, 0.098399, 0.110818),
    vec3(0.011892, 0.095924, 0.089485),
    vec3(0.027636, 0.101689, 0.100326),
    vec3(0.046564, 0.109883, 0.114838),
    vec3(0.064901, 0.117696, 0.097189),
    vec3(0.063761, 0.086895, 0.123646),
    vec3(0.084817, 0.111994, 0.166380),
    vec3(0.097489, 0.154120, 0.091064),
    vec3(0.106152, 0.131144, 0.195191),
    vec3(0.097721, 0.110188, 0.187229),
    vec3(0.133516, 0.138278, 0.148582),
    vec3(0.070006, 0.243332, 0.235792),
    vec3(0.196766, 0.142899, 0.214696),
    vec3(0.047281, 0.315338, 0.321970),
    vec3(0.204675, 0.390010, 0.302066),
    vec3(0.080955, 0.314821, 0.661491)
);

// roughly one repeat of the finest layer per block
const float WORLD_SCALE = 0.12;
const float DEEPEST = 3.0;
const int STAR_LAYERS = 8;

float starHash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

vec2 layerCoord(float layer, vec2 base, float seconds) {
    vec2 shifted = base + vec2(17.0 / layer, (2.0 + layer / 1.5) * (seconds * 0.0006));
    mat2 rotate = mat2_rotate_z(radians((layer * layer * 4321.0 + layer * 9.0) * 2.0) + seconds * 0.004 * (layer - 8.0));
    mat2 scale = mat2((4.5 - layer / 4.0) * 2.0);
    return scale * rotate * shifted;
}

vec3 starLayer(vec2 plane, float level, float seconds, float index) {
    float cell = mix(0.45, 1.5, level);
    vec2 p = plane + vec2(index * 7.31, index * 3.77);
    p.y -= seconds * 0.05 / (1.0 + level * 2.0);
    vec2 id = floor(p / cell);
    vec2 local = fract(p / cell);
    float pick = starHash(id + index * 17.3);
    if (pick < mix(0.4, 0.68, level)) {
        return vec3(0.0);
    }
    vec2 spot = vec2(0.2 + 0.6 * starHash(id * 1.7 + 3.1), 0.2 + 0.6 * starHash(id * 2.3 + 7.7));
    float radius = mix(0.022, 0.05, level) * (0.6 + 0.8 * starHash(id * 3.1 + 1.3));
    vec2 off = (local - spot) * cell;
    float twinkle = 0.65 + 0.35 * sin(seconds * (0.8 + 1.6 * pick) + pick * 40.0);
    float glow = exp(-dot(off, off) / (radius * radius) * 2.5) * twinkle;
    vec3 tint = mix(vec3(0.62, 0.95, 0.9), vec3(0.85, 0.8, 1.0), starHash(id * 4.7 + 9.1));
    return tint * glow * mix(1.8, 1.1, level);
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

    vec3 color = vec3(0.004, 0.016, 0.022) + textureProj(Sampler0, texProj0).rgb * COLORS[0] * 0.9;
    for (int i = 0; i < PORTAL_LAYERS; i++) {
        float layer = float(i + 1);
        float depth = 0.05 + LUCEAT_DEPTH * DEEPEST * (1.0 - float(i) / float(PORTAL_LAYERS - 1));
        vec3 hit = world + ray * (depth / facing);
        vec2 plane = axis.y > 0.5 ? hit.xz : (axis.x > 0.5 ? hit.zy : hit.xy);
        color += texture(Sampler1, layerCoord(layer, plane * WORLD_SCALE, seconds)).rgb * COLORS[i] * 1.25;
    }
    for (int k = 0; k < STAR_LAYERS; k++) {
        float level = float(k) / float(STAR_LAYERS - 1);
        float depth = 0.1 + LUCEAT_DEPTH * DEEPEST * 1.4 * pow(level, 1.3);
        vec3 hit = world + ray * (depth / facing);
        vec2 plane = axis.y > 0.5 ? hit.xz : (axis.x > 0.5 ? hit.zy : hit.xy);
        color += starLayer(plane, level, seconds, float(k));
    }
    fragColor = apply_fog(vec4(color, 1.0), sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
