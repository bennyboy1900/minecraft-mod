#version 330
#extension GL_ARB_separate_shader_objects : require

/* The light of the prism laser, brighter than white. core/glow_over lays it over the world: beams with two strands around them, what they light up, hexagons where a wall throws them back, and the glow that stays. */
#define PARTS 32
#define MARKS 32

/* Written by render/Prism.java. Places are seen from the eye. */
layout(std140) uniform Prism {
    vec4 Right;   /* of the camera, w: half the width of the picture at distance 1 */
    vec4 Up;      /* w: half the height */
    vec4 Back;    /* w: seconds */
    vec4 Lens;    /* xy: how depth becomes distance, z: how wide the picture is in pixels, w: how dark the world gets */
    vec4 Grid;    /* the eye in the world. w: how many parts */
    vec4 From[PARTS];  /* w: how thick */
    vec4 To[PARTS];    /* w: colour from 0 to 1, plus 2 if a wall throws it back there */
    vec4 Mark[MARKS];  /* w: seconds since the light was there */
};

uniform sampler2D WorldSampler;
uniform sampler2D DepthSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const vec3 PINK = vec3(1.0, 0.07, 0.52), CYAN = vec3(0.04, 0.78, 1.0), VIOLET = vec3(0.42, 0.16, 1.0);

float reach(vec2 uv) {
    float d = textureLod(DepthSampler, uv, 0.0).r;
    if (d <= 0.0) return 1e4;
#ifndef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    d = d * 2.0 - 1.0;
#endif
    return min(Lens.y / max(d + Lens.x, 1e-7), 1e4);
}

vec3 ray(vec2 uv) {
    vec2 p = uv * 2.0 - 1.0;
    return Right.xyz * p.x * Right.w + Up.xyz * p.y * Up.w - Back.xyz;
}

/* Once around: pink, violet, blue */
vec3 tint(float h) {
    h = fract(h) * 3.0;
    return h < 1.0 ? mix(PINK, VIOLET, h) : h < 2.0 ? mix(VIOLET, CYAN, h - 1.0) : mix(CYAN, PINK, h - 2.0);
}

/* Distance to the edge of a cell of six sides, and a number for the cell */
vec3 comb(vec2 p) {
    const vec2 s = vec2(1.0, 1.7320508);
    vec2 a = mod(p, s) - s * 0.5, b = mod(p - s * 0.5, s) - s * 0.5, g = dot(a, a) < dot(b, b) ? a : b;
    vec2 q = abs(g);
    return vec3(0.5 - max(dot(q, s * 0.5), q.x), p - g);
}

void main() {
    vec2 uv = texCoord;
    vec3 look = ray(uv), rd = normalize(look);
    float deep = reach(uv), far = deep * length(look);
    vec3 here = look * deep;
    /* The side of the block that this pixel is on */
    vec2 px = vec2(1.0) / vec2(textureSize(DepthSampler, 0));
    vec3 l = ray(uv - vec2(px.x, 0)) * reach(uv - vec2(px.x, 0)), r = ray(uv + vec2(px.x, 0)) * reach(uv + vec2(px.x, 0));
    vec3 d = ray(uv - vec2(0, px.y)) * reach(uv - vec2(0, px.y)), u = ray(uv + vec2(0, px.y)) * reach(uv + vec2(0, px.y));
    vec3 dx = length(l - here) < length(r - here) ? here - l : r - here, dy = length(d - here) < length(u - here) ? here - d : u - here;
    vec3 n = normalize(cross(dx, dy) + vec3(1e-9));
    if (dot(n, look) > 0.0) n = -n;
    vec3 flat_ = abs(n), axis = flat_.x > flat_.y && flat_.x > flat_.z ? vec3(1, 0, 0) : flat_.y > flat_.z ? vec3(0, 1, 0) : vec3(0, 0, 1);

    vec3 world = textureLod(WorldSampler, uv, 0.0).rgb;
    vec3 light = vec3(0.0), beam = vec3(0.0);
    float time = Back.w;
    int count = int(Grid.w);
    for (int i = 0; i < count; i++) {
        vec3 a = From[i].xyz, b = To[i].xyz, along = b - a;
        float size = From[i].w, len = max(length(along), 1e-4), kind = To[i].w;
        bool wall = kind > 1.5;
        float hue = wall ? kind - 2.0 : kind;
        along /= len;

        /* What it lights up: the nearest point of the beam counts. */
        if (deep < 9e3) {
            vec3 to = a + along * clamp(dot(here - a, along), 0.0, len) - here;
            float off = dot(to, to);
            float power = size * 3.6 / (0.5 + off * 1.4) * exp(-off * 0.010);
            light += mix(tint(hue), tint(hue + 0.33), 0.5 + 0.5 * sin(dot(here - a, along) * 0.5 - time * 9.0)) * power * (0.25 + 0.75 * max(dot(n, to) / sqrt(off + 1e-4), 0.0));
        }

        /* The beam itself: where the look comes closest to it */
        float e = dot(rd, along), f = dot(rd, a), g = dot(along, a), den = max(1.0 - e * e, 1e-5);
        float k = clamp((e * f - g) / den, 0.0, len);
        float s = max(dot(a + along * k, rd), 0.0);
        k = clamp(dot(rd * s - a, along), 0.0, len);
        vec3 gap = rd * s - a - along * k;
        if (s < far + size) {
            float off = length(gap), pixel = s * Right.w * 2.0 / Lens.z, real = size * mix(0.16, 1.0, smoothstep(0.4, 7.0, s)), wide = max(real, pixel * 0.9), dim = real / wide;
            float q = off / wide, beat = 0.85 + 0.15 * sin(k * 3.1 - time * 70.0);
            vec3 one = tint(hue), two = tint(hue + 0.38);
            vec3 c = vec3(1.0) * exp(-q * q * 3.2) * 3.0 + one * exp(-q * 1.1) * 3.4 * beat + two * exp(-q * (0.5 + size * 1.2)) * 0.22 * smoothstep(0.0, 0.1, 1.0 - e * e);
            /* two strands run around it */
            vec3 side = normalize(cross(rd, along) + vec3(1e-6));
            float x = dot(gap, side) / wide;
            for (int j = 0; j < 2; j++) {
                float turn = k * (1.5 / (0.6 + size * 3.0)) - time * 21.0 + float(j) * 3.14159;
                float strand = exp(-pow((x - sin(turn) * 2.7) / max(0.42, pixel / wide), 2.0)) * (0.6 + 0.4 * cos(turn)) * min(1.0, wide * 0.34 / pixel);
                c += (j == 0 ? CYAN : PINK) * strand * 4.2 * smoothstep(0.015, 0.20, 1.0 - e * e) * smoothstep(0.0, 2.5, k);
            }
            /* flashes that run ahead */
            c += two * pow(0.5 + 0.5 * sin(k * 0.55 - time * 26.0), 24.0) * exp(-q * 0.4) * 2.2;
            beam += c * dim * smoothstep(far + size, far - size, s) * smoothstep(0.02, 0.5, s);
        }

        /* A shield of light where the wall throws it back */
        if (wall) {
            vec3 o = here - b;
            float away = length(o), plane = abs(dot(o, axis));
            float grow = 0.9 + min(size, 0.2) * 6.0;
            if (deep < 9e3 && away < grow * 2.4 && plane < 0.3) {
                vec2 m = axis.x > 0.5 ? o.zy : axis.y > 0.5 ? o.xz : o.xy;
                float cell = 0.30 + size * 0.4;
                vec3 h = comb(m / cell);
                float edge = 1.0 - smoothstep(0.02, 0.05 + s * 0.004, h.x);
                float ring = length(h.yz * cell), wave = pow(0.5 + 0.5 * sin(ring * 5.0 - time * 13.0), 3.0), fade = exp(-ring / grow * 1.5);
                beam += mix(tint(hue + 0.38), tint(hue), wave) * (edge * (0.6 + 3.0 * wave) + 0.10 * wave) * fade;
            }
            /* and a star in front of it */
            float t = dot(b, rd);
            if (t > 0.0 && t < far + 0.6) {
                float ball = length(rd * t - b) / (min(size, 0.12) * 2.2 + t * 0.004);
                beam += (vec3(1.0) * exp(-ball * ball) * 3.0 + tint(hue) * exp(-ball * 1.3) * 1.5) * (0.8 + 0.2 * sin(time * 90.0 + float(i)));
            }
        }
    }

    /* Where it has been the wall still glows, white first, then red, then nothing. */
    if (deep < 9e3) {
        float heat = 0.0;
        for (int i = 0; i < MARKS; i++) {
            float age = Mark[i].w;
            if (age > 2.5) continue;
            vec3 o = here - Mark[i].xyz;
            heat = max(heat, exp(-dot(o, o) * 26.0) * (1.0 - age / 2.5));
        }
        /* in the grain of the pixels of a block */
        vec3 at = floor((here + Grid.xyz) * 16.0 + n * 0.1);
        heat *= 0.8 + 0.4 * fract(sin(dot(at, vec3(12.9898, 78.233, 37.719))) * 43758.5453);
        beam += vec3(1.0, 0.16, 0.30) * heat * 1.5 + vec3(0.9, 0.75, 0.8) * heat * heat * heat * 1.8;
    }

    fragColor = vec4(world * light * 3.4 + light * 0.05 + beam, 1.0 - Lens.w);
}
