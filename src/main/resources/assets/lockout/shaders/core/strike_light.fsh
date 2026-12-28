#version 330
#extension GL_ARB_separate_shader_objects : require

/* The light of the orbital railgun: lines that run over the ground, then the beam. Brighter than white where it has to be, core/strike makes a picture out of it. */
#include <lockout:strike.glsl>

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

/* How far the light has run over the ground before the beam comes, and how it falls back into the middle */
float front(float t) {
    return 30.0 * ease((t + 3.5) / 2.6) * (1.0 - ease((t + 0.62) / 0.5));
}

/* The beam from the sky: light in rgb, how much it covers in a. */
vec4 column(vec3 rd, vec3 at, float t, float far) {
    float size = thick(t), a = max(dot(rd.xz, rd.xz), 1e-6), b = dot(rd.xz, at.xz), away = dot(at.xz, at.xz);
    if (size < 0.02) return vec4(0.0);
    float s = clamp(b / a, 0.0, far);
    vec3 near = rd * s - at;
    float off = length(near.xz), foot = s * 2.0 * Right.w / Lens.z, up = smoothstep(-30.0, -6.0, near.y);
    bool inside = away < size * size;
    /* the air around it glows */
    vec3 c = GREEN * (exp(-max(off - size, 0.0) / 1.7) * 1.5 + exp(-max(off - size, 0.0) / 9.0) * 0.30) * min(size / 3.0, 1.0) * up;
    float body = 0.0, q = b * b - a * (away - size * size);
    if (q > 0.0) {
        float hit = (b + (inside ? 1.0 : -1.0) * sqrt(q)) / a;
        vec3 p = rd * clamp(hit, 0.0, far) - at;
        if (hit >= 0.0 && (inside || hit < far) && p.y > -34.0) {
            /* 0 at the edge, 1 where one looks through the middle */
            float side = inside ? 0.55 : sqrt(max(1.0 - off * off / (size * size), 0.0));
            float turn = atan(p.z, p.x), fall = p.y * 0.035 + t * 16.0;
            float run = noise(vec2(turn * 5.0, fall)) * 0.55 + noise(vec2(turn * 13.0 + 9.0, fall * 2.2)) * 0.45;
            float vein = smoothstep(0.60, 0.95, run);
            c = mix(GREEN * 2.2, BLUE * 1.5, smoothstep(0.0, 0.55, side));
            c = mix(c, vec3(2.6, 3.0, 2.8), smoothstep(0.45, 1.0, side) * 0.85);
            c += vec3(0.7, 1.0, 0.85) * vein * 1.1 * smoothstep(0.0, 0.4, side);
            c *= 0.92 + 0.08 * sin(t * 40.0 + p.y * 0.12);
            c += vec3(4.0) * exp(-t * 8.0);
            /* pulses that shoot down */
            c += vec3(1.2, 1.6, 1.3) * pow(0.5 + 0.5 * sin(p.y * 0.055 + t * 22.0), 14.0);
            body = inside ? 0.45 : smoothstep(size + foot, size - foot - 0.10, off);
            if (inside) c *= vec3(0.30, 0.48, 0.38) * (0.6 + 0.9 * smoothstep(-6.0, 20.0, p.y));
        }
    }
    return vec4(c, body);
}

void main() {
    vec2 uv = texCoord;
    int count = int(Lens.w + 0.5);
    float pixel = 2.0 * Right.w / Lens.z;
    uv = warp(uv, ray(uv) * reach(uv));
    vec3 look = ray(uv);
    float z = reach(uv);
    vec3 p = look * z;
    float len = length(look);
    vec3 rd = look / len;
    float far = z * len;
    bool sky = z > 9e4;

    float foot = z * pixel;
    vec3 n = vec3(0, 1, 0);
    if (!sky) {
        vec2 px = vec2(1.0) / vec2(textureSize(DepthSampler, 0));
        vec3 r = ray(uv + vec2(px.x, 0)) * reach(uv + vec2(px.x, 0)) - p, l = p - ray(uv - vec2(px.x, 0)) * reach(uv - vec2(px.x, 0));
        vec3 u = ray(uv + vec2(0, px.y)) * reach(uv + vec2(0, px.y)) - p, d = p - ray(uv - vec2(0, px.y)) * reach(uv - vec2(0, px.y));
        n = normalize(cross(dot(r, r) < dot(l, l) ? r : l, dot(u, u) < dot(d, d) ? u : d) + 1e-9);
    }
    /* Lines are drawn from above. On a wall they would smear over all of it. */
    float top = mix(0.22, 1.0, smoothstep(0.2, 0.8, abs(n.y)));

    float dark = 0.0;
    vec3 glow = vec3(0.0);
    vec4 over = vec4(0.0);
    for (int i = 0; i < count; i++) {
        vec3 at = Place[i].xyz;
        float t = Clock[i].x, since = Clock[i].y, crater = Clock[i].z, see = Clock[i].w;
        dark = max(dark, Place[i].w);
        vec3 q = p - at;
        float d = length(q.xz), high = exp(-max(abs(q.y) - 12.0, 0.0) / 12.0);
        vec3 light = vec3(0.0);
        if (!sky) {
            if (t < 0.0) {
                /* thin rings, long before */
                float beat = since * 0.62, ring = fract(beat) * 40.0;
                float early = smoothstep(0.0, 2.0, since) * (1.0 - smoothstep(-4.2, -3.4, t));
                light += mix(GREEN, PALE, 0.4) * (line(d - ring, 0.03, max(foot * 1.2, 0.03)) * 2.2 * top + 0.12 * exp(-max(ring - d, 0.0) / 3.0) * step(d, ring)) * early * pow(1.0 - ring / 40.0, 1.5);
                light += GREEN * line(d - 3.0, 0.03, max(foot * 1.2, 0.03)) * early * 1.6 * top * smoothstep(0.35, 0.36, abs(fract(atan(q.z, q.x) / TAU * 4.0 + since * 0.35) - 0.5) + 0.12);
                /* then a spiral that grows out of the middle, turns, and falls back into it */
                float edgeAt = front(t);
                if (edgeAt > 0.05) {
                    float turn = atan(q.z, q.x) / TAU, pitch = 5.2;
                    float arm = fract(d / pitch - turn - pow(max(t + 3.6, 0.0), 1.6) * 0.42) - 0.5;
                    float in_ = step(d, edgeAt), off = abs(arm) * pitch;
                    float shape = line(off, 0.035, max(foot * 1.2, 0.035)) * 2.4 * top + 0.22 * exp(-off * 2.2) + 0.05 * exp(-off * 0.5);
                    light += mix(GREEN, PALE, line(off, 0.05, max(foot, 0.04)) * 0.85) * shape * in_ * 1.5;
                    float rim = abs(d - edgeAt);
                    light += mix(GREEN, vec3(1.0), line(rim, 0.08, max(foot * 1.5, 0.06))) * (line(rim, 0.05, max(foot * 1.2, 0.04)) * 3.4 * top + 0.40 * exp(-rim * 1.4)) * smoothstep(0.0, 2.0, edgeAt);
                }
                float ball = smoothstep(-4.2, -1.0, t);
                light += mix(GREEN, BLUE, 0.4) * ball * (0.75 * exp(-length(q - vec3(0, 6, 0)) / 5.0)) * (0.35 + 0.65 * max(dot(n, normalize(vec3(0, 6, 0) - q)), 0.0));
            } else {
                float on = thick(t) / 5.2, wave = 95.0 * (1.0 - exp(-t * 1.1));
                float grain = 0.75 + 0.5 * noise((p + Grid.xyz).xz * 0.7);
                /* everything around is lit by it */
                float face = 0.30 + 0.70 * max(dot(n, normalize(vec3(-q.x, 3.0, -q.z))), 0.0);
                light += mix(GREEN, PALE, exp(-d / 9.0)) * on * (3.2 * exp(-d / 7.0) + 0.75 * exp(-d / 26.0)) * face;
                /* a hot ring around the crater */
                float hot = exp(-pow((d - crater * (0.55 + 0.75 * ease(t * 1.6))) / 2.6, 2.0));
                light += mix(PALE, vec3(1.0), 0.5) * hot * 3.4 * on;
                /* the wave that runs away */
                float w = d - wave, tail = exp(-max(-w, 0.0) / (3.0 + 5.0 * t)) * step(w, 0.0), gone = exp(-t * 1.25);
                light += (mix(GREEN, vec3(1.0), 0.55) * line(w, 0.25, max(foot * 2.0, 0.4)) * 3.6 * top + GREEN * tail * 1.1 * grain) * gone;
                float second = d - wave * 0.62;
                light += PALE * (line(second, 0.06, max(foot * 1.5, 0.08)) * 2.0 * top + 0.18 * exp(-abs(second) * 0.8)) * gone;
                /* what is left glows for a while */
                float ember = exp(-t * 0.42) * smoothstep(crater * 1.35, crater * 0.55, length(q * vec3(1.0, 0.8, 1.0))) * smoothstep(0.3, 1.6, t);
                float vein = pow(noise((p + Grid.xyz).xz * 0.9 + (p + Grid.xyz).y * 0.6), 3.0);
                light += mix(GREEN, PALE, vein) * vein * 2.2 * ember * (0.85 + 0.15 * sin(Back.w * 5.0 + d));
            }
            light *= high;
        }

        /* Thin beams that look for the place and run together on it */
        if (t < 0.0 && t > -4.3) {
            float come = ease((t + 4.3) / 0.6), radius = 15.0 * (1.0 - ease((t + 3.1) / 2.75)) + 0.05;
            for (int k = 0; k < 6; k++) {
                float a = float(k) * TAU / 6.0 + pow(t + 4.3, 2.0) * 0.45;
                vec3 c = at + vec3(cos(a), 0.0, sin(a)) * radius;
                float s = clamp(dot(rd.xz, c.xz) / max(dot(rd.xz, rd.xz), 1e-6), 0.0, 400.0);
                vec3 o = rd * s - c;
                float off = length(o.xz), wide = max(0.04, s * pixel * 0.7);
                float seen = (1.0 - smoothstep(far, far + 0.6, s)) * smoothstep(-3.5, 0.0, o.y);
                light += (PALE * line(off, wide * 0.6, wide) * 2.4 + GREEN * 0.20 * exp(-off / (0.16 + wide))) * seen * come;
                if (!sky) light += PALE * exp(-length(p - c - vec3(0, p.y - c.y, 0)) * 2.6) * 1.6 * come * high;
            }
        }

        /* The ball in the middle. It swells, trembles, and is gone the moment before. */
        if (t < 0.0 && t > -4.3) {
            vec3 c = at + vec3(0, 6, 0);
            /* It is there already when the shooter comes back from space. */
            float r = (1.7 * ease((t + 4.3) / 0.6) + 1.5 * ease((t + 3.4) / 2.4)) * (1.0 + 0.05 * sin(t * 47.0) * smoothstep(-2.0, -0.4, t)) * (1.0 - 0.93 * ease((t + 0.5) / 0.42));
            float s = dot(rd, c), o = length(rd * s - c);
            if (s > 0.0) {
                float vis = step(s - r, far);
                light += (mix(GREEN, BLUE, 0.5) * 0.9 * exp(-max(o - r, 0.0) * 1.1) + GREEN * 0.22 * exp(-max(o - r, 0.0) * 0.22)) * min(r, 1.0) * vis * (1.0 - step(o, r));
                /* two rings around it */
                float body = (1.0 - smoothstep(r - s * pixel, r + s * pixel, o)) * vis;
                float q2 = clamp(o / max(r, 0.01), 0.0, 1.0);
                over = mix(over, vec4(mix(vec3(2.4, 2.8, 2.6), BLUE * 1.3, smoothstep(0.0, 0.75, q2)) + GREEN * pow(q2, 7.0) * 1.8, 1.0), body * see);
            }
        }

        /* High above, where it comes from, the sky turns */
        if (t > -3.6 && t < 3.4 && rd.y > 0.02) {
            float s = (at.y + 150.0) / rd.y;
            if (s > 0.0 && sky) {
                vec2 h = rd.xz * s - at.xz;
                float r = length(h), a = atan(h.y, h.x) / TAU;
                float open = ease((t + 3.6) / 2.6) * (1.0 - ease((t - 1.9) / 1.5)), size = 60.0 * open;
                float arm = abs(fract(log(r + 1.0) * 1.6 + a * 3.0 - t * 1.1) - 0.5);
                float shape = exp(-max(r - size, 0.0) / 14.0) * smoothstep(0.0, 9.0, r);
                light += (GREEN * (0.20 + 0.75 * smoothstep(0.24, 0.0, arm)) * shape * 0.55 + PALE * exp(-abs(r - size) / 1.8) * 0.8 + PALE * exp(-r / 8.0)) * open * (t > 0.0 ? 1.5 : 0.8) * exp(-s / 900.0);
            }
        }

        if (t >= 0.0) {
            vec4 c = column(rd, at, t, far);
            light += c.rgb * (1.0 - c.a);
            over = mix(over, vec4(c.rgb, 1.0), c.a * see);
            /* a shell of pressed air */
            float s = clamp(dot(rd, at), 0.0, far), o = length(rd * s - at), shell = 95.0 * (1.0 - exp(-t * 1.1));
            if (s < far) light += PALE * 0.20 * exp(-pow((o - shell) / (0.6 + shell * 0.02), 2.0)) * exp(-t * 1.7);
            light += vec3(0.86, 1.0, 0.92) * (1.0 - 0.6 * step(length(at.xz), 6.0)) * 2.6 * exp(-t * 7.0) / (1.0 + length(at) * 0.010);
        }
        glow += light * see;
    }
    glow = mix(glow, over.rgb, over.a);
    fragColor = vec4(glow, (1.0 - dark) * (1.0 - over.a));
}
