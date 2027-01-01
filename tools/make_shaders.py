#!/usr/bin/env python3
"""Writes the full screen effects of the random events: one post_effect json and one fragment shader each."""
import json, os
ROOT = os.path.join(os.path.dirname(__file__), '..', 'src/main/resources/assets/lockout')
HEAD = '''#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(location = 0) out vec4 fragColor;

float seconds() { return GameTime * 1200.0; }
float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}
/* 0 in the middle of the picture, 1 in the corners */
float edge() { vec2 c = texCoord - 0.5; return clamp(length(c) * 1.414, 0.0, 1.0); }
vec4 look(vec2 uv) { return texture(InSampler, clamp(uv, 0.0, 1.0)); }

'''
S = {}
S['drunk'] = '''void main() {
    float t = seconds();
    vec2 uv = texCoord + vec2(sin(t * 1.3 + texCoord.y * 7.0), cos(t * 1.1 + texCoord.x * 6.0)) * 0.011;
    vec2 drift = vec2(sin(t * 0.8), cos(t * 0.63)) * 0.016;
    vec3 a = look(uv + drift).rgb;
    vec3 b = look(uv - drift).rgb;
    float d = 0.004 + 0.006 * edge();
    vec3 c = vec3(look(uv + vec2(d, 0)).r, look(uv).g, look(uv - vec2(d, 0)).b);
    vec3 warm = mix(c, (a + b) * 0.5, 0.5) * vec3(1.08, 1.0, 0.86);
    fragColor = vec4(warm, 1.0);
}
'''
S['old_movie'] = '''void main() {
    float t = seconds();
    float frame = floor(t * 14.0);
    vec2 uv = texCoord + vec2(0.0, (hash(vec2(frame, 3.0)) - 0.5) * 0.004);
    float g = luma(look(uv).rgb);
    g = smoothstep(0.03, 0.92, g);
    g += (hash(texCoord * OutSize * 0.5 + frame) - 0.5) * 0.13;
    g *= 0.93 + 0.1 * hash(vec2(frame, 1.0));
    for (int i = 0; i < 3; i++) {
        float x = hash(vec2(floor(t * 3.0) + float(i) * 7.0, 9.0));
        if (abs(texCoord.x - x) < 0.0007) g += 0.16;
    }
    vec2 spot = vec2(hash(vec2(frame, 5.0)), hash(vec2(frame, 6.0)));
    if (hash(vec2(frame, 7.0)) > 0.75 && length((texCoord - spot) * vec2(OutSize.x / OutSize.y, 1.0)) < 0.012) g *= 0.25;
    g *= 1.0 - smoothstep(0.55, 1.0, edge()) * 0.85;
    vec2 c = abs(texCoord - 0.5);
    float corner = length(max(c - vec2(0.44, 0.43), 0.0));
    if (corner > 0.05) g = 0.0;
    fragColor = vec4(vec3(g) * vec3(1.04, 0.98, 0.86), 1.0);
}
'''
S['eight_bit'] = '''void main() {
    float size = max(3.0, floor(OutSize.y / 170.0));
    vec2 cell = floor(texCoord * OutSize / size);
    vec3 c = look((cell + 0.5) * size / OutSize).rgb;
    int x = int(mod(cell.x, 4.0)), y = int(mod(cell.y, 4.0));
    int m[16] = int[16](0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5);
    float dither = (float(m[y * 4 + x]) + 0.5) / 16.0 - 0.5;
    c = pow(c, vec3(0.85));
    float g = luma(c);
    c = mix(vec3(g), c, 1.5);
    c = floor(clamp(c + dither * 0.2, 0.0, 1.0) * 5.0 + 0.5) / 5.0;
    vec2 inside = fract(texCoord * OutSize / size);
    c *= inside.y < 1.0 / size ? 0.86 : 1.0;
    fragColor = vec4(c, 1.0);
}
'''
S['keyhole'] = '''void main() {
    float t = seconds();
    vec2 p = (texCoord - vec2(0.5 + 0.02 * sin(t * 0.9), 0.52 + 0.015 * cos(t * 1.3))) * vec2(OutSize.x / OutSize.y, 1.0);
    float r = 0.21 + 0.03 * sin(t * 0.7);
    float head = length(p) - r;
    float neck = max(abs(p.x) - 0.055 - max(0.0, -p.y - r * 0.6) * 0.32, max(p.y, -p.y - 0.46));
    float d = min(head, neck);
    float open = 1.0 - smoothstep(0.0, 0.012, d);
    float rim = exp(-abs(d) * 90.0);
    vec3 metal = vec3(0.55, 0.42, 0.2) * rim * (0.6 + 0.4 * noise(texCoord * 40.0));
    vec3 wood = vec3(0.035, 0.024, 0.017) * (0.6 + 0.8 * noise(texCoord * vec2(6.0, 90.0)));
    fragColor = vec4(mix(wood, look(texCoord).rgb, open) + metal, 1.0);
}
'''
S['mirror'] = '''void main() {
    float t = seconds();
    vec2 uv = vec2(1.0 - texCoord.x, texCoord.y);
    float ripple = sin(length(texCoord - 0.5) * 42.0 - t * 4.0) * 0.0012;
    vec3 c = look(uv + ripple).rgb;
    c = mix(c, vec3(luma(c)) * vec3(0.8, 0.95, 1.12), 0.28);
    float shine = smoothstep(0.03, 0.0, abs(fract((texCoord.x + texCoord.y * 0.6) * 0.5 - t * 0.07) - 0.5)) * 0.1;
    fragColor = vec4(c + shine, 1.0);
}
'''
S['comic'] = '''void main() {
    vec2 px = 1.6 / OutSize;
    float gx = 0.0, gy = 0.0;
    float tl = luma(look(texCoord + px * vec2(-1, 1)).rgb), tr = luma(look(texCoord + px * vec2(1, 1)).rgb);
    float bl = luma(look(texCoord + px * vec2(-1, -1)).rgb), br = luma(look(texCoord + px * vec2(1, -1)).rgb);
    gx = tr + br - tl - bl;
    gy = tl + tr - bl - br;
    float ink = smoothstep(0.1, 0.34, length(vec2(gx, gy)));
    vec3 c = look(texCoord).rgb;
    float g = luma(c);
    c = mix(vec3(g), c, 1.75);
    c = floor(pow(clamp(c, 0.0, 1.0), vec3(0.8)) * 4.0 + 0.5) / 4.0;
    vec2 grid = mat2(0.707, -0.707, 0.707, 0.707) * texCoord * OutSize / max(4.0, OutSize.y / 190.0);
    float dots = length(fract(grid) - 0.5);
    float shade = clamp(0.62 - g, 0.0, 0.62);
    if (dots < shade * 0.72) c *= 0.62;
    fragColor = vec4(mix(c, vec3(0.05, 0.04, 0.09), ink), 1.0);
}
'''
S['ghost'] = '''void main() {
    float t = seconds();
    vec2 uv = texCoord + vec2(noise(texCoord * 6.0 + t * 0.6) - 0.5, noise(texCoord * 6.0 - t * 0.5) - 0.5) * 0.014 * edge();
    vec3 c = look(uv).rgb;
    float g = luma(c);
    vec3 pale = mix(vec3(g), c, 0.35) * vec3(0.78, 0.98, 1.1);
    float mist = noise(texCoord * 5.0 + vec2(t * 0.15, -t * 0.25)) * smoothstep(0.45, 1.0, edge());
    fragColor = vec4(mix(pale, vec3(0.72, 0.92, 1.0), mist * 0.62), 1.0);
}
'''
S['frost'] = '''void main() {
    vec3 c = look(texCoord).rgb;
    vec2 p = texCoord * vec2(OutSize.x / OutSize.y, 1.0);
    float crystal = abs(noise(p * 26.0) - 0.5) + abs(noise(p.yx * 47.0 + 3.0) - 0.5) * 0.7;
    float rim = smoothstep(0.62 + crystal * 0.45, 1.05, edge() + 0.1);
    c = mix(c, c * vec3(0.88, 0.98, 1.1), 0.7);
    fragColor = vec4(mix(c, vec3(0.86, 0.95, 1.0) * (0.75 + crystal * 0.5), rim * 0.8), 1.0);
}
'''
S['gold'] = '''void main() {
    float t = seconds();
    vec3 c = look(texCoord).rgb;
    float g = luma(c);
    vec3 tone = vec3(1.12, 0.86, 0.34) * pow(g, 0.9) * 1.1;
    float glint = step(0.9975, hash(floor(texCoord * OutSize / 5.0) + floor(t * 5.0))) * smoothstep(0.35, 0.9, g);
    fragColor = vec4(mix(c, tone, 0.36 + 0.3 * smoothstep(0.35, 1.0, edge())) + glint * vec3(0.8, 0.65, 0.3), 1.0);
}
'''
S['blood'] = '''void main() {
    float t = seconds();
    vec3 c = look(texCoord).rgb;
    float g = luma(c);
    float beat = 0.5 + 0.5 * pow(abs(sin(t * 2.4)), 6.0);
    vec3 v = mix(vec3(g), vec3(g * 1.2, c.g * 0.55, c.b * 0.6), 0.6);
    v += smoothstep(0.5, 1.1, edge()) * vec3(0.32, 0.0, 0.03) * beat;
    fragColor = vec4(v, 1.0);
}
'''
S['ember'] = '''void main() {
    float t = seconds();
    vec2 heat = vec2(noise(vec2(texCoord.x * 18.0, texCoord.y * 9.0 - t * 3.0)) - 0.5, 0.0) * 0.006 * edge();
    vec3 c = look(texCoord + heat).rgb * vec3(1.08, 0.98, 0.88);
    float flame = noise(vec2(texCoord.x * 9.0, texCoord.y * 4.0 - t * 1.8)) * noise(vec2(texCoord.x * 21.0 + 5.0, texCoord.y * 7.0 - t * 2.6));
    float rim = smoothstep(0.62, 1.0, edge() + flame * 0.35 - texCoord.y * 0.12);
    fragColor = vec4(c + rim * mix(vec3(0.75, 0.16, 0.02), vec3(1.0, 0.72, 0.2), flame) * 0.7, 1.0);
}
'''
S['void'] = '''void main() {
    float t = seconds();
    vec2 p = texCoord - 0.5;
    float r = length(p * vec2(OutSize.x / OutSize.y, 1.0));
    float a = 0.05 * sin(t * 1.4) * (1.0 - smoothstep(0.0, 0.9, r));
    vec2 uv = 0.5 + mat2(cos(a), -sin(a), sin(a), cos(a)) * p * (1.0 - 0.02 * sin(r * 22.0 - t * 5.0));
    float d = 0.007 * r;
    vec3 c = vec3(look(uv + p * d * 2.0).r, look(uv).g, look(uv - p * d * 2.0).b);
    fragColor = vec4(c * vec3(0.92, 0.84, 1.1) * (1.0 - 0.4 * smoothstep(0.4, 1.0, r)), 1.0);
}
'''
S['speed'] = '''void main() {
    vec2 p = texCoord - 0.5;
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 8; i++) sum += look(texCoord - p * float(i) * 0.012 * smoothstep(0.1, 0.8, length(p) * 1.4)).rgb;
    float t = seconds();
    float angle = atan(p.y, p.x);
    float line = step(0.93, noise(vec2(angle * 26.0, floor(t * 22.0)))) * smoothstep(0.55, 1.0, edge());
    fragColor = vec4(sum / 8.0 + line * 0.22, 1.0);
}
'''
S['slow'] = '''void main() {
    vec2 p = texCoord - 0.5;
    float d = 0.006 * edge();
    vec3 c = vec3(look(texCoord + p * d * 3.0).r, look(texCoord).g, look(texCoord - p * d * 3.0).b);
    float g = luma(c);
    c = mix(vec3(g), c, 0.62) * vec3(0.9, 1.0, 1.12);
    fragColor = vec4(c * (1.0 - 0.45 * smoothstep(0.5, 1.0, edge())), 1.0);
}
'''
S['oil'] = '''void main() {
    /* Kuwahara: of four areas around a point the calmest one gives the colour, which looks like strokes of a brush */
    vec2 px = max(1.0, OutSize.y / 380.0) / OutSize;
    float best = 1e9;
    vec3 c = vec3(0.0);
    for (int q = 0; q < 4; q++) {
        vec2 way = vec2(q % 2 == 0 ? -1.0 : 1.0, q < 2 ? -1.0 : 1.0);
        vec3 sum = vec3(0.0), squares = vec3(0.0);
        for (int x = 0; x <= 4; x++) for (int y = 0; y <= 4; y++) {
            vec3 s = look(texCoord + vec2(x, y) * way * px).rgb;
            sum += s;
            squares += s * s;
        }
        sum /= 25.0;
        vec3 spread = abs(squares / 25.0 - sum * sum);
        float v = spread.r + spread.g + spread.b;
        if (v < best) { best = v; c = sum; }
    }
    float g = luma(c);
    c = mix(vec3(g), c, 1.45) * vec3(1.05, 1.0, 0.92);
    /* relief of the paint and the canvas below it */
    float relief = luma(look(texCoord + px * 2.0).rgb) - luma(look(texCoord - px * 2.0).rgb);
    vec2 cloth = texCoord * OutSize / max(2.0, OutSize.y / 360.0);
    float canvas = 0.5 + 0.25 * sin(cloth.x * 3.14159) + 0.25 * sin(cloth.y * 3.14159);
    c += clamp(relief, -0.25, 0.25) * 0.28 + (canvas - 0.5) * 0.05;
    c *= 1.0 - 0.3 * smoothstep(0.6, 1.0, edge());
    fragColor = vec4(c, 1.0);
}
'''
S['matrix'] = '''void main() {
    float t = seconds();
    float size = max(7.0, floor(OutSize.y / 78.0));
    vec2 grid = texCoord * OutSize / vec2(size * 0.75, size);
    vec2 cell = floor(grid), inside = fract(grid);
    float g = luma(look((cell + 0.5) * vec2(size * 0.75, size) / OutSize).rgb);
    float soft = luma(look(texCoord).rgb);
    /* a made up sign per cell on 4 x 5 dots, which changes now and then */
    float turn = floor(t * (0.6 + 2.4 * hash(cell)) + hash(cell.yx) * 9.0);
    vec2 dot4 = floor(inside * vec2(5.0, 6.0));
    float sign = dot4.x < 4.0 && dot4.y < 5.0 ? step(0.45, hash(dot4 * 1.7 + cell * 3.1 + turn)) : 0.0;
    float speed = 5.0 + 9.0 * hash(vec2(cell.x, 2.0));
    float fall = fract((cell.y + t * speed) / 46.0 + hash(vec2(cell.x, 7.0)));
    float tail = pow(fall, 5.0);
    float head = smoothstep(0.975, 1.0, fall);
    float light = pow(clamp(g, 0.0, 1.0), 0.8);
    vec3 c = vec3(0.02, 0.1, 0.04) + vec3(0.12, 0.55, 0.22) * soft * 0.75;
    c += sign * (vec3(0.1, 0.95, 0.35) * (light * 0.62 + tail * 0.4) + vec3(0.75, 1.0, 0.85) * head * 0.8);
    fragColor = vec4(c, 1.0);
}
'''
S['synthwave'] = '''void main() {
    float t = seconds();
    vec2 px = 1.4 / OutSize;
    vec3 c = look(texCoord).rgb;
    float gx = luma(look(texCoord + vec2(px.x, 0)).rgb) - luma(look(texCoord - vec2(px.x, 0)).rgb);
    float gy = luma(look(texCoord + vec2(0, px.y)).rgb) - luma(look(texCoord - vec2(0, px.y)).rgb);
    float line = smoothstep(0.03, 0.2, length(vec2(gx, gy)));
    float g = luma(c);
    vec3 night = mix(vec3(0.06, 0.01, 0.16), vec3(0.5, 0.08, 0.5), g);
    night = mix(night, vec3(1.0, 0.45, 0.35), smoothstep(0.6, 1.0, g) * 0.75);
    night = mix(night, c, 0.22);
    vec3 neon = mix(vec3(1.0, 0.18, 0.75), vec3(0.1, 0.9, 1.0), 0.5 + 0.5 * sin(texCoord.x * 5.0 + texCoord.y * 3.0 + t * 0.9));
    night += neon * line * 0.95;
    night *= 0.93 + 0.07 * sin(texCoord.y * OutSize.y * 1.5708);
    fragColor = vec4(night * (1.0 - 0.35 * smoothstep(0.55, 1.0, edge())), 1.0);
}
'''
S['thermal'] = '''vec3 heat(float v) {
    vec3 c = mix(vec3(0.02, 0.0, 0.14), vec3(0.32, 0.03, 0.55), smoothstep(0.0, 0.28, v));
    c = mix(c, vec3(0.9, 0.18, 0.28), smoothstep(0.25, 0.52, v));
    c = mix(c, vec3(1.0, 0.64, 0.1), smoothstep(0.5, 0.75, v));
    return mix(c, vec3(1.0, 0.98, 0.8), smoothstep(0.75, 1.0, v));
}
void main() {
    float t = seconds();
    vec2 px = 1.5 / OutSize;
    vec3 a = look(texCoord).rgb;
    vec3 soft = (a + look(texCoord + vec2(px.x, 0)).rgb + look(texCoord - vec2(px.x, 0)).rgb + look(texCoord + vec2(0, px.y)).rgb + look(texCoord - vec2(0, px.y)).rgb) / 5.0;
    /* sky and water are cold, everything red is hot */
    float v = luma(soft) * 0.62 + (soft.r - soft.b) * 0.55 + 0.1;
    v += (hash(floor(texCoord * OutSize * 0.5) + floor(t * 20.0)) - 0.5) * 0.045;
    vec3 c = heat(clamp(v, 0.0, 1.0));
    /* the outline of living things is white and stays white */
    float white = smoothstep(0.93, 1.0, min(a.r, min(a.g, a.b)));
    c = mix(c, vec3(1.0), white * 0.8);
    c *= 0.96 + 0.04 * sin(texCoord.y * OutSize.y * 1.2);
    fragColor = vec4(c, 1.0);
}
'''
S['bodycam'] = '''void main() {
    float t = seconds();
    float aspect = OutSize.x / OutSize.y;
    vec2 p = (texCoord - 0.5) * 2.0;
    vec2 q = p * vec2(aspect, 1.0) / length(vec2(aspect, 1.0));
    float r2 = dot(q, q);
    /* wide lens: straight lines bend outwards */
    vec2 uv = 0.5 + 0.5 * p * (0.7 + 0.34 * r2);
    float d = 0.0035 * r2;
    vec3 c = vec3(look(uv + q * d).r, look(uv).g, look(uv - q * d).b);
    vec2 px = 1.2 / OutSize;
    vec3 soft = (look(uv + px).rgb + look(uv - px).rgb + look(uv + vec2(px.x, -px.y)).rgb + look(uv + vec2(-px.x, px.y)).rgb) * 0.25;
    c += (c - soft) * 0.55;
    c = pow(clamp(c, 0.0, 1.0), vec3(0.88));
    float g = luma(c);
    c = mix(vec3(g), c, 0.72) * vec3(0.95, 1.02, 1.0);
    c += (hash(floor(texCoord * OutSize * 0.6) + floor(t * 24.0)) - 0.5) * 0.055;
    c *= 1.0 - smoothstep(0.72, 1.02, sqrt(r2)) * 0.92;
    fragColor = vec4(c, 1.0);
}
'''
# The camera of a drone: a very wide lens, crisp in the middle, and otherwise a clean picture.
S['drone'] = '''void main() {
    float aspect = OutSize.x / OutSize.y;
    vec2 p = (texCoord - 0.5) * 2.0;
    vec2 q = p * vec2(aspect, 1.0) / length(vec2(aspect, 1.0));
    float r2 = dot(q, q);
    vec2 uv = 0.5 + 0.5 * p * (0.5 + 0.5 * r2);
    float d = 0.0022 * r2 * r2;
    vec3 c = vec3(look(uv + q * d).r, look(uv).g, look(uv - q * d).b);
    /* the middle is enlarged, so it gets its edges back */
    vec2 px = 0.9 / OutSize;
    vec3 soft = (look(uv + px).rgb + look(uv - px).rgb + look(uv + vec2(px.x, -px.y)).rgb + look(uv + vec2(-px.x, px.y)).rgb) * 0.25;
    c = clamp(c + (c - soft) * 0.28, 0.0, 1.0);
    float g = luma(c);
    c = mix(vec3(g), c, 1.08);
    c *= 1.0 - smoothstep(0.7, 1.05, sqrt(r2)) * 0.42;
    fragColor = vec4(c, 1.0);
}
'''
S['maps'] = '''void main() {
    vec3 c = look(texCoord).rgb;
    float g = luma(c);
    float most = max(c.r, max(c.g, c.b)), least = min(c.r, min(c.g, c.b));
    float sat = (most - least) / max(most, 0.001);
    vec3 paint = vec3(0.93, 0.93, 0.91);
    if (sat > 0.16) {
        if (c.b >= most - 0.001) paint = vec3(0.62, 0.82, 0.96);
        else if (c.g >= most - 0.02) paint = vec3(0.76, 0.89, 0.71);
        else paint = vec3(0.97, 0.93, 0.80);
    }
    /* borders between areas, like the edge of a building or a road */
    vec2 px = 1.5 / OutSize;
    vec3 a = look(texCoord + vec2(px.x, 0)).rgb - look(texCoord - vec2(px.x, 0)).rgb;
    vec3 b = look(texCoord + vec2(0, px.y)).rgb - look(texCoord - vec2(0, px.y)).rgb;
    float line = smoothstep(0.12, 0.4, length(a) + length(b));
    vec3 satellite = pow(c, vec3(0.8)) * 1.05;
    vec3 m = paint * (0.72 + 0.42 * smoothstep(0.05, 0.75, g));
    m = mix(m, satellite, 0.34);
    m = mix(m, m * 0.62, line * 0.6);
    fragColor = vec4(m, 1.0);
}
'''
S['tunnel'] = '''void main() {
    float t = seconds();
    vec2 p = (texCoord - 0.5) * vec2(OutSize.x / OutSize.y, 1.0);
    float r = length(p) + 0.004 * sin(atan(p.y, p.x) * 5.0 + t * 1.5);
    float open = 0.15 + 0.012 * sin(t * 2.2);
    float see = 1.0 - smoothstep(open, open + 0.09, r);
    vec3 c = look(texCoord).rgb * see;
    c += vec3(0.05, 0.02, 0.06) * exp(-abs(r - open - 0.05) * 16.0) * (0.7 + 0.3 * noise(p * 30.0 + t));
    fragColor = vec4(c, 1.0);
}
'''
S['flat'] = '''void main() {
    vec2 px = 1.0 / OutSize;
    vec3 c = vec3(0.0);
    for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) c += look(texCoord + vec2(x, y) * px * 1.6).rgb;
    c /= 9.0;
    /* only the colour stays, light and shadow are taken out */
    float most = max(c.r, max(c.g, c.b));
    vec3 hue = c / max(most, 0.02);
    float tone = mix(0.8, floor(most * 3.0 + 0.5) / 3.0, 0.18);
    vec3 plain = hue * tone;
    float g = luma(plain);
    fragColor = vec4(mix(vec3(g), plain, 1.15), 1.0);
}
'''
S['stopped'] = '''void main() {
    float t = seconds();
    vec2 p = texCoord - 0.5;
    float r = length(p * vec2(OutSize.x / OutSize.y, 1.0));
    float ring = exp(-abs(r - fract(t * 0.25) * 1.3) * 40.0) * 0.008;
    vec2 uv = texCoord + p * ring;
    vec3 c = look(uv).rgb;
    float g = luma(c);
    c = mix(vec3(g), c, 0.25) * vec3(0.86, 0.97, 1.14);
    c = mix(c, c * c * 1.5, 0.25);
    fragColor = vec4(c * (1.0 - 0.5 * smoothstep(0.5, 1.0, edge())), 1.0);
}
'''
S['rewind'] = '''void main() {
    float t = seconds();
    float y = texCoord.y;
    float line = floor(y * OutSize.y / 3.0);
    float shift = (hash(vec2(line, floor(t * 20.0))) - 0.5) * 0.004;
    /* bands of noise that run through the picture, as on a tape */
    for (int i = 0; i < 3; i++) {
        float band = fract(t * (0.35 + float(i) * 0.13) + float(i) * 0.37);
        shift += exp(-abs(y - band) * 60.0) * (0.03 * (hash(vec2(line, floor(t * 30.0))) - 0.35));
    }
    vec2 uv = vec2(texCoord.x + shift, y);
    vec3 c = vec3(look(uv + vec2(0.004, 0)).r, look(uv).g, look(uv - vec2(0.004, 0)).b);
    float g = luma(c);
    c = mix(vec3(g), c, 0.7) * vec3(0.95, 1.0, 1.12);
    for (int i = 0; i < 3; i++) {
        float band = fract(t * (0.35 + float(i) * 0.13) + float(i) * 0.37);
        c += exp(-abs(y - band) * 90.0) * step(0.55, hash(vec2(floor(texCoord.x * 160.0), line + floor(t * 40.0)))) * 0.55;
    }
    c *= 0.9 + 0.1 * sin(y * OutSize.y * 1.6);
    fragColor = vec4(c, 1.0);
}
'''
# Pictures of the perspective events and of the things the dealer sells. Each exists in four strengths, so that it can come and
# go softly and so that several of them can lie on top of each other.
V = {}
V['fisheye'] = '''void main() {
    vec2 c = (texCoord - 0.5) * vec2(OutSize.x / OutSize.y, 1.0);
    float r = dot(c, c);
    vec2 uv = 0.5 + c * (0.74 + 0.42 * r * STRENGTH) / vec2(OutSize.x / OutSize.y, 1.0) / mix(0.74, 0.95, STRENGTH);
    float d = 0.004 * r * STRENGTH;
    vec3 col = vec3(look(uv + c * d).r, look(uv).g, look(uv - c * d).b);
    col = mix(col, col * vec3(1.06, 1.0, 0.9), STRENGTH);
    fragColor = vec4(col * (1.0 - 0.75 * STRENGTH * smoothstep(0.55, 1.05, edge())), 1.0);
}
'''
# A video signal that gets lost: torn lines first, snow at the end.
V['drone_static'] = '''void main() {
    float t = floor(seconds() * 24.0);
    float row = floor(texCoord.y * 90.0);
    float tear = step(1.0 - 0.32 * STRENGTH, hash(vec2(floor(texCoord.y * 14.0), t)));
    float shift = (hash(vec2(row, t)) - 0.5) * (0.012 + 0.11 * tear) * STRENGTH * STRENGTH;
    float split = 0.007 * STRENGTH;
    vec2 uv = vec2(fract(texCoord.x + shift), texCoord.y);
    vec3 c = vec3(look(uv + vec2(split, 0.0)).r, look(uv).g, look(uv - vec2(split, 0.0)).b);
    vec2 cell = floor(texCoord * vec2(OutSize.x / OutSize.y, 1.0) * 260.0);
    float snow = hash(cell + vec2(t * 7.0, t * 3.0));
    float amount = clamp(STRENGTH * STRENGTH * 0.72 + tear * STRENGTH * 0.25 + step(0.985 - 0.03 * STRENGTH, snow) * 0.5 * STRENGTH, 0.0, 0.94);
    float roll = smoothstep(0.12, 0.0, abs(fract(texCoord.y + seconds() * 0.35) - 0.5)) * 0.16 * STRENGTH;
    c = mix(c, vec3(snow * 0.72), amount) + roll;
    fragColor = vec4(c, 1.0);
}
'''
V['acid'] = '''void main() {
    /* Neon drops run down the eyes, and slime creeps in from the top. Only as long as one really stands in the rain. */
    float t = seconds();
    vec2 uv = floor(texCoord * vec2(320.0, 180.0)) / vec2(320.0, 180.0);
    vec2 shift = vec2(0.0);
    float drop = 0.0, trail = 0.0;
    for (int i = 0; i < 2; i++) {
        vec2 many = i == 0 ? vec2(17.0, 4.0) : vec2(29.0, 6.0);
        float row = floor(uv.x * many.x);
        float fall = 0.35 + 0.5 * hash(vec2(row, 3.0 + float(i)));
        vec2 cell = vec2(uv.x * many.x, uv.y * many.y + t * fall + hash(vec2(row, 1.0)) * 7.0);
        vec2 p = fract(cell) - 0.5;
        float there = step(0.8, hash(floor(cell) + float(i) * 9.0));
        float d = there * smoothstep(0.26, 0.12, length(vec2(p.x, (p.y + 0.3) * 0.5)));
        drop = max(drop, d);
        trail = max(trail, there * smoothstep(0.1, 0.03, abs(p.x)) * smoothstep(-0.3, 0.45, p.y) * (1.0 - smoothstep(0.3, 0.5, p.y)));
        shift += p * d * 0.05;
    }
    vec3 plain = look(texCoord).rgb;
    vec3 c = look(texCoord - shift * STRENGTH).rgb;
    vec3 neon = vec3(0.32, 1.0, 0.08);
    float x = uv.x * 14.0;
    float slime = 0.015 + 0.06 * noise(vec2(x, t * 0.15)) + 0.035 * noise(vec2(x * 3.1, 4.0 + t * 0.1));
    float hang = smoothstep(slime, slime - 0.012, 1.0 - uv.y);
    float rim = hang * smoothstep(slime - 0.05, slime, 1.0 - uv.y);
    c = mix(c, vec3(luma(c)) * vec3(0.7, 1.25, 0.4), 0.18 + 0.3 * edge());
    c += neon * (0.32 * drop + 0.16 * trail + 0.14 * pow(edge(), 3.0));
    c = mix(c, neon * (0.45 + 0.5 * rim + 0.25 * noise(uv * vec2(40.0, 22.0) + t * 0.3)), 0.72 * hang);
    fragColor = vec4(mix(plain, c, STRENGTH), 1.0);
}
'''
V['only_red'] = '''void main() {
    vec3 c = look(texCoord).rgb;
    float most = max(c.r, max(c.g, c.b)), least = min(c.r, min(c.g, c.b));
    /* how red something is: far more red than green and blue, orange counts, skin and wood do not */
    float red = smoothstep(0.47, 0.62, (c.r - max(c.b, c.g * 0.86)) / max(most, 0.06)) * smoothstep(0.1, 0.3, c.r);
    float g = luma(c);
    g = mix(g, smoothstep(0.02, 0.95, g), 0.6);
    g *= 1.0 - 0.45 * smoothstep(0.45, 1.0, edge());
    float beat = 0.9 + 0.1 * sin(seconds() * 5.0);
    vec3 loud = vec3(min(1.0, most * 1.35 + 0.12), c.g * 0.22, c.b * 0.14) * beat;
    vec3 grey = vec3(g) * vec3(0.93, 0.96, 1.0);
    fragColor = vec4(mix(c, mix(grey, loud, red), STRENGTH), 1.0);
}
'''
V['toy_world'] = '''void main() {
    vec2 px = 1.0 / OutSize;
    float away = abs(texCoord.y - 0.47);
    float blur = smoothstep(0.09, 0.42, away) * 0.0135 * STRENGTH;
    vec3 sum = vec3(0.0); float weight = 0.0;
    for (int i = 0; i < 36; i++) {
        float f = (float(i) + 0.5) / 36.0, a = float(i) * 2.39996;
        vec2 o = vec2(cos(a), sin(a) * OutSize.x / OutSize.y) * sqrt(f) * blur;
        vec3 s = look(texCoord + o).rgb;
        /* bright spots grow to discs, like through a real lens */
        float w = 1.0 + 4.0 * smoothstep(0.75, 1.0, luma(s));
        sum += s * w; weight += w;
    }
    vec3 c = sum / weight;
    float g = luma(c);
    vec3 paint = mix(vec3(g), c, 1.55);
    paint = mix(paint, smoothstep(0.0, 0.92, paint), 0.55) * vec3(1.05, 1.02, 0.97) + 0.015;
    fragColor = vec4(mix(c, paint, STRENGTH) * (1.0 - 0.25 * STRENGTH * smoothstep(0.6, 1.0, edge())), 1.0);
}
'''
V['plastic'] = '''void main() {
    vec3 c = look(texCoord).rgb;
    /* bright things bloom a little, like light on polished plastic */
    vec3 bloom = vec3(0.0);
    vec2 px = 1.0 / OutSize;
    for (int i = 0; i < 12; i++) {
        float a = float(i) * 0.5236, r = i % 2 == 0 ? 3.0 : 6.5;
        vec3 near = look(texCoord + vec2(cos(a), sin(a)) * r * px * OutSize.y / 720.0).rgb;
        bloom += max(near - 0.62, vec3(0.0));
    }
    float grey = dot(c, vec3(0.299, 0.587, 0.114));
    vec3 toy = mix(vec3(grey), c, 1.38);
    toy = mix(toy, toy * toy * (3.0 - 2.0 * toy), 0.35) + bloom / 12.0 * 0.9;
    fragColor = vec4(mix(c, toy, STRENGTH), 1.0);
}
'''
V['deep'] = '''void main() {
    float t = seconds();
    vec2 uv = texCoord + vec2(sin(t * 1.1 + texCoord.y * 11.0) + 0.5 * sin(t * 1.9 + texCoord.y * 23.0), cos(t * 0.9 + texCoord.x * 9.0)) * 0.0021 * STRENGTH;
    vec3 c = look(uv).rgb;
    /* water eats the red first */
    vec3 sea = c * vec3(0.46, 0.93, 1.08) + vec3(0.0, 0.03, 0.06);
    /* the moving net of light on the ground, brightest on bright things */
    vec2 p = texCoord * vec2(OutSize.x / OutSize.y, 1.0) * 7.0;
    float net = 0.0;
    for (int i = 0; i < 3; i++) {
        float k = float(i);
        p += vec2(sin(p.y * 1.3 + t * 0.7 + k), cos(p.x * 1.2 - t * 0.6 + k * 2.0)) * 0.55;
        net += 1.0 / (1.0 + 34.0 * abs(sin(p.x) * cos(p.y)));
    }
    net = pow(net / 3.0, 1.7) * smoothstep(0.15, 0.7, luma(c));
    sea += vec3(0.22, 0.42, 0.42) * net;
    sea *= 1.0 - 0.45 * smoothstep(0.5, 1.0, edge());
    fragColor = vec4(mix(c, sea, STRENGTH), 1.0);
}
'''
V['panorama'] = '''void main() {
    vec3 c = look(texCoord).rgb;
    float side = min(texCoord.x, 1.0 - texCoord.x);
    float rim = smoothstep(0.0, 0.06, side) * smoothstep(0.0, 0.05, min(texCoord.y, 1.0 - texCoord.y));
    fragColor = vec4(c * mix(1.0, rim, STRENGTH), 1.0);
}
'''
V['joint'] = '''void main() {
    float t = seconds();
    vec2 uv = texCoord + vec2(sin(t * 0.5 + texCoord.y * 3.0), cos(t * 0.43 + texCoord.x * 3.0)) * 0.004 * STRENGTH;
    vec3 c = look(uv).rgb;
    vec3 soft = vec3(0.0);
    for (int i = 0; i < 24; i++) {
        float f = (float(i) + 0.5) / 24.0, a = float(i) * 2.39996;
        soft += look(uv + vec2(cos(a), sin(a) * OutSize.x / OutSize.y) * sqrt(f) * 0.011).rgb;
    }
    soft /= 24.0;
    /* bright things glow into their surroundings */
    vec3 dream = mix(c, soft, 0.45) + max(soft - 0.45, 0.0) * 0.55;
    dream *= vec3(1.07, 1.03, 0.86);
    dream = mix(dream, vec3(luma(dream)) * vec3(0.95, 1.05, 0.9), 0.12);
    fragColor = vec4(mix(c, dream, STRENGTH), 1.0);
}
'''
V['lsd'] = '''vec3 turn(vec3 c, float a) {
    const vec3 k = vec3(0.57735);
    return c * cos(a) + cross(k, c) * sin(a) + k * dot(k, c) * (1.0 - cos(a));
}
void main() {
    float t = seconds();
    vec2 c = texCoord - 0.5;
    float r = length(c * vec2(OutSize.x / OutSize.y, 1.0)), a = atan(c.y, c.x);
    /* the picture flows in slow rings and leaves of a flower */
    vec2 flow = c / max(r, 0.05) * sin(r * 22.0 - t * 2.1 + sin(a * 6.0 + t * 0.7) * 1.4) * 0.0055;
    flow += vec2(noise(texCoord * 5.0 + t * 0.35), noise(texCoord * 5.0 + 40.0 - t * 0.3)) * 0.016 - 0.008;
    vec2 uv = texCoord + flow * STRENGTH;
    float split = (0.003 + 0.007 * r) * STRENGTH;
    vec3 col = vec3(look(uv + c * split * 3.0).r, look(uv).g, look(uv - c * split * 3.0).b);
    /* light leaves trails that run towards the edge */
    vec3 trail = vec3(0.0);
    for (int i = 1; i <= 8; i++) {
        vec3 s = look(uv - c * float(i) * 0.016 * STRENGTH).rgb;
        trail += turn(max(s - 0.42, 0.0), float(i) * 0.55 + t) * (1.0 - float(i) / 9.0);
    }
    float hue = sin(r * 5.0 - t * 1.3) * 1.1 + t * 0.55 + noise(texCoord * 3.0 + t * 0.2) * 2.4;
    float g = luma(col);
    vec3 wild = max(turn(mix(vec3(g), col, 1.9), hue * 0.85), 0.0);
    wild = mix(wild, max(turn(vec3(g * 1.5, g * 0.35, g * 0.6), hue * 1.6 + g * 5.0), 0.0), 0.34);
    /* contour lines in the dark parts breathe */
    float lines = smoothstep(0.42, 0.5, abs(fract(g * 7.0 - t * 0.35) - 0.5));
    wild += turn(vec3(0.5, 0.12, 0.3), hue * 2.0) * lines * 0.16;
    wild += abs(trail) * 0.28;
    fragColor = vec4(mix(look(texCoord).rgb, wild, STRENGTH), 1.0);
}
'''
V['shrooms'] = '''vec3 turn(vec3 c, float a) {
    const vec3 k = vec3(0.57735);
    return c * cos(a) + cross(k, c) * sin(a) + k * dot(k, c) * (1.0 - cos(a));
}
void main() {
    float t = seconds();
    vec2 c = texCoord - 0.5;
    float breathe = sin(t * 0.9) * 0.012 * STRENGTH;
    vec2 uv = texCoord - c * (0.012 * STRENGTH + breathe * dot(c, c) * 4.0);
    /* surfaces crawl */
    vec2 q = texCoord * vec2(OutSize.x / OutSize.y, 1.0) * 9.0;
    vec2 crawl = vec2(noise(q + vec2(t * 0.5, 0.0)) - 0.5, noise(q + vec2(9.0, t * 0.45)) - 0.5);
    uv += crawl * 0.0095 * STRENGTH;
    vec3 col = look(uv).rgb;
    float g = luma(col);
    /* every colour becomes fuller, the shadows turn violet and the light golden */
    vec3 rich = mix(vec3(g), col, 1.85);
    rich = turn(rich, sin(t * 0.45 + g * 3.0 + texCoord.x * 2.0) * 0.42);
    rich += mix(vec3(0.10, 0.0, 0.16), vec3(0.13, 0.08, -0.03), smoothstep(0.1, 0.75, g)) * (0.8 + 0.2 * sin(t));
    vec3 glow = vec3(0.0);
    for (int i = 0; i < 16; i++) {
        float f = (float(i) + 0.5) / 16.0, a = float(i) * 2.39996;
        glow += max(look(uv + vec2(cos(a), sin(a) * OutSize.x / OutSize.y) * sqrt(f) * 0.018).rgb - 0.4, 0.0);
    }
    rich += glow / 16.0 * vec3(1.0, 0.75, 1.1) * 0.9;
    fragColor = vec4(mix(look(texCoord).rgb, max(rich, 0.0), STRENGTH), 1.0);
}
'''
V['tipsy'] = S['drunk'].replace('0.011;', '0.011 * STRENGTH;').replace('0.016;', '0.016 * STRENGTH;').replace('(0.004 + 0.006 * edge())', '(0.004 + 0.006 * edge()) * STRENGTH').replace('float d = 0.004 + 0.006 * edge();', 'float d = (0.004 + 0.006 * edge()) * STRENGTH;').replace('fragColor = vec4(warm, 1.0);', 'fragColor = vec4(mix(c, warm, STRENGTH), 1.0);')
V['energy'] = '''void main() {
    float t = seconds();
    vec2 c = texCoord - 0.5;
    float e = edge();
    vec3 col = vec3(0.0);
    for (int i = 0; i < 8; i++) col += look(texCoord - c * float(i) * 0.0055 * e * STRENGTH).rgb;
    col /= 8.0;
    vec3 sharp = col * 1.9 - (look(texCoord + vec2(1.5 / OutSize.x, 0.0)).rgb + look(texCoord - vec2(1.5 / OutSize.x, 0.0)).rgb + look(texCoord + vec2(0.0, 1.5 / OutSize.y)).rgb) * 0.3;
    float pulse = 0.75 + 0.25 * sin(t * 11.0);
    sharp += vec3(0.02, 0.16, 0.3) * smoothstep(0.55, 1.0, e) * pulse;
    fragColor = vec4(mix(look(texCoord).rgb, sharp, STRENGTH), 1.0);
}
'''
V['crash'] = '''void main() {
    float t = seconds();
    vec3 c = look(texCoord).rgb;
    vec3 soft = (look(texCoord + vec2(0.005, 0.0)).rgb + look(texCoord - vec2(0.005, 0.0)).rgb + look(texCoord + vec2(0.0, 0.007)).rgb + look(texCoord - vec2(0.0, 0.007)).rgb) * 0.25;
    vec3 tired = mix(vec3(luma(soft)), soft, 0.4) * vec3(0.8, 0.86, 0.95);
    float lid = smoothstep(0.62 + 0.12 * sin(t * 0.8), 1.0, abs(texCoord.y - 0.5) * 2.0);
    fragColor = vec4(mix(c, tired * (1.0 - 0.85 * lid), STRENGTH), 1.0);
}
'''
V['backrooms'] = '''void main() {
    float t = seconds();
    vec2 c = (texCoord - 0.5) * vec2(OutSize.x / OutSize.y, 1.0);
    float r = dot(c, c);
    vec2 uv = 0.5 + c * (0.72 + 0.4 * r) / vec2(OutSize.x / OutSize.y, 1.0) / 0.92;
    /* a cheap camcorder: washed out, soft, noisy, with lines that slip */
    float slip = step(0.985, hash(vec2(floor(uv.y * 90.0), floor(t * 9.0)))) * 0.006;
    uv.x += slip + (noise(vec2(uv.y * 60.0, t * 8.0)) - 0.5) * 0.0014;
    float d = 0.0018 + 0.004 * r;
    vec3 col = vec3(look(uv + vec2(d, 0.0)).r, look(uv).g, look(uv - vec2(d, 0.0)).b);
    vec3 soft = (look(uv + vec2(0.0022, 0.0)).rgb + look(uv - vec2(0.0022, 0.0)).rgb + look(uv + vec2(0.0, 0.003)).rgb + look(uv - vec2(0.0, 0.003)).rgb) * 0.25;
    col = mix(col, soft, 0.5);
    col = mix(vec3(luma(col)), col, 0.82) * vec3(1.08, 1.02, 0.8);
    col = (1.0 - exp(-col * 1.75)) * 1.08 + 0.02;
    float grain = hash(floor(texCoord * OutSize * 0.6) + floor(t * 24.0) * 7.13) - 0.5;
    col += grain * (0.085 + 0.05 * (1.0 - luma(col)));
    col *= 0.965 + 0.035 * sin(texCoord.y * OutSize.y * 1.5);
    vec3 plain = look(texCoord).rgb;
    fragColor = vec4(mix(plain, col * (1.0 - 0.7 * smoothstep(0.62, 1.15, edge())), STRENGTH), 1.0);
}
'''
V['dizzy'] = '''void main() {
    float t = seconds();
    vec2 c = texCoord - 0.5;
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 20; i++) {
        float a = (float(i) / 20.0 - 0.5) * 0.28 * STRENGTH;
        vec2 q = mat2(cos(a), -sin(a), sin(a), cos(a)) * c * (1.0 + a * 0.35);
        sum += look(0.5 + q + vec2(sin(t * 1.4), cos(t * 1.1)) * 0.02 * STRENGTH).rgb;
    }
    vec3 col = sum / 20.0;
    col = mix(col, vec3(luma(col)), 0.45 * STRENGTH);
    fragColor = vec4(col * (1.0 - 0.7 * STRENGTH * smoothstep(0.3, 1.0, edge())), 1.0);
}
'''
V['warp'] = '''void main() {
    /* the faster, the more the picture is torn towards its edges, and in the end the light itself falls apart */
    float t = seconds();
    vec2 c = texCoord - 0.5;
    float wide = OutSize.x / OutSize.y;
    float r = length(c * vec2(wide, 1.0));
    float out_ = smoothstep(0.12, 0.85, r);
    float beat = 1.0 + 0.12 * sin(t * 31.0) * STRENGTH;
    float jump = hash(gl_FragCoord.xy + fract(t) * 91.0);
    vec3 sum = vec3(0.0);
    vec3 total = vec3(0.0);
    for (int i = 0; i < 18; i++) {
        float k = (float(i) + jump) / 18.0;
        /* red at one end of the smear, blue at the other */
        vec3 w = mix(vec3(1.0), clamp(vec3(1.6 - 2.4 * k, 1.3 - 2.6 * abs(k - 0.5), 2.4 * k - 0.8), 0.0, 2.0), 0.85 * STRENGTH);
        sum += look(texCoord - c * k * 0.26 * STRENGTH * beat * out_).rgb * w;
        total += w;
    }
    vec3 col = sum / total;
    float angle = atan(c.y, c.x);
    float line = smoothstep(0.80, 0.98, noise(vec2(angle * 34.0, floor(t * 26.0) * 3.7))) * smoothstep(0.32, 0.95, r);
    vec3 rainbow = 0.5 + 0.5 * cos(6.2831 * (vec3(0.0, 0.33, 0.67) + angle * 0.32 + t * 0.6));
    float last = smoothstep(0.62, 1.0, STRENGTH);
    col += line * mix(vec3(0.7, 0.86, 1.0), rainbow * 1.2, last) * 0.42 * STRENGTH;
    col += rainbow * last * 0.16 * smoothstep(0.45, 1.05, r);
    col = mix(vec3(luma(col)), col, 1.0 + 0.3 * STRENGTH);
    fragColor = vec4(col * (1.0 - 0.38 * STRENGTH * smoothstep(0.6, 1.1, r)), 1.0);
}
'''
# Three pictures of a high five as if somebody had painted them: both players are pure black, everything else becomes paint.
FIVE = '''bool ink(vec2 uv) { vec3 c = look(uv).rgb; return max(c.r, max(c.g, c.b)) < 0.008; }
void main() {
    float t = floor(seconds() * 14.0);
    float wide = OutSize.x / OutSize.y;
    vec2 p = (texCoord - 0.5) * vec2(wide, 1.0);
    float r = length(p), a = atan(p.y, p.x);
    vec2 rough = (vec2(noise(p * 90.0 + t), noise(p * 90.0 + 31.0 + t)) - 0.5) * 0.004;
    vec2 uv = texCoord + rough;
    /* the ground: dry strokes that all run away from the hands */
    float g = luma(look(uv).rgb);
    float fine = noise(vec2(a * 58.0, r * 3.0 - t * 0.7)), broad = noise(vec2(a * 11.0 + t * 3.0, r * 1.1));
    float dirt = noise(p * 9.0 + g * 5.0) * 0.6 + noise(p * 37.0) * 0.4;
    vec3 col = mix(vec3(0.50, 0.07, 0.10), vec3(0.88, 0.40, 0.42), clamp(dirt * 0.75 + g * 0.45, 0.0, 1.0));
    float light = exp(-r * r * 11.0) * 1.35 + smoothstep(0.55, 0.92, broad) * exp(-r * 2.2) * 1.3 + smoothstep(0.74, 0.95, fine) * 0.55 * smoothstep(0.95, 0.15, r);
    col = mix(col, vec3(1.0, 0.97, 0.94), clamp(light, 0.0, 1.0));
    col *= 1.0 - 0.45 * smoothstep(0.6, 1.05, r + 0.15 * broad);
    /* the bodies: ink, with bare paper on every side that looks at the light */
    if (ink(uv)) {
        float brush = 0.010 + 0.050 * pow(noise(p * vec2(26.0, 9.0) + t), 1.6) + 0.018 * noise(p * 70.0);
        vec2 to = -p / max(r, 0.001) / vec2(wide, 1.0);
        bool lit = false;
        for (int i = 1; i <= 8; i++) if (!ink(texCoord + to * brush * float(i) / 8.0)) lit = true;
        col = lit ? vec3(1.0) : vec3(0.025, 0.012, 0.02);
        if (lit && abs(noise(p * 11.0 + 5.0) - 0.5) < 0.035 && noise(p * 4.0) > 0.55) col = vec3(0.16, 0.36, 1.0);
    }
    /* a star with broken arms */
    float star = smoothstep(0.0045, 0.0, abs(p.y)) * smoothstep(0.34, 0.05, abs(p.x)) + smoothstep(0.0045, 0.0, abs(p.x)) * smoothstep(0.46, 0.05, abs(p.y)) * step(0.30, noise(vec2(p.y * 21.0, t)));
    star += exp(-r * r * 420.0) * 1.5;
    col = mix(col, vec3(1.0), clamp(star, 0.0, 1.0));
    FINISH
    fragColor = vec4(col, 1.0);
}
'''
S['five_ink'] = FIVE.replace('FINISH', '')
S['five_light'] = FIVE.replace('FINISH', 'col = mix(col, vec3(1.0), ink(uv) ? 0.0 : 0.88);')
S['five_dark'] = FIVE.replace('FINISH', 'col = vec3(1.0) - vec3(luma(col)); col = mix(vec3(0.03, 0.0, 0.01), vec3(1.0, 0.93, 0.92), smoothstep(0.25, 0.62, col.g));')
os.makedirs(ROOT + '/post_effect', exist_ok=True)
os.makedirs(ROOT + '/shaders/post', exist_ok=True)
def step(shader, source, target, uniforms):
    p = {'vertex_shader': 'minecraft:core/screentriangle', 'fragment_shader': shader, 'inputs': [{'sampler_name': 'In', 'target': source}], 'output': target}
    if uniforms: p['uniforms'] = uniforms
    return p
# The own picture in its field of the split screen. The other fields are drawn over it.
for side, rows, name in ((2, 1, 2), (2, 2, 4), (3, 3, 9)):
    for i in range(side * rows):
        S[f'split_{name}_{i}'] = f'''void main() {{
    vec2 cell = vec2(texCoord.x, 1.0 - texCoord.y) * vec2({side}.0, {rows}.0) - vec2({i % side}.0, {i // side}.0);
    if (cell.x < 0.0 || cell.y < 0.0 || cell.x > 1.0 || cell.y > 1.0) {{
        fragColor = vec4(0.03, 0.035, 0.04, 1.0);
        return;
    }}
    vec2 at = vec2({'0.25 + cell.x * 0.5' if name == 2 else 'cell.x'}, 1.0 - cell.y);
    vec2 px = 0.25 / OutSize * vec2({side}.0, {rows}.0);
    fragColor = vec4((look(at + px * vec2(1.0, 1.0)).rgb + look(at + px * vec2(-1.0, 1.0)).rgb + look(at + px * vec2(1.0, -1.0)).rgb + look(at - px).rgb) * 0.25, 1.0);
}}
'''
V['sick_green'] = '''void main() {
    float t = seconds(), s = STRENGTH * STRENGTH * 0.6 + STRENGTH * 0.4;
    vec2 c = texCoord - 0.5;
    /* The picture rises and sinks like the stomach, and swims in slow waves. */
    vec2 uv = texCoord - c * (0.02 + 0.018 * sin(t * 1.5)) * s;
    uv += vec2(sin(t * 1.2 + texCoord.y * 6.5) + 0.4 * sin(t * 2.1 + texCoord.y * 15.0), cos(t * 1.0 + texCoord.x * 5.5)) * 0.0085 * s;
    float d = 0.007 * s * edge();
    vec3 a = look(uv).rgb, b = look(uv + vec2(sin(t * 0.8), cos(t * 0.65)) * 0.013 * s).rgb;
    vec3 col = mix(a, vec3(a.r, b.g, b.b), 0.45 * s);
    col.r = mix(col.r, look(uv + vec2(d, 0.0)).r, 0.5);
    float grey = luma(col);
    vec3 bile = mix(vec3(0.03, 0.10, 0.02), vec3(0.78, 1.0, 0.42), smoothstep(0.0, 0.95, grey));
    col = mix(col, bile, 0.52 * STRENGTH);
    float cloud = noise(vec2(texCoord.x * 5.0 + t * 0.12, texCoord.y * 4.0 - t * 0.2)) * 0.6 + noise(texCoord * 11.0 - t * 0.17) * 0.4;
    float rim = smoothstep(0.42, 1.0, edge() + (cloud - 0.5) * 0.32) * (0.85 + 0.15 * sin(t * 1.5));
    col = mix(col, vec3(0.20, 0.38, 0.07) * (0.55 + 0.6 * cloud), rim * 0.78 * STRENGTH);
    fragColor = vec4(col, 1.0);
}
'''
V['sick_fever'] = '''void main() {
    float t = seconds();
    /* Hot air, and the blood behind the eyes. */
    vec2 heat = vec2(noise(vec2(texCoord.x * 18.0, texCoord.y * 12.0 - t * 1.7)), noise(vec2(texCoord.x * 15.0 + 7.0, texCoord.y * 14.0 - t * 1.4))) - 0.5;
    vec2 uv = texCoord + heat * 0.009 * STRENGTH;
    float beat = pow(0.5 + 0.5 * sin(t * 5.6), 3.0);
    vec2 c = texCoord - 0.5;
    vec3 col = vec3(0.0);
    for (int i = 0; i < 5; i++) col += look(uv - c * float(i) * 0.0058 * edge() * STRENGTH).rgb;
    col /= 5.0;
    float bright = smoothstep(0.5, 1.0, luma(col));
    col = mix(col, col * vec3(1.16, 0.92, 0.78) + vec3(0.07, 0.015, 0.0), STRENGTH);
    col += vec3(0.16, 0.07, 0.01) * bright * STRENGTH;
    float rim = smoothstep(0.45, 1.02, edge() + 0.05 * beat + (noise(texCoord * 6.0 + t * 0.25) - 0.5) * 0.15);
    col = mix(col, vec3(0.66, 0.13, 0.04), rim * (0.56 + 0.16 * beat) * STRENGTH);
    /* Veins that swell with every beat. */
    float vein = 1.0 - smoothstep(0.0, 0.055, abs(noise(texCoord * vec2(9.0, 6.0) + noise(texCoord * 17.0) * 0.7) - 0.5));
    col = mix(col, vec3(0.42, 0.02, 0.03), vein * smoothstep(0.6, 1.05, edge()) * (0.35 + 0.35 * beat) * STRENGTH);
    fragColor = vec4(col, 1.0);
}
'''
V['sick_chill'] = '''void main() {
    float t = seconds();
    vec2 uv = texCoord + vec2(sin(t * 46.0), cos(t * 39.0)) * 0.0008 * STRENGTH;
    vec3 col = look(uv).rgb;
    float grey = luma(col);
    col = mix(col, mix(vec3(grey), col, 0.62) * vec3(0.88, 0.98, 1.14), STRENGTH);
    float e = edge(), ice = noise(texCoord * vec2(26.0, 16.0)) * 0.55 + noise(texCoord * vec2(61.0, 38.0)) * 0.45;
    float rim = smoothstep(0.62, 1.05, e + (ice - 0.5) * 0.34);
    col = mix(col, vec3(0.74, 0.88, 1.0), rim * 0.55 * STRENGTH);
    fragColor = vec4(col, 1.0);
}
'''
V['sick_weak'] = '''void main() {
    float t = seconds();
    vec2 px = 1.0 / OutSize;
    float far = 0.6 + 2.2 * edge();
    vec3 sharp = look(texCoord).rgb, soft = vec3(0.0);
    for (int i = 0; i < 8; i++) { float a = float(i) * 0.7854; soft += look(texCoord + vec2(cos(a), sin(a)) * px * far * 2.4 * STRENGTH).rgb; }
    vec3 col = mix(sharp, soft / 8.0, 0.8 * STRENGTH);
    col = mix(col, vec3(luma(col)) * vec3(0.96, 0.94, 1.06), 0.55 * STRENGTH);
    /* Heavy lids from above and below. */
    float lid = abs(texCoord.y - 0.5) * 2.0 + pow(abs(texCoord.x - 0.5) * 2.0, 2.0) * 0.28;
    float heavy = 0.05 * sin(t * 0.9);
    col *= 1.0 - 0.8 * STRENGTH * smoothstep(0.72 - heavy, 1.18, lid);
    fragColor = vec4(col, 1.0);
}
'''
V['sick_glare'] = '''void main() {
    /* Far too much light: everything bright runs, and the sun leaves spots behind. */
    float t = seconds();
    vec3 c = look(texCoord).rgb, bloom = vec3(0.0);
    for (int i = 0; i < 20; i++) {
        float a = float(i) * 2.4, r = sqrt(float(i) + 0.5) * 0.0145;
        vec3 s = look(texCoord + vec2(cos(a), sin(a) * OutSize.x / OutSize.y) * r).rgb;
        bloom += s * smoothstep(0.35, 0.95, luma(s));
    }
    bloom /= 20.0;
    vec3 hot = c * (1.0 + 0.45 * STRENGTH) + bloom * vec3(1.25, 1.12, 0.8) * (1.1 + 0.12 * sin(t * 2.0));
    hot = mix(hot, vec3(1.0, 0.96, 0.82), 0.18 * STRENGTH * smoothstep(0.0, 1.0, texCoord.y));
    fragColor = vec4(mix(c, min(hot, vec3(1.0)), STRENGTH), 1.0);
}
'''
V['sick_aura'] = '''void main() {
    /* What many people see before the pain comes: a ring of shimmering zigzags that grows around a blind spot. */
    float t = seconds();
    vec2 c = (texCoord - vec2(0.56, 0.53)) * vec2(OutSize.x / OutSize.y, 1.0);
    float a = atan(c.y, c.x), r = length(c);
    float zig = abs(fract(a * 3.5 + floor(t * 5.0) * 0.13) - 0.5) * 2.0;
    float ring = 0.40 + 0.10 * sin(t * 0.35) + 0.065 * zig;
    float line = smoothstep(0.034, 0.012, abs(r - ring)) * smoothstep(-0.6, 0.5, cos(a - 0.5 - t * 0.12));
    float inner = smoothstep(0.022, 0.008, abs(r - ring + 0.045)) * smoothstep(-0.3, 0.6, cos(a - 0.5 - t * 0.12));
    vec2 uv = texCoord + vec2(cos(a), sin(a)) * line * 0.02 * STRENGTH;
    float d = 0.0055 * STRENGTH * (0.3 + edge());
    vec3 col = vec3(look(uv + vec2(d, 0.0)).r, look(uv).g, look(uv - vec2(d, 0.0)).b);
    float flick = step(0.5, fract(a * 7.0 + t * 6.0));
    vec3 shine = 0.55 + 0.45 * cos(vec3(0.0, 2.1, 4.2) + a * 5.0 + t * 7.0);
    col = mix(col, mix(vec3(0.05), shine * 1.15, flick), line * 0.72 * STRENGTH);
    col = mix(col, vec3(1.0), inner * 0.4 * STRENGTH);
    col = mix(col, vec3(luma(col)), 0.25 * STRENGTH);
    col = mix(col, vec3(0.26, 0.03, 0.12), smoothstep(0.5, 1.05, edge()) * 0.75 * STRENGTH);
    fragColor = vec4(col, 1.0);
}
'''
V['sick_tears'] = '''void main() {
    /* Watery eyes: the picture swims at the bottom, and drops run down. */
    float t = seconds();
    vec2 uv = texCoord;
    float low = smoothstep(0.75, 0.0, texCoord.y);
    uv += vec2(sin(texCoord.y * 26.0 + t * 1.7) + sin(texCoord.x * 19.0 - t * 1.1), cos(texCoord.x * 23.0 + t * 1.4)) * 0.0042 * low * STRENGTH;
    float wet = 0.0;
    for (int i = 0; i < 6; i++) {
        float k = float(i), x = fract(hash(vec2(k, 3.0)) + floor(t * 0.16 + k * 0.37) * 0.31), y = 1.1 - fract(t * 0.16 + k * 0.37) * 1.4;
        vec2 p = (texCoord - vec2(x + 0.006 * sin(y * 30.0 + k), y)) * vec2(OutSize.x / OutSize.y, 1.0);
        float drop = smoothstep(0.030, 0.0, length(p * vec2(1.0, 0.7))), trail = smoothstep(0.011, 0.0, abs(p.x)) * step(0.0, p.y) * smoothstep(0.32, 0.0, p.y);
        uv -= p * (drop * 1.4 + trail * 0.5) * STRENGTH;
        wet += drop + trail * 0.35;
    }
    vec3 col = look(uv).rgb, soft = vec3(0.0);
    for (int i = 0; i < 6; i++) { float a = float(i) * 1.047; soft += look(uv + vec2(cos(a), sin(a)) * 0.0042 * (0.25 + low)).rgb; }
    col = mix(col, soft / 6.0, 0.7 * STRENGTH);
    col += vec3(0.10, 0.12, 0.13) * wet * STRENGTH;
    col = mix(col, vec3(0.86, 0.36, 0.34), smoothstep(0.62, 1.1, edge()) * 0.4 * STRENGTH);
    fragColor = vec4(col, 1.0);
}
'''
V['sick_spin'] = '''void main() {
    /* Turned around the middle by a few different angles at once. */
    float t = seconds(), wide = OutSize.x / OutSize.y;
    vec2 c = (texCoord - 0.5) * vec2(wide, 1.0);
    float r = length(c);
    vec3 col = vec3(0.0);
    for (int i = 0; i < 9; i++) {
        float a = (float(i) / 8.0 - 0.5) * 0.15 * STRENGTH * smoothstep(0.05, 0.9, r) + 0.05 * STRENGTH * sin(t * 1.1 + r * 5.0) * r;
        vec2 p = mat2(cos(a), sin(a), -sin(a), cos(a)) * c;
        col += look(p / vec2(wide, 1.0) + 0.5).rgb;
    }
    col /= 9.0;
    vec3 twin = look(texCoord + vec2(sin(t * 0.9), 0.4 * cos(t * 0.7)) * 0.024 * STRENGTH).rgb;
    col = mix(col, twin, 0.32 * STRENGTH);
    fragColor = vec4(mix(col, col * vec3(0.90, 1.02, 1.06), STRENGTH) * (1.0 - 0.42 * STRENGTH * smoothstep(0.55, 1.05, edge())), 1.0);
}
'''
for name, body in V.items():
    # What builds up slowly has finer steps.
    steps = 12 if name in ('joint', 'tipsy', 'lsd', 'shrooms', 'energy', 'crash', 'warp', 'sick_green', 'sick_fever', 'sick_chill', 'sick_weak', 'sick_glare', 'sick_aura', 'sick_tears', 'sick_spin') else 4
    for i in range(1, steps + 1): S[f'{name}_{i}'] = f'#define STRENGTH {round(i / steps, 3)}\n' + body
for name, body in S.items():
    with open(f'{ROOT}/shaders/post/{name}.fsh', 'w') as f: f.write(HEAD + body)
    blit = {'BlitConfig': [{'name': 'ColorModulate', 'type': 'vec4', 'value': [1.0, 1.0, 1.0, 1.0]}]}
    effect = {'targets': {'swap': {}}, 'passes': [step(f'lockout:post/{name}', 'minecraft:main', 'swap', None), step('minecraft:post/blit', 'swap', 'minecraft:main', blit)]}
    with open(f'{ROOT}/post_effect/{name}.json', 'w') as f: json.dump(effect, f, indent='\t')

# Delayed picture: an album with 25 small pictures, one per tick. The one from a second ago is on the screen.
ALBUM = {'width': 3200, 'height': 1800, 'persistent': True}
COMMON = HEAD.split('uniform sampler2D')[0]
STAMP = """uniform sampler2D %sSampler;
uniform sampler2D AlbumSampler;

layout(location = 0) in vec2 texCoord;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 FirstSize;
    vec2 AlbumSize;
};

layout(location = 0) out vec4 fragColor;

float ticks() { return GameTime * 24000.0; }
vec2 place(float tick) { float n = mod(tick, 25.0); return vec2(mod(n, 5.0), floor(n / 5.0)); }

"""
DELAY = {
    'delay_store': STAMP % 'Main' + """void main() {
    vec2 cell = floor(texCoord * 5.0);
    vec2 mine = place(floor(ticks()));
    if (all(lessThan(abs(cell - mine), vec2(0.5)))) fragColor = vec4(texture(MainSampler, fract(texCoord * 5.0)).rgb, 1.0);
    else fragColor = texture(AlbumSampler, texCoord);
}
""",
    'delay_show': STAMP % 'Main' + """vec4 old(float tick) {
    vec2 inside = clamp(texCoord, vec2(0.002), vec2(0.998));
    return texture(AlbumSampler, (place(tick) + inside) / 5.0);
}
void main() {
    float now = ticks() - 21.0 + 25.0;
    vec4 c = mix(old(floor(now)), old(floor(now) + 1.0), fract(now));
    vec3 fresh = texture(MainSampler, texCoord).rgb;
    float r = length(texCoord - 0.5);
    fragColor = vec4(mix(fresh, c.rgb * vec3(0.94, 1.0, 1.08), c.a) * (1.0 - 0.35 * smoothstep(0.45, 0.75, r)), 1.0);
}
"""}
for name, body in DELAY.items():
    with open(f'{ROOT}/shaders/post/{name}.fsh', 'w') as f: f.write(COMMON + body)
def two(shader, first, target):
    p = step(shader, first, target, None)
    p['inputs'] = [{'sampler_name': 'Main', 'target': first}, {'sampler_name': 'Album', 'target': 'album', 'bilinear': shader.endswith('show')}]
    return p
effect = {'targets': {'swap': {}, 'album': ALBUM, 'work': {'width': 3200, 'height': 1800}}, 'passes': [two('lockout:post/delay_store', 'minecraft:main', 'work'), step('minecraft:post/blit', 'work', 'album', blit),
    two('lockout:post/delay_show', 'minecraft:main', 'swap'), step('minecraft:post/blit', 'swap', 'minecraft:main', blit)]}
with open(f'{ROOT}/post_effect/delay.json', 'w') as f: json.dump(effect, f, indent='\t')
# Light that runs over its edges and a smear towards the edges of the picture. The light is taken out of a small copy, so it reaches far and costs little.
FAST = {'fast_light': ('In', """void main() {
    vec2 px = 1.0 / InSize;
    vec3 c = (look(texCoord + px).rgb + look(texCoord - px).rgb + look(texCoord + px * vec2(1, -1)).rgb + look(texCoord + px * vec2(-1, 1)).rgb) * 0.25;
    fragColor = vec4(c * smoothstep(0.78, 1.0, max(c.r, max(c.g, c.b))) * smoothstep(0.62, 0.95, luma(c) + 0.35 * (max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b)))), 1.0);
}
""")}
for name, way in (('fast_wide', 'vec2(1, 0)'), ('fast_high', 'vec2(0, 1)')):
    FAST[name] = ('In', f"""void main() {{
    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (int i = -14; i <= 14; i++) {{
        float w = exp(-float(i * i) / 60.0);
        sum += look(texCoord + {way} * float(i) * 1.5 / InSize).rgb * w;
        total += w;
    }}
    fragColor = vec4(sum / total, 1.0);
}}
""")
for name, (_, body) in FAST.items():
    with open(f'{ROOT}/shaders/post/{name}.fsh', 'w') as f: f.write(HEAD + body)
for i in range(1, 11):
    strength = i / 10
    with open(f'{ROOT}/shaders/post/fast_{i}.fsh', 'w') as f: f.write(HEAD.replace('uniform sampler2D InSampler;', 'uniform sampler2D InSampler;\nuniform sampler2D LightSampler;').replace('vec2 InSize;', 'vec2 InSize;\n    vec2 LightSize;') + f"""#define STRENGTH {strength}
""" + """void main() {
    vec2 c = texCoord - 0.5;
    float r = length(c * vec2(OutSize.x / OutSize.y, 1.0));
    float reach = 0.15 * STRENGTH * smoothstep(0.16, 0.95, r);
    float jump = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 16; i++) sum += look(texCoord - c * reach * (float(i) + jump) / 16.0).rgb;
    vec3 col = sum / 16.0;
    vec3 light = texture(LightSampler, texCoord).rgb;
    col = 1.0 - (1.0 - clamp(col, 0.0, 1.0)) * (1.0 - clamp(light * (0.25 + 0.45 * STRENGTH), 0.0, 1.0));
    float g = luma(col);
    col = mix(vec3(g), col, 1.0 + 0.16 * STRENGTH);
    col *= 1.0 - 0.3 * STRENGTH * smoothstep(0.55, 1.1, r);
    fragColor = vec4(col, 1.0);
}
""")
    last = step(f'lockout:post/fast_{i}', 'minecraft:main', 'swap', None)
    last['inputs'] = [{'sampler_name': 'In', 'target': 'minecraft:main'}, {'sampler_name': 'Light', 'target': 'one', 'bilinear': True}]
    small = {'width': 480, 'height': 270}
    first = step('lockout:post/fast_light', 'minecraft:main', 'one', None)
    first['inputs'][0]['bilinear'] = True
    effect = {'targets': {'swap': {}, 'one': small, 'two': small}, 'passes': [first, step('lockout:post/fast_wide', 'one', 'two', None), step('lockout:post/fast_high', 'two', 'one', None), last, step('minecraft:post/blit', 'swap', 'minecraft:main', blit)]}
    with open(f'{ROOT}/post_effect/fast_{i}.json', 'w') as f: json.dump(effect, f, indent='\t')
print(len(S) + 11, 'effects')

# The map service fades away while the camera goes into space.
for i in range(1, 9):
    with open(f'{ROOT}/shaders/post/maps_{i}.fsh', 'w') as f: f.write(HEAD + S['maps'].replace('vec4(m, 1.0)', f'vec4(mix(c, m, {i / 8}), 1.0)'))
    with open(f'{ROOT}/post_effect/maps.json') as f: effect = f.read()
    with open(f'{ROOT}/post_effect/maps_{i}.json', 'w') as f: f.write(effect.replace('post/maps"', f'post/maps_{i}"'))
