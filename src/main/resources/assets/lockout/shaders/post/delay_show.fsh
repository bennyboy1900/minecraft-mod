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

vec4 old(float tick) {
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
