#!/usr/bin/env python3
"""Writes the full screen effects of the random events: one post_effect json and one fragment shader each."""
import json, os
ROOT = os.path.join(os.path.dirname(__file__), '..', 'src/main/resources/assets/lockout')
HEAD = '''#version 330
#extension GL_ARB_separate_shader_objects : require

#moj_import <minecraft:globals.glsl>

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
S['eclipse'] = '''void main() {
    vec3 c = look(texCoord).rgb;
    float g = luma(c);
    vec3 dark = pow(c, vec3(1.35)) * vec3(0.34, 0.3, 0.48);
    dark += smoothstep(0.75, 1.0, g) * vec3(0.32, 0.12, 0.08);
    dark *= 1.0 - 0.45 * smoothstep(0.4, 1.0, edge());
    fragColor = vec4(dark, 1.0);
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
S['acid'] = '''void main() {
    float t = seconds();
    vec2 cell = vec2(texCoord.x * 22.0, texCoord.y * 7.0 + t * 0.5 + hash(vec2(floor(texCoord.x * 22.0), 1.0)) * 7.0);
    vec2 inside = fract(cell) - 0.5;
    float drop = step(0.8, hash(floor(cell))) * smoothstep(0.24, 0.0, length(inside * vec2(1.0, 0.45)));
    vec3 c = look(texCoord + inside * drop * 0.05).rgb;
    c = mix(c, vec3(luma(c)) * vec3(0.8, 1.15, 0.45), 0.4 + 0.25 * edge());
    fragColor = vec4(c + drop * vec3(0.05, 0.1, 0.0), 1.0);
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
S['aurora'] = '''void main() {
    float t = seconds();
    vec3 c = look(texCoord).rgb;
    float wave = noise(vec2(texCoord.x * 3.0 + t * 0.2, t * 0.1));
    vec3 light = mix(vec3(0.15, 0.95, 0.6), vec3(0.6, 0.3, 1.0), wave);
    c = c * 1.08 + light * luma(c) * 0.22 + light * smoothstep(0.5, 1.1, edge()) * 0.1;
    fragColor = vec4(c, 1.0);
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
os.makedirs(ROOT + '/post_effect', exist_ok=True)
os.makedirs(ROOT + '/shaders/post', exist_ok=True)
def step(shader, source, target, uniforms):
    p = {'vertex_shader': 'minecraft:core/screentriangle', 'fragment_shader': shader, 'inputs': [{'sampler_name': 'In', 'target': source}], 'output': target}
    if uniforms: p['uniforms'] = uniforms
    return p
for name, body in S.items():
    with open(f'{ROOT}/shaders/post/{name}.fsh', 'w') as f: f.write(HEAD + body)
    blit = {'BlitConfig': [{'name': 'ColorModulate', 'type': 'vec4', 'value': [1.0, 1.0, 1.0, 1.0]}]}
    effect = {'targets': {'swap': {}}, 'passes': [step(f'lockout:post/{name}', 'minecraft:main', 'swap', None), step('minecraft:post/blit', 'swap', 'minecraft:main', blit)]}
    with open(f'{ROOT}/post_effect/{name}.json', 'w') as f: json.dump(effect, f, indent='\t')
print(len(S), 'effects')
