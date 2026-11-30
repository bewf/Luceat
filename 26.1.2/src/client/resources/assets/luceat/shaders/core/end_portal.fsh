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

vec2 layerCoord(float layer, vec2 base) {
    vec2 shifted = base + vec2(17.0 / layer, (2.0 + layer / 1.5) * (GameTime * 1.5));
    mat2 rotate = mat2_rotate_z(radians((layer * layer * 4321.0 + layer * 9.0) * 2.0));
    mat2 scale = mat2((4.5 - layer / 4.0) * 2.0);
    return scale * rotate * shifted;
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

    vec3 color = textureProj(Sampler0, texProj0).rgb * COLORS[0];
    for (int i = 0; i < PORTAL_LAYERS; i++) {
        float layer = float(i + 1);
        // the finest layers sit deepest, so they shift the most as the view changes
        float depth = 0.05 + LUCEAT_DEPTH * DEEPEST * (1.0 - float(i) / float(PORTAL_LAYERS - 1));
        vec3 hit = world + ray * (depth / facing);
        vec2 plane = axis.y > 0.5 ? hit.xz : (axis.x > 0.5 ? hit.zy : hit.xy);
        color += texture(Sampler1, layerCoord(layer, plane * WORLD_SCALE)).rgb * COLORS[i];
    }
    fragColor = apply_fog(vec4(color, 1.0), sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
