#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

// Seen from the camera, but not turned with it.
layout(location = 0) in vec3 Position;
// r: daylight, g: lightning, b: how much of it is there
layout(location = 1) in vec4 Color;
// x: seconds, y: how much farther the next slice is, or the layer of the clouds
layout(location = 2) in vec2 UV0;
// The foot of the tornado, in 64ths of a block
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
// Colour of the dust
layout(location = 5) in vec3 Normal;

layout(location = 0) out vec3 place;
layout(location = 1) out vec3 state;
layout(location = 2) out vec2 extra;
layout(location = 3) out vec3 foot;
layout(location = 4) out vec3 dust;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    place = Position;
    state = Color.rgb;
    extra = UV0;
    foot = vec3(vec2(UV1), float(UV2.x)) / 64.0;
    dust = Normal;
}
