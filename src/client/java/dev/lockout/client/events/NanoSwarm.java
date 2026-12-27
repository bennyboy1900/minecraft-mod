package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lockout.client.Style;
import dev.lockout.events.Nanobots;
import dev.lockout.events.Nanobots.Doing;
import dev.lockout.events.Nanobots.Form;
import dev.lockout.events.Nanobots.Task;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * All bots of one player as this screen shows them. The server only says where the groups are and what they are; how every
 * single bot flows after the others, climbs, rolls and finds its place in a tool is worked out here.
 */
final class NanoSwarm {
	private static final int N = Nanobots.BOTS;
	/** Distance between two points of a trail. */
	private static final double GAP = 0.15;
	private static final int TRAIL = 80;

	/** One group. */
	static final class Squad {
		Task task = Task.IDLE;
		int sub;
		Form form = Form.SWARM;
		int since;
		int period;
		Vec3 goal = Vec3.ZERO;
		Vec3 at;
		Vec3 before = Vec3.ZERO;
		Vec3 aim = Vec3.ZERO;
		Vec3 target;
		Vec3 targetBefore = Vec3.ZERO;
		int victim;
		float cover;
		Doing doing = Doing.WAITING;
		ItemStack wanted = ItemStack.EMPTY;
		final List<ItemStack> load = new ArrayList<>();
		/** How fast it moves, 0 to 1. */
		float pace;
		/** Newest point last. */
		final double[] trail = new double[TRAIL * 3];
		int points;
		boolean grounded = true;
		float size = 1;
		/** From where the tool strikes, and for which place that was chosen. */
		Vec3 way = new Vec3(0, 0, 1);
		Vec3 chosenFor;
		final Frame frame = new Frame();
		double walked;
		/** As a wheel: where it rolls to, how far it has turned, and how much it leans into the bend. */
		float face, faceBefore, turned, turnedBefore, lean, leanBefore;

		/** @param lag distance behind the head */
		void behind(double lag, double[] out) {
			double back = lag / GAP;
			int i = (int) back;
			double f = back - i;
			for (int k = 0; k < 3; k++) {
				double a = i == 0 ? (k == 0 ? at.x : k == 1 ? at.y : at.z) : point(i - 1, k), b = point(i, k);
				out[k] = a + (b - a) * f;
			}
		}

		private double point(int back, int k) {
			if (points == 0) return k == 0 ? at.x : k == 1 ? at.y : at.z;
			return trail[(points - 1 - Math.min(back, Math.min(points, TRAIL) - 1)) % TRAIL * 3 + k];
		}

		void lay(Vec3 p) {
			Vec3 last = points == 0 ? null : new Vec3(point(0, 0), point(0, 1), point(0, 2));
			double far = last == null ? 0 : last.distanceTo(p);
			if (last != null && far < GAP) return;
			if (last == null || far > 6) {
				points = 0;
				write(p);
				return;
			}
			for (double d = GAP; d <= far; d += GAP) write(last.lerp(p, d / far));
		}

		private void write(Vec3 p) {
			int i = points++ % TRAIL * 3;
			trail[i] = p.x;
			trail[i + 1] = p.y;
			trail[i + 2] = p.z;
		}

		boolean tool() {
			return form != Form.SWARM && form != Form.ARMOR;
		}
	}

	/** Where a tool is and how it is turned. */
	static final class Frame {
		final Matrix3f turn = new Matrix3f();
		double x, y, z;
		/** End of the handle, where the others hold it. */
		double hx, hy, hz;
		float open;
	}

	final int owner;
	final List<Squad> squads = new ArrayList<>();
	int alive = N;
	int heard;
	int danger;
	/** Something was thrown back or stopped. */
	float rammed = -100;
	Vec3 ram = Vec3.ZERO;
	/** From this moment on nobody is needed any more. */
	float ended = -1;
	boolean whole;
	private boolean fresh = true;

	private final double[] x = new double[N], y = new double[N], z = new double[N], ox = new double[N], oy = new double[N], oz = new double[N];
	private final float[] vx = new float[N], vy = new float[N], vz = new float[N];
	/** Turned end over end so far, and where to. */
	private final float[] spin = new float[N], spinBefore = new float[N], head = new float[N], headBefore = new float[N];
	/** 1 when the bot sits in its place. */
	private final float[] grip = new float[N], gripBefore = new float[N];
	/** 0 when it is not there. */
	private final float[] size = new float[N], sizeBefore = new float[N];
	/** Two random numbers for life. */
	private final float[] ra = new float[N], rb = new float[N];
	private final int[] order = new int[N];
	private final int[] light = new int[N];
	private final byte[] group = new byte[N];
	private final int[] slot = new int[N];
	private final Form[] was = new Form[N];
	private final Long2FloatOpenHashMap floors = new Long2FloatOpenHashMap();
	private final double[] spot = new double[3], next = new double[3];
	private final BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
	private int ticks;

	NanoSwarm(int owner) {
		this.owner = owner;
		floors.defaultReturnValue(Float.NaN);
		for (int i = 0; i < N; i++) {
			ra[i] = (float) ((i + 0.5) * 0.7548776662466927 % 1);
			rb[i] = (float) ((i + 0.5) * 0.5698402909980532 % 1);
			// Whoever is lost first is anywhere in the crowd.
			order[i] = (int) ((i * 389L + 57) % N);
			head[i] = headBefore[i] = ra[i] * Mth.TWO_PI;
			spin[i] = spinBefore[i] = rb[i] * Mth.TWO_PI;
			was[i] = Form.SWARM;
			light[i] = -1;
		}
	}

	// ------------------------------------------------------------------ from the server

	void accept(CompoundTag tag) {
		heard = 0;
		alive = tag.getIntOr("alive", N);
		danger = tag.getIntOr("danger", 0);
		int[] s = tag.getIntArray("squads").orElse(new int[0]);
		int count = Math.max(1, s.length / Nanobots.FIELDS), before = squads.size();
		if (s.length < Nanobots.FIELDS) return;
		while (squads.size() > count) squads.removeLast();
		while (squads.size() < count) squads.add(new Squad());
		for (int n = 0; n < count; n++) {
			Squad q = squads.get(n);
			int i = n * Nanobots.FIELDS;
			q.task = Task.values()[s[i]];
			q.sub = s[i + 1];
			Form form = Form.values()[s[i + 2]];
			q.since = s[i + 3];
			q.period = s[i + 4];
			q.goal = new Vec3(s[i + 5], s[i + 6], s[i + 7]).scale(1 / Nanobots.GRID);
			q.aim = new Vec3(s[i + 8], s[i + 9], s[i + 10]).scale(1 / Nanobots.GRID);
			if (form != q.form) q.target = q.chosenFor = null;
			q.form = form;
			q.victim = s[i + 11];
			q.cover = s[i + 12] / 100F;
			q.doing = Doing.values()[s[i + 13]];
			q.wanted = stack(s[i + 14], 1);
			q.load.clear();
			for (int k = 0; k < 3; k++) if (s[i + 15 + k * 2] > 0) q.load.add(stack(s[i + 15 + k * 2], Math.max(1, s[i + 16 + k * 2])));
			if (q.at == null) q.at = q.before = q.goal;
		}
		if (before != count) for (int i = 0; i < N; i++) {
			group[i] = (byte) (i * count / N);
			slot[i] = i - (group[i] * N + count - 1) / count;
			grip[i] = 0;
		}
	}

	static ItemStack stack(int id, int count) {
		return id <= 0 ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.byId(id), count);
	}

	int each() {
		return N / Math.max(1, squads.size());
	}

	float cover() {
		float c = 0;
		for (Squad q : squads) c = Math.max(c, q.cover);
		return c;
	}

	// ------------------------------------------------------------------ every tick

	private static Vec3 follow(Vec3 now, Vec3 goal, double share) {
		Vec3 way = goal.subtract(now);
		return way.lengthSqr() > 64 ? goal : now.add(way.scale(share));
	}

	void tick(ClientLevel level, float now) {
		ticks++;
		heard++;
		floors.clear();
		Entity o = level.getEntity(owner);
		Vec3 feet = o == null ? null : o.position();
		for (Squad q : squads) {
			q.before = q.at;
			q.at = follow(q.at, q.goal, 0.5);
			double step = q.at.distanceTo(q.before);
			q.walked += step;
			wheel(q);
			q.pace += (Math.min(1, (float) step / 0.5F) - q.pace) * 0.2F;
			q.lay(q.at);
			q.grounded = !Float.isNaN(floor(level, q.at.x, q.at.y + 0.2, q.at.z, 1));
			Vec3 aim = q.aim;
			if (q.victim >= 0) {
				Entity e = level.getEntity(q.victim);
				if (e != null) aim = q.form == Form.SPHERE ? e.position().add(0, e.getBbHeight() + 1.45, 0) : q.form == Form.SHIELD ? e.position() : e.getBoundingBox().getCenter();
			}
			if (q.target == null) {
				q.target = q.targetBefore = aim;
				q.size = room(q);
			} else {
				q.targetBefore = q.target;
				q.target = follow(q.target, aim, q.victim >= 0 ? 0.8 : 0.35);
			}
			if (q.tool() && (q.chosenFor == null || q.chosenFor.distanceToSqr(aim) > 0.5)) {
				q.chosenFor = aim;
				choose(level, q, aim, feet);
			}
		}
		if (squads.isEmpty() || squads.getFirst().at == null) return;
		for (Squad q : squads) if (q.tool()) frame(q, now, 1);
		for (int i = 0; i < N; i++) step(level, i, squads.get(Math.min(group[i], squads.size() - 1)), now, feet, o);
		fresh = false;
	}

	/** Several groups on the same way keep next to each other. */
	private float lane(Squad q) {
		return (squads.indexOf(q) - (squads.size() - 1) / 2F) * 0.55F;
	}

	private static void wheel(Squad q) {
		q.faceBefore = q.face;
		q.turnedBefore = q.turned;
		q.leanBefore = q.lean;
		double dx = q.at.x - q.before.x, dz = q.at.z - q.before.z;
		float flat = (float) Math.sqrt(dx * dx + dz * dz), bend = 0;
		if (flat > 0.05F) {
			bend = Mth.wrapDegrees(((float) Mth.atan2(dx, dz) - q.face) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
			// It does not matter which way round it looks while it is not there yet.
			q.face += bend * (q.form == Form.WHEEL ? 0.35F : 1);
		}
		q.turned += flat / Math.max(0.4F, q.size);
		q.lean += (Math.clamp(bend * 0.9F, -0.55F, 0.55F) - q.lean) * 0.25F;
	}

	private float room(Squad q) {
		return switch (q.form) {
			case WHEEL -> Math.clamp((float) Math.pow(each() / 720.0, 0.38), 0.5F, 1) * 0.93F;
			case SHIELD -> 1;
			case SPHERE -> Math.clamp((float) Math.pow(each() / 360.0, 0.4), 0.7F, 1.25F);
			default -> Math.clamp((float) Math.pow(each() / 240.0, 0.5), 0.86F, 1.72F);
		};
	}

	/** Across the view of the owner if there is space, because a tool is best seen from the side. In a narrow tunnel it is smaller. */
	private void choose(ClientLevel level, Squad q, Vec3 aim, Vec3 feet) {
		Vec3 direct = aim.subtract(q.goal).multiply(1, 0, 1);
		direct = direct.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : direct.normalize();
		Vec3 seen = feet == null ? direct : aim.subtract(feet).multiply(1, 0, 1);
		if (seen.lengthSqr() < 0.01) seen = direct;
		seen = seen.normalize();
		Vec3 across = new Vec3(seen.z, 0, -seen.x);
		if (across.dot(direct) < 0) across = across.reverse();
		q.size = room(q);
		if (q.form == Form.DRILL || q.form == Form.SPEAR || q.form == Form.CLAW || q.form == Form.WHEEL) return;
		for (Vec3 way : List.of(across.scale(0.94).add(seen.scale(0.34)), across.scale(-0.94).add(seen.scale(0.34)), seen.scale(0.8).add(across.scale(0.6)), seen.scale(0.8).add(across.scale(-0.6)), direct)) {
			q.way = way;
			if (free(level, aim.subtract(way.scale(1.1))) && free(level, aim.subtract(way.scale(2)))) return;
		}
		q.size *= 0.7F;
	}

	private boolean free(ClientLevel level, Vec3 at) {
		cell.set(at.x, at.y + 0.2, at.z);
		if (!level.getBlockState(cell).getCollisionShape(level, cell).isEmpty()) return false;
		cell.set(at.x, at.y + 1, at.z);
		return level.getBlockState(cell).getCollisionShape(level, cell).isEmpty();
	}

	/** Height of the floor at or below a place, or not a number. */
	private float floor(ClientLevel level, double px, double py, double pz, int up) {
		int bx = Mth.floor(px), by = Mth.floor(py), bz = Mth.floor(pz);
		long key = BlockPos.asLong(bx, by, bz);
		float known = floors.get(key);
		if (!Float.isNaN(known)) return known < -9000 ? Float.NaN : known;
		float found = -9999;
		for (int d = up; d >= -3; d--) {
			cell.set(bx, by + d, bz);
			var shape = level.getBlockState(cell).getCollisionShape(level, cell);
			if (shape.isEmpty()) continue;
			double top = shape.max(Direction.Axis.Y);
			cell.set(bx, by + d + 1, bz);
			// Full above as well: this is a wall and not a floor.
			if (d == up && !level.getBlockState(cell).getCollisionShape(level, cell).isEmpty()) break;
			found = (float) (by + d + top);
			break;
		}
		floors.put(key, found);
		return found < -9000 ? Float.NaN : found;
	}

	/** Where in its form a bot belongs, or that it is one of those who hold the tool or wait on the ground. */
	private static final int TOOL = 0, STALK = 1, LOOSE = 2;

	private int tools(Squad q) {
		return switch (q.form) {
			case SPHERE, SHIELD, ARMOR -> each();
			// Some do not get hold of it and run after it.
			case WHEEL -> each() * 7 / 8;
			default -> each() * 3 / 4;
		};
	}

	private int part(Squad q, int s) {
		if (q.form == Form.SWARM) return LOOSE;
		int t = tools(q);
		return s < t ? TOOL : q.form == Form.WHEEL ? LOOSE : s < t + each() / 5 ? STALK : LOOSE;
	}

	private void step(ClientLevel level, int i, Squad q, float now, Vec3 feet, Entity body) {
		ox[i] = x[i];
		oy[i] = y[i];
		oz[i] = z[i];
		spinBefore[i] = spin[i];
		headBefore[i] = head[i];
		gripBefore[i] = grip[i];
		sizeBefore[i] = size[i];
		int s = slot[i], n = each();
		boolean lives = order[i] < alive && ended < 0;
		float bulk = 0.86F + 0.3F * rb[i];
		if (fresh) {
			// They come from everywhere.
			double a = ra[i] * Math.PI * 2, r = 2.5 + rb[i] * 3;
			x[i] = q.at.x + Math.sin(a) * r;
			z[i] = q.at.z + Math.cos(a) * r;
			y[i] = q.at.y + 0.3 + ra[(i * 7) % N] * 3;
			ox[i] = x[i];
			oy[i] = y[i];
			oz[i] = z[i];
		}
		int part = part(q, s);
		if (was[i] != q.form) {
			was[i] = q.form;
			grip[i] = 0;
		}
		float t = now - q.since;
		if (part == TOOL && q.form != Form.ARMOR) {
			float rank = (float) s / tools(q);
			if (t > rank * Nanobots.BUILD * 0.7F) grip[i] = Math.min(1, grip[i] + 0.2F);
		} else if (part == STALK) grip[i] = Math.min(1, grip[i] + 0.16F);
		else grip[i] = Math.max(0, grip[i] - 0.25F);

		double gx, gy, gz;
		float pull = 0.13F, drag = 0.7F, most = 0.95F + 0.6F * q.pace;
		boolean crawls = true;
		if (ended >= 0) {
			// All into one point, and the last ones pull the light in with them.
			gx = q.target.x;
			gy = q.target.y;
			gz = q.target.z;
			crawls = false;
			grip[i] = 0;
			if (!whole) {
				// Switched off: they simply fall.
				vy[i] -= 0.06F;
				x[i] += vx[i] *= 0.9F;
				z[i] += vz[i] *= 0.9F;
				y[i] += vy[i];
				float ground = floor(level, x[i], y[i] + 0.4, z[i], 1);
				if (!Float.isNaN(ground) && y[i] < ground + 0.04) {
					y[i] = ground + 0.04;
					vy[i] *= -0.3F;
				}
				size[i] = Math.max(0, size[i] - (now - ended > 6 + 14 * ra[i] ? 0.12F : 0));
				spin[i] += 0.3F * Mth.length(vx[i], vz[i]) * 8;
				return;
			}
			pull = 0.3F;
			most = 1.4F;
			size[i] = Math.max(0, size[i] - (now - ended > 3 + 6 * ra[i] ? 0.2F : 0));
		} else {
			// Over the armour only a few keep walking, the rest has become part of it.
			float want = lives ? bulk : 0;
			if (q.form == Form.ARMOR && q.cover > 0 && lives) want = settled(q, s, n) ? 0 : bulk;
			size[i] = Mth.approach(size[i], want, q.form == Form.ARMOR ? 0.16F : 0.09F);
			if (q.form == Form.ARMOR && q.cover > 0 && body != null) {
				armor(q, s, n, now, body);
				gx = next[0];
				gy = next[1];
				gz = next[2];
				pull = 0.3F;
				drag = 0.55F;
				crawls = false;
			} else {
				crowd(level, i, q, s, n, now, feet);
				gx = next[0];
				gy = next[1];
				gz = next[2];
			}
		}
		if (grip[i] < 1) {
			double dx = gx - x[i], dy = gy - y[i], dz = gz - z[i], far = dx * dx + dy * dy + dz * dz;
			if (far > 40 * 40) {
				x[i] = ox[i] = gx;
				y[i] = oy[i] = gy;
				z[i] = oz[i] = gz;
				vx[i] = vy[i] = vz[i] = 0;
			} else {
				vx[i] = vx[i] * drag + (float) dx * pull;
				vy[i] = vy[i] * drag + (float) dy * pull * 1.3F;
				vz[i] = vz[i] * drag + (float) dz * pull;
				float speed = Mth.sqrt(vx[i] * vx[i] + vy[i] * vy[i] + vz[i] * vz[i]);
				if (speed > most) {
					float f = most / speed;
					vx[i] *= f;
					vy[i] *= f;
					vz[i] *= f;
				}
				x[i] += vx[i];
				y[i] += vy[i];
				z[i] += vz[i];
				if (crawls) {
					// Nobody sinks into the ground on the way.
					float ground = floor(level, x[i], y[i] + 0.55, z[i], 0);
					if (!Float.isNaN(ground) && y[i] < ground + 0.03 && ground - y[i] < 0.9) y[i] = ground + 0.03;
				}
			}
		}
		if (grip[i] > 0 && part != LOOSE) {
			if (part == TOOL) place(q, s, 1);
			else stalk(q, s - tools(q), n / 5, now);
			double e = Style.easeInOut(grip[i]) * (grip[i] >= 1 ? 1 : 0.55);
			x[i] += (spot[0] - x[i]) * e;
			y[i] += (spot[1] - y[i]) * e;
			z[i] += (spot[2] - z[i]) * e;
			if (grip[i] >= 1) {
				vx[i] = (float) (x[i] - ox[i]) * 0.5F;
				vy[i] = (float) (y[i] - oy[i]) * 0.5F;
				vz[i] = (float) (z[i] - oz[i]) * 0.5F;
			}
		}
		// They roll: as far as they have come, they have turned end over end.
		double mx = x[i] - ox[i], my = y[i] - oy[i], mz = z[i] - oz[i];
		float far = (float) Math.sqrt(mx * mx + my * my * 0.5 + mz * mz);
		if (far > 0.012F) {
			float way = (float) Mth.atan2(mx, mz), turn = Mth.wrapDegrees((way - head[i]) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
			head[i] += turn * 0.4F;
			spin[i] += Math.min(1.25F, far / (NanoModel.HALF * 0.95F));
		} else {
			// Now and then one of the waiting ones turns over.
			float phase = (now * 0.02F + ra[i] * 7) % 1;
			if (phase < 0.12F) spin[i] += 0.5F * Mth.sin(phase / 0.12F * Mth.PI);
			else spin[i] = Mth.lerp(0.25F, spin[i], Math.round(spin[i] / Mth.PI) * Mth.PI);
		}
		if ((ticks + i) % 10 == 0 || light[i] < 0) light[i] = LightCoordsUtil.getLightCoords(level, cell.set(x[i], y[i] + 0.15, z[i]));
	}

	/** Whether this bot has already become a part of the armour. */
	private boolean settled(Squad q, int s, int n) {
		return s % 6 != 0 && (float) s / n < q.cover - 0.12F;
	}

	/** Up the legs, around the body, always a little behind the edge of what is covered. */
	private void armor(Squad q, int s, int n, float now, Entity body) {
		float high = Math.min((float) s / n, q.cover + 0.05F * ra[s]);
		if (s % 6 == 0) high = (ra[s] + now * 0.012F) % 1 * q.cover;
		float[] form = NanoForms.of(Form.ARMOR, n);
		int k = Math.min(n - 1, (int) (high * n)) * NanoForms.STRIDE;
		float yaw = body instanceof Player p ? p.yBodyRot * Mth.DEG_TO_RAD : 0, a = now * 0.09F * (s % 2 == 0 ? 1 : -1) + rb[s] * 6;
		float px = form[k] * Mth.cos(a) - form[k + 2] * Mth.sin(a), pz = form[k] * Mth.sin(a) + form[k + 2] * Mth.cos(a);
		// Around the limb and not around the whole player.
		px = Mth.lerp(0.35F, form[k], px);
		pz = Mth.lerp(0.35F, form[k + 2], pz);
		next[0] = body.getX() + px * Mth.cos(yaw) - pz * Mth.sin(yaw);
		next[1] = body.getY() + form[k + 1] * body.getBbHeight() / 1.8F;
		next[2] = body.getZ() + px * Mth.sin(yaw) + pz * Mth.cos(yaw);
	}

	/** Where a bot without a place in a tool wants to be: somewhere in the stream behind the head, or in the crowd around it. */
	private void crowd(ClientLevel level, int i, Squad q, int s, int n, float now, Vec3 feet) {
		float u = ra[i], w = rb[i] * 2 - 1, wide = (float) Math.sqrt(n / 360.0);
		boolean follows = (q.task == Task.IDLE || q.task == Task.RECALL || q.task == Task.DEFEND) && feet != null && q.at.distanceToSqr(feet) < 9 && q.load.isEmpty();
		// The stream.
		double lag = Math.pow(u, 0.8) * (1 + 7.5 * q.pace) * (0.7 + 0.3 * wide);
		q.behind(lag, spot);
		double tx = spot[0], ty = spot[1], tz = spot[2];
		q.behind(lag + 0.5, next);
		double dx = tx - next[0], dz = tz - next[2], l = Math.sqrt(dx * dx + dz * dz);
		float side = w * (0.34F + 0.3F * wide) * (1 - 0.45F * (float) (lag / 9)) + 0.12F * Mth.sin(now * 0.13F + u * 40) - lane(q) * Math.min(1, q.pace * 1.5F);
		if (l > 0.05) {
			tx += -dz / l * side;
			tz += dx / l * side;
		} else {
			tx += side * Mth.cos(u * 6);
			tz += side * Mth.sin(u * 6);
		}
		// The crowd: a slowly turning disc.
		float still = 1 - Math.min(1, q.pace * 2.2F);
		if (still > 0) {
			double cx = follows ? feet.x : q.at.x, cy = follows ? feet.y : q.at.y, cz = follows ? feet.z : q.at.z;
			int k = squads.indexOf(q);
			float inner = follows ? 0.55F + 0.1F * k : 0, r = inner + Mth.sqrt(u) * (follows ? 1.75F : 1.25F) * (0.55F + 0.45F * wide);
			float a = rb[i] * Mth.TWO_PI + now * (0.012F + 0.02F * (1 - u)) * (k % 2 == 0 ? 1 : -1) + 0.3F * Mth.sin(now * 0.03F + u * 9);
			if (follows && squads.size() > 1) {
				// Every group keeps to its own side.
				float share = Mth.TWO_PI / squads.size();
				a = k * share + rb[i] * share * 0.86F + now * 0.012F;
			}
			tx = Mth.lerp(still, tx, cx + Mth.cos(a) * r);
			ty = Mth.lerp(still, ty, cy);
			tz = Mth.lerp(still, tz, cz + Mth.sin(a) * r);
		}
		float ground = floor(level, tx, ty + 0.3, tz, 1);
		if (Float.isNaN(ground) && still < 0.5F) {
			// Something stands in the way: the stream parts and closes again behind it.
			tx = spot[0];
			tz = spot[2];
			ground = floor(level, tx, ty + 0.3, tz, 1);
		}
		if (q.grounded && !Float.isNaN(ground) && Math.abs(ground - ty) < 0.8 + 1.8 * still) {
			// Two or three on top of each other, and waves that run through the stream.
			float pile = (s % 3) * 0.055F * (1 - Math.abs(w) * 0.6F);
			float wave = q.pace * (1 - w * w) * (0.16F + 0.2F * Math.max(0, Mth.sin((float) lag * 1.7F - now * 0.42F)) + (lag < 1.6 ? 0.22F * (float) (1.6 - lag) * (s % 4) / 3 : 0)) * ((s % 5) / 4F);
			next[0] = tx;
			next[1] = ground + 0.036 + pile + wave * 1.4;
			next[2] = tz;
			return;
		}
		// On a wall, on a bridge or on a tower they hold on to each other.
		q.behind(lag, spot);
		q.behind(lag + 0.5, next);
		double ex = spot[0] - next[0], ey = spot[1] - next[1], ez = spot[2] - next[2], el = Math.sqrt(ex * ex + ey * ey + ez * ez);
		if (el < 0.05) {
			ey = 1;
			el = Math.sqrt(ex * ex + 1 + ez * ez);
		}
		ex /= el;
		ey /= el;
		ez /= el;
		// Two directions across the rope.
		double fl = Math.sqrt(ex * ex + ez * ez), ux = fl < 0.1 ? 1 : -ez / fl, uz = fl < 0.1 ? 0 : ex / fl, vx = ey * uz, vy = ez * ux - ex * uz, vz = -ey * ux;
		boolean falls = ey < -0.75 && q.pace > 0.3F;
		// Three strands, braided. Downhill it is a waterfall instead.
		float a = falls ? i * 2.4F : i % 3 * Mth.TWO_PI / 3 + (float) lag * 3.1F - now * 0.09F, r = falls ? 0.1F + 0.7F * rb[i] : (0.15F + 0.08F * wide) * (i % 7 == 0 ? 1.7F : 0.85F + 0.3F * rb[i]);
		next[0] = spot[0] + (Mth.cos(a) * ux + Mth.sin(a) * vx) * r;
		next[1] = spot[1] + Mth.sin(a) * vy * r;
		next[2] = spot[2] + (Mth.cos(a) * uz + Mth.sin(a) * vz) * r;
	}

	// ------------------------------------------------------------------ tools

	private static float swing(float phase, float back, float over) {
		if (phase < 0.36F) return Mth.lerp(Style.easeInOut(phase / 0.36F), over, back);
		if (phase < Nanobots.IMPACT) {
			float t = (phase - 0.36F) / (Nanobots.IMPACT - 0.36F);
			return Mth.lerp(t * t, back, 0);
		}
		float t = (phase - Nanobots.IMPACT) / (1 - Nanobots.IMPACT);
		return Mth.lerp(Style.easeOut(t), 0, over);
	}

	/** Works out how the tool of a group is held right now. */
	void frame(Squad q, float now, float partial) {
		Frame f = q.frame;
		Vec3 to = q.targetBefore.lerp(q.target, partial), at = q.before.lerp(q.at, partial);
		float s = q.size, age = now - q.since - Nanobots.BUILD, phase = q.period <= 0 || age < 0 ? 0 : age % q.period / q.period;
		int stroke = q.period <= 0 || age < 0 ? 0 : (int) (age / q.period);
		f.open = 0;
		if (q.form == Form.SPHERE) {
			f.turn.identity().rotateY(now * 0.09F).rotateX(0.35F).scale(s * (1 + 0.04F * Mth.sin(now * 0.3F)));
			f.x = f.hx = to.x;
			f.y = f.hy = to.y;
			f.z = f.hz = to.z;
			return;
		}
		if (q.form == Form.WHEEL) {
			float hop = 0.05F * q.pace * Math.abs(Mth.sin(now * 0.5F));
			f.turn.identity().rotateY(Mth.lerp(partial, q.faceBefore, q.face)).rotateZ(-Mth.lerp(partial, q.leanBefore, q.lean)).rotateX(Mth.lerp(partial, q.turnedBefore, q.turned)).scale(s);
			float lane = lane(q), face = Mth.lerp(partial, q.faceBefore, q.face);
			f.x = f.hx = at.x + Mth.cos(face) * lane;
			f.y = f.hy = at.y + s + 0.03 + hop;
			f.z = f.hz = at.z - Mth.sin(face) * lane;
			return;
		}
		if (q.form == Form.SHIELD) {
			float jab = Math.max(0, 1 - (now - rammed) / 7), turn = now * 0.075F + squads.indexOf(q) * 0.7F;
			f.turn.identity().rotateY(turn);
			float bulge = 1 + 0.45F * jab * jab;
			// In front of the own eyes they stay further away and low enough to look over them.
			Minecraft client = Minecraft.getInstance();
			boolean own = this == NanoView.own() && client.options.getCameraType().isFirstPerson();
			f.turn.scale(own ? bulge * 1.4F : bulge, own ? 0.68F : 1, own ? bulge * 1.4F : bulge);
			f.x = f.hx = to.x;
			f.y = f.hy = to.y + 0.05 * Mth.sin(now * 0.12F);
			f.z = f.hz = to.z;
			return;
		}
		Vec3 way = to.subtract(at.add(0, 0.3, 0));
		if (q.form != Form.DRILL && q.form != Form.SPEAR) way = q.way;
		if (way.lengthSqr() < 0.01) way = new Vec3(0, 0.1, 1);
		Vector3f ahead = way.normalize().toVector3f(), up = Math.abs(ahead.y) > 0.85F ? new Vector3f(0, 0, 1) : new Vector3f(0, 1, 0);
		up.sub(new Vector3f(ahead).mul(up.dot(ahead))).normalize();
		Vector3f right = new Vector3f(up).cross(ahead);
		f.turn.set(right, up, ahead);
		// Which point of the tool meets the target, and how it is held at that moment.
		float hy, hz, hold;
		switch (q.form) {
			case AXE -> {
				hy = 1.35F;
				hz = 0.8F;
				hold = 1.05F;
				f.turn.rotateY(0.25F).rotateX(hold);
				strike(f, to, hy, hz, s);
				turn(f, swing(phase, -1.35F, -0.3F), s, right, up, ahead, 0.25F, hold);
			}
			case PICK -> {
				hy = 1.08F;
				hz = 0.86F;
				hold = 0.95F;
				f.turn.rotateX(hold);
				strike(f, to, hy, hz, s);
				turn(f, swing(phase, -1.15F, -0.28F), s, right, up, ahead, 0, hold);
			}
			case HAMMER -> {
				hold = 1.45F;
				f.turn.rotateX(hold);
				strike(f, to, 1.55F, 0.62F, s);
				turn(f, swing(phase, -1.9F, -0.5F), s, right, up, ahead, 0, hold);
			}
			case SWORD -> {
				hold = 1.3F;
				float side = stroke % 2 == 0 ? 0.9F : -0.9F;
				f.turn.rotateZ(side).rotateX(hold);
				strike(f, to, 1.45F, 0, s);
				float a = phase < 0.36F ? Mth.lerp(Style.easeInOut(phase / 0.36F), 0.7F, -1.7F) : phase < 0.78F ? Mth.lerp((phase - 0.36F) / 0.42F, -1.7F, 1.1F) : Mth.lerp((phase - 0.78F) / 0.22F, 1.1F, 0.7F);
				f.turn.set(right, up, ahead).rotateZ(side).rotateX(hold + a * 0.75F);
				f.turn.scale(s);
			}
			case SICKLE -> {
				float a = swing(phase, -1.5F, 0.5F);
				f.turn.rotateX(1.25F);
				strike(f, to, 1.2F, 0.45F, s);
				f.turn.set(right, up, ahead).rotateY(a).rotateX(1.25F).rotateY(1.2F);
				f.turn.scale(s);
			}
			case SPEAR -> {
				float pull = swing(phase, 1.1F, 0.35F);
				f.turn.rotateX(Mth.HALF_PI).scale(s);
				Vector3f tip = new Vector3f(ahead).mul(2.3F * s + pull * s);
				f.x = to.x - tip.x;
				f.y = to.y - tip.y;
				f.z = to.z - tip.z;
			}
			case DRILL -> {
				float push = 1.42F * s + 0.07F * Mth.sin(now * 0.8F);
				f.x = to.x - ahead.x * push;
				f.y = to.y - ahead.y * push;
				f.z = to.z - ahead.z * push;
				f.hx = f.x - ahead.x * 0.6 * s;
				f.hy = f.y - ahead.y * 0.6 * s;
				f.hz = f.z - ahead.z * 0.6 * s;
				f.turn.rotateZ(now * 0.62F).scale(s);
				return;
			}
			default -> {
				// The claw hangs over what it takes, opens and closes.
				float grab = q.period <= 0 || age < 0 ? 1 : phase < Nanobots.IMPACT ? 1 - Style.easeInOut(phase / Nanobots.IMPACT) : Style.easeOut((phase - Nanobots.IMPACT) / (1 - Nanobots.IMPACT));
				f.open = grab;
				f.turn.identity().rotateY(now * 0.03F).scale(s * 0.85F);
				f.x = to.x;
				f.y = to.y - 0.12 + 0.35 * grab;
				f.z = to.z;
				f.hx = f.x;
				f.hy = f.y + 1.2 * s * 0.85;
				f.hz = f.z;
				return;
			}
		}
		f.hx = f.x;
		f.hy = f.y;
		f.hz = f.z;
	}

	/** Puts the end of the handle where it has to be so that this point of the tool is on the target. */
	private static void strike(Frame f, Vec3 to, float hy, float hz, float s) {
		Vector3f p = f.turn.transform(new Vector3f(0, hy * s, hz * s));
		f.x = to.x - p.x;
		f.y = to.y - p.y;
		f.z = to.z - p.z;
	}

	private static void turn(Frame f, float swing, float s, Vector3f right, Vector3f up, Vector3f ahead, float yaw, float hold) {
		f.turn.set(right, up, ahead).rotateY(yaw).rotateX(hold + swing).scale(s);
	}

	private final Vector3f v = new Vector3f();

	/** The place of a bot in its tool, in the world. */
	private void place(Squad q, int s, float partial) {
		float[] form = NanoForms.of(q.form, tools(q));
		int k = s * NanoForms.STRIDE;
		float wide = q.form == Form.CLAW ? 1 + q.frame.open * 0.9F * (1.1F - form[k + 1]) : 1;
		v.set(form[k] * wide, form[k + 1], form[k + 2] * wide);
		q.frame.turn.transform(v);
		spot[0] = q.frame.x + v.x;
		spot[1] = q.frame.y + v.y;
		spot[2] = q.frame.z + v.z;
	}

	/** Those who carry the tool: a rope of bots from the ground up to its handle, always on the move. */
	private void stalk(Squad q, int k, int all, float now) {
		float t = ((k + 0.5F) / all + now * 0.012F) % 1, u = 1 - t;
		double ax = q.at.x, ay = q.at.y, az = q.at.z, bx = q.frame.hx, by = q.frame.hy, bz = q.frame.hz;
		// Out of the ground first, then over to the handle.
		double mx = ax + (bx - ax) * 0.25, my = Math.max(ay, by) + 0.15, mz = az + (bz - az) * 0.25;
		float r = 0.07F + 0.28F * u * u * u, a = k * 2.4F + now * 0.05F;
		spot[0] = ax * u * u + 2 * mx * u * t + bx * t * t + Mth.cos(a) * r;
		spot[1] = ay * u * u + 2 * my * u * t + by * t * t + Mth.sin(a) * r * 0.5F * t + 0.04;
		spot[2] = az * u * u + 2 * mz * u * t + bz * t * t + Mth.sin(a) * r;
	}

	// ------------------------------------------------------------------ picture

	/** Pictures of all bots. Everything in here counts from the camera. */
	void draw(PoseStack.Pose pose, VertexConsumer buffer, Vec3 camera, float now, float partial) {
		NanoModel model = new NanoModel(buffer);
		var turn = pose.pose();
		Vector3f p = new Vector3f(), a = new Vector3f(), b = new Vector3f();
		Minecraft client = Minecraft.getInstance();
		boolean inside = client.options.getCameraType().isFirstPerson() && client.player != null && client.player.getId() == owner;
		int n = each();
		for (Squad q : squads) if (q.tool() && q.target != null) frame(q, now, partial);
		for (int i = 0; i < N; i++) {
			float big = Mth.lerp(partial, sizeBefore[i], size[i]);
			if (big <= 0.02F) continue;
			Squad q = squads.get(Math.min(group[i], squads.size() - 1));
			int s = slot[i], part = part(q, s);
			float g = Mth.lerp(partial, gripBefore[i], grip[i]);
			double wx, wy, wz;
			boolean fixed = part == TOOL && q.form != Form.ARMOR && g >= 1 && s < n && q.target != null;
			if (fixed) {
				place(q, s, partial);
				wx = spot[0];
				wy = spot[1];
				wz = spot[2];
			} else {
				wx = Mth.lerp(partial, ox[i], x[i]);
				wy = Mth.lerp(partial, oy[i], y[i]);
				wz = Mth.lerp(partial, oz[i], z[i]);
			}
			p.set((float) (wx - camera.x), (float) (wy - camera.y), (float) (wz - camera.z));
			float far = p.lengthSquared();
			if (far > 90 * 90 || far < 0.35F || inside && far < 0.5F && q.form == Form.ARMOR) continue;
			// In the distance every second one is enough, as long as it is bigger.
			if (far > 34 * 34) {
				if (i % 2 == 1) continue;
				big *= 1.4F;
			}
			int fine = far < 3.6F * 3.6F ? 2 : far < 13 * 13 ? 1 : 0;
			float glow = 0.55F + 0.35F * Mth.sin(now * 0.15F + ra[i] * 30);
			// Light that runs through the stream from the first to the last.
			if (part == LOOSE && q.pace > 0.08F) {
				float beat = Math.max(0, Mth.sin((float) Math.pow(ra[i], 0.8) * (1 + 7.5F * q.pace) * 1.5F - now * 0.5F));
				glow = Math.min(1, glow * 0.75F + q.pace * beat * beat * beat);
			}
			float roll = rb[i] * 6;
			if (fixed) {
				int k = s * NanoForms.STRIDE;
				float[] form = NanoForms.of(q.form, tools(q));
				a.set(form[k + 3], form[k + 4], form[k + 5]);
				q.frame.turn.transform(a).normalize();
				b.set(a).negate();
				// A joint that is never quite straight, otherwise it looks like a bundle of sticks.
				b.add(0.24F * (ra[i] - 0.5F), 0.24F * (rb[i] - 0.5F), 0.2F * (ra[i] - rb[i])).normalize();
				big *= 1 + 0.3F * (q.size - 0.8F);
				if (form[k + 6] > 0) glow = 1;
				else glow *= 0.7F;
				roll += now * 0.01F;
			} else {
				float w = Mth.lerp(partial, spinBefore[i], spin[i]), h = Mth.lerp(partial, headBefore[i], head[i]);
				float sh = Mth.sin(h), ch = Mth.cos(h);
				if (i % 5 == 0) {
					// One in five lies across and rolls like a log.
					a.set(ch, 0.12F * Mth.sin(w), -sh);
					b.set(-ch, 0.18F * Mth.cos(w), sh);
					roll = w * 2;
				} else {
					float bend = 0.45F + 0.3F * Mth.sin(w * 2);
					float c = Mth.cos(-w), d = Mth.sin(-w), e = Mth.cos(-w + Mth.PI - bend), f = Mth.sin(-w + Mth.PI - bend), off = (ra[i] - 0.5F) * 0.5F;
					a.set(sh * c + ch * off, d, ch * c - sh * off).normalize();
					b.set(sh * e - ch * off, f, ch * e + sh * off).normalize();
				}
			}
			turn.transformPosition(p);
			turn.transformDirection(a);
			turn.transformDirection(b);
			model.bot(p.x, p.y, p.z, a.x, a.y, a.z, b.x, b.y, b.z, roll, big, Math.max(0, light[i]), fine, glow);
		}
	}

	boolean gone(float now) {
		return ended >= 0 ? now - ended > 26 : heard > 50;
	}
}
