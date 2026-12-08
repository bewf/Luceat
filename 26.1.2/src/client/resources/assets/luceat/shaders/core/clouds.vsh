#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

layout(std140) uniform CloudInfo {
    vec4 CloudColor;
    vec3 CloudOffset;
    vec3 CellSize;
};

layout(std140) uniform LuceatCloud {
    vec4 CloudSun;
    vec4 CloudCam;
    vec4 CloudMisc;
    vec4 CloudRain;
};

uniform isamplerBuffer CloudFaces;

out vec3 rel;
flat out vec4 cloudTint;
flat out vec2 camera;
flat out float slabBase;
flat out int keepFaces;

const vec2[] corners = vec2[](vec2(-1.0, -1.0), vec2(1.0, -1.0), vec2(1.0, 1.0), vec2(-1.0, 1.0));

void main() {
    keepFaces = texelFetch(CloudFaces, 0).r;
    cloudTint = CloudColor;

    mat4 unproject = inverse(ProjMat);
    vec4 centre = unproject[2];
    vec3 bob = abs(centre.w) > 1e-8 ? transpose(mat3(ModelViewMat)) * (centre.xyz / centre.w) : vec3(0.0);
    slabBase = CloudOffset.y - bob.y;
    camera = CloudCam.xz + bob.xz;

    if (gl_VertexID > 3) {
        rel = vec3(0.0);
        gl_Position = vec4(0.0);
        return;
    }

    vec4 nearHit = unproject * vec4(corners[gl_VertexID], 0.25, 1.0);
    vec4 farHit = unproject * vec4(corners[gl_VertexID], 0.75, 1.0);
    vec3 heading = farHit.xyz / farHit.w - nearHit.xyz / nearHit.w;
    if (heading.z > 0.0) heading = -heading;
    vec3 viewPoint = heading * (-0.2 / heading.z);
    rel = transpose(mat3(ModelViewMat)) * viewPoint;
    vec4 clipPoint = ProjMat * vec4(viewPoint, 1.0);
    gl_Position = vec4(corners[gl_VertexID], clipPoint.z / clipPoint.w, 1.0);
}
