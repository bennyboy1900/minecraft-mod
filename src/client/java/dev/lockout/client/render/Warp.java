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
	public static final int FOLD = 1, PLANET = 2, TUBE = 3, WAVES = 4, PANORAMA = 5;
	private static final int BASE = 64;

	/** @param a 0 to 1023, b 0 to 127, c and d 0 to 2047; what they mean depends on the mode */
	public record Bend(int mode, int a, int b, int c, int d) {
	}

	private static Bend bend;

	private static final String FUNCTION = """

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
			    if (mode == 1) {
			        /* a sheet of paper that is bent up in front and laid over the head */
			        vec2 dir = vec2(sin(c * 2.0 * PI), cos(c * 2.0 * PI));
			        vec2 side = vec2(dir.y, -dir.x);
			        float way = dot(X.xz, dir), across = dot(X.xz, side);
			        float start = 14.0, radius = 20.0 + 14.0 * b;
			        if (way > start) {
			            float most = a * PI;
			            float turn = min((way - start) / radius, most);
			            float rest = way - start - turn * radius;
			            float high = min(X.y, radius - 2.0);
			            way = start + (radius - high) * sin(turn) + rest * cos(turn);
			            p.y = radius - (radius - high) * cos(turn) + rest * sin(turn);
			            p.xz = dir * way + side * across;
			        }
			    } else if (mode == 2) {
			        float curve = a * a / 30.0;
			        float far = length(X.xz);
			        if (curve > 0.00002 && far > 0.001) {
			            float radius = 1.0 / curve;
			            float turn = min(far * curve, PI * 0.985);
			            float up = max(radius + X.y, radius * 0.2);
			            p.xz = X.xz / far * up * sin(turn);
			            p.y = up * cos(turn) - radius;
			        }
			    } else if (mode == 3) {
			        float curve = a / (16.0 + 24.0 * b);
			        if (curve > 0.00002) {
			            vec2 dir = vec2(sin(c * 2.0 * PI), cos(c * 2.0 * PI));
			            vec2 side = vec2(dir.y, -dir.x);
			            float along = dot(X.xz, dir), across = dot(X.xz, side);
			            float radius = 1.0 / curve;
			            /* the seam above the head is straight, whatever lies behind it is not drawn */
			            float turn = clamp(across * curve, -PI, PI);
			            float high = min(X.y, radius - 3.0);
			            p.xz = dir * along + side * (radius - high) * sin(turn);
			            p.y = radius - (radius - high) * cos(turn);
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
			        float far = length(v);
			        vec4 usual = P * vec4(v, 1.0);
			        float turn = atan(v.x, -v.z), high = atan(v.y, length(v.xz));
			        /* the picture ends behind the back; a face that crosses this line would be drawn over everything */
			        if (v.z > 0.0 && abs(v.x) < 0.72 || abs(high) > 1.45) return vec4(uintBitsToFloat(0x7fc00000u));
			        vec4 straight = P * vec4(0.0, 0.0, -far, 1.0);
			        float w = max(straight.w, 0.0001);
			        vec4 around = vec4(turn / PI, (high - 0.1) / 1.06, clamp(straight.z / w, -1.0, 1.0), 1.0);
			        return around;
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

	public static void set(Bend next) {
		bend = next;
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
		scale(matrix, 1 + (c & 2047 | (d & 2047) << 11));
	}

	private static void scale(Matrix4f m, float f) {
		m.set(m.m00() * f, m.m01() * f, m.m02() * f, m.m03() * f, m.m10() * f, m.m11() * f, m.m12() * f, m.m13() * f,
				m.m20() * f, m.m21() * f, m.m22() * f, m.m23() * f, m.m30() * f, m.m31() * f, m.m32() * f, m.m33() * f);
	}
}
