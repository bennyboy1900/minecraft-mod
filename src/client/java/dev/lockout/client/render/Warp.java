package dev.lockout.client.render;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bends the world. The shaders of the game and of Sodium all project a point the same way, so one function in front of
 * that projection reaches everything: ground, creatures, particles, weather.
 * <p>
 * The numbers for it travel inside the matrices. Both are multiplied by a factor, which changes nothing for a shader that
 * does not look (the picture is divided by w in the end), and every shader has them without a new uniform.
 */
public final class Warp {
	public static final int FOLD = 1, PLANET = 2, TUBE = 3, WAVES = 4, PANORAMA = 5, CUBE = 6;
	private static final int BASE = 64;

	/** @param a 0 to 1023, b 0 to 127, c and d 0 to 2047; what they mean depends on the mode */
	public record Bend(int mode, int a, int b, int c, int d) {
	}

	private static Bend bend;
	private static boolean wide;
	private static double level;
	private static Vec3 back = Vec3.ZERO;

	private static final String FUNCTION = """

			float lockout_soft(float y, float from, float room) {
			    return y < from ? y : from + room * (1.0 - exp((from - y) / room));
			}

			vec4 lockout_project(mat4 P, mat4 M, vec3 X) {
			    float s = length(vec3(P[0][3], P[1][3], P[2][3]));
			    if (s < 32.0 || s > 4.0e6) return P * M * vec4(X, 1.0);
			    float u = M[3][3];
			    P /= s;
			    M /= u;
			    int code = int(s + 0.5) - 64;
			    int more = int(u + 0.5) - 1;
			    int mode = code & 7;
			    float a = float((code >> 3) & 1023) / 1023.0;
			    float b = float((code >> 13) & 127) / 127.0;
			    float c = float(more & 2047) / 2048.0;
			    float d = float((more >> 11) & 2047) / 2048.0;
			    const float PI = 3.14159265;
			    vec3 p = X;
			    /* how far the eyes are above the usual height, so that a jump does not move the whole world */
			    float up = d * 64.0 - 32.0;
			    if (mode == 1) {
			        /* a street that closes over the head: floor, bend, ceiling, from both sides */
			        vec2 dir = vec2(sin(c * 2.0 * PI), cos(c * 2.0 * PI));
			        vec2 side = vec2(dir.y, -dir.x);
			        float way = dot(X.xz, dir), across = dot(X.xz, side);
			        float radius = 10.0 + 40.0 * b, start = radius * 0.6, whole = start * 2.0 + PI * radius;
			        float front = way < 0.0 ? -1.0 : 1.0;
			        /* the half behind the back follows later */
			        float most = PI * smoothstep(0.0, 1.0, clamp(front > 0.0 ? a * 1.5 : a * 1.5 - 0.5, 0.0, 1.0));
			        float high = lockout_soft(X.y + up, radius * 0.25, radius * 0.5);
			        way = abs(way);
			        if (way > start && most > 0.001) {
			            float closed = smoothstep(0.96, 1.0, most / PI);
			            /* both ends meet at one height above the head */
			            high *= mix(1.0, 1.0 - 0.95 * smoothstep(whole - 40.0, whole - 8.0, way), closed);
			            way = mix(way, min(way, whole), closed);
			            float turn = min((way - start) / radius, most);
			            float rest = way - start - turn * radius;
			            way = start + (radius - high) * sin(turn) + rest * cos(turn);
			            p.y = radius - (radius - high) * cos(turn) + rest * sin(turn) - up;
			            p.xz = dir * way * front + side * across;
			        }
			    } else if (mode == 2) {
			        float curve = a * a / 18.0;
			        float far = length(X.xz);
			        if (curve > 0.00002 && far > 0.001) {
			            float radius = 1.0 / curve;
			            float turn = min(far * curve, PI * 0.985);
			            float high = X.y + up;
			            /* mountains and valleys become small, the ball stays a ball */
			            float flat_ = high > 0.0 ? lockout_soft(high, 4.0, 7.0) : -lockout_soft(-high, 3.0, 7.0);
			            high = mix(high, flat_, a);
			            float out_ = max(radius + high, radius * 0.2);
			            p.xz = X.xz / far * out_ * sin(turn);
			            p.y = out_ * cos(turn) - radius - up;
			        }
			    } else if (mode == 3) {
			        float curve = a / (16.0 + 24.0 * b);
			        if (curve > 0.00002) {
			            vec2 dir = vec2(sin(c * 2.0 * PI), cos(c * 2.0 * PI));
			            vec2 side = vec2(dir.y, -dir.x);
			            float along = dot(X.xz, dir), across = dot(X.xz, side);
			            float radius = 1.0 / curve;
			            float turn = clamp(across * curve, -PI, PI);
			            /* flat where both sides meet above the head */
			            float high = lockout_soft(X.y + up, radius * 0.25, radius * 0.5) * (1.0 - 0.95 * smoothstep(0.55 * PI, 0.9 * PI, abs(turn)));
			            p.xz = dir * along + side * (radius - high) * sin(turn);
			            p.y = radius - (radius - high) * cos(turn) - up;
			        }
			    } else if (mode == 4) {
			        vec2 world = X.xz + vec2(c, d) * 128.0;
			        float time = a * 2.0 * PI, k = 2.0 * PI / 128.0;
			        float far = smoothstep(3.0, 30.0, length(X.xz));
			        float wave = sin(dot(world, vec2(2.0, 1.0)) * k + time) + 0.6 * sin(dot(world, vec2(-2.0, 3.0)) * k + time * 2.0) + 0.35 * sin(dot(world, vec2(5.0, 2.0)) * k - time * 3.0);
			        p.y += wave * b * far * 4.5;
			        /* whatever stands high bends more */
			        float tall = clamp(X.y + 1.5, 0.0, 24.0) * smoothstep(1.5, 10.0, length(X.xz));
			        p.x += sin(world.x * k * 4.0 + world.y * k + time * 4.0) * b * tall * 0.16;
			        p.z += cos(world.y * k * 4.0 + world.x * k + time * 3.0) * b * tall * 0.12;
			    } else if (mode == 5) {
			        vec3 v = (M * vec4(X, 1.0)).xyz;
			        float off = length(v.xy);
			        /* As far from the middle as it is turned away from the view. Only w is bent, x and y stay in proportion: so
			           whatever lies in the line of sight is exactly under the crosshair, even in the middle of a large face close by. */
			        float turn = atan(off, -v.z);
			        float w = max(turn > 0.001 ? off / turn : length(v), 0.0001);
			        /* The picture ends behind the back. Close to that line w goes below zero, so a face that reaches across it is cut
			           off there and not drawn over everything, and the walls of a tunnel run out of the picture on both sides. */
			        if (v.z > 0.0) w = min(w, off - smoothstep(0.0, 0.25, v.z));
			        float wide = 1.0 / (PI * 0.8), high = wide * P[1][1] / P[0][0] * 1.15;
			        return vec4(v.x * wide, v.y * high, (P * vec4(0.0, 0.0, -w, 1.0)).z, w);
			    } else if (mode == 6) {
			        /* the top of a cube: at its edges the ground goes on straight down */
			        float half_ = 6.0 + 24.0 * b, turn = a * PI * 0.5;
			        vec2 over = abs(X.xz) - half_;
			        float ground = up + 1.62, high = X.y + ground, outer = max(over.x, over.y);
			        if (a > 0.0) {
			            /* underneath there is nothing but sky, and the corners belong to no side. Under water they close the gap between two sides */
			            if (a > 0.999 && outer > half_ * 2.0 || a > 0.5 && high > 0.3 && min(over.x, over.y) > 1.01) return vec4(uintBitsToFloat(0x7fc00000u));
			            float fold = smoothstep(0.0, 1.0, a), shallow = half_ * 0.5, level = high;
			            /* deep ground is pressed together, so that it never comes out on the other side */
			            if (high < -shallow) level = -shallow - half_ * 0.4 * (1.0 - exp((high + shallow) / 40.0));
			            /* what stands high is lower at the edge, or it would be torn apart there */
			            float near = min(abs(over.x), abs(over.y));
			            if (min(over.x, over.y) < 0.0 && outer < 0.0) near = -outer;
			            level = mix(high, min(level, 1.5 + near * 2.0), fold);
			            /* below the surface the faces meet on the diagonal and do not reach through each other */
			            float inset = min(level, 0.0), edge = half_ + inset * fold;
			            if (outer > 0.0) {
			                bool first = over.x >= over.y;
			                float far = max(first ? over.x : over.y, -inset * fold);
			                float out_ = half_ + far * cos(turn) + level * sin(turn);
			                float front = (first ? X.x : X.z) < 0.0 ? -1.0 : 1.0, across = first ? X.z : X.x;
			                /* the corners of the map have no place on a cube, they shrink into its edges */
			                across = mix(across, clamp(across, -edge, edge), fold);
			                p.y = level * cos(turn) - far * sin(turn) - ground;
			                p.xz = first ? vec2(out_ * front, across) : vec2(across, out_ * front);
			            } else {
			                p.y = level - ground;
			                p.xz = mix(X.xz, clamp(X.xz, vec2(-edge), vec2(edge)), fold);
			            }
			        }
			    }
			    return P * M * vec4(p, 1.0);
			}

			void main() {""";
	private static final String MAIN = "\nvoid main() {";
	private static final Pattern POSITION = Pattern.compile("gl_Position = (ProjMat|u_ProjectionMatrix) \\* (ModelViewMat|u_ModelViewMatrix) \\* vec4\\((\\w+), 1\\.0\\);");
	private static final Pattern PLAIN = Pattern.compile("(?<!gl_Position = )(ProjMat|u_ProjectionMatrix) \\* (ModelViewMat|u_ModelViewMatrix) \\* vec4\\((\\w+), 1\\.0\\)");
	private static final Pattern LINES = Pattern.compile("ProjMat \\* VIEW_SCALE \\* ModelViewMat \\* vec4\\((Position(?: \\+ Normal)?), 1\\.0\\)");

	private Warp() {
	}

	/**
	 * @param all    whether everything around is needed, also what the camera could not see in a straight world
	 * @param height where the eyes would be without jumping; the bent world stays still around it
	 * @param away   how far the picture is taken from outside. The world still bends around the real camera
	 */
	public static void set(Bend next, boolean all, double height, Vec3 away) {
		bend = next;
		wide = all;
		level = height;
		back = away;
	}

	public static void away(Vec3 to) {
		back = to;
	}

	public static boolean wide() {
		return wide;
	}

	public static Vec3 back() {
		return back;
	}

	/** How much the sky takes the colour of the haze, so that no edge shows where the bent ground ends. */
	public static float sky() {
		return bend != null && (bend.mode == FOLD || bend.mode == TUBE) ? Math.min(1, bend.a / 700F) : 0;
	}

	public static boolean active() {
		return bend != null;
	}

	public static Bend bend() {
		return bend;
	}

	/** Puts the function into a shader that draws something in the world. Sky, clouds and the interface stay as they are. */
	public static String patch(String path, String source) {
		String name = path.substring(path.lastIndexOf('/') + 1);
		if (switch (name) {
			case "sky", "stars", "position", "position_tex", "panorama", "gui", "clouds", "animate_sprite" -> true;
			default -> false;
		}) return source;
		if (!source.contains(MAIN)) return source;
		// The usual line stays and a second one follows it. Sodium Extra looks for exactly this line in Sodium's shader and
		// adds its own outputs there; without it the shader no longer compiles and the game crashes on entering a world.
		String changed = POSITION.matcher(source).replaceAll("$0\n    gl_Position = lockout_project($1, $2, $3);");
		changed = PLAIN.matcher(changed).replaceAll("lockout_project($1, $2, $3)");
		changed = LINES.matcher(changed).replaceAll("lockout_project(ProjMat, VIEW_SCALE * ModelViewMat, $1)");
		return changed.equals(source) ? source : changed.replaceFirst(Pattern.quote(MAIN), Matcher.quoteReplacement(FUNCTION.stripTrailing()));
	}

	/** The distance to things is calculated from the plain matrix. */
	public static String patchInclude(String source) {
		return source.replace("return ProjMat[3][2] / (deviceDepth + ProjMat[2][2]);",
				"float lockout = max(length(vec3(ProjMat[0][3], ProjMat[1][3], ProjMat[2][3])), 0.0001);\n    return ProjMat[3][2] / lockout / (deviceDepth + ProjMat[2][2] / lockout);");
	}

	public static void projection(Matrix4f matrix) {
		if (bend == null) return;
		float length = (float) Math.sqrt(matrix.m03() * matrix.m03() + matrix.m13() * matrix.m13() + matrix.m23() * matrix.m23());
		if (length < 0.01F) return;
		int code = bend.mode & 7 | (bend.a & 1023) << 3 | (bend.b & 127) << 13;
		scale(matrix, (code + BASE) / length);
	}

	public static void view(Matrix4f matrix, Vec3 camera) {
		if (bend == null) return;
		int c = bend.c, d = bend.d;
		if (bend.mode == WAVES) {
			// The waves stand in the world, not in front of the eyes.
			c = (int) (Mth.positiveModulo(camera.x, 128) * 16);
			d = (int) (Mth.positiveModulo(camera.z, 128) * 16);
		}
		else if (bend.mode != PANORAMA) d = Math.clamp(Math.round((camera.y - level + 32) * 32), 0, 2047);
		if (back != Vec3.ZERO) matrix.translate((float) -back.x, (float) -back.y, (float) -back.z);
		scale(matrix, 1 + (c & 2047 | (d & 2047) << 11));
	}

	private static void scale(Matrix4f m, float f) {
		m.set(m.m00() * f, m.m01() * f, m.m02() * f, m.m03() * f, m.m10() * f, m.m11() * f, m.m12() * f, m.m13() * f,
				m.m20() * f, m.m21() * f, m.m22() * f, m.m23() * f, m.m30() * f, m.m31() * f, m.m32() * f, m.m33() * f);
	}
}
