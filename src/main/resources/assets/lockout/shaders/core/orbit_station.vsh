#version 330
#extension GL_ARB_separate_shader_objects : require

#include <lockout:orbit.glsl>

layout(location = 0) in vec3 Position;
/* a: how much of the sky it sees */
layout(location = 1) in vec4 Color;
/* w: what it is made of, minus if it turns with the ring */
layout(location = 2) in vec4 Normal;

layout(location = 0) out vec3 self;
layout(location = 1) out vec3 place;
layout(location = 2) out vec4 tone;
layout(location = 3) out vec3 facing;
layout(location = 4) out vec3 flat_;
layout(location = 5) out float stuff;

void main() {
    self = Position;
    vec4 p = vec4(Position, 1.0);
    vec3 n = Normal.xyz;
    stuff = abs(Normal.w) * 127.0 - 1.0;
    if (Normal.w < 0.0) {
        p = Ring * p;
        n = mat3(Ring) * n;
    }
    place = p.xyz;
    facing = n;
    flat_ = Normal.xyz;
    tone = Color;
#ifdef SHADOW
    gl_Position = Light * p;
#else
    gl_Position = View * p;
#endif
#ifndef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    gl_Position.z = gl_Position.z * 2.0 - gl_Position.w;
#endif
}
