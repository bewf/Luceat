#version 330

#ifdef LUCEAT_COPY

uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    fragColor = texture(InSampler, texCoord);
}

#else

uniform sampler2D DepthSampler;

#ifdef LUCEAT_COMPOSITE
uniform sampler2D InSampler;
uniform sampler2D RaySampler;
#else
uniform sampler3D u_LuceatSunVolume;
#endif

layout(std140) uniform GodRayData {
    mat4 InvViewProj;
    vec4 Sun;
    vec4 Shift;
    vec4 Colour;
    vec4 Params;
    vec4 Water;
    vec4 Air;
};

in vec2 texCoord;

out vec4 fragColor;

const float REACH = 44.0;
const vec3 VIOLET = vec3(0.70, 0.55, 1.0);

float reachAt(vec2 uv, out vec3 dir) {
    float depth = texture(DepthSampler, uv).r;
    float ndc = Params.x > 0.5 ? depth : depth * 2.0 - 1.0;
    vec4 rel = InvViewProj * vec4(uv * 2.0 - 1.0, ndc, 1.0);
    vec3 point = rel.xyz / rel.w;
    float dist = max(length(point), 0.0001);
    dir = point / dist;
    return depth >= 0.99999 ? REACH : min(dist, REACH);
}

#ifdef LUCEAT_COMPOSITE

vec3 scatter(vec3 cell) {
    vec3 p = fract(mod(cell, 128.0) * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

float dust(vec3 dir, float far) {
    float turn = Shift.w * 6.2831853 / 1024.0;
    vec3 drift = Shift.w * vec3(0.125, -0.125, 0.125);
    vec3 eye = Water.xyz + drift;
    float glow = 0.0;
    for (int k = 0; k < 4; k++) {
        float depth = 1.8 + 1.7 * float(k);
        if (depth > far) {
            break;
        }
        vec3 cell = floor(eye + dir * depth);
        vec3 seed = scatter(cell);
        if (seed.x > 0.3) {
            continue;
        }
        vec3 rel = cell + 0.3 + 0.4 * fract(seed * 17.0) + 0.12 * sin(turn * 90.0 + seed.zxy * 6.2831853) - eye;
        float t = dot(rel, dir);
        float radius = 0.0024 * t;
        float spot = smoothstep(radius, radius * 0.3, length(rel - dir * t)) * smoothstep(0.8, 0.3, abs(t - depth));
        float twinkle = 0.6 + 0.4 * sin(turn * floor(200.0 + seed.y * 300.0) + seed.z * 6.2831853);
        glow += spot * twinkle * step(t, far);
    }
    return glow;
}

void main() {
    vec3 dir;
    float here = reachAt(texCoord, dir) / REACH;
    ivec2 size = textureSize(RaySampler, 0);
    vec2 at = texCoord * vec2(size) - 0.5;
    ivec2 middle = ivec2(floor(at + 0.5));
    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            ivec2 tap = clamp(middle + ivec2(i, j), ivec2(0), size - 1);
            vec4 ray = texelFetch(RaySampler, tap, 0);
            vec2 away = vec2(middle + ivec2(i, j)) - at;
            float weight = exp(-dot(away, away) * 0.9) / (0.01 + abs(ray.a - here));
            sum += ray.rgb * weight;
            total += weight;
        }
    }
    vec4 base = texture(InSampler, texCoord);
    vec3 shaft = sum / total;
    if (Water.w > 0.0 && texture(DepthSampler, texCoord).r < 0.99999) {
        shaft *= 1.0 + 5.0 * Water.w * dust(dir, here * REACH);
    }
    fragColor = vec4(base.rgb + shaft * (1.0 - 0.7 * base.rgb), base.a);
}

#else

vec3 sunAt(vec3 p) {
    vec3 span = vec3(textureSize(u_LuceatSunVolume, 0));
    vec3 rel = p + Shift.xyz;
    vec3 edge = min(rel, span - rel);
    float inside = smoothstep(0.0, 6.0, min(edge.x, min(edge.y, edge.z)));
    if (inside <= 0.0) {
        return vec3(1.0);
    }
    return mix(vec3(1.0), textureLod(u_LuceatSunVolume, rel / span, 0.0).rgb, inside);
}

float cell(vec2 p) {
    p = mod(p, 64.0);
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

float ripple(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(cell(i), cell(i + vec2(1.0, 0.0)), f.x), mix(cell(i + vec2(0.0, 1.0)), cell(i + vec2(1.0, 1.0)), f.x), f.y);
}

float shimmer(vec3 p) {
    vec2 slide = Sun.xz / max(Sun.y, 0.35);
    vec2 uv = Water.xz + p.xz - slide * (Water.y + p.y);
    float a = ripple(uv * 0.5 + Shift.w * 0.0625);
    float b = ripple(uv - Shift.w * 0.125);
    return smoothstep(0.2, 0.55, a * b);
}

void main() {
    vec3 dir;
    float len = reachAt(texCoord, dir);
    bool wet = Params.y > 0.5;
    if (wet) {
        len = min(len, 32.0);
    }
    float dither = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))) + Params.z);
    int steps = int(Params.w);
    vec3 sum = vec3(0.0);
    float weights = 0.0;
    for (int i = 0; i < steps; i++) {
        float t = len * (float(i) + dither) / float(steps);
        vec3 p = dir * t;
        vec3 seen = sunAt(p);
        if (wet) {
            seen *= 0.15 + 2.2 * shimmer(p);
        }
        float weight = exp(-t * Air.z);
        sum += seen * weight;
        weights += weight;
    }
    vec3 lit = sum / max(weights, 0.0001);
    float toward = dot(dir, Sun.xyz);
    float phase = 0.1665 / pow(1.2025 - 0.9 * toward, 1.5);
    float amount = 1.0 - exp(-len / (wet ? 10.0 : Air.y));
    vec3 tint = Colour.rgb;
    if (wet) {
        phase = 0.35 + 0.65 * max(toward, 0.0);
    } else {
        phase = max(min(phase, Sun.w), Air.x);
        tint = mix(tint, VIOLET, Air.w * smoothstep(0.97, 0.6, toward));
        if (texture(DepthSampler, texCoord).r >= 0.99999) {
            amount *= 0.35;
        }
    }
    fragColor = vec4(lit * amount * phase * tint * Colour.w, len / REACH);
}

#endif

#endif
