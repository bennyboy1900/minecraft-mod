package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.Mesh;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.events.RollerCoaster;
import dev.lockout.events.Track;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/** The ride as the passenger sees it. The client rolls along the same curve as the server, so the picture is smooth. */
public final class Coaster {
	/** Rails appear this far in front of the train. */
	private static final double SIGHT = 105;
	private static final double LAYING = 26;
	private static final int[] CARTS = {0xFFD93A3A, 0xFF2F7FE0, 0xFF35B45A, 0xFFE0A020, 0xFF9B4DE0, 0xFFE0609B};

	private static final class Noise extends AbstractTickableSoundInstance {
		private final float base;

		Noise(SoundEvent sound, float base) {
			super(sound, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
			this.base = base;
			looping = true;
			relative = true;
			attenuation = Attenuation.NONE;
			volume = 0.01F;
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			if (!riding()) {
				stop();
				return;
			}
			volume = Math.clamp((float) (v - 0.2) * base, 0.01F, 1);
			pitch = (float) (0.7 + v * 0.45);
		}
	}

	private static Track track;
	private static int known;
	private static int ticked;
	private static double s;
	private static double before;
	private static double v;
	private static double off;
	private static double offBefore;
	private static double push;
	private static double shown;
	private static int sent = Integer.MIN_VALUE;
	private static float lookX;
	private static float lookY;
	private static float baseX;
	private static float baseY;
	private static boolean based;
	private static float idle;
	private static boolean humming;
	private static int count;
	private static int streak;
	private static long ringAt;
	private static boolean ringHit;
	private static ItemStack gift = ItemStack.EMPTY;
	private static final Set<Integer> TAKEN = new HashSet<>();

	private Coaster() {
	}

	static void clear() {
		track = null;
		known = 0;
		ticked = 0;
		s = before = 0;
		v = 0.05;
		off = offBefore = push = 0;
		shown = 0;
		sent = Integer.MIN_VALUE;
		based = false;
		lookX = lookY = 0;
		humming = false;
		count = streak = 0;
		ringAt = 0;
		TAKEN.clear();
	}

	private static EventView.Live live() {
		return EventView.get("rollercoaster");
	}

	private static int place(int entity) {
		EventView.Live l = live();
		if (l == null) return -1;
		int[] riders = l.data().getIntArray("riders").orElse(new int[0]);
		for (int i = 0; i < riders.length; i++) if (riders[i] == entity) return i;
		return -1;
	}

	public static boolean riding() {
		LocalPlayer player = Minecraft.getInstance().player;
		EventView.Live l = live();
		return player != null && track != null && l != null && l.started() && place(player.getId()) >= 0;
	}

	static boolean accept(String what, CompoundTag tag) {
		if (!what.equals("ring") || !tag.getStringOr("id", "").equals("rollercoaster")) return false;
		streak = tag.getIntOr("streak", 0);
		count = tag.getIntOr("count", 0);
		ringHit = tag.getBooleanOr("hit", false);
		int n = tag.getIntOr("ring", 0);
		if (!ringHit || track == null) return true;
		ringAt = Util.getMillis();
		TAKEN.add(n);
		gift = tag.read("item", ItemStack.CODEC, Minecraft.getInstance().level.registryAccess().createSerializationContext(NbtOps.INSTANCE)).orElse(ItemStack.EMPTY);
		Track.Ring ring = track.ring(n, live().data().getLongOr("seed", 0));
		Vec3 at = track.spot(ring.s() + 3).add(track.up(ring.s()).scale(1.5)).add(track.right(ring.s()).scale(ring.off()));
		ClientLevel level = Minecraft.getInstance().level;
		for (int i = 0; i < 26; i++) level.addParticle(ParticleTypes.WAX_ON, at.x, at.y, at.z, (level.getRandom().nextGaussian()) * 8, level.getRandom().nextGaussian() * 8, level.getRandom().nextGaussian() * 8);
		return true;
	}

	/** Once per tick: new rails, and one step of the same sum as on the server. */
	static void tick() {
		EventView.Live l = live();
		if (l == null) {
			if (track != null) clear();
			return;
		}
		if (track == null) {
			clear();
			track = new Track();
		}
		int[] points = l.data().getIntArray("points").orElse(new int[0]);
		for (; known < points.length / 3; known++) track.add(new Vec3(points[known * 3] / 16.0, points[known * 3 + 1] / 16.0, points[known * 3 + 2] / 16.0));
		if (l.data().getBooleanOr("closed", false)) track.close();
		track.lift = l.data().getDoubleOr("lift", 0);
		int[] riders = l.data().getIntArray("riders").orElse(new int[0]);
		if (!l.started() || riders.length == 0) {
			// In front of everybody's feet, piece by piece.
			double want = Math.max(0, 1 - (l.begin() - EventView.now()) / 150.0) * 75;
			if ((int) (want / 3) > (int) (shown / 3)) UiSounds.play(sound("block.chain.place"), 0.6F, 0.8F + (float) want / 100);
			shown = want;
			return;
		}
		shown = Math.min(SIGHT, shown + 0.6);
		if (ticked == 0) s = before = 1 + (riders.length - 1) * RollerCoaster.GAP;
		int due = ClientMatch.running - l.begin();
		for (int guard = 0; ticked < due && guard < 400; ticked++, guard++) {
			before = s;
			v = track.roll(s, v);
			s = Math.min(s + v, track.length());
		}
		if (!riding()) return;
		Minecraft client = Minecraft.getInstance();
		offBefore = off;
		double dir = (client.options.keyRight.isDown() ? 1 : 0) - (client.options.keyLeft.isDown() ? 1 : 0);
		push = push * 0.78 + dir * 0.075;
		off = Math.clamp(off + push, -Track.WIDE, Track.WIDE);
		if (Math.abs(off) >= Track.WIDE) push = 0;
		int value = (int) Math.round(off * 100);
		if (value != sent) {
			sent = value;
			ClientMatch.send("event", "steer", value);
		}
		if (!humming) {
			humming = true;
			client.getSoundManager().play(new Noise(SoundEvents.ELYTRA_FLYING, 0.75F));
			client.getSoundManager().play(new Noise(SoundEvents.MINECART_RIDING, 0.55F));
		}
		if (s < track.lift && (int) (s / 1.1) > (int) (before / 1.1)) UiSounds.play(sound("block.chain.step"), 0.8F, 0.7F);
		if (v > 1 && client.level.getRandom().nextInt(2) == 0) {
			double d = mine(1) + 14;
			Vec3 at = track.spot(d).add(track.right(d).scale(client.level.getRandom().nextGaussian() * 5)).add(track.up(d).scale(1 + client.level.getRandom().nextGaussian() * 3));
			client.level.addParticle(ParticleTypes.WHITE_ASH, at.x, at.y, at.z, 0, 0, 0);
		}
	}

	private static double mine(float partial) {
		return Math.max(0, Mth.lerp(partial, before, s) - Math.max(0, place(Minecraft.getInstance().player.getId())) * RollerCoaster.GAP);
	}

	/** Where the eyes are. The mouse still turns the head, but it comes back to the front. */
	static CameraRig.Shot shot(float seconds, float partial) {
		if (!riding()) {
			based = false;
			return null;
		}
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (based) {
			float dx = Mth.wrapDegrees(player.getYRot() - baseX), dy = player.getXRot() - baseY;
			idle = Math.abs(dx) + Math.abs(dy) > 0.01F ? 0 : idle + seconds;
			lookX = Math.clamp(lookX + dx, -140, 140);
			lookY = Math.clamp(lookY + dy, -70, 70);
			if (idle > 0.7F) {
				float back = (float) Math.exp(-seconds * 2.6F);
				lookX *= back;
				lookY *= back;
			}
		}
		double d = mine(partial);
		Vec3 way = track.way(d), up = track.up(d), right = track.right(d);
		double o = Mth.lerp(partial, offBefore, off);
		float rattle = EventView.calm() ? 0 : (float) Math.max(0, v - 0.5) * 0.02F;
		double t = EventView.now() * 2.1;
		Vec3 eye = track.spot(d).add(right.scale(o + Math.sin(t) * rattle)).add(up.scale(1.72 + Math.cos(t * 1.7) * rattle)).subtract(way.scale(0.25));
		// Looks a little ahead into the curve, as one does.
		Vec3 ahead = track.way(d + 4), f = way.lerp(ahead, 0.4).normalize(), r = f.cross(up).normalize(), u = r.cross(f).normalize();
		double yaw = Math.toRadians(lookX), pitch = Math.toRadians(lookY + 4);
		Vec3 look = f.scale(Math.cos(yaw)).add(r.scale(Math.sin(yaw)));
		Vec3 across = look.cross(u).normalize();
		Vec3 view = look.scale(Math.cos(pitch)).subtract(u.scale(Math.sin(pitch))).normalize();
		Vec3 top = across.cross(view).normalize();
		float yRot, xRot = (float) -Math.toDegrees(Math.asin(Math.clamp(view.y, -1, 1)));
		if (view.horizontalDistance() > 1e-3) yRot = (float) Math.toDegrees(Math.atan2(-view.x, view.z));
		else yRot = (float) Math.toDegrees(Math.atan2(-top.x * -Math.signum(view.y), top.z * -Math.signum(view.y)));
		double a = Math.toRadians(yRot), b = Math.toRadians(xRot);
		Vec3 flatRight = new Vec3(-Math.cos(a), 0, -Math.sin(a)), flatUp = new Vec3(-Math.sin(a) * Math.sin(b), Math.cos(b), Math.cos(a) * Math.sin(b));
		float tilt = EventView.calm() ? 0.45F : 1;
		float roll = (float) Math.toDegrees(Math.atan2(-top.dot(flatRight), top.dot(flatUp)));
		if (Math.abs(roll) > 75) tilt = 1;
		// In the same picture as the turn, a frame later the world would flicker at the top of the loop.
		CameraRig.tilt(roll * tilt, CameraRig.zoom());
		player.setYRot(baseX = (float) Math.toDegrees(Math.atan2(-way.x, way.z)));
		player.setXRot(baseY = 0);
		based = true;
		return new CameraRig.Shot(eye, yRot, xRot, client.options.fov().get() * (float) (1 + (EventView.calm() ? 0 : Math.max(0, v - 0.6) * 0.28)));
	}

	private static SoundEvent sound(String id) {
		return net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id));
	}

	private static int rainbow(double at) {
		return 0xFF000000 | Mth.hsvToRgb((float) Mth.positiveModulo(at, 1), 0.75F, 1);
	}

	static boolean render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live l, float now, float partial) {
		if (!l.id().equals("rollercoaster")) return false;
		if (track == null || track.length() < 4) return true;
		ClientLevel level = Minecraft.getInstance().level;
		float day = 1 - 0.62F * Math.clamp(level.getSkyDarken() / 11F, 0, 1);
		Mesh solid = new Mesh(camera, day), glass = new Mesh(camera, 1), light = new Mesh(camera, 1);
		double lead = Mth.lerp(partial, before, s), front = lead + shown, from = Math.max(0, Math.floor(lead - 46));
		double end = Math.min(front, track.length() - 1);
		for (double d = from; d < end; d++) {
			double t = l.started() && track.closed() && front > track.length() ? 1 : Math.clamp((front - d) / LAYING, 0, 1);
			// Every piece falls into place, turns a little and locks.
			double fly = 1 - Style.easeOut((float) t);
			Vec3 up = track.up(d), right = track.right(d), up2 = track.up(d + 1), right2 = track.right(d + 1);
			Vec3 lift = fly < 0.002 ? Vec3.ZERO : up.scale(fly * 9).add(right.scale(((int) d % 2 == 0 ? 1 : -1) * fly * 12));
			Vec3 a = track.spot(d).add(lift), b = track.spot(d + 1).add(lift);
			for (int side = -1; side <= 1; side += 2) {
				Vec3 p = a.add(right.scale(2.85 * side)), q = b.add(right2.scale(2.85 * side));
				solid.beam(p, right, up, q, right2, up2, 0.17, 0.17, 0xFFE8EAF0);
				solid.beam(p.subtract(up.scale(0.5)), right, up, q.subtract(up2.scale(0.5)), right2, up2, 0.1, 0.1, 0xFF6A7080);
				int c = rainbow(d * 0.012 - now * 0.012);
				Vec3 in = right.scale(-0.2 * side), in2 = right2.scale(-0.2 * side);
				light.bright(p.add(in).add(up.scale(0.1)), p.add(in.scale(4)).add(up.scale(0.1)), q.add(in2.scale(4)).add(up2.scale(0.1)), q.add(in2).add(up2.scale(0.1)), Style.alpha(c, 0.55F), Style.alpha(c, 0.55F));
				light.bright(p.add(up.scale(0.2)), p.add(up.scale(0.75)), q.add(up2.scale(0.75)), q.add(up2.scale(0.2)), Style.alpha(c, 0.32F), Style.alpha(c, 0.32F));
			}
			int c = rainbow(d * 0.012 + 0.1 - now * 0.012);
			// Glass in the middle, with a light that runs ahead.
			double wave = Mth.positiveModulo(d - now * 1.6, 26);
			glass.bright(a.add(right.scale(-2.6)), a.add(right.scale(2.6)), b.add(right2.scale(2.6)), b.add(right2.scale(-2.6)), Style.alpha(c, wave < 3 ? 0.5F : 0.26F), Style.alpha(c, wave < 2 ? 0.5F : 0.26F));
			if ((int) d % 2 == 0) {
				solid.box(a, right, up, track.way(d), -2.85, -0.62, -0.14, 2.85, -0.4, 0.14, 0xFF3A3F4C);
				if ((int) d % 4 == 0) solid.box(a, right, up, track.way(d), -0.14, -1.05, -0.14, 0.14, -0.4, 2.14, 0xFF565C6C);
			}
			if (d < track.lift && (int) d % 2 == 0) {
				double chain = Mth.positiveModulo(now * 0.58, 2);
				solid.box(a.add(track.way(d).scale(chain)), right, up, track.way(d), -0.09, 0.02, 0, 0.09, 0.14, 1.1, 0xFFB8A050);
			}
			if (t >= 1 && (int) d % 14 == 0) support(solid, light, level, d, a, right, up, now);
		}
		solid.submit(pose, out, false);
		glass.submit(pose, out, false);
		light.submit(pose, out, true);
		if (!l.started()) return true;
		rings(pose, out, camera, l, lead, front, now);
		int[] riders = l.data().getIntArray("riders").orElse(new int[0]);
		Mesh carts = new Mesh(camera, day), lamps = new Mesh(camera, 1);
		for (int i = 0; i < riders.length; i++) {
			double d = Math.max(0, lead - i * RollerCoaster.GAP);
			Entity e = level.getEntity(riders[i]);
			double o = e == Minecraft.getInstance().player ? Mth.lerp(partial, offBefore, off) : e == null ? 0 : Math.clamp(e.getPosition(partial).subtract(track.spot(d)).dot(track.right(d)), -Track.WIDE, Track.WIDE);
			cart(carts, lamps, d, o, CARTS[i % CARTS.length]);
		}
		carts.submit(pose, out, false);
		lamps.submit(pose, out, true);
		return true;
	}

	/** Down to the ground, or an arch of light where the rails run through a mountain. */
	private static void support(Mesh solid, Mesh light, ClientLevel level, double d, Vec3 at, Vec3 right, Vec3 up, float now) {
		if (up.y < 0.4) return;
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(at.x), Mth.floor(at.z));
		Vec3 sky = new Vec3(0, 1, 0), flat = right.multiply(1, 0, 1).normalize(), deep = flat.cross(sky);
		if (ground > at.y + 4) {
			int c = rainbow(d * 0.012 - now * 0.012);
			for (int i = 0; i < 12; i++) {
				double a = Math.PI * (i / 12.0) - 0.0, b = Math.PI * ((i + 1) / 12.0);
				Vec3 p = at.add(right.scale(Math.cos(a) * 3.7)).add(up.scale(Math.sin(a) * 3.9)), q = at.add(right.scale(Math.cos(b) * 3.7)).add(up.scale(Math.sin(b) * 3.9)), w = track.way(d).scale(0.3);
				light.bright(p, p.add(w), q.add(w), q, Style.alpha(c, 0.9F), Style.alpha(c, 0.9F));
			}
			return;
		}
		double tall = Math.min(70, at.y - ground);
		if (tall < 1.5) return;
		for (int side = -1; side <= 1; side += 2) {
			Vec3 top = at.add(right.scale(2.3 * side)).subtract(up.scale(0.6)), foot = new Vec3(at.x, at.y - tall, at.z).add(flat.scale(side * (2.6 + tall * 0.06)));
			solid.beam(foot, flat, deep, top, flat, deep, 0.17, 0.17, 0xFFC9CEDA);
			for (double h = 6; h < tall; h += 8) {
				double t = h / tall, t2 = Math.min(1, (h + 6) / tall);
				Vec3 other = at.add(right.scale(-2.3 * side)).subtract(up.scale(0.6)), otherFoot = new Vec3(at.x, at.y - tall, at.z).add(flat.scale(-side * (2.6 + tall * 0.06)));
				solid.beam(foot.lerp(top, t), sky, deep, otherFoot.lerp(other, t2), sky, deep, 0.07, 0.07, 0xFF8A90A0);
			}
		}
	}

	private static void rings(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live l, double lead, double front, float now) {
		long seed = l.data().getLongOr("seed", 0);
		Mesh gold = new Mesh(camera, 1), shine = new Mesh(camera, 1);
		int first = Math.max(0, (int) ((lead - 20 - Track.FIRST_RING) / Track.RING_GAP));
		for (int i = first; i < first + 12; i++) {
			Track.Ring ring = track.ring(i, seed);
			if (ring.s() > front - LAYING || ring.s() > track.length() - 40) break;
			if (TAKEN.contains(i)) continue;
			Vec3 up = track.up(ring.s()), right = track.right(ring.s()), way = track.way(ring.s());
			Vec3 mid = track.spot(ring.s()).add(right.scale(ring.off())).add(up.scale(1.45));
			boolean rich = i % 4 == 3;
			double size = 0.95 + 0.04 * Math.sin(now * 0.3 + i);
			for (int k = 0; k < 20; k++) {
				double a = Math.PI * 2 * k / 20 + now * 0.05, b = a + Math.PI / 10;
				Vec3 p = right.scale(Math.cos(a)).add(up.scale(Math.sin(a))), q = right.scale(Math.cos(b)).add(up.scale(Math.sin(b)));
				gold.beam(mid.add(p.scale(size)), p, way, mid.add(q.scale(size)), q, way, 0.1, 0.1, k % 5 == 0 ? 0xFFFFF6C8 : rich ? 0xFF6AF0FF : 0xFFFFC62E);
				int c = rich ? 0xFF6AF0FF : 0xFFFFC62E;
				shine.bright(mid.add(p.scale(size + 0.1)), mid.add(q.scale(size + 0.1)), mid.add(q.scale(size + 0.55)), mid.add(p.scale(size + 0.55)), Style.alpha(c, 0.45F), Style.alpha(c, 0));
			}
		}
		gold.submit(pose, out, false);
		shine.submit(pose, out, true);
	}

	private static void cart(Mesh m, Mesh lamps, double d, double off, int color) {
		Vec3 up = track.up(d), right = track.right(d), way = track.way(d), o = track.spot(d).add(right.scale(off));
		int dark = 0xFF23262E, trim = 0xFFF2C14E;
		// The slide between the rails that lets it go left and right.
		m.box(track.spot(d), right, up, way, -2.75, 0.12, -0.5, 2.75, 0.26, -0.3, 0xFF8A90A0);
		m.box(track.spot(d), right, up, way, -2.75, 0.12, 0.3, 2.75, 0.26, 0.5, 0xFF8A90A0);
		m.box(o, right, up, way, -0.72, 0.26, -1.05, 0.72, 0.4, 1.2, dark);
		for (int side = -1; side <= 1; side += 2) {
			m.box(o, right, up, way, side * 0.72, 0.4, -1.05, side * 0.6, 0.92, 0.75, color);
			m.box(o, right, up, way, side * 0.74, 0.92, -1.05, side * 0.58, 0.98, 0.75, trim);
			m.box(o, right, up, way, side * 0.72, 0.4, 0.75, side * 0.5, 0.78, 1.2, color);
		}
		m.box(o, right, up, way, -0.6, 0.4, 0.95, 0.6, 0.86, 1.25, color);
		m.box(o, right, up, way, -0.42, 0.4, 1.25, 0.42, 0.72, 1.55, color);
		m.box(o, right, up, way, -0.08, 0.86, 0.95, 0.08, 0.9, 1.25, trim);
		m.box(o, right, up, way, -0.08, 0.72, 1.25, 0.08, 0.76, 1.55, trim);
		m.box(o, right, up, way, -0.6, 0.4, -1.05, 0.6, 1.5, -0.85, color);
		m.box(o, right, up, way, -0.5, 0.45, -0.85, 0.5, 0.7, -0.3, 0xFF7A3B24);
		// The bar over the knees.
		m.box(o, right, up, way, -0.55, 0.98, 0.42, 0.55, 1.06, 0.5, 0xFFD6DAE4);
		for (int side = -1; side <= 1; side += 2) lamps.box(o, right, up, way, side * 0.42, 0.55, 1.5, side * 0.26, 0.7, 1.58, 0xFFFFF4C0);
	}

	static void draw(Draw d, EventView.Live l) {
		float mid = d.width() / 2F;
		if (!l.started()) {
			d.centeredShadowed(Component.translatable("event.lockout.rollercoaster.wait"), mid, d.height() * 0.68F, 1.1F, Style.WARM);
			return;
		}
		if (!riding()) return;
		int speed = (int) Math.round(v * 72);
		float y = d.height() - 78;
		d.rect(mid - 74, y, 148, 24, 0xB0101217);
		d.rect(mid - 74, y + 22, 148 * Math.clamp((float) v / 1.45F, 0, 1), 2, Style.mix(Style.GOLD, Style.BAD, Math.clamp((float) v - 0.6F, 0, 1)));
		d.text(Component.translatable("event.lockout.rollercoaster.speed", speed), mid - 66, y + 7, 1.1F, Style.WARM);
		d.right(Component.translatable("event.lockout.rollercoaster.rings", count), mid + 66, y + 7, 1.1F, Style.GOLD);
		if (EventView.now() - l.begin() < 130) d.centeredShadowed(Component.translatable("event.lockout.rollercoaster.steer", Minecraft.getInstance().options.keyLeft.getTranslatedKeyMessage(), Minecraft.getInstance().options.keyRight.getTranslatedKeyMessage()), mid, y - 14, 1, Style.WARM);
		float age = (Util.getMillis() - ringAt) / 1000F;
		if (ringHit && age < 1.1F && !gift.isEmpty()) {
			float up = Style.easeOut(age / 1.1F);
			d.item(gift, mid, d.height() * 0.42F - up * 26, 22 * Style.easeBack(Math.min(1, age * 5)));
			if (streak > 1) d.centeredShadowed(Component.translatable("event.lockout.rollercoaster.streak", streak), mid, d.height() * 0.42F - up * 26 + 14, 1.1F, Style.alpha(Style.GOLD, Math.min(1, (1.1F - age) * 3)));
		}
	}
}
