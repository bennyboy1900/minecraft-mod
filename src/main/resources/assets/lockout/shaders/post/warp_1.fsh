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

#define STRENGTH 0.083
void main() {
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
