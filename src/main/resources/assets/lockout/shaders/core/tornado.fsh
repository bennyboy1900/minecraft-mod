#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>

// r: big soft shapes, g: smaller ones, b: long threads. All of them fit to themselves on every side.
uniform sampler2D Sampler0;

layout(location = 0) in vec3 place;
layout(location = 1) in vec3 state;
layout(location = 2) in vec2 extra;
layout(location = 3) in vec3 foot;
layout(location = 4) in vec3 dust;

layout(location = 0) out vec4 fragColor;

// The same numbers as in Twister.
const float HEIGHT = 78.0;
const int STEPS = 4;

float wall(float u) {
    return 3.0 + 5.0 * u + 13.0 * u * u * u * u;
}

vec2 bend(float up, float ticks) {
    float u = clamp(up / HEIGHT, 0.0, 1.0);
    return vec2(sin(ticks * 0.02 + up * 0.045), cos(ticks * 0.017 + up * 0.038)) * HEIGHT * u * (1.0 - u) * 0.24;
}

void main() {
    float seconds = extra.x, grow = state.b;
    float from = length(place), to = from * extra.y;
    vec3 way = place / from;

    // Only the part of the way that is near the funnel counts.
    float middle = clamp((way.y * (from + to) * 0.5 - foot.y) / HEIGHT, 0.0, 1.0);
    vec2 axis = foot.xz + bend(middle * HEIGHT, seconds * 20.0);
    float reach = max(wall(min(1.0, middle + 0.12)) * 1.6 + 5.0, 17.0 * (1.0 - middle * 6.0));
    float a = dot(way.xz, way.xz), b = dot(way.xz, axis), c = dot(axis, axis) - reach * reach;
    float root = b * b - a * c;
    if (root <= 0.0 || a < 1e-6 && c > 0.0) discard;
    if (a > 1e-6) {
        root = sqrt(root);
        from = max(from, (b - root) / a);
        to = min(to, (b + root) / a);
    }
    if (from >= to) discard;

    float part = (to - from) / float(STEPS);
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    float through = 1.0;
    vec3 sum = vec3(0.0);
    // The bright side of the sky
    vec2 sun = normalize(vec2(-0.75, 0.66));
    for (int i = 0; i < STEPS; i++) {
        float far = from + part * (float(i) + 0.2 + 0.6 * jitter);
        vec3 p = way * far - foot;
        float u = p.y / HEIGHT;
        if (u < -0.03 || u > 1.0) continue;
        // It comes down out of the clouds: the end gets thinner and frays.
        float tip = u - (1.0 - grow) * 1.12;
        float there = smoothstep(-0.02, 0.16, tip);
        vec2 q = p.xz - bend(p.y, seconds * 20.0);
        float r = length(q), R = wall(clamp(u, 0.0, 1.0)) * mix(0.35, 1.0, smoothstep(0.0, 0.35, tip + 0.1 * grow));
        float turn = atan(q.x, q.y) / 6.2831853;

        // Two layers of smoke wind upwards, the inner one faster. Whole numbers in front of the turn, so there is no seam.
        vec2 one = vec2(2.0 * (turn + seconds * 0.21) + p.y * 0.016, p.y * 0.011 - seconds * 0.035 + r * 0.012);
        vec2 two = vec2(3.0 * (turn + seconds * 0.34) + p.y * 0.034, p.y * 0.026 - seconds * 0.08 - r * 0.02);
        float big = textureLod(Sampler0, one, 0.0).r, small = textureLod(Sampler0, two, 0.0).g;
        float thread = textureLod(Sampler0, vec2(turn + seconds * 0.27 + p.y * 0.02, p.y * 0.0125 - turn * 1.0 - seconds * 0.045 + r * 0.021), 0.0).b;
        float rough = (big - 0.5) * 0.62 + (small - 0.5) * 0.42;

        float x = r / R + rough;
        float body = smoothstep(1.06, 0.72, x);
        // Whoever is in the middle can see up to the light.
        body *= mix(0.16, 1.0, smoothstep(0.18, 0.62, r / R));
        // Torn threads fly around it.
        float rag = smoothstep(0.56, 0.86, thread + rough * 0.45) * smoothstep(1.62, 1.05, r / R) * smoothstep(0.72, 1.0, r / R);
        float dense = (body * 10.0 + rag * 3.2) / (R * 0.5 + 1.0) * there;

        // The skirt of dust at the ground
        float high = 5.5 + 7.0 * big, wide = 5.0 + 9.0 * small + 0.35 * p.y;
        float skirt = smoothstep(high, 0.0, p.y) * smoothstep(-2.0, 1.2, p.y) * smoothstep(wide + 4.0, wide - 3.5, r) * smoothstep(0.2, 0.75, small * 0.6 + big * 0.6) * smoothstep(0.8, 1.0, grow);
        float earth = skirt * 0.3;

        // Not in the face of whoever stands in it
        float near = smoothstep(0.3, 5.0, far);
        float all = (dense + earth) * near;
        if (all <= 0.0005) continue;

        // The same smoke a bit farther to the light: what is higher there throws a shadow.
        float lit = textureLod(Sampler0, one + vec2(0.05, 0.03), 0.0).r * 0.6 + textureLod(Sampler0, two + vec2(0.07, 0.04), 0.0).g * 0.4;
        float relief = clamp(0.5 + (big * 0.6 + small * 0.4 - lit) * 1.9, 0.0, 1.0);
        float side = 0.5 + 0.5 * dot(q / max(r, 0.01), sun);
        float bright = clamp(0.12 + 0.42 * side + 0.5 * (relief - 0.3) + 0.12 * (r / R - 0.6), 0.0, 1.0);
        vec3 smoke = mix(vec3(0.1, 0.118, 0.16), vec3(0.5, 0.53, 0.6), bright);
        // Earth it has eaten, less and less of it on the way up
        smoke = mix(smoke, dust * (0.4 + 0.75 * bright), 0.5 * smoothstep(0.38, 0.0, u));
        vec3 color = mix(smoke, dust * (0.5 + 0.65 * bright), earth / (dense + earth + 1e-5));
        // Under the clouds it is darker, and there the lightning is.
        color *= mix(1.0, 0.66, smoothstep(0.5, 1.0, u));
        color = color * state.r + vec3(0.6, 0.66, 0.85) * state.g * (0.12 + 0.55 * u * u);

        float gone = 1.0 - exp(-all * part);
        sum += color * gone * through;
        through *= 1.0 - gone;
    }
    float alpha = 1.0 - through;
    if (alpha < 0.003) discard;
    vec3 color = sum / alpha;
    float haze = linear_fog_value(from, FogEnvironmentalStart, FogEnvironmentalEnd) * 0.6;
    fragColor = vec4(mix(color, FogColor.rgb, haze), alpha);
}
