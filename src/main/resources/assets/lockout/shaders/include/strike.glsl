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

#endif
