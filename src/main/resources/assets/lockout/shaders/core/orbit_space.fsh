#version 330
#extension GL_ARB_separate_shader_objects : require

/* What the camera of the orbital railgun sees between the ground and the station: the world as a ball, its clouds, its air and the stars. */
#include <lockout:orbit.glsl>

/* Colour and height of the land around, finer in the middle than at the edges. See OrbitMap. */
uniform sampler2D MapSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float SIZE = 512.0;
const float AIR = 150.0;

vec2 place(vec2 m) {
    m += Map.xy;
    float d = max(length(m), 0.001);
    return m / d * asinh(d / Map.z) / Map.w * 0.5 + 0.5;
}

/* Blocks between two points of the map, around the middle and away from it */
vec2 grain(vec2 m) {
    float x = max(length(m + Map.xy) / Map.z, 0.001);
    return Map.z * Map.w * 2.0 / SIZE * vec2(x / asinh(x), sqrt(1.0 + x * x));
}

vec4 land(vec2 m, float lod) {
    return textureLod(MapSampler, place(m), lod);
}

float high(vec2 m, float lod) {
    return (land(m, lod).a * 255.0 - 128.0) * 2.0;
}

float fbm(vec2 p, int n) {
    float sum = 0.0, a = 0.5;
    for (int i = 0; i < n; i++) {
        sum += a * noise(p);
        p = mat2(1.6, 1.2, -1.2, 1.6) * p + 17.3;
        a *= 0.5;
    }
    return sum;
}

/* 0 for blue sky, 1 for thick clouds. The same shapes from everywhere, with more and more detail from close by. */
float cloud(vec2 m, float foot) {
    vec2 q = m + vec2(Back.w * 14.0, 0.0);
    float box = max(12.0, foot);
    /* From below they are made of boxes, like the ones that everybody knows. */
    if (foot < 9.0) q = (floor(q / box) + 0.5) * box;
    vec2 swirl = vec2(fbm(q / 5200.0 + 3.0, 3), fbm(q / 5200.0 + 41.0, 3)) - 0.44;
    vec2 w = q + swirl * 5200.0;
    float big = fbm(w / 3600.0, 3), fine = fbm((q + swirl * 2100.0) / 620.0, foot < 60.0 ? 5 : 4);
    float c = big * 0.62 + fine * 0.55 - 0.02;
    return smoothstep(0.53, 0.74, c);
}

float noise2(vec2 i, vec2 f) {
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float lump(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec2 o = vec2(37.0, 17.0);
    return mix(noise2(i.xy + i.z * o, f.xy), noise2(i.xy + (i.z + 1.0) * o, f.xy), f.z);
}

float fog(vec3 p, int n) {
    float sum = 0.0, a = 0.5;
    for (int i = 0; i < n; i++) {
        sum += a * lump(p);
        p = p.zxy * 2.07 + 11.3;
        a *= 0.5;
    }
    return sum;
}

vec3 stars(vec3 d) {
    vec3 sum = vec3(0.0);
    vec3 a = abs(d);
    vec2 f = a.x > a.y && a.x > a.z ? d.yz / d.x + (d.x > 0.0 ? 0.0 : 9.0) : a.y > a.z ? d.xz / d.y + (d.y > 0.0 ? 20.0 : 31.0) : d.xy / d.z + (d.z > 0.0 ? 43.0 : 57.0);
    /* a band of light across the sky */
    vec3 pole = normalize(vec3(0.55, 0.32, -0.77));
    float off = dot(d, pole) + 0.16 * (fog(d * 2.2 + 3.0, 3) - 0.45), band = exp(-off * off * 26.0);
    float dust = fog(d * 5.0 + 5.0, 5), lanes = smoothstep(0.40, 0.66, fog(d * 7.0 + 60.0, 5));
    sum += band * band * (0.15 + dust) * mix(vec3(0.030, 0.034, 0.060), vec3(0.085, 0.060, 0.052), dust) * (1.0 - 0.85 * lanes);
    /* thin green and violet fog far away */
    sum += vec3(0.004, 0.017, 0.013) * pow(fog(d * 2.6 + 90.0, 4) * 1.5, 4.0);
    sum += vec3(0.012, 0.005, 0.020) * pow(fog(d * 2.1 + 30.0, 4) * 1.5, 4.0);
    float pixel = Right.w * 2.0 / Aim.w;
    for (int i = 0; i < 3; i++) {
        float cells = i == 0 ? 22.0 : i == 1 ? 60.0 : 130.0;
        vec2 g = f * cells, id = floor(g);
        float h = hash(id + float(i) * 71.0);
        if (h < 0.955 - 0.11 * band * float(i)) continue;
        vec2 at = vec2(hash(id + 13.7), hash(id + 91.1)) * 0.7 + 0.15;
        vec2 o = abs(fract(g) - at) / cells;
        /* small squares, as they should be here */
        float r = max(o.x, o.y), wide = max(pixel * 0.7, i == 0 ? 0.0012 : 0.0005);
        float power = (i == 0 ? 1.3 : i == 1 ? 0.5 : 0.22) * (0.25 + 1.6 * pow(hash(id + 5.0), 5.0));
        float tint = hash(id + 33.0);
        vec3 c = tint < 0.25 ? vec3(0.7, 0.82, 1.0) : tint > 0.85 ? vec3(1.0, 0.78, 0.56) : vec3(1.0);
        sum += c * power * (1.0 - smoothstep(wide * 0.7, wide * 1.3, r));
        if (i == 0) sum += c * power * 0.06 * exp(-r / wide * 0.5);
    }
    return sum;
}

vec3 sky(vec3 rd) {
    vec3 c = stars(rd);
    /* the sun: a square, with light around it */
    float d = dot(rd, Sun.xyz);
    if (d > 0.0) {
        vec3 u = normalize(cross(vec3(0.0, 1.0, 0.0), Sun.xyz)), v = cross(Sun.xyz, u);
        vec2 p = vec2(dot(rd, u), dot(rd, v)) / d;
        float r = max(abs(p.x), abs(p.y));
        c += vec3(1.0, 0.93, 0.8) * (14.0 * (1.0 - smoothstep(0.030, 0.034, r)) + 0.55 * exp(-length(p) * 9.0) + 0.16 * exp(-length(p) * 2.6));
    }
    return c;
}

/* Light that is held by the air above the edge of the ball. */
vec3 air(vec3 rd, float b) {
    vec3 oc = -Centre.xyz;
    float R = Centre.w;
    if (b > 0.0) return vec3(0.0);
    vec3 close = oc - rd * b;
    float up = length(close) - R;
    vec3 n = normalize(close);
    float day = smoothstep(-0.28, 0.45, dot(n, Sun.xyz));
    float thick = exp(-max(up, 0.0) / (R * 0.0125)), wide = exp(-max(up, 0.0) / (R * 0.042));
    vec3 c = vec3(0.36, 0.66, 1.0) * thick * 1.25 + vec3(0.10, 0.30, 0.85) * wide * 0.42;
    /* where the sun goes down it gets warm */
    float dusk = exp(-pow(dot(n, Sun.xyz) * 5.0, 2.0));
    if (StationEye.w > 0.5) c = StationEye.w > 1.5 ? c.bbb * vec3(0.50, 0.30, 0.62) * 0.5 : c.bbb * vec3(1.0, 0.26, 0.10) * 0.8;
    c = mix(c, vec3(1.0, 0.48, 0.2) * (thick + 0.2 * wide), dusk * 0.5);
    return c * day;
}

vec3 beam(vec3 rd, float far) {
    vec3 load = vec3(0.0);
    if (Show.z > 0.0) {
        /* what gathers in front of the barrel, with sparks that fall into it */
        float dist = length(Muzzle.xyz), r = length(cross(rd, Muzzle.xyz)), power = Show.z * Show.z * (0.8 + 0.2 * sin(Back.w * 60.0));
        if (dot(rd, Muzzle.xyz) > 0.0) {
            vec3 q = (rd * dist - Muzzle.xyz) / 40.0;
            float turn = atan(dot(q, Up.xyz), dot(q, Right.xyz));
            float spikes = pow(noise(vec2(turn * 5.0, r * 0.05 + Back.w * 7.0)), 3.0);
            load = vec3(0.7, 1.0, 0.78) * exp(-r * r / (14.0 * power + 0.5)) * 9.0 * power;
            load += vec3(0.10, 1.0, 0.28) * power * (1.6 * exp(-r / 7.0) + 0.30 * exp(-r / 26.0) + spikes * 1.5 * exp(-r / 22.0));
        }
    }
    if (Show.w <= 0.0 || Muzzle.w <= 0.0) return load;
    /* the shortest way between the look and the beam */
    vec3 w = -Muzzle.xyz, d = Aim.xyz;
    float a = dot(rd, d), e = dot(d, w), f = dot(rd, w), den = max(1.0 - a * a, 1e-6);
    float s = (a * e - f) / den, k = clamp((e - a * f) / den, 0.0, Muzzle.w);
    s = max(dot(Muzzle.xyz + d * k, rd), 0.0);
    if (s > far) return load;
    float r = length(rd * s - Muzzle.xyz - d * k);
    float thin = max(1.0, s * Right.w * 2.0 / Aim.w / 1.1);
    float wide = 3.0 * Show.w * max(1.0, thin);
    float pulse = 0.85 + 0.15 * sin(k * 0.05 - Back.w * 90.0);
    /* rings of light run along it */
    float knots = pow(0.5 + 0.5 * sin(k * 0.012 - Back.w * 34.0), 12.0);
    float q = r / wide;
    vec3 c = vec3(0.75, 1.0, 0.8) * exp(-q * q * 1.3) * 9.0 + vec3(0.12, 1.0, 0.28) * (exp(-q * 0.8) * 2.2 + 0.35 / (1.0 + q * q * 0.05)) * pulse;
    c += vec3(0.3, 1.0, 0.45) * knots * exp(-q * 0.35) * 1.6;
    return c * Show.w + load;
}

void main() {
    vec3 rd = lockout_ray(texCoord), oc = -Centre.xyz;
    float R = Centre.w, b = dot(oc, rd);
    float root = b * b - Eye.w;
    float pixel = Right.w * 2.0 / Aim.w;
    vec3 col;
    float far = 1e9;
    if (root > 0.0 && b < 0.0) {
        /* The usual formula is too coarse for numbers this big. */
        float t = Eye.w / (-b + sqrt(root));
        far = t;
        vec3 p = Eye.xyz + rd * t, n = normalize(vec3(p.x, p.y + R, p.z));
        float flat_ = length(n.xz);
        vec2 m = flat_ < 0.01 ? p.xz : n.xz / flat_ * atan(flat_, n.y) * R;
        float facing = max(dot(n, -rd), 0.0), foot = t * pixel / max(facing, 0.12);
        vec2 g = grain(m);
        float lod = clamp(log2(foot / sqrt(g.x * g.y)), 0.0, 6.0);
        vec4 ground = land(m, lod);
        float h = (ground.a * 255.0 - 128.0) * 2.0;

        /* Mountains: a little taller than they are, the higher the camera is. */
        float e = max(max(g.x, g.y) * 0.9, foot), tall = mix(1.0, 7.0, smoothstep(300.0, 6000.0, t));
        float dx = high(m + vec2(e, 0), lod) - high(m - vec2(e, 0), lod), dz = high(m + vec2(0, e), lod) - high(m - vec2(0, e), lod);
        bool wet = h < 63.0;
        vec3 east = normalize(vec3(n.y, -n.x, 0.0) + vec3(1e-5, 0, 0)), south = cross(east, n);
        vec3 bump = wet ? n : normalize(n - (east * dx + south * dz) * tall / (2.0 * e));

        /* Blocks. One sees them only as a grain that never gets smaller than a pixel. */
        float cell = exp2(ceil(log2(max(foot * 1.7, 1.0))));
        vec2 id = floor((m + Map.xy) / cell);
        float grainy = hash(id) - 0.5, coarse = hash(floor(id / 4.0) + 7.0) - 0.5;
        vec3 c = ground.rgb * ground.rgb;
        float sun = dot(bump, Sun.xyz), day = smoothstep(-0.12, 0.25, dot(n, Sun.xyz));
        vec3 light = vec3(1.0, 0.95, 0.86) * max(sun, 0.0) * 1.5 * day + vec3(0.20, 0.27, 0.40) * (0.12 + 0.55 * day);
        vec3 s = normalize(Sun.xyz - rd);
        if (wet && StationEye.w > 1.5) {
            /* nothing at all between the islands */
            col = vec3(0.006, 0.003, 0.012) + stars(reflect(rd, n)) * 0.12;
        } else if (wet && StationEye.w > 0.5) {
            /* seas of lava, with a crust on them */
            float crust = fbm(m / max(foot * 3.0, 26.0) + Back.w * 0.05, 4);
            col = mix(vec3(1.0, 0.17, 0.02) * 1.25, vec3(0.13, 0.02, 0.008), smoothstep(0.34, 0.58, crust)) * (0.8 + 0.4 * smoothstep(40.0, 63.0, h));
        } else if (wet) {
            float deep = clamp((63.0 - h) / 42.0, 0.0, 1.0);
            vec3 shallow = mix(c * 0.75, vec3(0.03, 0.27, 0.33), 0.5);
            c = mix(shallow, c * vec3(0.10, 0.15, 0.30), smoothstep(0.0, 0.42, deep));
            c *= 1.0 + 0.10 * grainy;
            /* the sun in the waves */
            vec2 wave = vec2(noise(m / max(foot * 1.5, 9.0) + Back.w), noise(m / max(foot * 1.5, 9.0) + 40.0 - Back.w)) - 0.5;
            vec3 wn = normalize(n + (east * wave.x + south * wave.y) * 0.10);
            col = c * light + vec3(1.0, 0.86, 0.66) * day * (pow(max(dot(wn, s), 0.0), 160.0) * 1.5 + pow(max(dot(n, s), 0.0), 18.0) * 0.16);
        } else {
            c *= 1.0 + 0.34 * grainy + 0.22 * coarse;
            /* steep walls are stone */
            col = c * light;
        }
        /* At night only as bright as it is down there, until the camera has reached the sun. */
        col *= mix(mix(0.12, 1.0, Sun.w), 1.0, smoothstep(200.0, 3000.0, t));

        float seen = smoothstep(160.0, 900.0, Eye.y);
        if (seen > 0.0) {
            vec2 to = Sun.xz / max(Sun.y, 0.35) * AIR * 1.4;
            float shade = cloud(m + to, foot + 6.0);
            col *= 1.0 - 0.62 * shade * seen * day;
            float c0 = cloud(m, foot);
            /* lit from the side of the sun, darker where they are thick behind */
            float c1 = cloud(m + normalize(Sun.xz + 1e-4) * max(90.0, foot * 2.0), foot);
            float body = clamp(0.80 + (c0 - c1) * 0.55, 0.45, 1.15);
            vec3 puff = StationEye.w > 1.5 ? vec3(0.30, 0.22, 0.36) : StationEye.w > 0.5 ? vec3(0.22, 0.10, 0.08) : vec3(1.0, 0.985, 0.96);
            if (StationEye.w > 0.5) c0 *= 0.6;
            vec3 white = puff * body * (max(dot(n, Sun.xyz), 0.0) * 1.35 + 0.12) * day + vec3(0.02, 0.028, 0.045);
            col = mix(col, white, c0 * 0.94 * seen);
        }

        /* The beam has arrived: light under the clouds, and a ring that runs around the world. */
        if (Hit.x >= 0.0) {
            float d = length(m), age = Hit.x;
            float ring = age * 5200.0 * (1.0 - 0.22 * age);
            float w = 90.0 + age * 260.0;
            col += vec3(0.16, 1.0, 0.34) * exp(-pow((d - ring) / w, 2.0)) * 2.6 / (1.0 + age * 2.4);
            col += vec3(0.16, 1.0, 0.34) * exp(-pow((d - ring * 0.55) / w, 2.0)) * 1.1 / (1.0 + age * 3.0);
            col += vec3(0.5, 1.0, 0.6) * exp(-d / (190.0 + 420.0 * min(age * 3.0, 1.0))) * 7.0;
            col += vec3(0.10, 0.9, 0.25) * exp(-d / (900.0 + 1700.0 * min(age, 1.0))) * 0.8;
        }

        /* Air between the ground and the eye. */
        float haze = pow(1.0 - facing, 3.2) * smoothstep(400.0, 9000.0, t);
        vec3 blue = mix(vec3(0.30, 0.60, 1.0), vec3(1.0, 0.5, 0.25), exp(-pow(dot(n, Sun.xyz) * 5.0, 2.0)) * 0.55);
        if (StationEye.w > 0.5) blue = StationEye.w > 1.5 ? vec3(0.30, 0.16, 0.42) : vec3(0.85, 0.20, 0.08);
        col = mix(col, blue * (0.05 + 1.15 * smoothstep(-0.2, 0.4, dot(n, Sun.xyz))), clamp(haze * 0.92, 0.0, 1.0));
        col += (StationEye.w > 0.5 ? vec3(0.16, 0.05, 0.05) : vec3(0.05, 0.12, 0.26)) * 0.24 * day * smoothstep(1500.0, 9000.0, t);
    } else {
        col = sky(rd) * smoothstep(300.0, 2500.0, Eye.y);
        /* Low above the ground the sky is still blue. */
        col += (StationEye.w > 1.5 ? vec3(0.05, 0.03, 0.08) : StationEye.w > 0.5 ? vec3(0.25, 0.05, 0.03) : vec3(0.42, 0.65, 1.0)) * Sun.w * (1.0 - smoothstep(200.0, 2200.0, Eye.y));
        col += air(rd, b);
    }

    /* Straight through the clouds. */
    if (Show.y > 0.0) {
        float a = atan(rd.x, rd.z), fly = Back.w * 3.0;
        float streak = noise(vec2(a * 9.0, length(rd.xz) * 5.0 - fly * 2.5)) * 0.6 + noise(vec2(a * 24.0, length(rd.xz) * 9.0 - fly * 4.0)) * 0.4;
        float f = clamp(Show.y * (0.55 + 0.75 * streak), 0.0, 1.0);
        col = mix(col, (StationEye.w > 1.5 ? vec3(0.20, 0.14, 0.26) : StationEye.w > 0.5 ? vec3(0.30, 0.12, 0.09) : vec3(0.94, 0.97, 1.0)) * mix(0.25, 1.05, Sun.w), f);
    }
    col += beam(rd, far);
    fragColor = vec4(min(col, vec3(60.0)), 1.0);
}
