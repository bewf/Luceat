#version 330

uniform sampler2D InSampler;

#ifndef LUCEAT_COPY
layout(std140) uniform GradeData {
    vec4 Curve;
    vec4 Night;
};
#endif

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 scene = texture(InSampler, texCoord);
#ifdef LUCEAT_COPY
    fragColor = scene;
#else
    vec3 c = scene.rgb;
    float l = clamp(dot(c, vec3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
    float curved = mix(l, l * l * (3.0 - 2.0 * l), Curve.x);
    c *= mix(1.0, curved / max(l, 0.0001), smoothstep(0.02, 0.12, l));
    c.g -= max(c.g - max(c.r, c.b), 0.0) * Night.y;

    float peak = max(c.r, max(c.g, c.b));
    float low = min(c.r, min(c.g, c.b));
    float sat = (peak - low) / max(peak, 0.0001);
    float grey = dot(c, vec3(0.2126, 0.7152, 0.0722));
    c = mix(vec3(grey), c, 1.0 + Curve.y * (1.0 - sat) * smoothstep(0.02, 0.2, grey));

    float shade = 1.0 - smoothstep(0.05, 0.55, l);
    c *= vec3(1.0 - Curve.w * shade, 1.0 - 0.7 * Curve.w * shade, 1.0 + 0.4 * Curve.w * shade);
    float glow = smoothstep(0.45, 0.95, l);
    c *= vec3(1.0 + Curve.z * glow, 1.0 + 0.35 * Curve.z * glow, 1.0 - 0.6 * Curve.z * glow);

    float dark = 1.0 - smoothstep(0.0, 0.3, dot(c, vec3(0.2126, 0.7152, 0.0722)));
    c += vec3(0.45, 0.6, 1.0) * Night.x * dark;
    fragColor = vec4(clamp(c, 0.0, 1.0), scene.a);
#endif
}
