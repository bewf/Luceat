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
uniform sampler2D InSampler;

#ifdef LUCEAT_COMPOSITE
uniform sampler2D RaySampler;
#else
uniform sampler3D u_LuceatSunVolume;
uniform sampler2D u_LuceatSunMap;
uniform vec4 u_LuceatSunMapU;
uniform vec4 u_LuceatSunMapV;
uniform vec4 u_LuceatSunMapS;
uniform vec2 u_LuceatSunMapMid;
#endif

layout(std140) uniform GodRayData {
    mat4 InvViewProj;
    vec4 Sun;
    vec4 Shift;
    vec4 Colour;
    vec4 Params;
    vec4 Water;
    vec4 Air;
    vec4 Limit;
    vec4 Inside;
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
    // under a roof whatever shows through a window is already bright, only the dark should glow
    float dim = 1.0 - dot(base.rgb, vec3(0.299, 0.587, 0.114));
    vec3 keep = mix(1.0 - 0.7 * base.rgb, vec3(dim * dim), Inside.w);
    fragColor = vec4(base.rgb + shaft * keep, base.a);
}

#else

vec3 coarseSunAt(vec3 p) {
    vec3 span = vec3(textureSize(u_LuceatSunVolume, 0));
    vec3 rel = p + Shift.xyz;
    vec3 edge = min(rel, span - rel);
    float inside = smoothstep(0.0, 6.0, min(edge.x, min(edge.y, edge.z)));
    if (inside <= 0.0) {
        return vec3(1.0);
    }
    return mix(vec3(1.0), textureLod(u_LuceatSunVolume, rel / span, 0.0).rgb, inside);
}

// share of the sun at p going by the sharp map, or -1 outside it
float mapAt(vec3 p) {
    vec3 q = p + Inside.xyz;
    vec2 at = (vec2(dot(q, u_LuceatSunMapU.xyz), dot(q, u_LuceatSunMapV.xyz)) - u_LuceatSunMapMid) / (2.0 * u_LuceatSunMapU.w) + 0.5;
    float deep = dot(q, u_LuceatSunMapS.xyz);
    if (u_LuceatSunMapS.w < 0.5 || any(lessThan(at, vec2(0.0))) || any(greaterThanEqual(at, vec2(1.0))) || abs(deep) >= u_LuceatSunMapV.w) {
        return -1.0;
    }
    float depth = (u_LuceatSunMapV.w - deep) / (2.0 * u_LuceatSunMapV.w);
    vec4 texel = texelFetch(u_LuceatSunMap, ivec2(at * vec2(textureSize(u_LuceatSunMap, 0))), 0);
    if (depth > texel.r + texel.g / 255.0 + 0.001) {
        return 0.0;
    }
    return depth > texel.b + 0.006 ? texel.a : 1.0;
}

vec3 sunAt(vec3 p) {
    vec3 coarse = coarseSunAt(p);
    float sharp = mapAt(p);
    if (sharp < 0.0) {
        return coarse;
    }
    // only the coarse volume knows the colour of stained glass
    float strongest = max(coarse.r, max(coarse.g, coarse.b));
    return (strongest > 0.05 ? coarse / strongest : vec3(1.0)) * sharp;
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

float streak(float turn, float count, float seed) {
    float at = turn * count;
    float i = floor(at);
    float f = fract(at);
    float a = fract(sin((mod(i, count) + seed) * 91.7) * 43758.5453);
    float b = fract(sin((mod(i + 1.0, count) + seed) * 91.7) * 43758.5453);
    return mix(a, b, f * f * (3.0 - 2.0 * f));
}

// a few shafts fanning out from the sun, cut off by whatever stands between it and this pixel
float beams(float dither) {
    vec2 size = vec2(textureSize(DepthSampler, 0));
    vec2 away = (texCoord - Limit.yz) * vec2(size.x / size.y, 1.0);
    float far = length(away);
    float fall = exp(-far * 2.6) * smoothstep(0.02, 0.12, far);
    if (fall < 0.01) {
        return 0.0;
    }
    float open = 0.0;
    for (int i = 0; i < 16; i++) {
        vec2 at = mix(texCoord, Limit.yz, (float(i) + dither) / 16.0);
        open += clamp(at, 0.0, 1.0) == at ? step(0.99999, textureLod(DepthSampler, at, 0.0).r) : 1.0;
    }
    open /= 16.0;
    float turn = atan(away.y, away.x) / 6.2831853;
    float fan = streak(turn + Shift.w / 512.0, 17.0, 3.0) * 0.65 + streak(turn - Shift.w / 1024.0, 41.0, 11.0) * 0.35;
    // the sun is overhead of whoever is looking, so most shafts come down from it
    float down = mix(0.3, 1.0, smoothstep(0.55, -0.35, away.y / far));
    return open * open * smoothstep(0.42, 0.82, fan) * fall * down;
}

// daylight falling in through an opening, whichever side of the sky the sun is on
vec3 spill(float dither) {
    vec2 size = vec2(textureSize(DepthSampler, 0));
    float slant = (fract(dither * 7.31) - 0.5) * 0.18 * size.y / size.x;
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 16; i++) {
        float k = (float(i) + dither) / 16.0;
        vec2 at = texCoord + vec2(slant, 0.3) * k;
        if (at == clamp(at, 0.0, 1.0) && textureLod(DepthSampler, at, 0.0).r >= 0.99999) {
            sum += textureLod(InSampler, at, 0.0).rgb * (1.0 - k);
        }
    }
    return sum * 0.044;
}

void main() {
    vec3 dir;
    float len = reachAt(texCoord, dir);
    bool wet = Params.y > 0.5;
    if (wet) {
        len = min(len, 32.0);
    }
    float seenAt = len / REACH;
    if (!wet) {
        len = min(len, mix(REACH, 24.0, Inside.w));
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
    vec3 scattered = lit * amount;
    if (!wet) {
        // under a roof a beam is as bright as the stretch of lit air along the ray, so it stands out
        scattered = mix(scattered, vec3(1.0) - exp(-lit * len * 0.5), Inside.w);
    }
    vec3 ray = scattered * (phase * Colour.w);
    float top = max(ray.r, max(ray.g, ray.b));
    // facing the sun the sum runs far past white, so it eases into a ceiling instead
    float ceiling = Limit.x * mix(1.0, 0.65, smoothstep(0.75, 0.97, toward));
    float knee = 0.6 * ceiling;
    if (top > knee) {
        float over = ceiling - knee;
        ray *= (knee + over * (1.0 - exp((knee - top) / over))) / top;
    }
    if (Limit.w > 0.0) {
        ray += vec3(Limit.w * beams(dither));
    }
    ray *= tint * mix(vec3(1.0), vec3(1.0, 0.92, 0.8), Inside.w);
    if (!wet && Inside.w > 0.0) {
        ray += spill(dither) * Inside.w;
    }
    fragColor = vec4(ray, seenAt);
}

#endif

#endif
