#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:globals.glsl>

layout(std140) uniform LuceatCloud {
    vec4 CloudSun;
    vec4 CloudCam;
    vec4 CloudMisc;
    vec4 CloudRain;
};

uniform sampler2D LuceatNoise;

in vec3 rel;
flat in vec4 cloudTint;
flat in vec2 camera;
flat in float slabBase;
flat in int keepFaces;

#ifndef LUCEAT_CUT
#define LUCEAT_CUT 0.0
#endif
#ifndef LUCEAT_DEPTH
#define LUCEAT_DEPTH 40.0
#endif
#ifndef LUCEAT_LIFT
#define LUCEAT_LIFT 0.0
#endif
#ifndef LUCEAT_ALPHA
#define LUCEAT_ALPHA 1.0
#endif
#ifndef LUCEAT_DARK
#define LUCEAT_DARK 1.0
#endif
#ifndef LUCEAT_FORM
#define LUCEAT_FORM 0
#endif
#ifndef LUCEAT_FLAT
#define LUCEAT_FLAT 0.0
#endif
#ifndef LUCEAT_ERODE
#define LUCEAT_ERODE 0.6
#endif
#ifndef LUCEAT_STEPS
#define LUCEAT_STEPS 20
#endif
#ifndef LUCEAT_TAPS
#define LUCEAT_TAPS 3
#endif
#ifndef LUCEAT_DETAIL
#define LUCEAT_DETAIL 1
#endif
#ifndef LUCEAT_ZZERO
#define LUCEAT_ZZERO 0
#endif

const float DEPTH = LUCEAT_DEPTH;
const float SLAB = LUCEAT_DEPTH * 1.3;
const float SIGMA = 0.12;
const float EDGE = mix(0.3, 0.55, LUCEAT_FLAT);
const float RANGE = 3600.0;
const float SOFTEN = LUCEAT_FORM == 3 ? 0.55 : 1.0;
const float CURTAIN = 110.0;
const float HAZE = mix(2400.0, 650.0, LUCEAT_FLAT);

out vec4 fragColor;

float footprint = 0.0;
float curtain = 0.0;

vec4 tex(vec2 xz, float n) {
    vec4 raw = texture(LuceatNoise, xz * (n / 720.0));
    return mix(raw, vec4(0.46, 0.51, 0.52, 0.50), smoothstep(1.5, 5.0, footprint * n * 0.7111));
}

float coverage(vec2 xz) {
    vec2 drift = vec2(0.6, -0.4) * CloudRain.z;
#if LUCEAT_FORM == 1
    return 0.6 * tex(xz, 2.0).r + 0.4 * tex(xz + vec2(17.0, 5.0) + drift, 5.0).r;
#elif LUCEAT_FORM == 2
    float broad = 0.6 * tex(xz, 1.0).r + 0.4 * tex(xz + vec2(17.0, 41.0) + drift, 2.0).r;
    vec2 q = xz + 7.0 * (vec2(tex(xz + vec2(3.0, 9.0), 2.0).r, tex(xz + vec2(9.0, 3.0), 2.0).r) - 0.5) * 2.0;
    float puffs = 0.55 * tex(vec2(q.x * 3.0, q.y * 8.0), 1.0).r + 0.45 * tex(vec2(q.x * 7.0, q.y * 11.0) + 5.0, 1.0).r;
    return broad * (0.25 + 0.95 * puffs);
#elif LUCEAT_FORM == 3
    return 0.72 * tex(xz, 1.0).r + 0.28 * tex(xz + vec2(9.0, 23.0) + drift, 2.0).r;
#elif LUCEAT_FORM == 4
    float broad = tex(vec2(xz.x, xz.y * 3.0), 1.0).r;
    float mid = tex(vec2(xz.x * 2.0, xz.y * 6.0) + 4.0, 1.0).r;
    float fibre = tex(vec2(xz.x * 3.0, xz.y * 20.0) + 9.0, 1.0).a;
    return 0.5 * broad + 0.28 * mid + 0.22 * fibre;
#else
    vec4 a = tex(xz, 1.0);
    vec2 q = xz + 16.0 * (a.rg - 0.5);
    return 0.45 * a.r + 0.4 * tex(q + 17.0 + drift, 2.0).r + 0.15 * tex(q + 3.0 - drift.yx, 4.0).r;
#endif
}

float cutoff() {
    float base = LUCEAT_CUT > 0.0 ? LUCEAT_CUT : 0.40;
    return mix(base, -0.25, LUCEAT_FLAT);
}

struct Column {
    float cover;
    float amount;
    float base;
    float top;
};

Column column(vec2 xz) {
    Column k;
    k.cover = coverage(xz);
    k.amount = smoothstep(cutoff(), cutoff() + EDGE, k.cover);
    vec2 slow = tex(xz, 1.0).gb;
    float grow = mix(mix(0.35, 1.0, smoothstep(0.2, 0.8, slow.x)), 1.0, LUCEAT_FLAT);
    k.base = DEPTH * (0.1 + (slow.y - 0.5) * 0.3 * (1.0 - 0.7 * LUCEAT_FLAT));
    k.top = k.base + DEPTH * grow * (0.25 + 0.75 * pow(k.amount, 0.75));
    return k;
}

float lite(vec2 xz, float height, Column k) {
    float cover = 0.6 * tex(xz, 1.0).r + 0.4 * tex(xz + vec2(17.0, 5.0) + vec2(0.6, -0.4) * CloudRain.z, 2.0).r;
    float amount = smoothstep(cutoff(), cutoff() + EDGE, cover);
    float h = (height - k.base) / max(k.top - k.base, 1.0);
    return amount * smoothstep(-0.1, 0.15, h) * (1.0 - smoothstep(0.7, 1.4, h));
}

float density(vec2 xz, float height, Column k, float wide, float fine, float soft) {
    float amount = k.amount;
#if LUCEAT_FORM == 3
    float relative = (height - k.base) / max(k.top - k.base, 1.0);
    float lowered = cutoff() - 0.24 * smoothstep(0.62, 0.9, relative);
    amount = smoothstep(lowered, lowered + EDGE, k.cover);
#endif
    if (height < k.base) {
        float below = k.base - height;
        if (curtain <= 0.0 || below > CURTAIN || amount <= 0.0) {
            return 0.0;
        }
        float streak = 0.55 + 0.9 * tex(xz, 6.0).a;
        return curtain * smoothstep(0.05, 0.4, amount) * (1.0 - smoothstep(0.25 * CURTAIN, CURTAIN, below)) * smoothstep(0.0, 6.0, below) * streak * 0.5;
    }
    if (amount <= 0.0 || height > k.top) {
        return 0.0;
    }
    float h = (height - k.base) / max(k.top - k.base, 1.0);
    float profile = smoothstep(0.0, 0.14, h) * (1.0 - smoothstep(0.5, 1.0, h));
#if LUCEAT_FORM == 3
    profile = max(profile, smoothstep(0.5, 0.7, h) * (1.0 - smoothstep(0.86, 1.0, h)) * 0.85);
#endif
    float d = profile * amount;
    if (d <= 0.0) {
        return 0.0;
    }
    vec2 warp = xz + 14.0 * (tex(xz + vec2(31.0, 7.0), 1.0).rg - 0.5);
    vec2 s = warp + vec2(0.8, 0.5) * height + vec2(0.3, -0.2) * CloudRain.z;
    float billow = 0.42 * tex(s, 1.0).g + 0.3 * tex(s + vec2(53.0, 17.0), 2.0).g;
    billow += 0.28 * (wide > 0.0 ? mix(0.5, tex(s + vec2(11.0, 29.0), 2.0).b, wide) : 0.5);
    d -= (1.0 - billow) * LUCEAT_ERODE * (0.45 + 0.55 * h) * (1.0 - LUCEAT_FLAT * 0.5) * soft;
    if (LUCEAT_DETAIL == 1 && fine > 0.0) {
        d -= (1.0 - tex(s + vec2(7.0, 29.0), 1.0).a) * 0.42 * LUCEAT_ERODE * soft * fine;
    }
    return clamp(d * 2.3, 0.0, 1.0);
}

float wake(inout vec3 p, vec3 axis, float speed, float amount, float time) {
    float along = dot(p, -axis);
    float trail = 34.0 + speed * 1.6;
    if (along < -8.0 || along > trail) {
        return 0.0;
    }
    float behind = smoothstep(-8.0, 4.0, along) * (1.0 - smoothstep(0.3 * trail, trail, along));
    vec3 side = p + axis * along;
    float radius = 6.0 + max(along, 0.0) * 0.14;
    float sideSq = dot(side, side);
    if (sideSq > 9.0 * radius * radius) {
        return 0.0;
    }
    float core = exp(-sideSq / (radius * radius)) * behind * amount;
    float away = max(sqrt(sideSq), 0.001);
    float angle = core * 1.3 * sin(along * 0.07 - time * 2.2);
    vec3 turn = cross(axis, side / away);
    p += (side / away) * (core * radius * 0.9) + turn * (sin(angle) * radius * 0.8);
    p.y -= core * radius * (0.55 * axis.y + 0.45 * sin(along * 0.05 - time * 1.7));
    return core;
}

void main() {
    if (keepFaces == 0x7fffffff) {
        discard;
    }
    vec3 dir = normalize(rel);
    float base = slabBase + LUCEAT_LIFT;
    float invY = abs(dir.y) > 0.0005 ? 1.0 / dir.y : (dir.y >= 0.0 ? 2000.0 : -2000.0);
    float aboveSlab = smoothstep(0.0, 24.0, -(base + SLAB));
    curtain = CloudRain.x * aboveSlab;
    float tLow = (curtain > 0.0 ? base - CURTAIN : base) * invY;
    float tHigh = (base + SLAB) * invY;
    float tMin = max(min(tLow, tHigh), 0.0);
    float tMax = max(tLow, tHigh);
    if (tMax <= 0.0) {
        discard;
    }
    tMax = min(tMax, min(tMin + RANGE, RANGE));
    if (tMax <= tMin || tMin > 3300.0) {
        discard;
    }

    float pixel = 2.0 / (ProjMat[1][1] * ScreenSize.y);

    vec3 sun = CloudSun.xyz;
    float sunLength = length(sun);
    vec3 light = sunLength > 0.1 ? sun / sunLength : vec3(0.30, 0.86, 0.41);
    bool night = CloudSun.y < -0.06;
    if (night) {
        light = -light;
    }
    float warm = night ? 0.0 : (1.0 - smoothstep(0.05, 0.4, light.y)) * smoothstep(-0.12, 0.04, light.y);
    float mu = max(dot(dir, light), 0.0);
    float g1 = 0.62;
    float g2 = -0.25;
    float phase = 0.55 * (1.0 - g1 * g1) / pow(1.0 + g1 * g1 - 2.0 * g1 * mu, 1.5) * 0.25 + 0.45 * (1.0 - g2 * g2) / pow(1.0 + g2 * g2 - 2.0 * g2 * mu, 1.5) * 0.25;
    float silver = 0.78 + 1.35 * phase;

    vec3 lit = cloudTint.rgb * 1.18 * mix(vec3(1.0), vec3(1.0, 0.74, 0.5), warm * 0.85) * (1.0 - 0.07 * warm) * silver;
    vec3 sky = mix(FogColor.rgb, vec3(0.52, 0.66, 0.98), 0.45 * (1.0 - 0.8 * LUCEAT_FLAT) * (1.0 - 0.75 * warm));
    vec3 shade = cloudTint.rgb * sky * 0.8 * mix(vec3(1.0), vec3(0.78, 0.72, 1.05), warm * 0.55);

    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))) + CloudCam.y);
    float span = tMax - tMin;
    float budget = float(LUCEAT_STEPS) * clamp(SLAB / 70.0, 1.0, 1.6) * mix(1.0, 0.5, smoothstep(300.0, 2400.0, tMin));
    int steps = int(clamp(span / (LUCEAT_FLAT > 0.3 ? 5.0 : 9.0), LUCEAT_FLAT > 0.3 ? 6.0 : 4.0, max(budget, LUCEAT_FLAT > 0.3 ? 6.0 : 4.0)));
    float transmittance = 1.0;
    vec3 accum = vec3(0.0);
    float first = -1.0;
    float moveSpeed = length(CloudMisc.xyz);
    float wakeAmount = CloudMisc.w;
    vec3 moveAxis = CloudMisc.xyz / max(moveSpeed, 0.001);
    float wakeReach = 40.0 + moveSpeed * 1.6;
    for (int i = 0; i < steps; i++) {
        float u = (float(i) + jitter) / float(steps);
        float t = tMin + span * pow(u, 1.7);
        float stride = min(span * 1.7 * pow(u, 0.7) / float(steps), 18.0 + t * 0.02) + 0.25;
        float measure = max(t * pixel, stride * 0.6);
        footprint = measure;
        float wide = 1.0 - smoothstep(5.0, 9.0, measure);
        float fine = 1.0 - smoothstep(1.6, 2.6, measure);
        float soft = (1.0 - smoothstep(5.0, 22.0, measure)) * SOFTEN;
        vec3 p = dir * t;
        float cut = 0.0;
        if (wakeAmount > 0.001 && t < wakeReach) {
            cut = wake(p, moveAxis, moveSpeed, wakeAmount, CloudCam.w);
        }
        vec2 xz = camera + p.xz;
        float height = p.y - base;
        Column k = column(xz);
        float d = density(xz, height, k, wide, fine, soft) * (1.0 - 0.6 * cut);
        if (d > 0.01) {
            float spare = smoothstep(6.0, 10.0, measure);
            float od = 0.0;
            if (spare < 1.0) {
                for (int j = 1; j <= LUCEAT_TAPS; j++) {
                    float reachJ = 5.0 * float(j) * float(j);
                    vec3 q = p + light * reachJ;
                    od += lite(camera + q.xz, q.y - base, k) * reachJ * 1.6;
                }
            }
            if (spare > 0.0) {
                float reachAll = 2.5 * float(LUCEAT_TAPS * (LUCEAT_TAPS + 1) * (2 * LUCEAT_TAPS + 1)) / 3.0;
                vec3 q = p + light * 5.0;
                od = mix(od, lite(camera + q.xz, q.y - base, k) * reachAll * 1.6, spare);
            }
            float beer = exp(-od * SIGMA * 0.5);
            float shadow = 0.06 + 0.94 * (0.72 * beer + 0.28 * sqrt(beer));
            float far = smoothstep(250.0, 1800.0, t);
            shadow = mix(shadow, max(shadow, 0.8), far);
            float h = clamp((height - k.base) / max(k.top - k.base, 1.0), 0.0, 1.0);
            float under = mix(mix(0.66, 1.0, smoothstep(0.0, 0.5, h)), 1.0, far);
            vec3 colour = mix(shade, lit, shadow) * under * (0.92 + 0.16 * k.cover);
            if (height < k.base) {
                colour = mix(colour, vec3(dot(colour, vec3(0.333))) * mix(mix(vec3(0.92, 0.97, 1.05), vec3(1.08, 0.95, 0.95), warm), vec3(1.1), CloudRain.y), 0.55);
            }
            float absorbed = 1.0 - exp(-d * SIGMA * stride);
            accum += transmittance * absorbed * colour;
            transmittance *= 1.0 - absorbed;
            if (first < 0.0) {
                first = t;
            }
            if (transmittance < 0.03) {
                break;
            }
        }
    }

    float alpha = (1.0 - transmittance) * clamp(cloudTint.a * 1.25, 0.0, 1.0) * LUCEAT_ALPHA;
    if (alpha <= 0.002 || first < 0.0) {
        discard;
    }
    vec3 colour = accum / max(1.0 - transmittance, 0.0001);
    float haze = 1.0 - exp(-first / HAZE);
    colour = mix(colour, FogColor.rgb, 0.9 * haze);
    alpha *= 1.0 - smoothstep(0.3, 0.8, haze);
    fragColor = vec4(colour * LUCEAT_DARK, min(alpha, 1.0));

    vec4 clip = ProjMat * ModelViewMat * vec4(dir * first, 1.0);
    float ndc = clip.z / clip.w;
    gl_FragDepth = clamp(LUCEAT_ZZERO == 1 ? ndc : ndc * 0.5 + 0.5, 0.0, 1.0);
}
