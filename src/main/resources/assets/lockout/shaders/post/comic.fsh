#version 330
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

void main() {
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
