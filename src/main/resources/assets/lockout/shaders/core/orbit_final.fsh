#version 330
#extension GL_ARB_separate_shader_objects : require

/* Puts the picture from space over the world: glow, lens, bars, and the flash between the two. */
#include <lockout:orbit.glsl>

uniform sampler2D InSampler;
uniform sampler2D NearSampler;
uniform sampler2D FarSampler;
uniform sampler2D WorldSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

vec3 film(vec3 c) {
    c *= 0.92;
    return clamp(c * (2.51 * c + 0.03) / (c * (2.43 * c + 0.59) + 0.14), 0.0, 1.0);
}

void main() {
    vec2 c = texCoord - 0.5;
    float r2 = dot(c, c), fast = Hit.w;
    vec3 space = vec3(0.0);
    vec2 off = c * r2 * (0.007 + 0.012 * Show.w);
    if (fast > 0.01) {
        /* everything flies past */
        float jump = hash(gl_FragCoord.xy);
        for (int i = 0; i < 12; i++) space += texture(InSampler, 0.5 + c * (1.0 - fast * 0.11 * (float(i) + jump) / 12.0)).rgb;
        space /= 12.0;
    } else space = vec3(texture(InSampler, texCoord + off).r, texture(InSampler, texCoord).g, texture(InSampler, texCoord - off).b);
    space += texture(NearSampler, texCoord).rgb * 0.30 + texture(FarSampler, texCoord).rgb * 0.34;
    space = film(space);
    space = pow(space, vec3(1.0 / 2.2));
    space *= 1.0 - 0.55 * smoothstep(0.18, 0.55, r2);
    vec3 col = mix(texture(WorldSampler, texCoord).rgb, space, Show.x);
    col += (hash(gl_FragCoord.xy + Back.w) - 0.5) * 0.012;
    col = mix(col, vec3(0.80, 1.0, 0.86), clamp(Hit.y, 0.0, 1.0));
    if (abs(c.y) > 0.5 - 0.105 * Hit.z) col = vec3(0.0);
    fragColor = vec4(col, 1.0);
}
