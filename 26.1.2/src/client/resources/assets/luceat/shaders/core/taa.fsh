#version 330

uniform sampler2D CurrentSampler;
uniform sampler2D DepthSampler;
uniform sampler2D HistorySampler;

layout(std140) uniform TaaData {
    mat4 InvViewProj;
    mat4 PrevViewProj;
    vec4 CameraDelta;
    vec4 Jitter;
    vec4 Params;
    vec4 Size;
};

in vec2 texCoord;

out vec4 fragColor;

vec3 toYcc(vec3 c) {
    return vec3(dot(c, vec3(0.25, 0.5, 0.25)), dot(c, vec3(0.5, 0.0, -0.5)), dot(c, vec3(-0.25, 0.5, -0.25)));
}

vec3 fromYcc(vec3 c) {
    return vec3(c.x + c.y - c.z, c.x + c.z, c.x - c.y - c.z);
}

vec3 historyAt(vec2 uv) {
    vec2 samplePos = uv * Size.zw;
    vec2 base = floor(samplePos - 0.5) + 0.5;
    vec2 f = samplePos - base;
    vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f));
    vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
    vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f));
    vec2 w3 = f * f * (-0.5 + 0.5 * f);
    vec2 w12 = w1 + w2;
    vec2 mid = (base + w2 / w12) * Size.xy;
    vec2 lo = (base - 1.0) * Size.xy;
    vec2 hi = (base + 2.0) * Size.xy;
    vec3 sum = texture(HistorySampler, mid).rgb * (w12.x * w12.y)
        + texture(HistorySampler, vec2(lo.x, mid.y)).rgb * (w0.x * w12.y)
        + texture(HistorySampler, vec2(hi.x, mid.y)).rgb * (w3.x * w12.y)
        + texture(HistorySampler, vec2(mid.x, lo.y)).rgb * (w12.x * w0.y)
        + texture(HistorySampler, vec2(mid.x, hi.y)).rgb * (w12.x * w3.y);
    float total = w12.x * w12.y + (w0.x + w3.x) * w12.y + w12.x * (w0.y + w3.y);
    return sum / total;
}

#ifdef LUCEAT_PRESENT

void main() {
    vec3 centre = texture(CurrentSampler, texCoord).rgb;
#if LUCEAT_QUALITY > 0
    vec2 px = Size.xy;
    vec3 a = texture(CurrentSampler, texCoord + vec2(px.x, 0.0)).rgb;
    vec3 b = texture(CurrentSampler, texCoord - vec2(px.x, 0.0)).rgb;
    vec3 c = texture(CurrentSampler, texCoord + vec2(0.0, px.y)).rgb;
    vec3 d = texture(CurrentSampler, texCoord - vec2(0.0, px.y)).rgb;
    vec3 lo = min(centre, min(min(a, b), min(c, d)));
    vec3 hi = max(centre, max(max(a, b), max(c, d)));
    vec3 soft = (a + b + c + d) * 0.25;
    centre = clamp(centre + (centre - soft) * Params.x, lo, hi);
#endif
    fragColor = vec4(centre, 1.0);
}

#else

void main() {
    vec2 px = Size.xy;
    vec2 jitterPx = Jitter.xy * 0.5 * Size.zw;
    float depth = texture(DepthSampler, texCoord + Jitter.xy * 0.5).r;
    float ndcDepth = Params.w > 0.5 ? depth : depth * 2.0 - 1.0;
    vec4 rel = InvViewProj * vec4(texCoord * 2.0 - 1.0, ndcDepth, 1.0);
    vec3 point = rel.xyz / rel.w;
    bool sky = depth >= 0.99999;
    bool handheld = length(point) < 0.9;

    vec2 prevUv = texCoord;
    vec2 shift = jitterPx;
    if (handheld) {
        shift = vec2(0.0);
    } else {
        vec4 prevClip = PrevViewProj * vec4(sky ? point : point + CameraDelta.xyz, 1.0);
        prevUv = (prevClip.xy / prevClip.w) * 0.5 + 0.5;
    }

    vec2 q = texCoord * Size.zw + shift;
    vec2 base = floor(q);
    vec3 cur;
    vec3 lo;
    vec3 hi;
#if LUCEAT_QUALITY > 0
    vec3 sum = vec3(0.0);
    vec3 sq = vec3(0.0);
    vec3 acc = vec3(0.0);
    float weights = 0.0;
    lo = vec3(1.0e4);
    hi = vec3(-1.0e4);
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 tap = base + vec2(float(i), float(j)) + 0.5;
            vec3 n = toYcc(texture(CurrentSampler, tap * px).rgb);
            vec2 d = tap - q;
            float w = exp(-9.0 * dot(d, d));
            acc += n * w;
            weights += w;
            sum += n;
            sq += n * n;
            lo = min(lo, n);
            hi = max(hi, n);
        }
    }
    cur = acc / weights;
    vec3 mean = sum / 9.0;
    vec3 sigma = sqrt(max(sq / 9.0 - mean * mean, 0.0));
    lo = max(lo, mean - sigma * 1.4);
    hi = min(hi, mean + sigma * 1.4);
#else
    cur = toYcc(texture(CurrentSampler, q * px).rgb);
    vec2 centre = (base + 0.5) * px;
    vec3 n0 = toYcc(texture(CurrentSampler, centre).rgb);
    vec3 n1 = toYcc(texture(CurrentSampler, centre + vec2(px.x, 0.0)).rgb);
    vec3 n2 = toYcc(texture(CurrentSampler, centre - vec2(px.x, 0.0)).rgb);
    vec3 n3 = toYcc(texture(CurrentSampler, centre + vec2(0.0, px.y)).rgb);
    vec3 n4 = toYcc(texture(CurrentSampler, centre - vec2(0.0, px.y)).rgb);
    lo = min(n0, min(min(n1, n2), min(n3, n4)));
    hi = max(n0, max(max(n1, n2), max(n3, n4)));
#endif
    lo = min(lo, cur);
    hi = max(hi, cur);

    vec3 history = toYcc(historyAt(prevUv));
    history = clamp(history, lo, hi);

    float speed = length((prevUv - texCoord) * Size.zw);
    float blend = mix(CameraDelta.w, 0.55, clamp(speed / 2.0, 0.0, 1.0));
    bool outside = any(lessThan(prevUv, vec2(0.0))) || any(greaterThan(prevUv, vec2(1.0)));
    if (outside || Params.z < 0.5) {
        blend = 1.0;
    }
    fragColor = vec4(fromYcc(mix(history, cur, blend)), 1.0);
}

#endif
