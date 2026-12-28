#version 330
#extension GL_ARB_separate_shader_objects : require

/* Metal, glass and foil of the station of the orbital railgun. The materials have the same numbers as in tools/make_station.py. */
#include <lockout:orbit.glsl>

uniform sampler2D ShadowSampler;

layout(location = 0) in vec3 self;
layout(location = 1) in vec3 place;
layout(location = 2) in vec4 tone;
layout(location = 3) in vec3 facing;
layout(location = 4) in vec3 flat_;
layout(location = 5) in float stuff;

layout(location = 0) out vec4 fragColor;

/* 1 where the sun shines */
float lit(vec3 p, vec3 n) {
    vec3 q = (Light * vec4(p + n * 0.35, 1.0)).xyz;
    vec2 uv = q.xy * 0.5 + 0.5;
    if (uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) return 1.0;
    float px = 1.0 / 2048.0, sum = 0.0;
    float turn = hash(gl_FragCoord.xy) * 6.2832;
    for (int i = 0; i < 9; i++) {
        float a = turn + float(i) * 2.4, r = sqrt(float(i) + 0.5) * 0.62;
        /* near is 1 */
        sum += texture(ShadowSampler, uv + vec2(cos(a), sin(a)) * r * px).r <= q.z + 0.0007 ? 1.0 : 0.0;
    }
    return sum / 9.0;
}

float line(float x, float wide, float pixel) {
    float d = abs(fract(x + 0.5) - 0.5);
    return 1.0 - smoothstep(wide, wide + pixel, d);
}

/* light of a polished or rough surface */
float shine(vec3 n, vec3 v, vec3 l, float rough) {
    vec3 h = normalize(v + l);
    float a = rough * rough, nh = max(dot(n, h), 0.0), nv = max(dot(n, v), 0.02), nl = max(dot(n, l), 0.0);
    float d = nh * nh * (a * a - 1.0) + 1.0;
    float k = (rough + 1.0) * (rough + 1.0) / 8.0;
    return a * a / (3.1416 * d * d) * nl / (4.0 * mix(nv, 1.0, k) * mix(max(nl, 0.02), 1.0, k));
}

void main() {
    int kind = int(stuff + 0.5);
    vec3 n = normalize(facing), v = normalize(StationEye.xyz - place), a = abs(flat_);
    vec2 uv = a.z > a.x && a.z > a.y ? self.xy : a.y > a.x ? self.zx : self.zy;
    /* round bodies: the seams run around them */
    float far = length(StationEye.xyz - place), pixel = far * Right.w * 2.0 / Muzzle.w;
    vec3 base = tone.rgb * tone.rgb;
    float rough = 0.55, metal = 0.2, sky = tone.a;
    vec3 glow = vec3(0.0);

    if (kind == 0 || kind == 1 || kind == 8 || kind == 9) {
        /* plates in different sizes */
        vec2 big = uv / vec2(4.3, 3.1);
        big.x += 0.5 * mod(floor(big.y), 2.0);
        vec2 id = floor(big);
        float r = hash(id + 3.0);
        vec2 small = r > 0.55 ? big * vec2(2.0, 1.0) : r > 0.25 ? big * vec2(1.0, 2.0) : big;
        float tint = hash(floor(small) + r * 17.0);
        float seam = max(line(small.x, 0.008, pixel / 2.2), line(small.y, 0.010, pixel / 1.6)) * (1.0 - smoothstep(0.35, 1.1, pixel));
        float near = 1.0 - smoothstep(0.06, 0.25, pixel);
        base *= 0.80 + 0.34 * tint;
        if (kind == 0 && hash(floor(small) + 77.0) > 0.86) base *= vec3(0.50, 0.52, 0.56);
        if (kind == 1 && hash(floor(small) + 77.0) > 0.9) base *= 1.9;
        /* dirt that has run down, scratches */
        float dirt = noise(uv * vec2(0.55, 3.0) + 9.0) * 0.6 + noise(uv * 2.7) * 0.4;
        base *= 0.82 + 0.30 * dirt;
        rough = (kind == 1 ? 0.42 : 0.5) + 0.22 * (dirt - 0.5) + 0.12 * (tint - 0.5);
        metal = kind == 1 ? 0.75 : 0.35;
        base *= 1.0 - 0.72 * seam;
        /* rivets next to the seams */
        vec2 f = fract(small) - 0.5;
        vec2 rv = fract(uv * 1.9) - 0.5;
        float border = max(abs(f.x), abs(f.y));
        base *= 1.0 - 0.35 * near * step(0.40, border) * (1.0 - smoothstep(0.10, 0.16, length(rv)));
        /* tiny letters and stripes on some of them */
        if (kind == 0 && near > 0.0 && hash(id + 50.0) > 0.8) {
            vec2 l = fract(big) * vec2(4.3, 3.1) - vec2(0.7, 0.8);
            if (l.x > 0.0 && l.x < 1.6 && l.y > 0.0 && l.y < 0.34 && hash(floor(l * vec2(9.0, 9.0)) + id) > 0.45) base = mix(base, vec3(0.03), 0.8 * near);
        }
        if (kind == 9) base = mix(base, vec3(0.02), step(0.5, fract((self.x + self.y + self.z) * 0.28)) * 0.9);
        if (kind == 8) {
            base *= 0.86 + 0.14 * step(0.12, fract(uv.x * 0.9));
            rough = 0.35;
        }
    } else if (kind == 2) {
        /* cells of silicon under glass */
        vec2 c = uv / vec2(1.32, 1.32);
        float grid = max(line(c.x, 0.028, pixel / 1.32), line(c.y, 0.028, pixel / 1.32)) * (1.0 - smoothstep(0.4, 1.3, pixel));
        float wires = line(c.x * 5.0, 0.05, pixel * 3.8) * (1.0 - smoothstep(0.05, 0.2, pixel));
        float r = hash(floor(c)), group = hash(floor(c / 6.0) + 4.0);
        base = mix(vec3(0.006, 0.014, 0.060), vec3(0.016, 0.036, 0.130), r * 0.6 + group * 0.4);
        base = mix(base, vec3(0.30, 0.32, 0.36), max(grid * mix(0.6, 0.22, smoothstep(0.1, 0.5, pixel)), wires * 0.25));
        rough = 0.24 + 0.08 * r;
        metal = 0.55;
        n = normalize(n + (vec3(hash(floor(c) + 1.0), hash(floor(c) + 2.0), hash(floor(c) + 3.0)) - 0.5) * 0.035);
    } else if (kind == 3) {
        /* foil, full of creases */
        vec2 c = uv * 1.5;
        vec3 crease = vec3(noise(c), noise(c + 31.0), noise(c + 57.0)) - 0.5 + (vec3(noise(c * 3.1), noise(c * 3.1 + 31.0), noise(c * 3.1 + 57.0)) - 0.5) * 0.6;
        n = normalize(n + crease * 0.75);
        rough = 0.26;
        metal = 1.0;
    } else if (kind == 6) {
        base *= 0.75 + 0.5 * step(0.35, fract(self.z * 3.0 + atan(self.y, self.x) * 0.0));
        rough = 0.33;
        metal = 1.0;
    } else if (kind == 4) {
        /* it runs forward along the rails, faster and brighter the more is stored */
        float charge = Show.z, run = smoothstep(0.0, 0.25, charge * 1.3 - (self.z + 10.0) / 150.0);
        float wave = pow(0.5 + 0.5 * sin(self.z * 0.16 - Back.w * (5.0 + 26.0 * charge)), 5.0);
        glow = vec3(0.09, 1.0, 0.24) * (0.30 + run * (1.5 + 2.6 * wave) + 3.0 * Show.w);
        glow += vec3(0.5, 1.0, 0.6) * (run * charge * charge * 1.4 + 2.0 * Show.w);
        base = vec3(0.02, 0.06, 0.03);
    } else if (kind == 5) {
        glow = vec3(1.0, 0.70, 0.34) * 2.1 * tone.r * (0.6 + 0.7 * hash(floor(self.zx * 0.7)));
        base = vec3(0.05);
        rough = 0.1;
    } else if (kind == 7) {
        float on = pow(max(0.0, sin(Back.w * 3.4 + self.x * 0.02)), 14.0);
        glow = vec3(1.0, 0.10, 0.05) * (0.3 + 14.0 * on);
    } else {
        glow = vec3(0.85, 0.95, 1.0) * 2.6;
    }

    vec3 l = Sun.xyz;
    float sun = max(dot(n, l), 0.0) * lit(place, normalize(facing));
    vec3 cold = mix(vec3(0.04), base, metal), dull = base * (1.0 - metal * 0.85);
    float rim = pow(1.0 - max(dot(n, v), 0.0), 5.0);
    vec3 col = (dull * max(dot(n, l), 0.0) * 1.15 + mix(cold, vec3(1.0), rim * 0.6) * min(shine(n, v, l, max(rough, 0.18)), 14.0) * 1.7) * vec3(1.0, 0.95, 0.87) * 3.0 * (sun > 0.0 ? lit(place, normalize(facing)) : 0.0);
    /* the planet shines back from the front, blue and white */
    float front = dot(n, vec3(0.0, 0.0, 1.0));
    vec3 earth = vec3(0.30, 0.46, 0.66);
    col += (dull + cold * 0.5) * earth * (0.5 + 0.5 * front) * 0.42 * sky;
    vec3 r = reflect(-v, n);
    col += mix(cold, vec3(1.0), rim) * earth * smoothstep(0.75, 1.0, r.z) * (1.0 - rough) * 1.0 * sky;
    col += (dull + cold * 0.4) * vec3(0.030, 0.036, 0.055) * sky;
    /* green light of the weapon on everything around it */
    float power = Show.z * Show.z * 1.2 + Show.w * 5.0;
    vec3 to = vec3(0.0, 0.0, clamp(place.z, 24.0, 132.0)) - place;
    float d2 = dot(to, to);
    col += (dull + cold * 0.6) * vec3(0.12, 1.0, 0.30) * power * max(dot(n, normalize(to)) * 0.75 + 0.25, 0.0) * 160.0 / (60.0 + d2) * (0.35 + 0.65 * sky);
    vec3 end = vec3(0.0, 0.0, 142.0) - place;
    col += (dull + cold) * vec3(0.2, 1.0, 0.4) * Show.w * 6.0 * max(dot(n, normalize(end)), 0.0) * 500.0 / (300.0 + dot(end, end));
    fragColor = vec4(min(col + glow, vec3(40.0)), 1.0);
}
