#version 330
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

bool ink(vec2 uv) { vec3 c = look(uv).rgb; return max(c.r, max(c.g, c.b)) < 0.008; }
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
    col = vec3(1.0) - vec3(luma(col)); col = mix(vec3(0.03, 0.0, 0.01), vec3(1.0, 0.93, 0.92), smoothstep(0.25, 0.62, col.g));
    fragColor = vec4(col, 1.0);
}
