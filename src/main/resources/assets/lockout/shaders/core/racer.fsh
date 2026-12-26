#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:light.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
// All around the car: u is the direction on the map, v runs from the sky down. a is how much brighter than white it is.
uniform sampler2D MirrorSampler;

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 light;
layout(location = 3) in vec2 texCoord0;
layout(location = 4) in vec3 place;
layout(location = 5) in vec3 normal;
layout(location = 6) in vec3 surface;

layout(location = 0) out vec4 fragColor;

// Without this the fine lines of the paint would flicker from far away.
vec4 paint() {
    vec2 size = vec2(textureSize(Sampler0, 0));
    vec2 dx = dFdx(texCoord0), dy = dFdy(texCoord0);
    int n = int(clamp(ceil(max(length(dx * size), length(dy * size)) * 0.6), 1.0, 5.0));
    vec4 sum = vec4(0.0);
    for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
            vec2 at = (vec2(i, j) + 0.5) / float(n) - 0.5;
            sum += textureLod(Sampler0, texCoord0 + dx * at.x + dy * at.y, 0.0);
        }
    }
    return sum / float(n * n);
}

vec3 mirrored(vec3 to) {
    vec2 at = vec2(atan(to.x, to.z) / 6.2831853 + 0.5, clamp(acos(clamp(to.y, -1.0, 1.0)) / 3.14159265, 0.005, 0.995));
    vec4 seen = textureLod(MirrorSampler, at, 0.0);
    return seen.rgb * (1.0 + 5.0 * seen.a);
}

void main() {
    vec4 color = paint();
    if (color.a < 0.1) {
        discard;
    }
    vec3 n = normalize(normal);
    vec3 eye = normalize(place);
    float facing = clamp(-dot(eye, n), 0.0, 1.0);
    float clean = surface.z;
    // The last steps of the opacity are the polish of the spot.
    bool glass = color.a < 0.9;
    float gloss = color.a < 0.975 ? 1.0 : clamp((color.a * 255.0 - 250.0) / 5.0, 0.0, 1.0);
    float shine = surface.x * gloss * smoothstep(0.1, 1.0, clean);
    vec3 to = reflect(eye, n);
    vec3 around = mirrored(to);
    float alpha = glass ? color.a : 1.0;
    vec3 own = minecraft_mix_light(Light0_Direction, Light1_Direction, n, vec4(color.rgb * mix(0.15, 1.0, clean), 1.0)).rgb * light.rgb;
    float edge = pow(1.0 - facing, 3.5);
    vec3 result;
    if (surface.y > 0.5) {
        float strong = max(color.r, max(color.g, color.b));
        vec3 tint = color.rgb / max(strong, 0.01) * mix(0.45, 1.0, strong);
        // A mirror shows nearly nothing but the others.
        float much = surface.y > 1.5 ? 0.95 : mix(0.6, 0.95, edge);
        result = mix(own, around * (surface.y > 1.5 ? vec3(0.95) : tint), much * shine);
    } else {
        float much = (glass ? mix(0.22, 0.95, edge) : mix(0.28, 0.94, edge)) * shine;
        result = own * (1.0 - much) + around * much;
        if (glass) {
            float covered = alpha + much * (1.0 - alpha);
            result = (own * alpha * (1.0 - much) + around * much) / max(covered, 0.01);
            alpha = covered;
        }
    }
    fragColor = apply_fog(vec4(result, alpha) * ColorModulator, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
