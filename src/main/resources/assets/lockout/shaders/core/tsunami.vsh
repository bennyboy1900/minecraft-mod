#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

// Seen from the camera, but not turned with it.
layout(location = 0) in vec3 Position;
// r: daylight, g: lightning, b: foam
layout(location = 1) in vec4 Color;
// Place on the skin of the water in blocks, along the wave and over it
layout(location = 2) in vec2 UV0;
// Height over the ground and blocks behind the front, both in 64ths
layout(location = 3) in ivec2 UV1;
// Seconds in 128ths, and the direction in which it runs
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

layout(location = 0) out vec3 place;
layout(location = 1) out vec3 state;
layout(location = 2) out vec2 skin;
layout(location = 3) out vec2 where;
layout(location = 4) out vec2 clock;
layout(location = 5) out vec3 normal;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    place = Position;
    state = Color.rgb;
    skin = UV0;
    where = vec2(UV1) / 64.0;
    clock = vec2(float(UV2.x) / 128.0, float(UV2.y) / 5000.0);
    normal = Normal;
}
