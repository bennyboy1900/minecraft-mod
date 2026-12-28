#version 330
#extension GL_ARB_separate_shader_objects : require

/* The scope of the orbital railgun, and the picture of the place that it hits: the world gets dark, the light of core/strike_light comes over it. */
#include <lockout:strike.glsl>

uniform sampler2D WorldSampler;
uniform sampler2D LightSampler;
uniform sampler2D NearSampler;
uniform sampler2D FarSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    int count = int(Lens.w + 0.5);
    float pixel = 2.0 * Right.w / Lens.z;
    vec2 uv = warp(texCoord, ray(texCoord) * reach(texCoord));
    vec3 look = ray(uv);
    float z = reach(uv);
    vec3 p = look * z, rd = normalize(look);
    bool sky = z > 9e4;
    float foot = z * pixel;

    vec3 col = texture(WorldSampler, uv).rgb;
    if (count > 0) {
        vec4 light = texture(LightSampler, texCoord);
        vec3 glow = light.rgb + texture(NearSampler, texCoord).rgb * 0.55 + texture(FarSampler, texCoord).rgb * 0.65;
        float dark = 1.0 - light.a;
        vec3 base = col;
        col = mix(col, vec3(dot(col, vec3(0.3, 0.6, 0.1))) * vec3(0.75, 1.0, 0.85), dark * 0.6) * light.a;
        /* light makes the ground visible again */
        col += base * min(glow, vec3(2.5)) * (sky ? 0.0 : 0.6) * step(0.001, light.a);
        /* what is far too bright turns white */
        glow += max(max(glow.r, max(glow.g, glow.b)) - 1.0, 0.0) * 0.22;
        col = 1.0 - (1.0 - min(col, vec3(1.0))) * exp(-glow * 0.95);
        col += (hash(gl_FragCoord.xy + Back.w) - 0.5) / 160.0;
    }

    if (Aim.w > 0.0) {
        float open = Aim.w, lum = dot(col, vec3(0.32, 0.58, 0.10));
        bool good = Scope.y > 0.5;
        vec3 tint = good ? vec3(0.42, 0.86, 0.42) : vec3(0.95, 0.42, 0.34), lit = good ? vec3(0.42, 1.0, 0.44) : vec3(1.0, 0.36, 0.28);
        vec3 seen = mix(col, vec3(lum), 0.62) * tint * 1.12 + tint * 0.10;
        /* soft bands that wander over the picture, and fine lines */
        float y = texCoord.y, time = Back.w;
        float band = pow(noise(vec2(y * 9.0 - time * 0.55, 3.0)), 3.0) * 1.1 + pow(noise(vec2(y * 26.0 + time * 0.9, 9.0)), 4.0) * 0.55;
        seen += lit * band * 0.42;
        seen *= 0.95 + 0.05 * sin(y * 900.0);
        seen += (hash(gl_FragCoord.xy + floor(time * 24.0)) - 0.5) * 0.035;
        if (!sky && good) {
            /* drawn on the ground around the place that gets hit */
            vec3 q = p - Aim.xyz;
            float d = length(q.xz), thin = max(foot * 1.3, 0.02), soft = foot * 5.0 + 0.10;
            float ring = Scope.x + 0.35 * sin(time * 3.0), a = atan(q.z, q.x);
            float mark = line(d - 2.6, 0.04, thin) + line(d - ring, 0.07, thin) * step(0.12, fract(a / TAU * 24.0 + time * 0.10));
            float haze = exp(-abs(d - 2.6) / soft) + exp(-abs(d - ring) / soft);
            float cross_ = min(abs(q.x), abs(q.z)), along = max(abs(q.x), abs(q.z));
            float part = step(1.5, along) * step(along, 6.2);
            mark += line(cross_, 0.035, thin) * part;
            haze += exp(-cross_ / soft) * part;
            /* a line that runs from the middle to the edge, as long as it looks */
            float sweep = fract(time * 0.45) * ring;
            mark += 0.45 * line(d - sweep, 0.03, thin) * (1.0 - sweep / ring);
            seen += lit * 0.10 * step(d, ring) * smoothstep(0.0, ring, d);
            seen = mix(seen, vec3(0.90, 1.0, 0.92), clamp(mark, 0.0, 1.0) * 0.95) + lit * haze * 0.22;
        }
        if (good) {
            /* the block in the middle as a box of wires. One sees it through everything. */
            vec3 lo = Aim.xyz - 0.56, hi = Aim.xyz + 0.56, inv = 1.0 / (rd + vec3(equal(rd, vec3(0.0))) * 1e-6);
            vec3 a = (lo - vec3(0.0)) * inv, b = hi * inv, m0 = min(a, b), m1 = max(a, b);
            float s0 = max(m0.x, max(m0.y, m0.z)), s1 = min(m1.x, min(m1.y, m1.z));
            if (s1 > max(s0, 0.0)) {
                float wire = 0.0;
                for (int k = 0; k < 2; k++) {
                    float s = k == 0 ? s0 : s1;
                    vec3 o = 0.56 - abs(rd * s - Aim.xyz);
                    float e = o.x + o.y + o.z - min(o.x, min(o.y, o.z)) - max(o.x, max(o.y, o.z));
                    wire = max(wire, line(e, 0.045, max(s * pixel, 0.01)) * (k == 0 ? 1.0 : 0.5));
                }
                seen = mix(seen, vec3(1.0, 0.72, 0.42), wire);
            }
        }
        /* the frame: outside of it the picture is dim and out of focus */
        vec2 side = vec2(1.0 / Scope.w, 1.0), c = (texCoord - 0.5) * side, box = 0.5 * side - 0.055;
        vec2 e = abs(c) - box;
        float out_ = max(e.x, e.y), px = side.x / Lens.z;
        if (out_ > 0.0) {
            vec3 soft = vec3(0.0);
            for (int k = 0; k < 12; k++) {
                float a = float(k) * 2.4, r = sqrt(float(k) + 0.5) * 0.0045;
                soft += texture(WorldSampler, texCoord + vec2(cos(a) * Scope.w, sin(a)) * r).rgb;
            }
            seen = mix(soft / 12.0, vec3(dot(soft / 12.0, vec3(0.33))), 0.6) * tint * 0.55;
        }
        float rim = abs(out_);
        seen += lit * (0.75 * exp(-rim / 0.007) + 0.22 * exp(-rim / 0.030));
        seen = mix(seen, mix(lit, vec3(1.0), 0.35), 1.0 - smoothstep(0.0018, 0.0018 + px * 1.5, rim));
        /* corners */
        vec2 k = box - abs(c);
        float corner = step(0.0, min(k.x, k.y)) * step(abs(min(k.x, k.y) - 0.018), 0.0022) * step(max(k.x, k.y), 0.085);
        seen = mix(seen, mix(lit, vec3(1.0), 0.5), corner);
        seen *= 1.0 - 0.35 * smoothstep(0.25, 0.75, dot(c, c) * 1.6);
        /* it opens like an old screen */
        float slit = abs(texCoord.y - 0.5) * 2.0;
        float shown = smoothstep(slit - 0.02, slit + 0.02, open * 1.1);
        col = mix(col, seen, shown);
        col += lit * exp(-abs(slit - open * 1.1) * 30.0) * (1.0 - smoothstep(0.85, 1.0, open));
    }
    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
