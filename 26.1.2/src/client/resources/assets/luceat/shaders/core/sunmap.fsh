#version 330

// The blocks as the sun sees them: how far each ray gets before something solid stops it,
// where it first passes through something tinted, and how much survives.

uniform usampler3D u_LuceatVoxels;
uniform sampler3D u_LuceatBricks;
uniform sampler2D u_LuceatPatterns;
uniform sampler2D u_LuceatShapes;

layout(std140) uniform SunMapData {
    vec4 MapU;
    vec4 MapV;
    vec4 MapS;
    ivec4 MapCell;
    ivec4 MapVol;
    vec4 MapMid;
};

in vec2 texCoord;

out vec4 fragColor;

ivec3 wrapped(ivec3 cell) {
    // % on a negative int is undefined, and some cards read the wrong block
    return (cell + DIM * 262144) % DIM;
}

bool known(ivec3 world) {
    return all(lessThanEqual(abs((world >> 4) - MapVol.xyz), ivec3(MapVol.w)));
}

vec3 pattern(uint id, vec3 hit, ivec3 cell, int axis, bool positiveFace) {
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
    return texelFetch(u_LuceatPatterns, tile + min(ivec2(uv * 16.0), ivec2(15)), 0).rgb;
}

// distance at which the block's shape turns solid, or -1 when light gets through
float carve(uint tile, vec3 origin, vec3 dir, ivec3 cell, float t0, float t1, vec3 sgn, vec3 safe, inout vec3 trans, inout float soft) {
    vec3 local = (origin + dir * t0 - vec3(cell)) * float(RES) + dir * 0.01;
    local = clamp(local, vec3(0.0), vec3(float(RES) - 0.001));
    ivec3 v = ivec3(floor(local));
    vec3 tDelta = 1.0 / (safe * float(RES));
    vec3 tMax = vec3(t0) + (vec3(v) + max(sgn, 0.0) - local) * sgn / (safe * float(RES));
    ivec3 stepCell = ivec3(sgn);
    ivec2 base = ivec2(int(tile % uint(PER_ROW)) * TILE_W, int(tile / uint(PER_ROW)) * TILE_H);
    float t = t0;
    for (int k = 0; k < RES * 3; k++) {
        float tNext = min(tMax.x, min(tMax.y, tMax.z));
        vec3 vt = texelFetch(u_LuceatShapes, base + ivec2(v.z * RES + v.x, v.y), 0).rgb;
        if (vt.r < 0.999 || vt.g < 0.999 || vt.b < 0.999) {
            if (max(vt.r, max(vt.g, vt.b)) < 0.03) {
                return t;
            }
            soft = min(soft, t);
            trans *= pow(max(vt, vec3(0.03)), vec3(max(min(tNext, t1) - t, 0.0) * float(RES)));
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
        if (any(lessThan(v, ivec3(0))) || any(greaterThan(v, ivec3(RES - 1)))) {
            break;
        }
    }
    return -1.0;
}

void main() {
    vec2 plane = (texCoord * 2.0 - 1.0) * MapU.w + MapMid.xy;
    float len = 2.0 * MapV.w;
    vec3 origin = MapU.xyz * plane.x + MapV.xyz * plane.y + MapS.xyz * MapV.w;
    vec3 dir = -MapS.xyz;
    ivec3 cell = ivec3(floor(origin));
    vec3 sgn = vec3(dir.x >= 0.0 ? 1.0 : -1.0, dir.y >= 0.0 ? 1.0 : -1.0, dir.z >= 0.0 ? 1.0 : -1.0);
    vec3 safe = max(abs(dir), vec3(1.0e-5));
    vec3 tDelta = 1.0 / safe;
    vec3 tMax = (vec3(cell) + max(sgn, 0.0) - origin) * sgn / safe;
    ivec3 stepCell = ivec3(sgn);
    float tEntry = 0.0;
    int entryAxis = 1;
    vec3 trans = vec3(1.0);
    float soft = len;
    float solid = len;
    for (int i = 0; i < 260; i++) {
        ivec3 world = cell + MapCell.xyz;
        if (!known(world) || texelFetch(u_LuceatBricks, wrapped(world) >> 2, 0).r <= 0.0) {
            ivec3 corner = ((world >> 2) << 2) - MapCell.xyz;
            vec3 reach = (vec3(corner) + 4.0 * max(sgn, 0.0) - origin) * sgn / safe;
            float tb = min(reach.x, min(reach.y, reach.z));
            if (tb >= len) {
                break;
            }
            entryAxis = reach.x <= reach.y && reach.x <= reach.z ? 0 : (reach.y <= reach.z ? 1 : 2);
            ivec3 next = clamp(ivec3(floor(origin + dir * tb)), corner, corner + ivec3(3));
            next[entryAxis] = corner[entryAxis] + (sgn[entryAxis] > 0.0 ? 4 : -1);
            cell = next;
            tMax = max((vec3(next) + max(sgn, 0.0) - origin) * sgn / safe, vec3(tb));
            tEntry = tb;
            continue;
        }
        float tExit = min(tMax.x, min(tMax.y, tMax.z));
        int exitAxis = tMax.x <= tMax.y && tMax.x <= tMax.z ? 0 : (tMax.y <= tMax.z ? 1 : 2);
        uint id = texelFetch(u_LuceatVoxels, wrapped(world), 0).r;
        if (id == 1u) {
            solid = tEntry;
            break;
        }
        if (id > 1u) {
            if ((id & 32768u) != 0u) {
                if ((id & 16384u) != 0u) {
                    uint tile = id & 16383u;
                    ivec2 at = ivec2(int(tile % uint(PER_ROW)) * TILE_W, int(tile / uint(PER_ROW)) * TILE_H + RES);
                    trans *= pow(max(texelFetch(u_LuceatShapes, at, 0).rgb, vec3(0.03)), vec3(max(min(tExit, len) - tEntry, 0.0) * float(RES / 2)));
                    soft = min(soft, tEntry);
                } else {
                    float hit = carve(id & 16383u, origin, dir, cell, tEntry, min(tExit, len), sgn, safe, trans, soft);
                    if (hit >= 0.0) {
                        solid = hit;
                        break;
                    }
                }
            } else {
                // leaves and panes: the texture on the face the ray enters, then on the one it leaves by
                vec3 near = pattern(id, origin + dir * tEntry, cell, entryAxis, sgn[entryAxis] < 0.0);
                vec3 far = pattern(id, origin + dir * tExit, cell, exitAxis, sgn[exitAxis] > 0.0);
                if (max(near.r, max(near.g, near.b)) < 0.03) {
                    solid = tEntry;
                    break;
                }
                if (max(far.r, max(far.g, far.b)) < 0.03) {
                    solid = tExit;
                    break;
                }
                vec3 through = near * far;
                if (max(through.r, max(through.g, through.b)) < 0.999) {
                    soft = min(soft, tEntry);
                    trans *= through;
                }
            }
            if (max(trans.r, max(trans.g, trans.b)) < 0.05) {
                solid = tEntry;
                break;
            }
        }
        if (tExit >= len) {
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
    float share = clamp(solid / len, 0.0, 1.0) * 255.0;
    fragColor = vec4(floor(share) / 255.0, fract(share), clamp(soft / len, 0.0, 1.0), dot(trans, vec3(0.3333333)));
}
