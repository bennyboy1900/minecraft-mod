#version 330
#extension GL_ARB_separate_shader_objects : require

/* The scope of the orbital railgun, and the place that it hits: it gets dark, light runs over the ground, then the beam comes down. */
#include <lockout:strike.glsl>

uniform sampler2D WorldSampler;
uniform sampler2D DepthSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const vec3 GREEN = vec3(0.16, 1.0, 0.30);
const vec3 PALE = vec3(0.70, 1.0, 0.76);
const vec3 BLUE = vec3(0.50, 0.85, 0.88);
const float TAU = 6.2831853;

/* Blocks to the front, very far for the sky */
float reach(vec2 uv) {
    float d = textureLod(DepthSampler, uv, 0.0).r;
    if (d <= 0.0) return 1e5;
#ifndef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    d = d * 2.0 - 1.0;
#endif
    return min(Lens.y / max(d + Lens.x, 1e-7), 1e5);
}

/* 1 on the line, soft next to it, never thinner than a pixel */
float line(float d, float wide, float pixel) {
    return 1.0 - smoothstep(wide, wide + pixel, abs(d));
}

float ease(float x) {
    x = clamp(x, 0.0, 1.0);
    return x * x * (3.0 - 2.0 * x);
}

/* How thick the beam is */
float thick(float t) {
    if (t < 0.0) return 0.0;
    return 5.2 * (1.0 - exp(-t * 18.0)) * (1.0 - smoothstep(1.75, 2.35, t)) * (1.0 + 0.04 * sin(t * 61.0) + 0.35 * exp(-t * 6.0));
}

/* How far the light has run over the ground before the beam comes, and how it falls back into the middle */
float front(float t) {
    return 30.0 * ease((t + 3.5) / 2.6) * (1.0 - ease((t + 0.62) / 0.5));
}

/* The beam from the sky: its body in a, light in rgb. */
vec4 column(vec3 rd, vec3 at, float t, float far) {
    float size = thick(t), a = dot(rd.xz, rd.xz);
    float s = clamp(dot(rd.xz, at.xz) / max(a, 1e-6), 0.0, far);
    vec3 near = rd * s - at;
    float off = length(near.xz), up = smoothstep(-30.0, -8.0, near.y);
    vec3 c = GREEN * (exp(-max(off - size, 0.0) / 2.6) * 1.1 + exp(-max(off - size, 0.0) / 13.0) * 0.38) * min(size / 3.0, 1.0) * up;
    float body = 0.0;
    float b = dot(rd.xz, at.xz), q = b * b - a * (dot(at.xz, at.xz) - size * size);
    bool inside = dot(at.xz, at.xz) < size * size;
    if (size > 0.02 && q > 0.0) {
        float hit = inside ? 0.0 : (b - sqrt(q)) / a;
        if (hit >= 0.0 && hit < far && (rd * hit).y > at.y - 34.0) {
            vec3 p = rd * hit - at;
            float side = sqrt(q) / (sqrt(a) * size);
            float turn = atan(p.z, p.x);
            float run = noise(vec2(turn * 6.0, p.y * 0.05 + t * 34.0)) * 0.6 + noise(vec2(turn * 15.0 + 9.0, p.y * 0.12 + t * 60.0)) * 0.4;
            body = 1.0;
            c = BLUE * (0.92 + 0.24 * run) + vec3(1.0) * (pow(side, 5.0) * 0.16 + 0.75 * (1.0 - smoothstep(0.0, 0.30, side)));
            c += vec3(1.0) * exp(-t * 9.0);
        }
    }
    return vec4(c, body);
}

void main() {
    vec2 uv = texCoord;
    int count = int(Lens.w + 0.5);
    float pixel = 2.0 * Right.w / Lens.z;
    vec3 look = ray(uv);
    float z = reach(uv);
    vec3 p = look * z;

    /* What bends the picture: the wave of the hit */
    float torn = 0.0;
    for (int i = 0; i < count; i++) {
        float t = Clock[i].x, see = Clock[i].w;
        if (t < 0.0 || t > 4.0) continue;
        vec3 at = Place[i].xyz;
        float wave = 95.0 * (1.0 - exp(-t * 1.1)), d = length(p - at);
        vec3 eye = vec3(dot(at, Right.xyz) / Right.w, dot(at, Up.xyz) / Up.w, -dot(at, Back.xyz));
        vec2 way = eye.z > 0.1 ? uv - (eye.xy / eye.z * 0.5 + 0.5) : uv - 0.5;
        float ring = exp(-pow((d - wave) / 5.0, 2.0)) * exp(-t * 1.0);
        uv += normalize(way + 1e-5) * ring * -0.030 * see;
        torn += (thick(t) / 5.2 * 0.0035 + 0.012 * exp(-t * 5.0)) * see / (1.0 + length(at) * 0.006);
    }
    if (count > 0) {
        look = ray(uv);
        z = reach(uv);
        p = look * z;
    }
    float len = length(look);
    vec3 rd = look / len;
    float far = z * len;
    bool sky = z > 9e4;

    vec3 col = torn > 0.0002 ? vec3(texture(WorldSampler, uv + vec2(torn, 0)).r, texture(WorldSampler, uv).g, texture(WorldSampler, uv - vec2(torn, 0)).b) : texture(WorldSampler, uv).rgb;

    /* The side of the block one looks at, and how close its edge is */
    float foot = z * pixel, edge = 0.0;
    vec3 n = vec3(0, 1, 0);
    if (!sky) {
        vec2 px = vec2(1.0, Lens.z > 0.0 ? 1.0 : 1.0) / vec2(textureSize(DepthSampler, 0));
        vec3 r = ray(uv + vec2(px.x, 0)) * reach(uv + vec2(px.x, 0)) - p, l = p - ray(uv - vec2(px.x, 0)) * reach(uv - vec2(px.x, 0));
        vec3 u = ray(uv + vec2(0, px.y)) * reach(uv + vec2(0, px.y)) - p, d = p - ray(uv - vec2(0, px.y)) * reach(uv - vec2(0, px.y));
        n = normalize(cross(dot(r, r) < dot(l, l) ? r : l, dot(u, u) < dot(d, d) ? u : d) + 1e-9);
        vec3 f = abs(fract(p + Grid.xyz + 0.5) - 0.5), a = abs(n);
        f += step(0.8, a) * 9.0;
        edge = line(min(f.x, min(f.y, f.z)), 0.03, max(foot, 0.02)) * (1.0 - smoothstep(0.10, 0.45, foot)) * step(0.8, max(a.x, max(a.y, a.z)));
    }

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
                light += mix(GREEN, PALE, 0.4) * (line(d - ring, 0.05, max(foot * 1.5, 0.05)) + 0.22 * exp(-max(ring - d, 0.0) / 2.5) * step(d, ring)) * early * (1.0 - ring / 40.0);
                light += GREEN * line(d - 3.0, 0.05, max(foot * 1.5, 0.05)) * early * 0.8;
                /* then a spiral that grows out of the middle, turns, and falls back into it */
                float edgeAt = front(t);
                if (edgeAt > 0.05) {
                    float turn = atan(q.z, q.x) / TAU, pitch = 5.2;
                    float arm = fract(d / pitch - turn - pow(max(t + 3.6, 0.0), 1.6) * 0.42) - 0.5;
                    float in_ = step(d, edgeAt), off = abs(arm) * pitch;
                    float shape = line(off, 0.07, max(foot * 1.5, 0.05)) + 0.42 * exp(-off * 1.5) + 0.10 * exp(-off * 0.45);
                    light += mix(GREEN, PALE, line(off, 0.05, max(foot, 0.04)) * 0.85) * shape * in_ * 1.6;
                    float rim = abs(d - edgeAt);
                    light += mix(GREEN, vec3(1.0), line(rim, 0.08, max(foot * 1.5, 0.06))) * (line(rim, 0.10, max(foot * 1.5, 0.06)) * 1.6 + 0.55 * exp(-rim * 0.9)) * smoothstep(0.0, 2.0, edgeAt);
                    light += GREEN * edge * in_ * (0.16 + 0.5 * exp(-off * 0.8));
                }
                float ball = smoothstep(-3.3, -1.0, t);
                light += mix(GREEN, BLUE, 0.4) * ball * (0.75 * exp(-length(q - vec3(0, 5, 0)) / 5.0)) * (0.35 + 0.65 * max(dot(n, normalize(vec3(0, 5, 0) - q)), 0.0));
            } else {
                float on = thick(t) / 5.2, wave = 95.0 * (1.0 - exp(-t * 1.1));
                float grain = 0.75 + 0.5 * noise((p + Grid.xyz).xz * 0.7);
                /* everything around is lit by it */
                float face = 0.30 + 0.70 * max(dot(n, normalize(vec3(-q.x, 3.0, -q.z))), 0.0);
                light += mix(GREEN, PALE, exp(-d / 9.0)) * on * (3.2 * exp(-d / 7.0) + 0.75 * exp(-d / 26.0)) * face;
                /* a hot ring around the crater */
                float hot = exp(-pow((d - crater * (0.55 + 0.75 * ease(t * 1.6))) / 2.6, 2.0));
                light += mix(PALE, vec3(1.0), 0.5) * hot * 2.6 * on;
                /* the wave that runs away */
                float w = d - wave, tail = exp(-max(-w, 0.0) / (3.0 + 5.0 * t)) * step(w, 0.0), gone = exp(-t * 1.25);
                light += (mix(GREEN, vec3(1.0), 0.55) * line(w, 0.35, max(foot * 2.0, 0.5)) * 2.4 + GREEN * tail * 1.1 * grain) * gone;
                float second = d - wave * 0.62;
                light += PALE * (line(second, 0.08, max(foot * 1.5, 0.1)) + 0.3 * exp(-abs(second) * 0.7)) * gone;
                light += GREEN * edge * (tail * 1.6 * gone + on * exp(-d / 20.0) * 0.9);
                /* what is left glows for a while */
                float ember = exp(-t * 0.42) * smoothstep(crater * 1.35, crater * 0.55, length(q * vec3(1.0, 0.8, 1.0))) * smoothstep(0.3, 1.6, t);
                float vein = pow(noise((p + Grid.xyz).xz * 0.9 + (p + Grid.xyz).y * 0.6), 3.0);
                light += (GREEN * 0.55 * vein + mix(GREEN, PALE, 0.35) * edge * 0.75) * ember * (0.85 + 0.15 * sin(Back.w * 5.0 + d));
            }
            light *= high;
        }

        /* Thin beams that look for the place and run together on it */
        if (t < 0.0 && t > -3.6) {
            float come = ease((t + 3.6) / 0.7), radius = 15.0 * (1.0 - ease((t + 3.1) / 2.75)) + 0.05;
            for (int k = 0; k < 6; k++) {
                float a = float(k) * TAU / 6.0 + pow(t + 3.6, 2.0) * 0.55;
                vec3 c = at + vec3(cos(a), 0.0, sin(a)) * radius;
                float s = clamp(dot(rd.xz, c.xz) / max(dot(rd.xz, rd.xz), 1e-6), 0.0, 400.0);
                vec3 o = rd * s - c;
                float off = length(o.xz), wide = max(0.05, s * pixel * 0.7);
                float seen = s < far + 0.5 && o.y > -1.0 ? 1.0 : 0.0;
                light += (PALE * line(off, wide, wide) * 0.9 + GREEN * 0.22 * exp(-off / (0.35 + wide))) * seen * come;
                if (!sky) light += PALE * exp(-length(p - c - vec3(0, p.y - c.y, 0)) * 1.4) * come * high;
            }
        }

        /* The ball in the middle. It swells, trembles, and is gone the moment before. */
        if (t < 0.0 && t > -3.3) {
            vec3 c = at + vec3(0, 5, 0);
            float r = 2.3 * ease((t + 3.3) / 1.6) * (1.0 + 0.05 * sin(t * 47.0) * smoothstep(-2.0, -0.4, t)) * (1.0 - 0.93 * ease((t + 0.5) / 0.42));
            float s = dot(rd, c), o = length(rd * s - c);
            if (s > 0.0) {
                float vis = step(s - r, far);
                light += (mix(GREEN, BLUE, 0.5) * 0.9 * exp(-max(o - r, 0.0) * 1.1) + GREEN * 0.22 * exp(-max(o - r, 0.0) * 0.22)) * min(r, 1.0) * vis * (1.0 - step(o, r));
                /* two rings around it */
                float body = (1.0 - smoothstep(r - s * pixel, r + s * pixel, o)) * vis;
                float q2 = clamp(o / max(r, 0.01), 0.0, 1.0);
                over = mix(over, vec4(BLUE * (0.95 + 0.12 * noise(vec2(o * 3.0, t * 20.0))) + vec3(1.0) * pow(q2, 9.0) * 0.45, 1.0), body * see);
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
            if (torn > 0.0002) {
                vec4 r = column(normalize(rd + Right.xyz * torn * 2.6 * Right.w), at, t, far), b = column(normalize(rd - Right.xyz * torn * 2.6 * Right.w), at, t, far);
                /* the colours of its edge part */
                light += vec3(r.r, c.g, b.b) * (1.0 - vec3(r.a, c.a, b.a));
                over.rgb = mix(over.rgb, vec3(r.r, c.g, b.b), vec3(r.a, c.a, b.a) * see);
                over.a = max(over.a, max(r.a, max(c.a, b.a)) * see);
            } else {
                light += c.rgb * (1.0 - c.a);
                over = mix(over, vec4(c.rgb, 1.0), c.a * see);
            }
            /* a shell of pressed air */
            float s = clamp(dot(rd, at), 0.0, far), o = length(rd * s - at), shell = 95.0 * (1.0 - exp(-t * 1.1));
            if (s < far) light += PALE * 0.20 * exp(-pow((o - shell) / (0.6 + shell * 0.02), 2.0)) * exp(-t * 1.7);
            light += vec3(0.86, 1.0, 0.92) * 2.6 * exp(-t * 7.0) / (1.0 + length(at) * 0.010);
        }
        glow += light * see;
    }
    if (count > 0) {
        float grey = dot(col, vec3(0.3, 0.6, 0.1));
        col = mix(col, vec3(grey) * vec3(0.75, 1.0, 0.85), dark * 0.6) * (1.0 - dark);
        /* light makes the ground visible again */
        vec3 base = texture(WorldSampler, uv).rgb;
        col += base * min(glow, vec3(3.0)) * (sky ? 0.0 : 0.55);
        col = 1.0 - (1.0 - min(col, vec3(1.0))) * exp(-glow * 0.95);
        col = mix(col, min(over.rgb, vec3(1.0)), over.a);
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
