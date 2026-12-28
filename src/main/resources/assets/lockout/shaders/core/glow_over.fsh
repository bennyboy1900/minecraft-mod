#version 330
#extension GL_ARB_separate_shader_objects : require

/* Lays light that is brighter than white over the world. See render/Bloom.java. */
uniform sampler2D WorldSampler;
uniform sampler2D LightSampler;
uniform sampler2D NearSampler;
uniform sampler2D FarSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 light = texture(LightSampler, texCoord);
    vec3 glow = light.rgb + texture(NearSampler, texCoord).rgb * 0.75 + texture(FarSampler, texCoord).rgb * 0.70;
    glow += max(max(glow.r, max(glow.g, glow.b)) - 1.2, 0.0) * 0.12;
    vec3 col = 1.0 - (1.0 - texture(WorldSampler, texCoord).rgb * light.a) * exp(-glow);
    /* no stripes in soft light */
    vec3 q = fract(vec3(gl_FragCoord.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    col += (fract((q.x + q.y) * q.z) - 0.5) / 160.0;
    fragColor = vec4(col, 1.0);
}
