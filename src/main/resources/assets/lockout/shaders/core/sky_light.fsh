#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>
#include <minecraft:dynamictransforms.glsl>

/* The light of the flight event. KIND says which of the shapes in SkyLight is meant. */
#if KIND == 5
uniform sampler2D Sampler0;
#endif

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

float hash(vec2 p) { return fract(sin(dot(mod(p, 289.0), vec2(12.9898, 78.233))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

void main() {
    vec4 tone = vertexColor * ColorModulator;
    vec2 p = texCoord0;
    float t = GameTime * 1200.0;
    /* colour, white and how much of the background goes */
    float body = 0.0, core = 0.0, cover = 0.55;
#if KIND == 0
    /* glow */
    float r = length(p), rim = 1.0 - smoothstep(0.55, 1.0, r);
    body = exp(-r * r * 5.0) * rim;
    core = exp(-r * r * 38.0);
#elif KIND == 1
    /* haze: glow without a middle */
    float r = length(p), rim = 1.0 - smoothstep(0.4, 1.0, r);
    body = exp(-r * r * 3.0) * rim;
#elif KIND == 2
    /* ray of a lens */
    float thin = pow(max(0.0, 1.0 - abs(p.x)), 1.7);
    body = exp(-abs(p.y) / (0.26 * thin + 0.012)) * thin * (1.0 - smoothstep(0.7, 1.0, abs(p.y)));
    core = exp(-abs(p.y) / (0.085 * thin + 0.004)) * thin;
#elif KIND == 3
    /* fire of an engine, x runs from the nozzle to the end */
    float wide = mix(0.42, 0.95, sqrt(p.x)), y = p.y / wide;
    float stream = 0.7 + 0.45 * noise(vec2(p.x * 5.0 - t * 11.0, p.y * 3.5 + 20.0)) + 0.15 * noise(vec2(p.x * 16.0 - t * 23.0, p.y * 9.0));
    float fade = pow(1.0 - p.x, 1.5) * (1.0 - smoothstep(0.6, 1.0, abs(p.y)));
    body = exp(-y * y * 4.2) * fade * stream;
    float knots = 0.62 + 0.5 * pow(0.5 + 0.5 * cos(p.x * 46.0), 2.0) * (1.0 - smoothstep(0.0, 0.55, p.x));
    core = exp(-y * y * 34.0 * (0.5 + p.x)) * pow(1.0 - p.x, 2.6) * knots * 1.25;
    cover = 0.85;
#elif KIND == 4
    /* stream of light behind somebody, x runs along it in blocks */
    float edge = 1.0 - smoothstep(0.6, 1.0, abs(p.y));
    float threads = 0.55 + 0.6 * noise(vec2(p.x * 0.07, p.y * 6.0)) + 0.35 * noise(vec2(p.x * 0.18 + 40.0, p.y * 15.0));
    body = exp(-p.y * p.y * 4.0) * edge * threads;
    core = exp(-p.y * p.y * 48.0) * (0.75 + 0.35 * noise(vec2(p.x * 0.3, 3.0)));
    cover = 0.85;
#elif KIND == 5
    vec4 cloud = texture(Sampler0, p) * tone;
    if (cloud.a < 0.004) discard;
    fragColor = vec4(cloud.rgb * cloud.a, cloud.a);
    return;
#elif KIND == 6
    /* bubble of pressed air, x is 1 at its edge */
    body = 0.9 * pow(p.x, 7.0) + 0.2 * p.x * p.x;
    core = 0.7 * smoothstep(0.93, 1.0, p.x);
    cover = 0.35;
#else
    /* vapour */
    float edge = 1.0 - smoothstep(0.45, 1.0, abs(p.y));
    body = exp(-p.y * p.y * 4.0) * edge * (0.35 + 0.9 * noise(vec2(p.x * 2.3 + t * 1.7, p.y * 2.0 + t)));
    cover = 1.0;
#endif
    body *= tone.a;
    core *= tone.a;
    fragColor = vec4(tone.rgb * body * (1.0 - min(core, 1.0)) + vec3(core), clamp(max(body * cover, core), 0.0, 1.0));
}
