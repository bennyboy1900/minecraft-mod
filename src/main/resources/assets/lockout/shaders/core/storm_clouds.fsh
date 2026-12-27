#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec3 place;
layout(location = 1) in vec3 state;
layout(location = 2) in vec2 extra;
layout(location = 3) in vec3 foot;
layout(location = 4) in vec3 dust;

layout(location = 0) out vec4 fragColor;

vec2 turned(vec2 p, float a) {
    float s = sin(a), c = cos(a);
    return vec2(c * p.x - s * p.y, s * p.x + c * p.y);
}

void main() {
    float seconds = extra.x, layer = extra.y;
    vec2 p = place.xz - foot.xz;
    float r = length(p);
    // Everything turns around the tornado, and close to it the clouds are drawn out into arms.
    float arms = 26.0 / (r + 14.0);
    vec2 q = turned(p, seconds * 0.05 + arms * 2.4);
    vec2 drift = vec2(seconds * 0.0016, seconds * 0.0009) * (1.0 + layer);
    float big = texture(Sampler0, q * 0.0036 + drift + layer * 0.37).r;
    float small = texture(Sampler0, q * 0.0115 - drift * 2.0 + layer * 0.61).g;
    float fine = texture(Sampler0, q * 0.031 + drift * 3.0).r;
    float shape = big * 0.55 + small * 0.32 + fine * 0.13;
    // Bellies of the clouds are dark, the gaps between them let some light through.
    float gap = smoothstep(0.36, 0.68, shape);
    vec3 color = mix(vec3(0.25, 0.262, 0.3), vec3(0.6, 0.605, 0.64), gap);
    color *= mix(0.62, 1.0, smoothstep(6.0, 90.0, r));
    float spark = state.g * smoothstep(0.35, 0.75, small) * exp(-r / 170.0);
    color = color * state.r + vec3(0.75, 0.8, 1.0) * spark;

    float cover = layer > 0.5 ? 1.0 : smoothstep(0.7, 0.42, shape);
    // The sky closes from the edges of the clouds inwards instead of all at once.
    float closed = smoothstep(0.0, 0.35, state.b * 1.35 - shape * 0.55 * (1.0 - state.b) - 0.25 * (1.0 - state.b));
    // Far away it all ends in haze.
    float far = length(place.xz), slope = abs(place.y) / max(far, 0.01);
    float haze = max(smoothstep(110.0, 480.0, far), smoothstep(0.2, 0.05, slope) * 0.8);
    color = mix(color, FogColor.rgb, haze);
    float alpha = cover * closed * (1.0 - smoothstep(420.0, 860.0, far));
    if (alpha < 0.004) discard;
    fragColor = vec4(color, alpha);
}
