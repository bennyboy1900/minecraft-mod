#ifndef LOCKOUT_STRIKE_GLSL
#define LOCKOUT_STRIKE_GLSL

#define STRIKES 4

/* What the orbital railgun does to the picture of the world. Written by render/Strike.java. Places are seen from the eye. */
layout(std140) uniform Strike {
    vec4 Right;   /* of the camera, w: half the width of the picture at distance 1 */
    vec4 Up;      /* w: half the height */
    vec4 Back;    /* w: seconds */
    vec4 Lens;    /* xy: how depth becomes distance, z: how wide the picture is in pixels, w: how many places get hit */
    vec4 Grid;    /* where the eye is inside of its block */
    vec4 Aim;     /* the block one aims at, w: how far the scope is open */
    vec4 Scope;   /* x: radius that gets hit, y: 0 if out of reach, z: loaded from 0 to 1, w: height of the picture through its width */
    vec4 Place[STRIKES];  /* w: how dark it is around it */
    vec4 Clock[STRIKES];  /* x: seconds since the beam arrived, minus before. y: seconds since the shot, z: radius of the crater, w: how much this player sees of it */
};

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

vec3 ray(vec2 uv) {
    vec2 p = uv * 2.0 - 1.0;
    return Right.xyz * p.x * Right.w + Up.xyz * p.y * Up.w - Back.xyz;
}

uniform sampler2D DepthSampler;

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


/* The wave of the hit bends the picture. @return where to look instead */
vec2 warp(vec2 uv, vec3 p) {
    for (int i = 0; i < int(Lens.w + 0.5); i++) {
        float t = Clock[i].x, see = Clock[i].w;
        if (t < 0.0 || t > 4.0) continue;
        vec3 at = Place[i].xyz;
        float wave = 95.0 * (1.0 - exp(-t * 1.1)), d = length(p - at);
        vec3 eye = vec3(dot(at, Right.xyz) / Right.w, dot(at, Up.xyz) / Up.w, -dot(at, Back.xyz));
        vec2 way = eye.z > 0.1 ? uv - (eye.xy / eye.z * 0.5 + 0.5) : uv - 0.5;
        float ring = exp(-pow((d - wave) / 5.0, 2.0)) * exp(-t * 1.0);
        uv += normalize(way + 1e-5) * ring * -0.030 * see;
    }
    return uv;
}

#endif
