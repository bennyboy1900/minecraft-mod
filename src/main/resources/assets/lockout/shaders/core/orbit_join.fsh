#version 330
#extension GL_ARB_separate_shader_objects : require

/* Puts the station, which was drawn twice as big, in front of space. Very bright spots count less, or the edges would get steps. */
uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    ivec2 size = textureSize(InSampler, 0), at = ivec2(texCoord * vec2(size) - 0.5);
    vec4 sum = vec4(0.0);
    float all = 0.0;
    for (int i = 0; i < 4; i++) {
        vec4 c = texelFetch(InSampler, clamp(at + ivec2(i & 1, i >> 1), ivec2(0), size - 1), 0);
        float w = 1.0 / (1.0 + max(c.r, max(c.g, c.b)));
        sum += c * w;
        all += w;
    }
    fragColor = sum / all;
}
