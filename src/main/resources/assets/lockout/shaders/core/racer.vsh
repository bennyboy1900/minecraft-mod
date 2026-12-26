#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:light.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

// The place is seen from the camera, but not turned with it. So reflections can be worked out in the directions of the world.
layout(location = 0) in vec3 Position;
// rgb: what the normal lost when it was rounded to bytes, a: how clean the car is
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
// x: how much it mirrors, y: 0 paint, 1 metal, 2 mirror
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

uniform sampler2D Sampler2;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 light;
layout(location = 3) out vec2 texCoord0;
layout(location = 4) out vec3 place;
layout(location = 5) out vec3 normal;
layout(location = 6) out vec3 surface;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    normal = normalize(Normal + (Color.rgb - 128.0 / 255.0) / 60.0);
    light = sample_lightmap(Sampler2, UV2);
    texCoord0 = UV0;
    place = Position;
    surface = vec3(float(UV1.x) / 255.0, float(UV1.y), Color.a);
}
