#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>

// r: big soft shapes, g: smaller ones, b: long threads. All of them fit to themselves on every side.
uniform sampler2D Sampler0;

layout(location = 0) in vec3 place;
layout(location = 1) in vec3 state;
layout(location = 2) in vec2 skin;
layout(location = 3) in vec2 where;
layout(location = 4) in vec2 clock;
layout(location = 5) in vec3 normal;

layout(location = 0) out vec4 fragColor;

// How high the small waves are here. Large ones slowly, small ones faster and across.
float ripple(vec2 p, float t) {
    float a = texture(Sampler0, p * vec2(0.021, 0.013) + vec2(t * 0.008, 0.0)).r;
    float b = texture(Sampler0, p * vec2(0.058, 0.036) + vec2(-t * 0.02, t * 0.013)).g;
    float c = texture(Sampler0, p * 0.17 + vec2(t * 0.045, -t * 0.03)).r;
    return a * 1.5 + b * 0.75 + c * 0.24;
}

void main() {
    float t = clock.x, high = where.x, behind = where.y, far = length(place);
    vec3 look = place / max(far, 0.001);
    vec3 n = normalize(normal);
    vec3 side = vec3(cos(clock.y), 0.0, -sin(clock.y));
    vec3 over = normalize(cross(n, side));
    // The front, from 0 at its foot to 1 at the crest, and 0 again in the flood
    float front = smoothstep(13.0, 7.0, behind), up = clamp(high / 25.0, 0.0, 1.05);
    float calm = smoothstep(18.0, 60.0, behind);

    float e = 0.35 + far * 0.006;
    float here = ripple(skin, t);
    float dx = ripple(skin + vec2(e, 0.0), t) - here, dy = ripple(skin + vec2(0.0, e), t) - here;
    float steep = mix(1.15, 0.5, calm) / (1.0 + far * 0.012);
    vec3 m = normalize(n - side * dx / e * steep + over * dy / e * steep * (dot(cross(side, over), n) > 0.0 ? 1.0 : -1.0));
    bool below = dot(n, look) > 0.0;
    if (below) {
        m = -m;
        n = -n;
    }

    // Water that is drawn up the front hangs in long threads, but none of them is straight.
    vec2 warp = (vec2(texture(Sampler0, skin * vec2(0.016, 0.011)).r, texture(Sampler0, skin * vec2(0.043, 0.03) + 0.4).g) - 0.5) * vec2(9.0, 3.5);
    float drawn = skin.x + warp.x + warp.y;
    float thread = texture(Sampler0, vec2(skin.y * 0.0085, drawn * 0.027)).b;
    float fine = texture(Sampler0, vec2(skin.y * 0.026, drawn * 0.083 + 0.3)).b;
    float grain = texture(Sampler0, skin * vec2(0.31, 0.23) + here * 0.06).g;
    float web = 0.16 * (grain - 0.5) + texture(Sampler0, skin * vec2(0.034, 0.026) + here * 0.03).g * 0.62 + texture(Sampler0, skin * 0.093 - here * 0.05).g * 0.38;

    // Deep down it is nearly black, and close to the crest it is so thin that the light comes through.
    vec3 deep = vec3(0.02, 0.062, 0.075), mid = vec3(0.05, 0.15, 0.168), thin = vec3(0.17, 0.43, 0.42);
    float through = front * smoothstep(0.42, 0.97, up);
    vec3 water = mix(deep, mid, clamp(0.25 + 0.55 * up + 0.35 * (thread - 0.45) + 0.4 * (here - 1.2), 0.0, 1.0));
    water = mix(water, thin, through * (0.42 + 0.5 * thread));
    water *= mix(1.0, 0.72 + 0.6 * smoothstep(0.3, 0.75, fine), front);
    // Behind it all the earth it has eaten is in it.
    water = mix(water, vec3(0.15, 0.158, 0.13) * (0.7 + 0.3 * here), calm * 0.85);

    vec3 sky = mix(FogColor.rgb, vec3(0.62, 0.65, 0.7) * state.r, 0.4);
    // Foam lets no single edge be seen.
    m = normalize(mix(m, vec3(0.0, 1.0, 0.0), 0.55 * state.b));
    float light = clamp(0.5 + 0.5 * m.y, 0.0, 1.0);
    vec3 color = water * (0.62 + 0.75 * light) * state.r * 1.25;
    float glance = pow(1.0 - clamp(dot(m, -look), 0.0, 1.0), 5.0);
    vec3 mirror = reflect(look, m);
    color = mix(color, sky * mix(0.5, 1.08, smoothstep(-0.2, 0.5, mirror.y)), clamp(0.04 + 0.8 * glance, 0.0, 0.85));
    // A break in the clouds somewhere behind it
    vec3 sun = normalize(vec3(-0.5, 0.55, 0.45));
    color += vec3(0.85, 0.9, 0.95) * pow(max(dot(mirror, sun), 0.0), 60.0) * 0.55 * state.r;

    // Foam: closed at the lip and at the foot, torn into nets and streaks everywhere else.
    float want = state.b;
    float net = mix(web, max(web, thread * 0.92), front * 0.8);
    float edge = mix(0.82, 0.12, pow(want, 0.8));
    float white = smoothstep(edge, edge + 0.2, net) * mix(0.7, 1.0, want);
    white = max(white, front * 0.55 * smoothstep(0.66, 0.86, thread) * (0.35 + up));
    float puffs = 0.7 + 1.5 * (web - 0.5) + 0.55 * (here - 1.25) + 0.5 * (grain - 0.5) + 0.26 * m.y;
    vec3 foam = mix(vec3(0.4, 0.46, 0.5), vec3(0.88, 0.9, 0.91), clamp(puffs, 0.0, 1.0)) * state.r;
    foam = mix(foam, foam * vec3(0.8, 0.79, 0.72), calm * 0.7);
    // The lip is torn into rags where it falls.
    float lip = front * smoothstep(1.5, -2.0, behind) * smoothstep(0.55, 0.7, up);
    if (web + 0.25 * (thread - 0.5) < 0.5 * lip) discard;
    // The roof of the tube is in the shadow.
    float inside = front * smoothstep(0.1, -0.7, n.y);
    color *= 1.0 - 0.3 * inside;
    foam *= 1.0 - 0.38 * inside;
    color = mix(color, foam, clamp(white, 0.0, 1.0));
    color += vec3(0.5, 0.56, 0.7) * state.g * (0.12 + 0.35 * white + 0.3 * glance);
    if (below) color = mix(color, vec3(0.2, 0.42, 0.42) * state.r, 0.45);

    float haze = smoothstep(70.0, 330.0, far);
    haze = max(haze, linear_fog_value(far, FogEnvironmentalStart, FogEnvironmentalEnd) * (FogEnvironmentalEnd < 100.0 ? 1.0 : 0.6));
    color = mix(color, FogColor.rgb, haze);
    float alpha = mix(1.0, 0.93, calm) * smoothstep(0.02, 0.12, max(want, high * 0.2 + 0.3));
    fragColor = vec4(color, alpha);
}
