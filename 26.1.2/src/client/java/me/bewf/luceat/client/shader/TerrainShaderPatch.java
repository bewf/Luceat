package me.bewf.luceat.client.shader;

import me.bewf.luceat.Luceat;
import me.bewf.luceat.client.light.EmissionShape;
import me.bewf.luceat.client.light.EmissionAtlas;
import me.bewf.luceat.client.light.EmitterMap;
import me.bewf.luceat.client.light.LightBuffer;
import me.bewf.luceat.client.light.LightGrid;
import me.bewf.luceat.client.light.RiverMap;
import me.bewf.luceat.client.light.LightSpread;
import me.bewf.luceat.client.light.LightVolume;
import me.bewf.luceat.client.shadow.EntityShadows;
import me.bewf.luceat.client.shadow.PatternAtlas;
import me.bewf.luceat.client.shadow.ShadowCache;
import me.bewf.luceat.client.shadow.SunCache;
import me.bewf.luceat.client.shadow.ShapeMasks;
import me.bewf.luceat.client.shadow.ShadowVolume;
import me.bewf.luceat.client.shadow.Shine;

import net.minecraft.resources.Identifier;

public final class TerrainShaderPatch {
	private static final String NAMESPACE = "sodium";
	private static final String VERTEX_PATH = "blocks/block_layer_opaque.vsh";
	private static final String FRAGMENT_PATH = "blocks/block_layer_opaque.fsh";

	private static final String BLOCK_DECL = """
			layout(std140) uniform @BLOCK@ {
			    vec4 u_LuceatState;
			    vec4 u_LuceatOptions;
			    vec4 u_LuceatExtra;
			    ivec4 u_LuceatCamBlock;
			    vec4 u_LuceatCamFrac;
			    ivec4 u_LuceatVol;
			    vec4 u_LuceatMore;
			    ivec4 u_LuceatGridOrigin;
			    vec4 u_LuceatSun;
			    vec4 u_LuceatSun2;
			    ivec4 u_LuceatSunOrigin;
			    ivec4 u_LuceatBakeOrigin;
			    vec4 u_LuceatBakeParams;
			    vec4 u_LuceatView;
			    vec4 u_LuceatPosRadius[@LIGHTS@];
			    vec4 u_LuceatColor[@LIGHTS@];
			    vec4 u_LuceatWater[2];
			    vec4 u_LuceatWind;
			    vec4 u_LuceatPortal;
			    vec4 u_LuceatPortals[8];
			    vec4 u_LuceatMotes[96];
			    vec4 u_LuceatPlayer;
			};
			""";

	private static final String WAVES = """

			const vec2 LUCEAT_WAVE_DIR[5] = vec2[5](vec2(0.800, 0.600), vec2(-0.550, 0.835), vec2(0.218, -0.976), vec2(-0.929, -0.370), vec2(0.640, -0.768));
			const vec3 LUCEAT_WAVE[5] = vec3[5](
			    vec3(0.52, 0.040, 1.130973),
			    vec3(0.90, 0.028, 1.482832),
			    vec3(1.57, 0.018, 1.960354),
			    vec3(2.50, 0.005, 2.500796),
			    vec3(4.20, 0.0022, 3.198230));

			vec2 luceatWaterCoord(vec3 pos) {
			    return vec2(u_LuceatCamBlock.xz & 4095) + pos.xz + u_LuceatCamFrac.xz;
			}

			uniform sampler2D @RIVER@;
			uniform ivec2 @RIVERORIGIN@;

			vec3 luceatRiverAt(vec3 pos) {
			    vec2 rel = vec2(u_LuceatCamBlock.xz - @RIVERORIGIN@) + pos.xz + u_LuceatCamFrac.xz;
			    vec2 uv = rel / @RIVERSPAN@;
			    if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) {
			        return vec3(0.0);
			    }
			    vec3 sampled = textureLod(@RIVER@, uv, 0.0).rgb;
			    return vec3(sampled.rg * 2.0 - 1.0, sampled.b);
			}

			float luceatWaterCalm(vec3 pos) {
			    return 1.0 - 0.7 * smoothstep(40.0, 160.0, length(pos));
			}

			float luceatWaveHash(vec2 c) {
			    return fract(sin(dot(c, vec2(127.1, 311.7))) * 43758.5453);
			}

			float luceatWaveNoise(vec2 p) {
			    vec2 i = floor(p);
			    vec2 f = fract(p);
			    f = f * f * (3.0 - 2.0 * f);
			    return mix(mix(luceatWaveHash(i), luceatWaveHash(i + vec2(1.0, 0.0)), f.x),
			        mix(luceatWaveHash(i + vec2(0.0, 1.0)), luceatWaveHash(i + vec2(1.0, 1.0)), f.x), f.y);
			}

			vec2 luceatWaveWarp(vec2 p, float t) {
			    return p + 1.6 * vec2(luceatWaveNoise(p * 0.06 + t * 0.03) - 0.5, luceatWaveNoise(p * 0.06 + 19.7 - t * 0.025) - 0.5);
			}

			float luceatWaveGain(vec2 p, float t, int i) {
			    return 0.55 + 0.9 * luceatWaveNoise(p * (0.04 + 0.015 * float(i)) + float(i) * 11.3 + t * 0.02);
			}

			vec3 luceatFlowOf(vec3 river) {
			    float pull = length(river.xy);
			    return vec3(pull > 0.001 ? river.xy / pull : vec2(1.0, 0.0), smoothstep(0.05, 0.35, pull));
			}

			float luceatWaveLift(vec3 pos) {
			    vec2 base = luceatWaterCoord(pos);
			    float t = u_LuceatCamFrac.w;
			    vec3 flow = luceatFlowOf(luceatRiverAt(pos));
			    vec2 warped = luceatWaveWarp(base, t);
			    float h = 0.0;
			    for (int layer = 0; layer < (flow.z > 0.0 ? 2 : 1); layer++) {
			        float phase = fract(t * 0.3333 + 0.5 * float(layer));
			        float weight = flow.z > 0.0 ? 1.0 - abs(2.0 * phase - 1.0) : 1.0;
			        vec2 p = warped - flow.xy * (flow.z * phase * 4.5);
			        for (int i = 0; i < 3; i++) {
			            vec3 w = LUCEAT_WAVE[i];
			            h += weight * w.y * luceatWaveGain(base, t, i) * cos(w.x * dot(p, LUCEAT_WAVE_DIR[i]) + w.z * t);
			        }
			    }
			    return h * luceatWaterCalm(pos) * u_LuceatBakeParams.w;
			}

			vec2 luceatWaveGrad(vec3 pos, float footprint, vec3 river) {
			    vec2 base = luceatWaterCoord(pos);
			    float t = u_LuceatCamFrac.w;
			    vec3 flow = luceatFlowOf(river);
			    vec2 warped = luceatWaveWarp(base, t);
			    vec2 grad = vec2(0.0);
			    for (int layer = 0; layer < (flow.z > 0.0 ? 2 : 1); layer++) {
			        float phase = fract(t * 0.3333 + 0.5 * float(layer));
			        float weight = flow.z > 0.0 ? 1.0 - abs(2.0 * phase - 1.0) : 1.0;
			        vec2 p = warped - flow.xy * (flow.z * phase * 4.5);
			        for (int i = 0; i < 5; i++) {
			            vec3 w = LUCEAT_WAVE[i];
			            float fan = (float(i) - 2.0) * 0.16;
			            vec2 current = vec2(flow.x * cos(fan) - flow.y * sin(fan), flow.x * sin(fan) + flow.y * cos(fan));
			            vec2 dir = normalize(mix(LUCEAT_WAVE_DIR[i], current, flow.z * 0.85));
			            float keep = 1.0 - smoothstep(0.35, 0.9, w.x * footprint);
			            grad -= dir * (weight * w.y * luceatWaveGain(base, t, i) * w.x * sin(w.x * dot(p, dir) + w.z * t) * keep);
			        }
			    }
			    return grad * (3.0 * luceatWaterCalm(pos) * u_LuceatBakeParams.w);
			}
			""";

	private static final String VERTEX_WATER = """

			@UBO@
			@WAVES@
			uniform sampler3D @SHINE@;

			// amplitude per block, flutter, 1 when it hangs from an anchor, how much fast gusts reach it
			const vec4 LUCEAT_WIND_KIND[9] = vec4[9](
			    vec4(0.0),
			    vec4(0.170, 0.55, 0.0, 1.0),
			    vec4(0.140, 0.45, 0.0, 1.0),
			    vec4(0.090, 0.25, 0.0, 0.8),
			    vec4(0.115, 0.50, 0.0, 1.0),
			    vec4(0.040, 0.10, 0.0, 0.7),
			    vec4(0.075, 0.40, 1.0, 1.0),
			    vec4(0.028, 0.06, 1.0, 0.4),
			    vec4(0.075, 0.45, 0.0, 1.0));

			float luceatWindAt(ivec3 cell) {
			    ivec3 offset = (cell >> 4) - u_LuceatVol.xyz;
			    if (any(greaterThan(abs(offset), ivec3(u_LuceatVol.w)))) {
			        return 0.0;
			    }
			    // % on a negative int is undefined, and some cards read the wrong block
			    ivec3 m = (cell + @DIM@ * 262144) % @DIM@;
			    return texelFetch(@SHINE@, m, 0).g * 255.0;
			}

			vec3 luceatWind(vec3 position, float skyLevel) {
			    float strength = u_LuceatWind.x;
			    float distance = length(position);
			    if (strength <= 0.001 || distance > 72.0 || ((_material_params >> 1u) & 3u) != 2u) {
			        return vec3(0.0);
			    }
			    strength *= 1.0 - smoothstep(44.0, 72.0, distance);
			    vec3 world = position + u_LuceatCamFrac.xyz;
			    ivec3 lo = ivec3(floor(world - vec3(0.01)));
			    ivec3 hi = ivec3(floor(world + vec3(0.01)));
			    vec2 edge = abs(world.xz - round(world.xz));
			    bool corner = edge.x < 0.01 && edge.y < 0.01;
			    ivec3 cell = ivec3(0);
			    int code = 0;
			    for (int k = 0; k < 8; k++) {
			        bvec3 up = bvec3((k & 1) != 0, (k & 2) != 0, (k & 4) != 0);
			        if ((up.x && lo.x == hi.x) || (up.y && lo.y == hi.y) || (up.z && lo.z == hi.z)) {
			            continue;
			        }
			        ivec3 pick = u_LuceatCamBlock.xyz + ivec3(up.x ? hi.x : lo.x, up.y ? hi.y : lo.y, up.z ? hi.z : lo.z);
			        int found = int(luceatWindAt(pick) + 0.5);
			        if (found >= 16 && ((found >> 4) == 8 || !corner)) {
			            code = found;
			            cell = pick;
			            break;
			        }
			    }
			    int kind = code >> 4;
			    if (kind == 0 || kind > 8) {
			        return vec3(0.0);
			    }
			    vec4 kindData = LUCEAT_WIND_KIND[kind];
			    float within = world.y - float(cell.y - u_LuceatCamBlock.y);
			    bool hangs = kindData.z > 0.5;
			    float reach = float(code & 15) + (hangs ? 1.0 - within : within);
			    reach = clamp(reach, 0.0, 6.0);
			    float open = u_LuceatWind.y > 0.5 ? mix(0.35, 1.0, smoothstep(0.15, 0.6, skyLevel)) : 1.0;
			    vec2 field = vec2(u_LuceatCamBlock.xz & 4095) + world.xz;
			    float t = u_LuceatCamFrac.w;
			    vec2 heading = u_LuceatWind.zw;
			    vec2 turned = vec2(heading.x * -0.178 - heading.y * 0.984, heading.x * 0.984 - heading.y * 0.178);
			    vec2 dir = normalize(mix(heading, turned, smoothstep(0.55, 0.75, luceatWaveNoise(field * 0.11 + t * 0.07 + 7.0))));
			    vec2 side = vec2(-dir.y, dir.x);
			    float surge = 1.0 + 0.3 * smoothstep(0.55, 0.9, luceatWaveNoise(field * 0.045 - t * 0.05 + 31.0));
			    // gusts travel along a fixed line: turning it with the wind sweeps far coordinates
			    // through hundreds of waves at once, which read as a sudden frantic shake
			    const vec2 track = vec2(0.878, 0.479);
			    float along = dot(field, track);
			    float across = dot(field, vec2(-track.y, track.x));
			    float front = sin(along * 0.05 - t * 0.85 + 0.9 * sin(across * 0.022));
			    float gust = sin(along * 0.21 - t * 2.1 + across * 0.06);
			    float push = (0.55 + 0.33 * front + 0.12 * kindData.w * gust) * surge;
			    float flutter = 0.5 * sin(t * 3.1 + field.x * 1.7 + field.y * 1.3 + reach) + 0.5 * sin(t * 5.3 + field.y * 2.3 - field.x * 0.9);
			    if (kind == 8) {
			        float lean = 0.3 + 0.7 * push;
			        vec2 ripple = vec2(sin(t * 2.3 + field.x * 0.9 + field.y * 0.6), cos(t * 2.9 + field.y * 0.8 - field.x * 0.5));
			        float amount = kindData.x * strength;
			        vec2 sway = dir * (amount * lean) + ripple * (amount * kindData.y * lean);
			        if (u_LuceatPlayer.w > 0.001) {
			            vec2 away = world.xz - u_LuceatPlayer.xz;
			            float feet = world.y - u_LuceatPlayer.y;
			            float body = smoothstep(-0.6, 0.0, feet) * (1.0 - smoothstep(2.0, 2.8, feet));
			            sway += away * (exp(-dot(away, away) / 1.62) * body * 0.22 * u_LuceatPlayer.w);
			        }
			        return vec3(sway.x, amount * 0.25 * ripple.x * lean, sway.y);
			    }
			    float bend = pow(reach, hangs ? 1.15 : 1.8) * kindData.x * strength * open;
			    vec2 move = dir * (bend * push) + side * (bend * kindData.y * 0.35 * flutter * push) + dir * (bend * kindData.y * 0.15 * flutter);
			    if (kind <= 4 && u_LuceatPlayer.w > 0.001) {
			        vec2 away = world.xz - u_LuceatPlayer.xz;
			        float feet = world.y - u_LuceatPlayer.y;
			        float body = smoothstep(-0.35, 0.05, feet) * (1.0 - smoothstep(1.5, 2.0, feet));
			        move += away * (exp(-dot(away, away) / 1.62) * body * 0.75 * min(reach, 1.6) * u_LuceatPlayer.w);
			    }
			    return vec3(move.x, 0.0, move.y);
			}

			float luceatIsWater() {
			    if (u_LuceatBakeParams.w <= 0.001 || u_LuceatWater[0].z <= 0.0) {
			        return 0.0;
			    }
			    vec2 uv = _vert_tex_diffuse_coord;
			    bool still = all(greaterThanEqual(uv, u_LuceatWater[0].xy)) && all(lessThanEqual(uv, u_LuceatWater[0].zw));
			    bool flowing = all(greaterThanEqual(uv, u_LuceatWater[1].xy)) && all(lessThanEqual(uv, u_LuceatWater[1].zw));
			    return still || flowing ? 1.0 : 0.0;
			}

			float luceatSurfaceLift(vec3 position) {
			    if (luceatIsWater() < 0.5) {
			        return 0.0;
			    }
			    float height = fract(_vert_position.y);
			    float window = smoothstep(0.08, 0.3, height) * (1.0 - smoothstep(0.9, 0.93, height));
			    return luceatWaveLift(position) * window;
			}
			""";

	private static final String FRAGMENT_LIGHTING = """

			in vec3 v_LuceatPos;
			in vec4 v_LuceatBase;
			in float v_LuceatLevel;
			flat in float v_LuceatWet;

			@UBO@

			layout(std140) uniform @ENTBLOCK@ {
			    vec4 u_EntHead;
			    vec4 u_EntSphere[@CASTERS@];
			    vec4 u_EntInfo[@CASTERS@];
			    vec4 u_EntBox[@BOXVEC@];
			};

			uniform usampler3D @SAMPLER@;
			uniform usampler3D @GRID@;
			uniform sampler3D @SHINE@;
			uniform sampler3D @BRICKS@;
#ifdef LUCEAT_RAYS
			uniform sampler3D @CACHE@;
			uniform sampler3D @SUNVOL@;
#endif
#ifdef LUCEAT_SPREAD
			uniform sampler3D @SPREAD@;
#endif
#ifdef LUCEAT_BAKE
			uniform sampler3D @BAKELIGHT@;
			uniform sampler3D @BAKEDIR@;
			uniform sampler3D @BAKEEMIT@;
			uniform sampler3D @EMITMAP@;
			uniform sampler2D @EMITTEX@;
#endif

			vec3 luceatSpec;
			vec3 luceatBumped;
			float luceatShade = 0.0;
			uniform sampler2D @PATTERNS@;
			uniform sampler2D @SHAPES@;

			vec3 luceatNormal(vec3 pos) {
			    vec3 n = cross(dFdx(pos), dFdy(pos));
			    float size = length(n);
			    if (size < 1.0e-12) {
			        return vec3(0.0, 1.0, 0.0);
			    }
			    n /= size;
			    n = dot(n, pos) > 0.0 ? -n : n;
			    vec3 a = abs(n);
			    float m = max(a.x, max(a.y, a.z));
			    if (m > 0.93) {
			        n = vec3(a.x == m ? sign(n.x) : 0.0, a.y == m ? sign(n.y) : 0.0, a.z == m ? sign(n.z) : 0.0);
			    }
			    return n;
			}

#ifdef LUCEAT_RAYS
			ivec3 luceatWrap(ivec3 cell) {
			    // % on a negative int is undefined, and some cards read the wrong block
			    return (cell + @DIM@ * 262144) % @DIM@;
			}

			uint luceatId(ivec3 cell) {
			    ivec3 world = cell + u_LuceatCamBlock.xyz;
			    ivec3 offset = (world >> 4) - u_LuceatVol.xyz;
			    if (any(greaterThan(abs(offset), ivec3(u_LuceatVol.w)))) {
			        return 0u;
			    }
			    return texelFetch(@SAMPLER@, luceatWrap(world), 0).r;
			}

			bool luceatBrick(ivec3 cell) {
			    ivec3 world = cell + u_LuceatCamBlock.xyz;
			    ivec3 offset = (world >> 4) - u_LuceatVol.xyz;
			    if (any(greaterThan(abs(offset), ivec3(u_LuceatVol.w)))) {
			        return false;
			    }
			    return texelFetch(@BRICKS@, luceatWrap(world) >> 2, 0).r > 0.0;
			}

			float luceatLeave(inout ivec3 cell, inout vec3 tMax, inout int axis, vec3 origin, vec3 dir, vec3 sgn, vec3 safe) {
			    ivec3 corner = (((cell + u_LuceatCamBlock.xyz) >> 2) << 2) - u_LuceatCamBlock.xyz;
			    vec3 reach = (vec3(corner) + 4.0 * max(sgn, 0.0) - origin) * sgn / safe;
			    float tb = min(reach.x, min(reach.y, reach.z));
			    axis = reach.x <= reach.y && reach.x <= reach.z ? 0 : (reach.y <= reach.z ? 1 : 2);
			    ivec3 next = ivec3(floor(origin + dir * tb));
			    next = clamp(next, corner, corner + ivec3(3));
			    next[axis] = corner[axis] + (sgn[axis] > 0.0 ? 4 : -1);
			    cell = next;
			    tMax = max((vec3(next) + max(sgn, 0.0) - origin) * sgn / safe, vec3(tb));
			    return tb;
			}

			vec3 luceatPattern(uint id, vec3 hit, ivec3 cell, int axis, bool positiveFace) {
			    vec3 local = clamp(hit - vec3(cell), 0.0, 0.999);
			    vec2 uv;
			    if (axis == 0) {
			        uv = vec2(positiveFace ? 1.0 - local.z : local.z, 1.0 - local.y);
			    } else if (axis == 1) {
			        uv = vec2(local.x, positiveFace ? local.z : 1.0 - local.z);
			    } else {
			        uv = vec2(positiveFace ? local.x : 1.0 - local.x, 1.0 - local.y);
			    }
			    int index = int(id) - 2;
			    ivec2 tile = ivec2(index & 63, index >> 6) * 16;
			    return texelFetch(@PATTERNS@, tile + min(ivec2(uv * 16.0), ivec2(15)), 0).rgb;
			}

			vec3 luceatShape(uint tile, vec3 origin, vec3 dir, ivec3 cell, float t0, float t1, vec3 sgn, vec3 safe) {
			    vec3 local = (origin + dir * t0 - vec3(cell)) * @RES@.0 + dir * 0.01;
			    local = clamp(local, vec3(0.0), vec3(@RES@.0 - 0.001));
			    ivec3 v = ivec3(floor(local));
			    vec3 tDelta = 1.0 / (safe * @RES@.0);
			    vec3 tMax = vec3(t0) + (vec3(v) + max(sgn, 0.0) - local) * sgn / (safe * @RES@.0);
			    ivec3 stepCell = ivec3(sgn);
			    ivec2 base = ivec2(int(tile % @PER_ROW@u) * @TILE_W@, int(tile / @PER_ROW@u) * @TILE_H@);
			    vec3 trans = vec3(1.0);
			    float t = t0;
			    for (int k = 0; k < @STEPS@; k++) {
			        float tNext = min(tMax.x, min(tMax.y, tMax.z));
			        float tEnd = min(tNext, t1);
			        if (tEnd > 0.02) {
			            vec3 vt = texelFetch(@SHAPES@, base + ivec2(v.z * @RES@ + v.x, v.y), 0).rgb;
			            if (vt.r < 0.999 || vt.g < 0.999 || vt.b < 0.999) {
			                if (max(vt.r, max(vt.g, vt.b)) < 0.03) {
			                    return vec3(0.0);
			                }
			                trans *= pow(max(vt, vec3(0.03)), vec3(max(tEnd - max(t, 0.02), 0.0) * @RES@.0));
			            }
			        }
			        if (tNext >= t1) {
			            break;
			        }
			        t = tNext;
			        if (tMax.x <= tMax.y && tMax.x <= tMax.z) {
			            v.x += stepCell.x;
			            tMax.x += tDelta.x;
			        } else if (tMax.y <= tMax.z) {
			            v.y += stepCell.y;
			            tMax.y += tDelta.y;
			        } else {
			            v.z += stepCell.z;
			            tMax.z += tDelta.z;
			        }
			        if (any(lessThan(v, ivec3(0))) || any(greaterThan(v, ivec3(@RES@ - 1)))) {
			            break;
			        }
			    }
			    return trans;
			}

			vec3 luceatBlur(uint tile, float chord) {
			    ivec2 at = ivec2(int(tile % @PER_ROW@u) * @TILE_W@, int(tile / @PER_ROW@u) * @TILE_H@ + @RES@);
			    vec3 mean = texelFetch(@SHAPES@, at, 0).rgb;
			    return pow(max(mean, vec3(0.03)), vec3(max(chord, 0.0) * @HALF_RES@));
			}

			vec3 luceatCached(vec3 pos, vec3 normal, vec3 lightPos, int slot) {
			    vec3 at = pos + normal * 0.5;
			    vec3 apart = at - lightPos;
			    float gap2 = dot(apart, apart);
			    if (gap2 >= @CACHE_REACH@) {
			        return vec3(1.0);
			    }
			    vec3 voxel = at + u_LuceatCamFrac.xyz - vec3(ivec3(floor(lightPos + u_LuceatCamFrac.xyz))) + @CACHE_HALF@;
			    voxel = clamp(voxel, vec3(0.5), vec3(@CACHE_SIDE@ - 0.5));
			    vec3 base = vec3(ivec3(slot % @CACHE_AXIS@, slot / @CACHE_AXIS@ % @CACHE_AXIS@, slot / (@CACHE_AXIS@ * @CACHE_AXIS@))) * @CACHE_SIDE@;
			    vec3 seen = texture(@CACHE@, (base + voxel) * @CACHE_INV@).rgb;
			    return mix(seen, vec3(1.0), smoothstep(@CACHE_FADE@, @CACHE_REACH@, gap2));
			}

			vec3 luceatVisibility(vec3 pos, vec3 normal, vec3 lightPos, int steps) {
			    vec3 delta = lightPos - pos;
			    float len = length(delta);
			    if (len < 0.15) {
			        return vec3(1.0);
			    }
			    vec3 dir = delta / len;
			    vec3 origin = pos + normal * 0.02 + dir * 0.01 + u_LuceatCamFrac.xyz;
			    vec3 target = lightPos + u_LuceatCamFrac.xyz;
			    ivec3 cell = ivec3(floor(origin));
			    ivec3 lightCell = ivec3(floor(target));
			    vec3 sgn = vec3(dir.x >= 0.0 ? 1.0 : -1.0, dir.y >= 0.0 ? 1.0 : -1.0, dir.z >= 0.0 ? 1.0 : -1.0);
			    vec3 safe = max(abs(dir), vec3(1.0e-5));
			    vec3 tDelta = 1.0 / safe;
			    vec3 tMax = (vec3(cell) + max(sgn, 0.0) - origin) * sgn / safe;
			    ivec3 stepCell = ivec3(sgn);
			    float limit = len;
			    float tEntry = 0.0;
			    int entryAxis = 0;
			    vec3 trans = vec3(1.0);
			    for (int i = 0; i < steps; i++) {
			        if (!luceatBrick(cell)) {
			            int leaveAxis = 0;
			            float tb = luceatLeave(cell, tMax, leaveAxis, origin, dir, sgn, safe);
			            if (tb >= limit) {
			                break;
			            }
			            tEntry = tb;
			            entryAxis = leaveAxis;
			            continue;
			        }
			        float tExit = min(tMax.x, min(tMax.y, tMax.z));
			        int exitAxis = tMax.x <= tMax.y && tMax.x <= tMax.z ? 0 : (tMax.y <= tMax.z ? 1 : 2);
			        if (any(notEqual(cell, lightCell))) {
			            uint id = luceatId(cell);
			            if (id == 1u) {
			                return vec3(0.0);
			            }
			            if (id > 1u) {
			                if ((id & 32768u) != 0u) {
			                    ivec3 gap = abs(cell - lightCell);
			                    if (max(gap.x, max(gap.y, gap.z)) > 1) {
			                        if ((id & 16384u) != 0u) {
			                            trans *= luceatBlur(id & 16383u, min(tExit, limit) - tEntry);
			                        } else {
			                            trans *= luceatShape(id & 16383u, origin, dir, cell, tEntry, min(tExit, limit), sgn, safe);
			                        }
			                    }
			                } else if (i > 0) {
			                    bool enterPositive = sgn[entryAxis] < 0.0;
			                    bool exitPositive = sgn[exitAxis] > 0.0;
			                    vec3 through = luceatPattern(id, origin + dir * tEntry, cell, entryAxis, enterPositive);
			                    if (tExit < limit) {
			                        through *= luceatPattern(id, origin + dir * tExit, cell, exitAxis, exitPositive);
			                    }
			                    trans *= through;
			                }
			                if (max(trans.r, max(trans.g, trans.b)) < 0.02) {
			                    return vec3(0.0);
			                }
			            }
			        }
			        if (tExit >= limit) {
			            break;
			        }
			        tEntry = tExit;
			        entryAxis = exitAxis;
			        if (exitAxis == 0) {
			            cell.x += stepCell.x;
			            tMax.x += tDelta.x;
			        } else if (exitAxis == 1) {
			            cell.y += stepCell.y;
			            tMax.y += tDelta.y;
			        } else {
			            cell.z += stepCell.z;
			            tMax.z += tDelta.z;
			        }
			    }
			    return trans;
			}

			float luceatCheap(vec3 pos, vec3 normal, vec3 lightPos) {
			    vec3 delta = lightPos - pos;
			    float len = length(delta);
			    if (len < 0.15) {
			        return 1.0;
			    }
			    vec3 dir = delta / len;
			    vec3 origin = pos + normal * 0.02 + dir * 0.01 + u_LuceatCamFrac.xyz;
			    ivec3 cell = ivec3(floor(origin));
			    ivec3 lightCell = ivec3(floor(lightPos + u_LuceatCamFrac.xyz));
			    vec3 sgn = vec3(dir.x >= 0.0 ? 1.0 : -1.0, dir.y >= 0.0 ? 1.0 : -1.0, dir.z >= 0.0 ? 1.0 : -1.0);
			    vec3 safe = max(abs(dir), vec3(1.0e-5));
			    vec3 tDelta = 1.0 / safe;
			    vec3 tMax = (vec3(cell) + max(sgn, 0.0) - origin) * sgn / safe;
			    ivec3 stepCell = ivec3(sgn);
			    for (int i = 0; i < 40; i++) {
			        if (!luceatBrick(cell)) {
			            int leaveAxis = 0;
			            float tb = luceatLeave(cell, tMax, leaveAxis, origin, dir, sgn, safe);
			            if (tb >= len) {
			                break;
			            }
			            continue;
			        }
			        if (any(notEqual(cell, lightCell)) && luceatId(cell) == 1u) {
			            return 0.0;
			        }
			        float tExit = min(tMax.x, min(tMax.y, tMax.z));
			        if (tExit >= len) {
			            break;
			        }
			        if (tMax.x <= tMax.y && tMax.x <= tMax.z) {
			            cell.x += stepCell.x;
			            tMax.x += tDelta.x;
			        } else if (tMax.y <= tMax.z) {
			            cell.y += stepCell.y;
			            tMax.y += tDelta.y;
			        } else {
			            cell.z += stepCell.z;
			            tMax.z += tDelta.z;
			        }
			    }
			    return 1.0;
			}

			vec3 luceatPenumbra(vec3 centre, float a, float b) {
			    float dark = 1.0 - smoothstep(0.02, 0.1, max(centre.r, max(centre.g, centre.b)));
			    float lost = (2.0 - a - b) * 0.3333333;
			    return mix(centre * (1.0 - lost), vec3((a + b) * 0.3333333), dark);
			}

			float luceatProbe(vec3 pos, vec3 normal, vec3 lightPos, float dist) {
			    if (u_LuceatMore.w < 0.5) {
			        return luceatCheap(pos, normal, lightPos);
			    }
			    vec3 dir = normalize(lightPos - pos);
			    vec3 side = normalize(cross(dir, abs(dir.y) < 0.9 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
			    vec3 up = cross(dir, side);
			    vec3 home = lightPos + u_LuceatCamFrac.xyz;
			    vec3 base = floor(home);
			    float seen = 0.0;
			    for (int k = 0; k < 4; k++) {
			        vec3 shift = (((k & 1) == 0 ? side : up) * ((k & 2) == 0 ? 0.3 : -0.3));
			        vec3 tap = clamp(home + shift, base + 0.08, base + 0.92) - u_LuceatCamFrac.xyz;
			        seen += luceatCheap(pos, normal, tap);
			    }
			    return smoothstep(0.0, 1.0, seen * 0.25);
			}

			float luceatCaustic(vec2 p, float t) {
			    vec2 q = p * 0.19634954;
			    q += vec2(sin(q.y * 5.0 + t), cos(q.x * 4.0 - t * 0.8)) * 0.5;
			    float a = sin(q.x * 6.0 + sin(q.y * 5.0 + t * 0.7));
			    float b = sin(q.y * 7.0 + sin(q.x * 6.0 - t * 0.6));
			    return pow(clamp(1.0 - abs(a * b), 0.0, 1.0), 5.0);
			}

			bool luceatRayBox(vec3 origin, vec3 dir, int index, float reach) {
			    vec4 first = u_EntBox[index * 5];
			    vec4 second = u_EntBox[index * 5 + 1];
			    mat3 axes = mat3(u_EntBox[index * 5 + 2].xyz, u_EntBox[index * 5 + 3].xyz, u_EntBox[index * 5 + 4].xyz);
			    vec3 local = (origin - first.xyz) * axes;
			    vec3 along = dir * axes;
			    along = mix(along, vec3(1.0e-5), lessThan(abs(along), vec3(1.0e-5)));
			    vec3 extent = vec3(first.w, second.x, second.y);
			    vec3 rcp = 1.0 / along;
			    vec3 t1 = (-extent - local) * rcp;
			    vec3 t2 = (extent - local) * rcp;
			    vec3 enter = min(t1, t2);
			    vec3 leave = max(t1, t2);
			    float tNear = max(enter.x, max(enter.y, enter.z));
			    float tFar = min(leave.x, min(leave.y, leave.z));
			    return tFar > max(tNear, 0.0) && tNear < reach;
			}

			float luceatEntitySee(vec3 origin, vec3 dir, float reach) {
			    int count = int(u_EntHead.x + 0.5);
			    for (int k = 0; k < count; k++) {
			        vec4 sphere = u_EntSphere[k];
			        vec3 toCentre = sphere.xyz - origin;
			        float run = dot(toCentre, dir);
			        if (run < -sphere.w || run > reach + sphere.w) {
			            continue;
			        }
			        vec3 off = toCentre - dir * run;
			        if (dot(off, off) > sphere.w * sphere.w) {
			            continue;
			        }
			        vec4 info = u_EntInfo[k];
			        int firstBox = int(info.x + 0.5);
			        int boxes = int(info.y + 0.5);
			        for (int b = 0; b < boxes; b++) {
			            if (luceatRayBox(origin, dir, firstBox + b, reach)) {
			                return 0.0;
			            }
			        }
			    }
			    return 1.0;
			}

			float luceatEntityShadow(vec3 origin, vec3 dir, float reach) {
			    float noise = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
			    float turn = noise * 6.2831853;
			    vec3 sideA = normalize(cross(dir, vec3(0.0, 0.0, 1.0)));
			    vec3 sideB = cross(dir, sideA);
			    vec3 spread = (sideA * cos(turn) + sideB * sin(turn)) * 0.03;
			    float a = luceatEntitySee(origin, normalize(dir + spread), reach);
			    float b = luceatEntitySee(origin, normalize(dir - spread), reach);
			    return 0.5 * (a + b);
			}

			uniform sampler2D u_LuceatSunMap;
			uniform vec4 u_LuceatSunMapU;
			uniform vec4 u_LuceatSunMapV;
			uniform vec4 u_LuceatSunMapS;
			uniform ivec3 u_LuceatSunMapCell;
			uniform vec2 u_LuceatSunMapMid;

			// share of the sun from the sun map, and how far inside the map the spot is
			float luceatSunMapped(vec3 pos, vec3 normal, float facing, bool leafy, out float cover) {
			    cover = 0.0;
			    if (u_LuceatSunMapS.w < 0.5) {
			        return 1.0;
			    }
			    vec3 q = pos + vec3(u_LuceatCamBlock.xyz - u_LuceatSunMapCell) + u_LuceatCamFrac.xyz + normal * 0.04;
			    vec2 at = (vec2(dot(q, u_LuceatSunMapU.xyz), dot(q, u_LuceatSunMapV.xyz)) - u_LuceatSunMapMid) / (2.0 * u_LuceatSunMapU.w) + 0.5;
			    vec2 edge = min(at, 1.0 - at);
			    float deep = dot(q, u_LuceatSunMapS.xyz);
			    cover = smoothstep(0.004, 0.08, min(edge.x, edge.y)) * (1.0 - smoothstep(u_LuceatSunMapV.w - 8.0, u_LuceatSunMapV.w - 1.0, abs(deep)));
			    if (cover <= 0.0) {
			        return 1.0;
			    }
			    float side = float(textureSize(u_LuceatSunMap, 0).x);
			    float texel = 2.0 * u_LuceatSunMapU.w / side;
			    // plants are thin cards, so they skip their own block
			    float slack = leafy ? 0.75 : 0.02 + texel * 0.4 / max(facing, 0.2);
			    float len = 2.0 * u_LuceatSunMapV.w;
			    float depth = (u_LuceatSunMapV.w - deep - slack) / len;
			    // each tap is compared where this face would be under it, so shadows can start right at the base
			    vec2 slope = leafy ? vec2(0.0) : vec2(dot(normal, u_LuceatSunMapU.xyz), dot(normal, u_LuceatSunMapV.xyz)) * (texel / (max(facing, 0.15) * len));
			    vec2 grid = at * side;
			    ivec2 base = ivec2(floor(grid));
			    vec2 f = fract(grid) - 0.5;
			    vec3 wx = vec3(0.5 * (0.5 - f.x) * (0.5 - f.x), 0.75 - f.x * f.x, 0.5 * (0.5 + f.x) * (0.5 + f.x));
			    vec3 wy = vec3(0.5 * (0.5 - f.y) * (0.5 - f.y), 0.75 - f.y * f.y, 0.5 * (0.5 + f.y) * (0.5 + f.y));
			    float lit = 0.0;
			    for (int j = 0; j < 3; j++) {
			        for (int i = 0; i < 3; i++) {
			            vec4 t = texelFetch(u_LuceatSunMap, base + ivec2(i - 1, j - 1), 0);
			            float tap = depth + dot(slope, vec2(float(i - 1) - f.x, float(j - 1) - f.y));
			            float seen = tap > t.r + t.g / 255.0 ? 0.0 : (tap > t.b + 0.005 ? t.a : 1.0);
			            lit += seen * wx[i] * wy[j];
			        }
			    }
			    return lit;
			}

			vec3 luceatSun(vec3 pos, vec3 normal, vec4 baseColor) {
			    float power = u_LuceatSun.w;
			    float sky = max(baseColor.r, max(baseColor.g, baseColor.b));
			    float reach = u_LuceatSun2.y;
			    float fadeOut = 1.0 - smoothstep(0.72 * reach, reach, length(pos));
			    if (power <= 0.001 || sky < 0.15 || fadeOut <= 0.01) {
			        return vec3(0.0);
			    }
			    vec3 sun = u_LuceatSun.xyz;
			    float facing = dot(normal, sun);
			    vec3 absNormal = abs(normal);
			    bool leafy = max(absNormal.x, max(absNormal.y, absNormal.z)) < 0.9;
			    float lit = leafy ? 0.75 : smoothstep(0.0, 0.35, facing);
			    float turned = leafy ? 0.0 : 0.65 * (1.0 - smoothstep(-0.35, 0.15, facing));
			    float strength = u_LuceatSun2.x;
			    float base = strength * power * fadeOut;
			    vec3 result = vec3(0.0);
			    if (strength > 0.0) {
			        if (lit > 0.0) {
			            float dist = length(pos);
			            bool volume = u_LuceatSunOrigin.w != 0;
			            float closeBlend = volume ? 1.0 - smoothstep(@SUN_NEAR_A@, @SUN_NEAR_B@, dist) : 1.0;
			            float runLength = volume ? @SUN_RUN@ : 48.0;
			            vec3 seen = vec3(1.0);
			            vec3 span = vec3(@SUN_X@.0, @SUN_Y@.0, @SUN_Z@.0);
			            vec3 shift = vec3(u_LuceatCamBlock.xyz - u_LuceatSunOrigin.xyz) + u_LuceatCamFrac.xyz;
			            vec3 distant = vec3(1.0);
			            bool settled = false;
			            if (volume) {
			                vec3 rel = pos + shift + normal * 0.6;
			                vec3 edge = min(rel, span - rel);
			                float inside = smoothstep(0.0, 6.0, min(edge.x, min(edge.y, edge.z)));
			                distant = mix(vec3(1.0), texture(@SUNVOL@, rel / span).rgb, inside);
			                float lowest = min(distant.r, min(distant.g, distant.b));
			                float highest = max(distant.r, max(distant.g, distant.b));
			                settled = inside > 0.999 && (lowest > 0.985 || highest < 0.012);
			            }
			            float cover = 0.0;
			            float mapped = luceatSunMapped(pos, normal, facing, leafy, cover);
			            if (cover >= 0.999) {
			                // nothing further to trace
			            } else if (settled) {
			                seen = distant;
			            } else {
			                if (closeBlend > 0.001) {
			                    seen = luceatVisibility(pos, normal, pos + sun * runLength, volume ? @SUN_STEPS@ : 56);
			                    float blocked = 1.0 - dot(seen, vec3(0.3333333));
			                    if (blocked > 0.02 && u_LuceatMore.w > 0.3) {
			                        float noise = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
			                        float turn = noise * 6.2831853;
			                        vec3 sideA = normalize(cross(sun, vec3(0.0, 0.0, 1.0)));
			                        vec3 sideB = cross(sun, sideA);
			                        vec3 spread = (sideA * cos(turn) + sideB * sin(turn)) * (runLength * 0.0354);
			                        float first = luceatCheap(pos, normal, pos + sun * runLength + spread);
			                        float second = luceatCheap(pos, normal, pos + sun * runLength - spread);
			                        seen = luceatPenumbra(seen, first, second);
			                    }
			                    if (volume) {
			                        vec3 reachRel = pos + shift + sun * (runLength + 0.5);
			                        vec3 reachEdge = min(reachRel, span - reachRel);
			                        float reachIn = smoothstep(0.0, 6.0, min(reachEdge.x, min(reachEdge.y, reachEdge.z)));
			                        seen *= mix(vec3(1.0), texture(@SUNVOL@, reachRel / span).rgb, reachIn);
			                    }
			                }
			                if (volume && closeBlend < 0.999) {
			                    seen = mix(distant, seen, closeBlend);
			                }
			            }
			            if (cover > 0.0) {
			                // the coarse volume still knows the colour of stained glass
			                float strongest = max(distant.r, max(distant.g, distant.b));
			                vec3 glass = strongest > 0.05 ? distant / strongest : vec3(1.0);
			                seen = mix(seen, glass * mapped, cover);
			            }
			            if (u_EntHead.x > 0.5) {
			                seen *= luceatEntityShadow(pos + normal * 0.04, sun, 40.0);
			            }
			            vec3 cut = max((vec3(1.0) - seen) * lit, vec3(turned));
			            result -= baseColor.rgb * cut * vec3(1.0, 0.98, 0.84) * base;
			            float low = 1.0 - smoothstep(0.1, 0.5, sun.y);
			            float sunward = leafy ? 0.75 : lit * (0.6 + 0.4 * facing);
			            vec3 warmth = vec3(1.0, 0.6, 0.25) * (0.08 + 0.35 * low) - vec3(0.0, 0.0, 0.1 * low);
			            result += baseColor.rgb * (dot(seen, vec3(0.3333333)) * base * sunward) * warmth;
			            luceatShade = clamp(dot(cut, vec3(0.3333333)) * base * 1.2, 0.0, 1.0);
			        } else {
			            float away = 1.0 - smoothstep(-0.2, 0.2, facing);
			            result -= baseColor.rgb * vec3(1.0, 0.98, 0.84) * (base * turned);
			            luceatShade = clamp(away * base * 1.2, 0.0, 1.0);
			        }
			    }
			    if (u_LuceatSun2.z > 0.5) {
			        ivec3 cell = ivec3(floor(pos + u_LuceatCamFrac.xyz + normal * 0.5)) + u_LuceatCamBlock.xyz;
			        ivec3 away = (cell >> 4) - u_LuceatVol.xyz;
			        if (all(lessThanEqual(abs(away), ivec3(u_LuceatVol.w))) && texelFetch(@SHINE@, luceatWrap(cell), 0).r > 0.99) {
			            int depth = 0;
			            for (int k = 1; k < 16; k++) {
			                if (texelFetch(@SHINE@, luceatWrap(cell + ivec3(0, k, 0)), 0).r < 0.99) {
			                    break;
			                }
			                depth = k;
			            }
			            vec2 flat2 = vec2(cell.xz & 63) + fract(pos.xz + u_LuceatCamFrac.xz);
			            float pattern = luceatCaustic(flat2, u_LuceatCamFrac.w);
			            result += baseColor.rgb * (pattern * 0.5 * power * exp(-float(depth) * 0.12) * fadeOut * clamp(facing + 0.3, 0.0, 1.0));
			        }
			    }
			    return result;
			}
#else
			vec3 luceatSun(vec3 pos, vec3 normal, vec4 baseColor) {
			    return vec3(0.0);
			}
#endif


			@AIM@
			float luceatAim(int shape, vec3 rel) {
			    if (shape <= 0 || shape >= @SHAPE_COUNT@) {
			        return 1.0;
			    }
			    vec3 d = rel - LUCEAT_ORIGIN[shape];
			    float len = length(d);
			    if (len < 1.0e-4) {
			        return 1.0;
			    }
			    d /= len;
			    vec3 safe = vec3(abs(d.x) < 1.0e-6 ? 1.0e-6 : d.x, abs(d.y) < 1.0e-6 ? 1.0e-6 : d.y, abs(d.z) < 1.0e-6 ? 1.0e-6 : d.z);
			    float kept = 1.0;
			    for (int b = 0; b < 2; b++) {
			        vec4 centre = LUCEAT_PART_CENTRE[shape * 2 + b];
			        if (centre.w <= 0.0) {
			            continue;
			        }
			        vec3 half3 = LUCEAT_PART_HALF[shape * 2 + b];
			        vec3 from = LUCEAT_ORIGIN[shape] - centre.xyz;
			        vec3 a = (-half3 - from) / safe;
			        vec3 c = (half3 - from) / safe;
			        float tNear = max(0.0, max(min(a.x, c.x), max(min(a.y, c.y), min(a.z, c.z))));
			        float tFar = min(len, min(max(a.x, c.x), min(max(a.y, c.y), max(a.z, c.z))));
			        if (tFar > tNear) {
			            kept *= exp(-centre.w * (tFar - tNear));
			        }
			    }
			    return kept;
			}

			float luceatRamp(float x, float low, float inverseWidth) {
			    float t = clamp((x - low) * inverseWidth, 0.0, 1.0);
			    return t * t * (3.0 - 2.0 * t);
			}

			float luceatCurve(float level, float top) {
			    float lifted = pow(level, 0.8);
			    float liftedTop = pow(top, 0.8);
			    float peak = max(liftedTop / (4.0 - 3.0 * liftedTop), 1.0e-6);
			    return peak * pow((lifted / (4.0 - 3.0 * lifted)) / peak, u_LuceatBakeParams.z);
			}

			vec3 luceatSoft(vec3 x, float cap) {
			    float knee = cap * 0.7;
			    vec3 over = max(x - vec3(knee), vec3(0.0));
			    return min(x, vec3(knee)) + (cap - knee) * (vec3(1.0) - exp(-over / (cap - knee)));
			}

#ifdef LUCEAT_BAKE
			uint luceatHash(uint slot, uint seed) {
			    uint x = slot * 0x9E3779B1u ^ seed * 0x85EBCA6Bu;
			    x ^= x >> 16;
			    x *= 0x7FEB352Du;
			    x ^= x >> 15;
			    x *= 0x846CA68Bu;
			    x ^= x >> 16;
			    return x;
			}

			float luceatSlot(uint slot, uint seed) {
			    uint x = luceatHash(slot, seed);
			    if ((x & 0x300u) == 0u) {
			        x = luceatHash(slot - 1u, seed);
			    }
			    float n = float(x) / 4294967295.0 * 2.0 - 1.0;
			    return sign(n) * pow(abs(n), 1.5);
			}

			float luceatLayer(float t, float rate, uint seed) {
			    float x = t * rate;
			    float slot = floor(x);
			    float ramp = clamp((x - slot) / 0.5, 0.0, 1.0);
			    ramp = ramp * ramp * (3.0 - 2.0 * ramp);
			    uint index = uint(slot);
			    return mix(luceatSlot(index, seed), luceatSlot(index + 1u, seed), ramp);
			}

			float luceatFlame(float t, uint seed) {
			    return 0.7 * luceatLayer(t, 1.9, seed) + 0.3 * luceatLayer(t, 4.1, seed * 31u + 7u);
			}

			float luceatFlameAt(vec3 at, vec3 span) {
			    vec3 cell = at * span - 0.5;
			    ivec3 base = ivec3(floor(cell));
			    vec3 f = fract(cell);
			    float t = u_LuceatCamFrac.w;
			    float sum = 0.0;
			    float open = 0.0;
			    uint lastSeed = 0u;
			    float lastValue = 0.0;
			    for (int k = 0; k < 8; k++) {
			        ivec3 off = ivec3(k & 1, (k >> 1) & 1, (k >> 2) & 1);
			        vec3 w3 = mix(vec3(1.0) - f, f, vec3(off));
			        float w = w3.x * w3.y * w3.z;
			        vec2 texel = texelFetch(@BAKEEMIT@, clamp(base + off, ivec3(0), ivec3(span) - 1), 0).rg;
			        if (texel.g > 0.5) {
			            open += w;
			            uint seed = uint(texel.r * 255.0 + 0.5);
			            if (seed > 0u) {
			                if (seed != lastSeed) {
			                    lastSeed = seed;
			                    lastValue = luceatFlame(t, seed);
			                }
			                sum += w * lastValue;
			            }
			        }
			    }
			    return sum / max(open, 1.0e-4);
			}

			void luceatBake(vec3 pos, vec3 normal, out vec3 term, out float cover) {
			    term = vec3(0.0);
			    cover = 0.0;
			    if (u_LuceatBakeOrigin.w == 0) {
			        return;
			    }
			    vec3 span = vec3(@BAKE_X@.0, @BAKE_Y@.0, @BAKE_Z@.0);
			    vec3 rel = pos + vec3(u_LuceatCamBlock.xyz - u_LuceatBakeOrigin.xyz) + u_LuceatCamFrac.xyz + normal * 0.5;
			    if (any(lessThan(rel, vec3(0.5))) || any(greaterThan(rel, span - 0.5))) {
			        return;
			    }
			    vec3 at = rel / span;
			    float open = texture(@BAKEEMIT@, at).g;
			    if (open < 0.02) {
			        return;
			    }
			    float renorm = 1.0 / open;
			    vec4 stored = texture(@BAKELIGHT@, at) * renorm;
			    vec4 pull = texture(@BAKEDIR@, at) * renorm;
			    float concentration = min(length(pull.xyz), 1.0);
			    vec3 toward = pull.xyz / max(concentration, 1.0e-4);
			    float ndotl = dot(normal, toward);
			    float lambert = mix(1.0, 0.4 + 0.6 * clamp(ndotl, 0.0, 1.0), u_LuceatOptions.y);
			    float facing = mix(1.0, smoothstep(-0.35, 0.15, ndotl), u_LuceatOptions.y);
			    float shade = mix(1.0, lambert * facing, concentration);
			    float flicker = 1.0;
			    if (u_LuceatBakeParams.x > 0.0 && pull.w > 0.0) {
			        flicker = 1.0 + u_LuceatBakeParams.x * pull.w * luceatFlameAt(at, span);
			    }
			    float strength = u_LuceatExtra.x * u_LuceatState.z;
			    term = max(stored.rgb, vec3(0.0)) * (strength * shade * flicker);
			    cover = stored.a;
			}
#endif

			vec3 luceatRelief(vec2 uv, vec3 pos, vec3 normal) {
#ifdef LUCEAT_BAKE
			    if (u_LuceatMore.y <= 0.0) {
			        return normal;
			    }
			    vec3 dp1 = dFdx(pos);
			    vec3 dp2 = dFdy(pos);
			    vec2 duv1 = dFdx(uv);
			    vec2 duv2 = dFdy(uv);
			    float reach = 1.0 - smoothstep(20.0, 40.0, length(pos));
			    if (reach <= 0.0) {
			        return normal;
			    }
			    vec4 data = textureLod(@EMITTEX@, uv, 0.0);
			    float amount = smoothstep(0.0, 0.1, u_LuceatMore.y) * (0.6 + 0.4 * u_LuceatMore.y) * reach * step(0.99, data.a);
			    vec2 slope = (data.gb - 0.502) * 2.0;
			    vec3 dp2perp = cross(dp2, normal);
			    vec3 dp1perp = cross(normal, dp1);
			    vec3 tangent = dp2perp * duv1.x + dp1perp * duv2.x;
			    vec3 bitangent = dp2perp * duv1.y + dp1perp * duv2.y;
			    float scale = inversesqrt(max(max(dot(tangent, tangent), dot(bitangent, bitangent)), 1.0e-12));
			    vec3 tilt = (tangent * slope.x + bitangent * slope.y) * scale;
			    float tiltLength = length(tilt);
			    tilt *= min(1.0, 0.9 / max(tiltLength, 1.0e-4));
			    return normalize(normal - tilt * (amount * 1.6));
#else
			    return normal;
#endif
			}

			bool luceatPortalHit = false;

			float luceatPortalHash(vec2 p) {
			    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
			}

			vec4 luceatPortal(sampler2D tex, vec2 uv, vec3 pos, vec3 normal, vec4 surface) {
			    vec4 rect = u_LuceatPortal;
			    if (u_LuceatView.y <= 0.0 || rect.z <= rect.x || any(lessThan(uv, rect.xy)) || any(greaterThan(uv, rect.zw))) {
			        return surface;
			    }
			    int slot = -1;
			    vec3 rel = vec3(0.0);
			    vec2 extent = vec2(0.0);
			    bool turned = false;
			    for (int i = 0; i < 4; i++) {
			        vec4 head = u_LuceatPortals[i * 2];
			        vec4 size = u_LuceatPortals[i * 2 + 1];
			        vec3 d = pos - head.xyz;
			        bool along = head.w > 0.5;
			        if (slot < 0 && size.x > 0.0 && abs(along ? d.z : d.x) <= size.x + 0.05 && abs(d.y) <= size.y + 0.05 && abs(along ? d.x : d.z) < 0.3) {
			            slot = i;
			            rel = d;
			            extent = size.xy;
			            turned = along;
			        }
			    }
			    if (slot < 0) {
			        return surface;
			    }
			    vec3 dir = normalize(pos);
			    vec2 start = vec2(turned ? rel.z : rel.x, rel.y);
			    vec2 slide = vec2(turned ? dir.z : dir.x, dir.y) / max(abs(turned ? dir.x : dir.z), 0.1);
			    float zoom = clamp(u_LuceatView.y / 0.8, 0.3, 1.5);
			    float time = u_LuceatCamFrac.w;
			    vec2 centre = slide / 1.3 + start / 48.0;
			    float radius = length(centre);
			    float arms = 0.5 + 0.5 * cos(atan(centre.y, centre.x) * 2.0 + radius * 6.0 - time * 0.5);
			    float core = exp(-radius * radius * 1.6);
			    vec3 color = vec3(0.02, 0.0, 0.07);
			    color += mix(vec3(0.08, 0.02, 0.26), vec3(0.50, 0.18, 0.90), arms * 0.5) * (core * 0.85 + 0.12);
			    for (int k = 0; k < 9; k++) {
			        float level = float(k) / 8.0;
			        float z = 0.8 * pow(1.75, float(k)) * zoom;
			        float cell = mix(0.9, 2.4, level);
			        vec2 p = start + slide * z;
			        p.y -= time * 0.15 / (1.0 + z * 0.2);
			        vec2 id = floor(p / cell);
			        vec2 local = fract(p / cell);
			        float pick = luceatPortalHash(id + float(k) * 17.3);
			        if (pick < mix(0.78, 0.40, level)) {
			            continue;
			        }
			        vec2 spot = vec2(0.2 + 0.6 * luceatPortalHash(id * 1.7 + 3.1), 0.2 + 0.6 * luceatPortalHash(id * 2.3 + 7.7));
			        spot += 0.12 * vec2(sin(time * 0.6 + pick * 40.0), cos(time * 0.5 + pick * 30.0));
			        float radius = mix(0.009, 0.002, level) * (5.0 + z) * (0.6 + 0.8 * luceatPortalHash(id * 3.1 + 1.3));
			        vec2 off = (local - spot) * cell;
			        float glow = exp(-dot(off, off) / (radius * radius) * 2.5);
			        vec3 tint = mix(vec3(0.55, 0.33, 1.0), vec3(0.85, 0.5, 1.0), luceatPortalHash(id * 4.7 + 9.1));
			        color += tint * glow * mix(0.9, 0.7, level);
			    }
			    float reachFrag = length(pos);
			    for (int m = 0; m < 48; m++) {
			        vec4 mote = u_LuceatMotes[m * 2];
			        if (mote.w <= 0.0) {
			            continue;
			        }
			        float along = dot(dir, mote.xyz);
			        if (along <= reachFrag) {
			            continue;
			        }
			        vec3 off = mote.xyz - dir * along;
			        if (dot(off, off) > mote.w * mote.w * 9.0) {
			            continue;
			        }
			        color += u_LuceatMotes[m * 2 + 1].rgb * exp(-dot(off, off) / (mote.w * mote.w) * 3.2);
			    }
			    luceatPortalHit = true;
			    return vec4(color, 1.0);
			}

			vec3 luceatEmit(vec3 lit, vec3 albedo, vec3 pos, vec3 normal, vec2 uv) {
#ifdef LUCEAT_BAKE
			    float glow = u_LuceatBakeParams.y;
			    if (glow <= 0.0) {
			        return lit;
			    }
			    ivec3 cell = ivec3(floor(pos + u_LuceatCamFrac.xyz - normal * 0.05)) + u_LuceatCamBlock.xyz;
			    float emitter = texelFetch(@EMITMAP@, cell & 127, 0).r;
			    if (emitter <= 0.0) {
			        return lit;
			    }
			    float mask = texture(@EMITTEX@, uv).r;
			    float body = emitter * glow;
			    float k = mask * body;
			    float lift = k + 0.3 * (1.0 - mask) * body;
			    vec3 own = albedo / max(max(albedo.r, max(albedo.g, albedo.b)), 0.2);
			    vec3 hot = lit * (1.0 + 0.7 * lift);
			    hot /= max(max(hot.r, max(hot.g, hot.b)), 1.0);
			    return mix(hot, min(own, vec3(1.0)), clamp(0.4 * k, 0.0, 0.8));
#else
			    return lit;
#endif
			}

#ifdef LUCEAT_RAYS
			float luceatShineAt(vec3 pos, vec3 normal, float depth) {
			    ivec3 inner = ivec3(floor(pos + u_LuceatCamFrac.xyz - normal * depth)) + u_LuceatCamBlock.xyz;
			    ivec3 away = (inner >> 4) - u_LuceatVol.xyz;
			    if (any(greaterThan(abs(away), ivec3(u_LuceatVol.w)))) {
			        return -1.0;
			    }
			    vec2 stored = texelFetch(@SHINE@, luceatWrap(inner), 0).rg;
			    return stored.g > 0.99 ? -1.0 : stored.r;
			}

			float luceatHash(vec3 p) {
			    p = fract(p * 0.3183099 + 0.1);
			    p *= 17.0;
			    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
			}

			@WAVES@
			float luceatWaterMask(float alpha, vec3 pos, vec3 normal, vec4 tint) {
			    if (((v_Material >> 1u) & 3u) != 1u || u_LuceatBakeParams.w <= 0.001 || alpha > 0.99 || alpha < 0.05) {
			        return 0.0;
			    }
			    if (v_LuceatWet > 0.5) {
			        return 1.0;
			    }
			    float shine = luceatShineAt(pos, normal, 0.25);
			    if (shine >= 0.0) {
			        return shine > 0.99 ? 1.0 : 0.0;
			    }
			    return alpha > 0.4 && alpha < 0.95 && tint.b > tint.r * 1.02 ? 1.0 : 0.0;
			}

			float luceatWaterColumn(vec3 pos) {
			    float depth = 0.0;
			    for (int k = 0; k < 8; k++) {
			        float stored = luceatShineAt(pos, vec3(0.0, 1.0, 0.0), 0.25 + float(k));
			        if (stored < 0.0) {
			            return k == 0 ? 3.0 : depth;
			        }
			        if (stored < 0.99) {
			            break;
			        }
			        depth += 1.0;
			    }
			    return depth;
			}

			float luceatWaterDepth(vec3 pos) {
			    if (length(pos) > 72.0) {
			        return 3.0;
			    }
			    vec2 world = pos.xz + u_LuceatCamFrac.xz;
			    vec2 lower = floor(world - 0.5);
			    vec2 blend = world - 0.5 - lower;
			    vec2 reach = lower + 0.5 - world;
			    float near = mix(luceatWaterColumn(pos + vec3(reach.x, 0.0, reach.y)), luceatWaterColumn(pos + vec3(reach.x + 1.0, 0.0, reach.y)), blend.x);
			    float far = mix(luceatWaterColumn(pos + vec3(reach.x, 0.0, reach.y + 1.0)), luceatWaterColumn(pos + vec3(reach.x + 1.0, 0.0, reach.y + 1.0)), blend.x);
			    return mix(near, far, blend.y);
			}

			vec4 luceatWaterBase(vec4 colour, float depth) {
			    float style = 1.0 - pow(1.0 - u_LuceatBakeParams.w, 6.0);
			    float body = 1.0 - exp(-depth * 0.4);
			    return vec4(mix(colour.rgb, vec3(0.86, 0.93, 0.95), style), mix(colour.a, mix(0.26, 0.82, body), style));
			}

			vec4 luceatWaterTint(vec4 vertexColour, float depth) {
			    float style = 1.0 - pow(1.0 - u_LuceatBakeParams.w, 6.0);
			    float grey = dot(vertexColour.rgb, vec3(0.2126, 0.7152, 0.0722));
			    vec3 shallow = mix(vec3(grey), vertexColour.rgb, 0.5);
			    vec3 deep = shallow * vec3(0.55, 0.78, 0.92);
			    vec3 clear = mix(shallow * 1.12, deep, 1.0 - exp(-depth * 0.3));
			    return vec4(mix(vertexColour.rgb, clear, style), vertexColour.a);
			}

			vec4 luceatWaterGleam(vec3 pos, vec3 normal, vec4 baseColor) {
			    vec3 view = normalize(-pos);
			    if (dot(normal, view) <= 0.0) {
			        return vec4(0.0);
			    }
			    vec3 n = normal;
			    bool under = normal.y < -0.99;
			    if (normal.y > 0.99 || under) {
			        vec2 spread = fwidth(pos.xz);
			        vec2 grad = luceatWaveGrad(pos, max(spread.x, spread.y), luceatRiverAt(pos));
			        n = normalize(vec3(-grad.x, 1.0, -grad.y));
			        n = under ? -n : n;
			    }
			    float cosine = clamp(dot(n, view), 0.0, 1.0);
			    if (under) {
			        float mirror = (1.0 - smoothstep(0.58, 0.72, cosine)) * u_LuceatBakeParams.w;
			        return vec4(u_FogColor.rgb * (0.5 * mirror), 0.9 * mirror);
			    }
			    float fresnel = 0.05 + 0.95 * pow(1.0 - cosine, 4.0);
			    vec3 r = reflect(-view, n);
			    r.y = abs(r.y);
			    float skyLevel = smoothstep(0.3, 0.85, max(baseColor.r, max(baseColor.g, baseColor.b)));
			    vec3 fog = u_FogColor.rgb;
			    vec3 sky = mix(fog * vec3(1.06, 1.04, 1.0), fog * vec3(0.55, 0.74, 1.1), smoothstep(0.0, 0.75, r.y));
			    float aim = max(dot(r, u_LuceatSun.xyz), 0.0);
			    float glint = pow(aim, 64.0) * 0.9 + pow(aim, 12.0) * 0.1;
			    float sunPower = u_LuceatSun.w * (1.0 - luceatShade);
			    vec3 moonDir = -u_LuceatSun.xyz;
			    float moonUp = smoothstep(0.02, 0.3, moonDir.y) * (1.0 - smoothstep(-0.1, 0.15, u_LuceatSun.y));
			    float moonAim = max(dot(r, moonDir), 0.0);
			    float moonGlint = (pow(moonAim, 80.0) * 0.8 + pow(moonAim, 14.0) * 0.06) * moonUp;
			    vec3 shine = sky * fresnel + vec3(1.0, 0.93, 0.8) * (glint * sunPower) + vec3(0.62, 0.74, 1.0) * moonGlint;
			    float style = u_LuceatBakeParams.w;
			    return vec4(shine * (skyLevel * style), fresnel * 0.85 * style);
			}

			vec3 luceatGlitter(vec3 pos, vec3 normal, vec4 baseColor) {
			    float shine = u_LuceatMore.y * u_LuceatView.w;
			    float low = 1.0 - smoothstep(0.08, 0.5, u_LuceatSun.y);
			    float power = sqrt(u_LuceatSun.w) * (0.1 + 0.9 * low);
			    float dist = length(pos);
			    if (shine <= 0.001 || power < 0.02 || dist > 64.0) {
			        return vec3(0.0);
			    }
			    float band = luceatShineAt(pos, normal, 0.05);
			    if (band < 0.05 || band > 0.99 || luceatShineAt(pos, normal, -0.5) > 0.99) {
			        return vec3(0.0);
			    }
			    float tight;
			    float gain;
			    vec3 tint = vec3(1.0, 0.95, 0.82);
			    if (abs(band - @SAND@) < 0.012) {
			        tight = 16.0;
			        gain = 0.24;
			    } else if (abs(band - @SNOW@) < 0.012) {
			        tight = 14.0;
			        gain = 0.2;
			        tint = vec3(0.9, 0.96, 1.0);
			    } else if (band < 0.3) {
			        return vec3(0.0);
			    } else {
			        tight = mix(18.0, 60.0, band);
			        gain = mix(0.08, 0.3, band);
			    }
			    vec3 bisector = normalize(u_LuceatSun.xyz + normalize(-pos));
			    float lobe = pow(max(dot(normal, bisector), 0.0), tight);
			    vec3 texel = floor((pos + u_LuceatCamFrac.xyz + vec3(u_LuceatCamBlock.xyz & 4095) - normal * 0.01) * 16.0);
			    float chance = luceatHash(texel);
			    float threshold = 0.15 + 0.8 * chance * chance;
			    float twinkle = smoothstep(threshold, threshold + 0.3, lobe);
			    float skyLevel = smoothstep(0.3, 0.85, max(baseColor.r, max(baseColor.g, baseColor.b)));
			    float fade = 1.0 - smoothstep(24.0, 64.0, dist);
			    float level = gain * twinkle * lobe * shine * power * skyLevel * fade * (1.0 - luceatShade);
			    return tint * (level / (1.0 + 2.0 * level));
			}
#else
			float luceatWaterMask(float alpha, vec3 pos, vec3 normal, vec4 tint) {
			    return 0.0;
			}

			float luceatWaterDepth(vec3 pos) {
			    return 0.0;
			}

			vec4 luceatWaterBase(vec4 colour, float depth) {
			    return colour;
			}

			vec4 luceatWaterTint(vec4 vertexColour, float depth) {
			    return vertexColour;
			}

			vec4 luceatWaterGleam(vec3 pos, vec3 normal, vec4 baseColor) {
			    return vec4(0.0);
			}

			vec3 luceatGlitter(vec3 pos, vec3 normal, vec4 baseColor) {
			    return vec3(0.0);
			}
#endif

			vec3 luceatGroundFog(vec3 rgb, vec3 pos) {
			    float amount = u_LuceatView.z;
			    if (amount <= 0.001) {
			        return rgb;
			    }
			    float camY = float(u_LuceatCamBlock.y) + u_LuceatCamFrac.y;
			    float k = 0.07;
			    float sunY = u_LuceatSun.y;
			    float twilight = 1.0 + 1.1 * (1.0 - smoothstep(0.0, 0.4, sunY)) * smoothstep(-0.25, 0.0, sunY);
			    float slope = abs(pos.y * k) < 0.001 ? 1.0 : (1.0 - exp(-k * pos.y)) / (k * pos.y);
			    float optical = 0.0035 * amount * twilight * length(pos) * exp(-k * clamp(camY - 62.0, -20.0, 200.0)) * slope;
			    vec3 haze = mix(u_FogColor.rgb, vec3(dot(u_FogColor.rgb, vec3(0.333))), 0.3) * 1.04;
			    return mix(rgb, haze, clamp(1.0 - exp(-optical), 0.0, 0.85));
			}

			float luceatBlockBrightness(float level) {
			    float x = clamp(level * 0.0666667, 0.0, 1.0);
			    return x / (4.0 - 3.0 * x);
			}

			vec3 luceatFinish(vec3 total, float placedCover, vec3 blockPart, float fade) {
			    float coverage = smoothstep(0.0, 0.03, placedCover * fade);
			    float shown = 15.0 * clamp(4.0 * placedCover / (1.0 + 3.0 * placedCover), 0.0, 1.0);
			    float accounted = luceatBlockBrightness(shown + 3.0) / max(luceatBlockBrightness(v_LuceatLevel), 1.0e-3);
			    return luceatSoft(total, u_LuceatState.w) * fade - blockPart * (u_LuceatOptions.w * coverage * min(accounted, 1.0));
			}

			vec3 luceatLight(vec3 pos, vec3 normal, vec4 vertexColor, vec4 baseColor) {
			    float exposure = max(baseColor.r, max(baseColor.g, baseColor.b)) * (1.0 - 0.6 * luceatShade);
			    float fade = 1.0 - u_LuceatOptions.x * smoothstep(0.25, 0.95, exposure);
			    luceatSpec = vec3(0.0);
			    if (fade <= 0.01) {
			        return vec3(0.0);
			    }
			    vec3 blockPart = max(vertexColor.rgb - baseColor.rgb, vec3(0.0));
			    vec3 total = vec3(0.0);
			    float placedCover = 0.0;
#ifdef LUCEAT_BAKE
			    luceatBake(pos, normal, total, placedCover);
#endif
			    ivec3 gc = ivec3(floor((pos + u_LuceatCamFrac.xyz + vec3(u_LuceatCamBlock.xyz - u_LuceatGridOrigin.xyz)) / 8.0));
			    if (u_LuceatState.x < 0.5 || any(lessThan(gc, ivec3(0))) || any(greaterThanEqual(gc, ivec3(@GX@, @GY@, @GZ@)))) {
			        return luceatFinish(total, placedCover, blockPart, fade);
			    }
			    int luceatTexels = u_LuceatGridOrigin.w;
			    int luceatPer = @TEXELS@ + 4 - luceatTexels;
			    float quality = clamp(u_LuceatMore.w, 0.3, 1.0);
			    float shadowReach = u_LuceatExtra.y * mix(0.6, 1.0, quality);
			    float shadowFade = u_LuceatState.y > 0.5 ? 1.0 - smoothstep(0.6 * shadowReach, shadowReach, length(pos)) : 0.0;
			    float dayCut = (1.0 - fade) * 8.0;
			    float sumPower = 0.0;
			    bool reached = false;
			    int slotCap = int(u_LuceatSun2.w + 0.5);
			    int taken = 0;
#ifdef LUCEAT_SPREAD
			    vec3 hueSum = vec3(0.0);
			    float hueWeight = 0.0;
#endif
			    for (int g = 0; g < luceatTexels && taken < slotCap; g++) {
			        uvec4 slots = texelFetch(@GRID@, ivec3(gc.x * @TEXELS@ + g, gc.y, gc.z), 0);
			        for (int c = 0; c < luceatPer; c++) {
			            uint id = slots[c];
			            if (id == 0u || taken >= slotCap) {
			                break;
			            }
			            taken++;
			            vec4 light = u_LuceatPosRadius[int(id) - 1];
			            float away = length(light.xyz - pos);
			            if ((light.w - dayCut) * 1.2 > away) {
			                reached = true;
			            }
			            float level = clamp((light.w - dayCut - away) / 15.0, 0.0, 1.0);
			            if (level <= 0.0) {
			                continue;
			            }
			            vec4 colour = u_LuceatColor[int(id) - 1];
			            float near = luceatCurve(level, clamp((light.w - dayCut) * 0.0666667, 0.0, 1.0));
			            sumPower += near * max(colour.r, max(colour.g, colour.b));
#ifdef LUCEAT_SPREAD
			            if ((int(colour.w + 0.5) & 1) != 0) {
			                hueSum += colour.rgb * near;
			                hueWeight += near;
			            }
#endif
			        }
			    }
			    if (!reached) {
			        return luceatFinish(total, placedCover, blockPart, fade);
			    }
			    sumPower = max(sumPower, 1.0e-4);
			    float invSum = 1.0 / sumPower;
			    vec3 shiny = vec3(0.0);
			    float bounce = u_LuceatMore.x * smoothstep(0.35, 0.6, quality);
			    float gloss = 0.0;
#ifdef LUCEAT_RAYS
			    if (u_LuceatMore.y > 0.001) {
			        ivec3 inner = ivec3(floor(pos + u_LuceatCamFrac.xyz - normal * 0.25)) + u_LuceatCamBlock.xyz;
			        ivec3 away = (inner >> 4) - u_LuceatVol.xyz;
			        if (all(lessThanEqual(abs(away), ivec3(u_LuceatVol.w)))) {
			            gloss = texelFetch(@SHINE@, luceatWrap(inner), 0).r * u_LuceatMore.y;
			        }
			        ivec3 ahead = ivec3(floor(pos + u_LuceatCamFrac.xyz + normal * 0.5)) + u_LuceatCamBlock.xyz;
			        ivec3 aheadAway = (ahead >> 4) - u_LuceatVol.xyz;
			        if (all(lessThanEqual(abs(aheadAway), ivec3(u_LuceatVol.w))) && texelFetch(@SHINE@, luceatWrap(ahead), 0).r > 0.99) {
			            gloss = 0.0;
			        }
			    }
#endif
			    vec3 viewDir = normalize(-pos);
			    int probes = 0;
			    int probeCap = int(u_LuceatMore.z * quality + 0.5);
			    vec3 live = vec3(0.0);
			    vec3 liveSquares = vec3(0.0);
			    taken = 0;
			    for (int g = 0; g < luceatTexels && taken < slotCap; g++) {
			        uvec4 slots = texelFetch(@GRID@, ivec3(gc.x * @TEXELS@ + g, gc.y, gc.z), 0);
			        for (int c = 0; c < luceatPer; c++) {
			            uint id = slots[c];
			            if (id == 0u || taken >= slotCap) {
			                break;
			            }
			            taken++;
			            int i = int(id) - 1;
			            vec4 light = u_LuceatPosRadius[i];
			            vec3 toLight = light.xyz - pos;
			            float away2 = dot(toLight, toLight);
			            float invDist = inversesqrt(max(away2, 1.0e-8));
			            float dist = away2 * invDist;
			            float level = clamp((light.w - dayCut - dist) * 0.0666667, 0.0, 1.0);
			            float bounceLevel = bounce > 0.001 ? clamp(((light.w - dayCut) * 1.2 - dist) * 0.0555556, 0.0, 1.0) : 0.0;
			            if (level <= 0.0 && bounceLevel <= 0.0) {
			                continue;
			            }
			            vec4 colour = u_LuceatColor[i];
			            vec3 tint = colour.rgb;
			            float basis = level / (4.0 - 3.0 * level);
			            float curved = luceatCurve(level, clamp((light.w - dayCut) * 0.0666667, 0.0, 1.0));
			            float share = curved * max(tint.r, max(tint.g, tint.b)) * invSum;
			            float keep = level > 0.0 ? luceatRamp(share, 0.006, 71.4286) : 1.0;
			            if (keep <= 0.0 && bounceLevel <= 0.0) {
			                continue;
			            }
			            curved *= keep;
			            basis *= keep;
			            vec3 dirToLight = toLight * invDist;
			            float ndotl = dot(normal, dirToLight);
			            float facing = mix(1.0, smoothstep(-0.35, 0.15, ndotl), u_LuceatOptions.y);
			            int flags = int(colour.w + 0.5);
			            bool placed = (flags & 1) != 0;
			            bool noShadow = (flags & 2) != 0;
			            int stored = ((flags >> 6) & 1023) - 1;
			            int shape = flags >> 16;
			            float strength = placed ? u_LuceatExtra.x : 1.0;
			            int vanillaReach = (flags >> 2) & 15;
			            if (placed && vanillaReach > 0) {
			                vec3 gap = abs(toLight);
			                float expected = float(vanillaReach) - (gap.x + gap.y + gap.z) - 1.0;
			                // the game's light goes round walls, so getting far less of it than a clear path
			                // would means something is in the way
			                strength *= 1.0 - smoothstep(0.5, 3.0, expected - v_LuceatLevel);
			            }
			            if (placed && level > 0.0) {
			                placedCover += basis;
			            }
			            float tintPeak = max(tint.r, max(tint.g, tint.b));
			            float power = 0.0;
			            if (level > 0.0 && facing > 0.0) {
			                float lambert = mix(1.0, 0.4 + 0.6 * clamp(dot(luceatBumped, dirToLight), 0.0, 1.0), u_LuceatOptions.y);
			                power = curved * lambert * facing * strength * luceatAim(shape, -toLight);
			            }
#ifdef LUCEAT_RAYS
			            // stored shadows are one lookup, so only the traced ones fade with distance
			            float shadowHere = stored >= 0 && u_LuceatState.y > 0.5 ? 1.0 : shadowFade;
			            bool shadowAny = shadowHere > 0.01 && !noShadow;
			            bool directShadowed = shadowAny && power * u_LuceatState.z * fade * tintPeak > 0.02;
			            vec3 kept = vec3(1.0);
			            if (directShadowed || (shadowAny && bounceLevel > 0.0 && ndotl < 0.6)) {
			                if (stored >= 0) {
			                    kept = luceatCached(pos, normal, light.xyz, stored);
			                } else if (probes < probeCap && curved * tintPeak * strength > 0.025) {
			                    probes++;
			                    kept = vec3(luceatProbe(pos, normal, light.xyz, dist));
			                }
			            }
#endif
			            if (level > 0.0 && facing > 0.0) {
			                vec3 visible = vec3(1.0);
#ifdef LUCEAT_RAYS
			                if (directShadowed) {
			                    visible = mix(vec3(1.0), kept, u_LuceatOptions.z * shadowHere);
			                }
#endif
			                vec3 direct = tint * (u_LuceatState.z * power) * visible;
			                live += direct;
			                liveSquares += direct * direct;
#ifdef LUCEAT_RAYS
			                if (gloss > 0.01 && ndotl > 0.0) {
			                    float spec = pow(max(dot(luceatBumped, normalize(dirToLight + viewDir)), 0.0), mix(28.0, 110.0, gloss)) * 0.22 * gloss * curved * strength;
			                    shiny += tint * (spec * u_LuceatState.z) * visible;
			                }
#endif
			            }
			            // eased out, a hard cut here drew circles on floors
			            float turnedAway = (1.0 - clamp(ndotl, 0.0, 1.0)) * (1.0 - smoothstep(0.2, 0.6, ndotl));
			            if (bounceLevel > 0.0 && turnedAway > 0.0) {
			                float curvedBounce = bounceLevel / (4.0 - 3.0 * bounceLevel);
			                float seen = 1.0;
#ifdef LUCEAT_RAYS
			                if (shadowAny) {
			                    seen = mix(1.0, dot(kept, vec3(0.3333333)), u_LuceatOptions.z * shadowHere);
			                }
#endif
			                vec3 reflected = tint * (u_LuceatState.z * bounce * 0.2 * curvedBounce * turnedAway * strength * seen);
			                live += reflected;
			                liveSquares += reflected * reflected;
			            }
			        }
			    }
			    vec3 inGrid = pos + u_LuceatCamFrac.xyz + vec3(u_LuceatCamBlock.xyz - u_LuceatGridOrigin.xyz);
			    vec3 gridSpan = vec3(@GX@.0, @GY@.0, @GZ@.0) * 8.0;
			    vec3 gridEdge = min(inGrid, gridSpan - inGrid);
			    float gridFade = smoothstep(0.0, 32.0, min(gridEdge.x, gridEdge.z)) * smoothstep(0.0, 12.0, gridEdge.y);
			    total += mix(live, sqrt(liveSquares), 0.7) * gridFade;
#ifdef LUCEAT_SPREAD
			    if (u_LuceatExtra.w > 0.001) {
			        vec3 q = pos + normal * 0.6;
			        vec3 tc = (vec3(u_LuceatCamBlock.xyz & 63) + q + u_LuceatCamFrac.xyz) / 64.0;
			        float edge = 1.0 - smoothstep(20.0, 28.0, max(abs(q.x), max(abs(q.y), abs(q.z))));
			        float direct = max(total.r, max(total.g, total.b));
			        vec3 field = texture(@SPREAD@, tc).rgb * 1.4667;
			        float peak = max(field.r, max(field.g, field.b));
			        if (peak > 0.001) {
			            float level = min(peak, 1.0);
			            field *= pow(level / (4.0 - 3.0 * level), u_LuceatBakeParams.z) / peak;
			        }
			        // the field only covers blocks near you, so placed lights bend along the game's own
			        // block light instead, which is the same at any distance
			        vec3 bent = field * edge;
			        if (hueWeight > 0.0) {
			            float flood = v_LuceatLevel / 15.0;
			            bent = max(bent, hueSum * (flood / (4.0 - 3.0 * flood) / hueWeight));
			        }
			        total += bent * (u_LuceatState.z * u_LuceatExtra.w * (1.0 - smoothstep(0.0, 0.6, direct)));
			    }
#endif
			    luceatSpec = shiny / (1.0 + 3.0 * shiny) * fade;
			    return luceatFinish(total, placedCover, blockPart, fade);
			}
			"""
			.replace("@AIM@", EmissionShape.glsl())
			.replace("@SHAPE_COUNT@", Integer.toString(EmissionShape.COUNT))
			.replace("@UBO@", BLOCK_DECL)
			.replace("@WAVES@", WAVES)
			.replace("@BLOCK@", LightBuffer.BLOCK_NAME)
			.replace("@LIGHTS@", Integer.toString(LightBuffer.MAX_LIGHTS))
			.replace("@SAMPLER@", ShadowVolume.SAMPLER)
			.replace("@PATTERNS@", PatternAtlas.SAMPLER)
			.replace("@SHAPES@", ShapeMasks.SAMPLER)
			.replace("@GRID@", LightGrid.SAMPLER)
			.replace("@ENTBLOCK@", EntityShadows.BLOCK_NAME)
			.replace("@CASTERS@", Integer.toString(EntityShadows.MAX_CASTERS))
			.replace("@BOXVEC@", Integer.toString(EntityShadows.BOX_VECTORS))
			.replace("@SHINE@", ShadowVolume.SHINE_SAMPLER)
			.replace("@SAND@", Float.toString(Shine.SAND))
			.replace("@SNOW@", Float.toString(Shine.SNOW))
			.replace("@BRICKS@", ShadowVolume.BRICK_SAMPLER)
			.replace("@CACHE@", ShadowCache.SAMPLER)
			.replace("@SUNVOL@", SunCache.SAMPLER)
			.replace("@SUN_X@", Integer.toString(SunCache.SIDE_X))
			.replace("@SUN_Y@", Integer.toString(SunCache.SIDE_Y))
			.replace("@SUN_Z@", Integer.toString(SunCache.SIDE_Z))
			.replace("@SUN_NEAR_A@", "4.0")
			.replace("@SUN_NEAR_B@", "9.0")
			.replace("@SUN_RUN@", "12.0")
			.replace("@SUN_STEPS@", "32")
			.replace("@CACHE_HALF@", ShadowCache.HALF + ".0")
			.replace("@CACHE_SIDE@", ShadowCache.SIDE + ".0")
			.replace("@CACHE_INV@", Float.toString(1.0F / ShadowCache.ATLAS))
			.replace("@CACHE_AXIS@", Integer.toString(ShadowCache.AXIS))
			.replace("@CACHE_REACH@", Double.toString(ShadowCache.RADIUS * ShadowCache.RADIUS))
			.replace("@CACHE_FADE@", Double.toString((ShadowCache.RADIUS - 3.5) * (ShadowCache.RADIUS - 3.5)))
			.replace("@SPREAD@", LightSpread.SAMPLER)
			.replace("@BAKELIGHT@", LightVolume.LIGHT_SAMPLER)
			.replace("@BAKEDIR@", LightVolume.DIRECTION_SAMPLER)
			.replace("@BAKEEMIT@", LightVolume.EMIT_SAMPLER)
			.replace("@EMITMAP@", EmitterMap.SAMPLER)
			.replace("@EMITTEX@", EmissionAtlas.SAMPLER)
			.replace("@RIVERSPAN@", RiverMap.SIZE * RiverMap.STEP + ".0")
			.replace("@RIVER@", RiverMap.SAMPLER)
			.replace("@RIVERORIGIN@", RiverMap.ORIGIN)
			.replace("@BAKE_X@", Integer.toString(LightVolume.SIDE_X))
			.replace("@BAKE_Y@", Integer.toString(LightVolume.SIDE_Y))
			.replace("@BAKE_Z@", Integer.toString(LightVolume.SIDE_Z))
			.replace("@GX@", Integer.toString(LightGrid.GX))
			.replace("@GY@", Integer.toString(LightGrid.GY))
			.replace("@GZ@", Integer.toString(LightGrid.GZ))
			.replace("@TEXELS@", Integer.toString(LightGrid.SLOTS / 4))
			.replace("@DIM@", Integer.toString(ShadowVolume.DIMENSION))
			.replace("@RES@", Integer.toString(ShapeMasks.RES))
			.replace("@PER_ROW@", Integer.toString(ShapeMasks.PER_ROW))
			.replace("@TILE_W@", Integer.toString(ShapeMasks.TILE_WIDTH))
			.replace("@TILE_H@", Integer.toString(ShapeMasks.TILE_HEIGHT))
			.replace("@HALF_RES@", ShapeMasks.RES / 2 + ".0")
			.replace("@STEPS@", Integer.toString(ShapeMasks.RES * 3));

	private static boolean vertexPatched;
	private static ShaderVariant current;
	private static ShaderVariant built;
	private static boolean bakeCompiled;

	private TerrainShaderPatch() {
	}

	public static ShaderVariant built() {
		return built;
	}

	public static boolean bakeCompiled() {
		return bakeCompiled;
	}

	public static String apply(Identifier id, String source) {
		if (!NAMESPACE.equals(id.getNamespace())) {
			return source;
		}
		me.bewf.luceat.client.light.GlLookups.forget();
		if (VERTEX_PATH.equals(id.getPath())) {
			current = ShaderVariant.wanted();
			built = current;
			bakeCompiled = LightVolume.capable();
			if (current == ShaderVariant.OFF) {
				vertexPatched = false;
				return source;
			}
			String patched = patchVertex(source);
			vertexPatched = patched != null;
			return orOriginal(id, source, patched);
		}
		if (FRAGMENT_PATH.equals(id.getPath()) && vertexPatched) {
			return orOriginal(id, source, patchFragment(source));
		}
		return source;
	}

	private static String patchVertex(String source) {
		String water = VERTEX_WATER.replace("@UBO@", BLOCK_DECL).replace("@WAVES@", WAVES)
			.replace("@SHINE@", ShadowVolume.SHINE_SAMPLER).replace("@DIM@", Integer.toString(ShadowVolume.DIMENSION))
			.replace("@BLOCK@", LightBuffer.BLOCK_NAME)
			.replace("@LIGHTS@", Integer.toString(LightBuffer.MAX_LIGHTS))
			.replace("@RIVERSPAN@", RiverMap.SIZE * RiverMap.STEP + ".0")
			.replace("@RIVER@", RiverMap.SAMPLER)
			.replace("@RIVERORIGIN@", RiverMap.ORIGIN);
		String patched = replaceOnce(source, "flat out uint v_Material;", "flat out uint v_Material;\nout vec3 v_LuceatPos;\nout vec4 v_LuceatBase;\nout float v_LuceatLevel;\nflat out float v_LuceatWet;" + water);
		patched = replaceOnce(patched, "vec3 position = _vert_position + translation;", "vec3 position = _vert_position + translation;\n    position.y += luceatSurfaceLift(position);\n    v_LuceatWet = luceatIsWater();\n    position += luceatWind(position, _vert_tex_light_coord.y);\n    v_LuceatPos = position;");
		return replaceOnce(patched, "v_Color = _vert_color * texture(u_LightTex, _vert_tex_light_coord);", "v_Color = _vert_color * texture(u_LightTex, _vert_tex_light_coord);\n    v_LuceatBase = _vert_color * texture(u_LightTex, vec2(0.0, _vert_tex_light_coord.y));\n    v_LuceatLevel = clamp(_vert_tex_light_coord.x * 16.0 - 0.5, 0.0, 15.0);");
	}

	private static String patchFragment(String source) {
		String defines = (current.rays() ? "\n#define LUCEAT_RAYS 1" : "") + (current.spread() ? "\n#define LUCEAT_SPREAD 1" : "") + (bakeCompiled ? "\n#define LUCEAT_BAKE 1" : "");
		String lighting = defines + FRAGMENT_LIGHTING;
		String patched = replaceOnce(source, "flat in uint v_Material;", "flat in uint v_Material;\n" + lighting);
		patched = replaceOnce(patched, "color *= v_Color;", "vec3 luceatAlbedo = color.rgb;\n    vec3 luceatFaceNormal = luceatNormal(v_LuceatPos);\n    float luceatWater = luceatWaterMask(color.a, v_LuceatPos, luceatFaceNormal, v_Color);\n    float luceatDepth = luceatWater > 0.0 ? (luceatFaceNormal.y < 0.0 ? 1.0 : luceatWaterDepth(v_LuceatPos)) : 0.0;\n    vec3 luceatTilted = luceatRelief(v_TexCoord, v_LuceatPos, luceatFaceNormal);\n    luceatBumped = luceatWater > 0.0 ? luceatFaceNormal : luceatTilted;\n    if (luceatWater > 0.0) {\n        color = luceatWaterBase(color, luceatDepth);\n        luceatAlbedo = color.rgb;\n    }\n    color = luceatPortal(u_BlockTex, v_TexCoord, v_LuceatPos, luceatFaceNormal, color);\n    luceatAlbedo = luceatWater > 0.0 ? luceatAlbedo : color.rgb;\n    color *= luceatWater > 0.0 ? luceatWaterTint(v_Color, luceatDepth) : v_Color;\n    if (luceatPortalHit) {\n        color.rgb = luceatAlbedo;\n    }");
		return replaceOnce(patched, "fragColor = _linearFog(", "if (!luceatPortalHit) {\n    vec3 luceatSunTerm = luceatSun(v_LuceatPos, luceatFaceNormal, v_LuceatBase);\n    color.rgb += luceatAlbedo * luceatLight(v_LuceatPos, luceatFaceNormal, v_Color, v_LuceatBase);\n    float luceatSunRelief = clamp((max(dot(luceatBumped, u_LuceatSun.xyz), 0.0) + 0.15) / (max(dot(luceatFaceNormal, u_LuceatSun.xyz), 0.0) + 0.15), 0.5, 1.5);\n    color.rgb += luceatAlbedo * luceatSunTerm * luceatSunRelief * (luceatWater > 0.0 ? 0.5 : 1.0);\n    color.rgb = max(color.rgb, vec3(0.0));\n    color.rgb /= max(max(color.r, max(color.g, color.b)), 1.0);\n    color.rgb += luceatSpec;\n    color.rgb = luceatEmit(color.rgb, luceatAlbedo, v_LuceatPos, luceatFaceNormal, v_TexCoord);\n    if (luceatWater > 0.0) {\n        vec4 gleam = luceatWaterGleam(v_LuceatPos, luceatFaceNormal, v_LuceatBase);\n        color.rgb = color.rgb * (1.0 - (luceatFaceNormal.y > 0.0 ? gleam.a : 0.0)) + gleam.rgb;\n        color.a = mix(color.a, 1.0, gleam.a);\n    }\n    color.rgb += luceatGlitter(v_LuceatPos, luceatFaceNormal, v_LuceatBase);\n    color.rgb = luceatGroundFog(color.rgb, v_LuceatPos);\n    }\n\n    fragColor = _linearFog(");
	}

	private static String replaceOnce(String source, String anchor, String replacement) {
		if (source == null) {
			return null;
		}
		int first = source.indexOf(anchor);
		if (first < 0 || source.indexOf(anchor, first + 1) >= 0) {
			return null;
		}
		return source.replace(anchor, replacement);
	}

	private static String orOriginal(Identifier id, String source, String patched) {
		if (patched == null) {
			Luceat.LOGGER.warn("Could not patch shader {}", id);
			return source;
		}
		return patched;
	}
}
