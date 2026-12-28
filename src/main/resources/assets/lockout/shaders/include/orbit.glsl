#ifndef LOCKOUT_ORBIT_GLSL
#define LOCKOUT_ORBIT_GLSL

/* Everything the pictures of the orbital railgun share. Written by render/Orbit.java. One unit is one block, the origin is the place that gets hit. */
layout(std140) uniform Orbit {
    vec4 Right;     /* of the camera, w: half the width of the picture at distance 1 */
    vec4 Up;        /* w: half the height */
    vec4 Back;      /* w: seconds */
    vec4 Eye;       /* w: distance to the middle of the planet squared, minus radius squared */
    vec4 Centre;    /* of the planet, seen from the eye. w: radius */
    vec4 Sun;       /* w: how bright the day is down there */
    vec4 Map;       /* xy: from the middle of the map to the origin, z: size of the fine part, w: stretch */
    vec4 Show;      /* x: planet over world, y: clouds around the camera, z: charge, w: fire */
    vec4 Hit;       /* x: seconds since the beam arrived, y: flash, z: bars above and below, w: speed of the camera */
    vec4 Muzzle;    /* seen from the eye. w: length of the beam */
    vec4 Aim;       /* where the beam goes, w: how wide the picture is in pixels */
    mat4 View;      /* station to picture */
    mat4 Ring;      /* turn of the ring */
    mat4 Light;     /* station to shadow */
    vec4 StationEye;  /* w: 0 for a world with a sky, 1 for the Nether, 2 for the End */
};

vec3 lockout_ray(vec2 uv) {
    vec2 p = uv * 2.0 - 1.0;
    return normalize(Right.xyz * p.x * Right.w + Up.xyz * p.y * Up.w - Back.xyz);
}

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

#endif
