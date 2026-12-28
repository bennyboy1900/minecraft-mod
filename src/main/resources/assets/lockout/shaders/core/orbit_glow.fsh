#version 330
#extension GL_ARB_separate_shader_objects : require

/* Takes the bright parts out of the picture and smears them, in steps that get wider. STEP 0 also throws away what is not bright. */
uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

vec3 look(vec2 uv) {
    vec3 c = min(texture(InSampler, uv).rgb, vec3(24.0));
#if STEP == 0
    float m = max(c.r, max(c.g, c.b));
    c *= smoothstep(0.85, 1.7, m);
#endif
    return c;
}

#ifdef ACROSS
const vec2 WAY = vec2(1, 0);
#else
const vec2 WAY = vec2(0, 1);
#endif

void main() {
    vec2 px = 1.0 / vec2(textureSize(InSampler, 0));
#if STEP == 0
    fragColor = vec4((look(texCoord + px * vec2(-1, -1)) + look(texCoord + px * vec2(1, -1)) + look(texCoord + px * vec2(-1, 1)) + look(texCoord + px * vec2(1, 1))) * 0.25, 1.0);
#else
    vec3 sum = vec3(0.0);
    float all = 0.0;
    for (int i = -9; i <= 9; i++) {
        float w = exp(-float(i * i) / 26.0);
        sum += look(texCoord + WAY * px * float(i) * 1.5) * w;
        all += w;
    }
    fragColor = vec4(sum / all, 1.0);
#endif
}
