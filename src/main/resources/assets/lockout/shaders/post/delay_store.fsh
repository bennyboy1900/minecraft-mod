#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>

uniform sampler2D MainSampler;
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

void main() {
    vec2 cell = floor(texCoord * 5.0);
    vec2 mine = place(floor(ticks()));
    if (all(lessThan(abs(cell - mine), vec2(0.5)))) fragColor = vec4(texture(MainSampler, fract(texCoord * 5.0)).rgb, 1.0);
    else fragColor = texture(AlbumSampler, texCoord);
}
