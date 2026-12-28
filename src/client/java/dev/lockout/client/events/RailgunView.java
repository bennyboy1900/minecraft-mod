package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.Orbit;
import dev.lockout.client.render.Strike;
import dev.lockout.client.ui.Draw;
import dev.lockout.events.OrbitMap;
import dev.lockout.events.Railgun;
import dev.lockout.events.Strikes;
import dev.lockout.game.Marks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.zip.InflaterInputStream;

/** The orbital railgun: its scope, the film that the shooter sees and what happens to the place for everybody. */
public final class RailgunView {
	/** @param roof blocks of free sight above the target */
	private record Film(int id, float start, Vec3 at, Vec3 eye, float yaw, float pitch, double roof) {
	}

	private static final class Hit {
		final int id;
		final Vec3 at;
		final float start;
		final boolean own;
		/** When the server said that it is there, or -1. */
		float landed = -1;
		int step;

		Hit(int id, Vec3 at, float start, boolean own) {
			this.id = id;
			this.at = at;
			this.start = start;
			this.own = own;
		}

		/** Ticks since the beam has arrived. Never gets ahead of the server. */
		float since(float now) {
			return landed >= 0 ? now - landed : Math.min(now - start - Strikes.HIT, -0.5F);
		}
	}

	static final CyberGun GUN = new CyberGun("railgun", Marks.RAILGUN, new Vector3f(-0.2F, -3.2F, -4.6F), new Vector3f(0.4F, -2.2F, 11.5F), new Vector3f(0, 2.6F, 36)) {
		@Override
		void parts(PoseStack pose, SubmitNodeCollector out, int light, Matrix4f gun, Hold h) {
			part(pose, out, light, gun, 0, false, -1);
			// It breathes, and it is dark while the station is busy.
			float ready = h.since() > Strikes.READY ? 1 : 0.18F + 0.5F * Math.clamp((h.since() - Strikes.BACK) / (Strikes.READY - Strikes.BACK), 0, 1), glow = ready * (0.86F + 0.14F * Mth.sin(h.time() * 0.16F));
			part(pose, out, light, gun, 1, true, Style.mix(0xFF0C1A10, 0xFFFFFFFF, Math.min(1, glow)));
			part(pose, out, light, new Matrix4f(gun).translate(0, 2.6F, 0).rotateZ(EventView.calm() ? 0 : h.time() * (0.04F + 0.35F * h.aim())).translate(0, -2.6F, 0), 2, false, -1);
			// The dish on its back looks for the station.
			part(pose, out, light, new Matrix4f(gun).translate(0, 7.2F, -5).rotateY(EventView.calm() ? 0 : 0.5F * Mth.sin(h.time() * 0.05F)).rotateX(-0.25F * h.aim()), 3, false, -1);
		}

		@Override
		float aim(Player p) {
			return p == Minecraft.getInstance().player ? aim : 0;
		}

		@Override
		float heat(Player p) {
			return 0;
		}

		@Override
		boolean hidden() {
			return scoped();
		}
	};
	private static final List<Hit> HITS = new ArrayList<>();
	private static final float THROUGH = 0.55F, NEAR = 0.62F;
	private static Film film;
	private static float aim, lost = -1000, shot = -1000;
	private static BlockPos target;
	private static int filmStep;

	private RailgunView() {
	}

	static void clear() {
		HITS.clear();
		film = null;
		aim = 0;
		shot = lost = -1000;
		target = null;
		Orbit.close();
		Strike.close();
	}

	static boolean any() {
		return film != null || !HITS.isEmpty() || GUN.holds(Minecraft.getInstance().player);
	}

	/** The camera is on its way. */
	public static boolean filming() {
		return film != null && EventView.now() - film.start < Orbit.END;
	}

	private static boolean ready(LocalPlayer p) {
		return GUN.holds(p) && p.isAlive() && !p.isSpectator() && EventView.active("railgun") && !filming();
	}

	public static boolean scoped() {
		LocalPlayer p = Minecraft.getInstance().player;
		return aim > THROUGH && ready(p) && Minecraft.getInstance().options.getCameraType().isFirstPerson() && !CameraRig.onStage();
	}

	private static float loaded() {
		return Math.clamp((EventView.now() - shot) / Strikes.READY, 0, 1);
	}

	// ------------------------------------------------------------------ shooting

	static void trigger(LocalPlayer p) {
		if (!ready(p)) return;
		if (loaded() < 1 || aim < THROUGH || target == null) {
			HardwareView.play(p, "gear.tick", 0.5F, 0.8F);
			if (aim >= THROUGH && target == null) lost = EventView.now();
			return;
		}
		ClientMatch.send("event", Railgun.aim(p.getYRot(), p.getXRot()), 0);
	}

	static boolean accept(String what, CompoundTag tag, float now) {
		Minecraft client = Minecraft.getInstance();
		switch (what) {
			case "rail_map" -> Util.backgroundExecutor().execute(() -> {
				int[] land = paint(client.level, tag);
				if (land != null) client.execute(() -> Orbit.map(land, tag.getIntOr("x", 0), tag.getIntOr("z", 0), tag.getIntOr("kind", 0)));
			});
			case "rail_fire" -> {
				Vec3 at = EventView.point(tag).add(0.5, 1, 0.5);
				boolean own = client.player != null && tag.getIntOr("entity", -1) == client.player.getId();
				if (client.level.getEntity(tag.getIntOr("entity", -1)) instanceof Player p) GUN.shot(p);
				HITS.add(new Hit(tag.getIntOr("strike", 0), at, now, own));
				if (!own) return true;
				shot = now;
				filmStep = 0;
				var above = client.level.clip(new ClipContext(at.add(0, 0.1, 0), at.add(0, 300, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player));
				double roof = above.getType() == HitResult.Type.MISS ? 300 : above.getLocation().y - at.y;
				film = new Film(tag.getIntOr("strike", 0), now, at, start(client.player), client.player.getYRot(), client.player.getXRot(), roof);
				HardwareView.play(client.player, "rail.fire", 1, 1);
			}
			case "rail_hit" -> {
				for (Hit h : HITS) if (h.id == tag.getIntOr("strike", 0)) h.landed = now;
			}
			case "rail_lost" -> lost = now;
			default -> {
				return false;
			}
		}
		return true;
	}

	/** A little in front of the face, otherwise one flies through the inside of the own head. */
	private static Vec3 start(LocalPlayer p) {
		Vec3 eye = p.getEyePosition(1), front = eye.add(p.getViewVector(1).scale(0.7));
		return p.level().clip(new ClipContext(eye, front, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS ? front : eye;
	}

	// ------------------------------------------------------------------ the map

	/** Every biome in the colours it has in this game, so other packs are right as well. */
	private static int[] paint(ClientLevel level, CompoundTag tag) {
		int size = OrbitMap.SIZE, all = size * size;
		byte[] land = new byte[all * 2];
		try (var in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(tag.getByteArray("land").orElse(new byte[0]))))) {
			in.readFully(land);
		} catch (IOException e) {
			Lockout.LOGGER.warn("The map from space is broken", e);
			return null;
		}
		if (level == null) return null;
		for (int o = 1; o < land.length; o++) land[o] += land[o - 1];
		String[] names = tag.getStringOr("biomes", "").split(" ");
		int kind = tag.getIntOr("kind", 0);
		int[] ground = new int[names.length], water = new int[names.length];
		var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
		for (int i = 0; i < names.length; i++) {
			Biome biome = biomes.getValue(Identifier.parse(names[i]));
			String name = names[i].substring(names[i].indexOf(':') + 1);
			ground[i] = biome == null ? 0x74964A : ground(name, biome, kind);
			water[i] = biome == null ? 0x3F76E4 : name.contains("frozen") ? 0xBFD4EE : biome.getWaterColor();
		}
		int[] out = new int[all];
		for (int o = 0; o < all; o++) {
			int b = Math.min(names.length - 1, land[o] & 255), high = land[all + o] & 255, y = (high - 128) * 2;
			int c;
			if (kind != 0) {
				// These have no heights in their noise. Lava and nothing are where the waves of the biome say so.
				double wave = sea(OrbitMap.place(o % size, o / size) + tag.getIntOr("x", 0), OrbitMap.place(o / size, o % size) + tag.getIntOr("z", 0));
				boolean gap = kind == 1 ? wave < -0.12 : names[b].endsWith("the_end") || names[b].endsWith("small_end_islands") ? wave < 0.55 : wave < -0.5;
				c = ground[b];
				high = gap ? 128 + 20 : 128 + 34 + (int) ((wave + 0.12) * 60);
			} else if (y < 63) c = water[b];
			else {
				c = ground[b];
				// Bare rock high up, and snow on top of it
				if (y > 118) c = Style.mix(c, 0x8C8C90, Math.min(1, (y - 118) / 26F) * 0.85F);
				if (y > 150) c = Style.mix(c, 0xF2F6FB, Math.min(1, (y - 150) / 16F));
			}
			out[o] = high << 24 | c & 0xFFFFFF;
		}
		return out;
	}

	private static double sea(double x, double z) {
		double sum = 0, much = 0.34;
		for (double size = 5200; size > 60; size /= 2.3) {
			sum += much * soft(x / size + size, z / size - size);
			much *= 0.8;
			double turned = x * 0.8 - z * 0.6;
			z = x * 0.6 + z * 0.8;
			x = turned;
		}
		return sum;
	}

	private static double soft(double x, double z) {
		int i = Mth.floor(x), j = Mth.floor(z);
		double u = Mth.smoothstep((float) (x - i)), v = Mth.smoothstep((float) (z - j));
		return Mth.lerp2(u, v, dot(i, j), dot(i + 1, j), dot(i, j + 1), dot(i + 1, j + 1));
	}

	/** Always the same number from -1 to 1 for the same place. */
	private static double dot(int i, int j) {
		long h = (i * 0x9E3779B97F4A7C15L ^ j * 0xC2B2AE3D27D4EB4FL) * 0x165667B19E3779F9L;
		return ((h ^ h >>> 29) & 0xFFFF) / 32767.5 - 1;
	}

	private static int ground(String name, Biome biome, int kind) {
		if (kind == 1) return name.contains("crimson") ? 0x6E1A1E : name.contains("warped") ? 0x20504E : name.contains("soul") ? 0x4E4036 : name.contains("basalt") ? 0x3E3C44 : 0x5C2826;
		if (kind == 2) return 0xDDDFA5;
		if (name.contains("badlands")) return 0xC2683A;
		if (name.contains("desert") || name.contains("beach") && !name.contains("snowy")) return 0xE0D2A0;
		if (name.contains("frozen") || name.contains("snowy") || name.contains("ice") || name.contains("grove") && !name.contains("mangrove") || name.contains("jagged")) return 0xF0F5FB;
		if (name.contains("stony") || name.contains("windswept_gravelly")) return 0x8A8A8C;
		if (name.contains("mushroom")) return 0x8B7480;
		if (name.contains("cherry")) return 0xE3A9C6;
		if (name.contains("pale")) return 0x9AA098;
		int grass = biome.getGrassColor(0, 0), leaves = biome.getFoliageColor();
		// From above one sees leaves, and the shadow between them.
		if (name.contains("jungle") || name.contains("dark_forest") || name.contains("mangrove")) return Style.mix(0x000000, leaves, 0.62F) & 0xFFFFFF;
		if (name.contains("forest") || name.contains("taiga") || name.contains("swamp")) return Style.mix(0x000000, leaves, 0.72F) & 0xFFFFFF;
		return Style.mix(0x000000, grass, 0.88F) & 0xFFFFFF;
	}

	// ------------------------------------------------------------------ every tick

	static void tick(ClientLevel level) {
		Minecraft client = Minecraft.getInstance();
		float now = EventView.now();
		if (film != null && (client.player == null || !client.player.isAlive() || now - film.start > Orbit.END + 20 || now < film.start - 5)) film = null;
		HITS.removeIf(h -> now < h.start - 5 || h.landed < 0 && now - h.start > Strikes.HIT + 60 || h.landed >= 0 && now - h.landed > 200);
		boolean away = filming();
		if (away) {
			float t = now - film.start;
			filmStep = cues(client, t, filmStep, null, FILM);
		}
		for (Hit h : HITS) {
			// Those who watch the film hear nothing from down there.
			if (away) {
				h.step = passed(h.since(now), PLACE);
				continue;
			}
			h.step = cues(client, h.since(now), h.step, h.at, PLACE);
			double far = client.player == null ? 1000 : client.player.position().distanceTo(h.at);
			float t = h.since(now), near = (float) Math.clamp(1.3 - far / 110, 0, 1);
			if (t > -30 && t < 0) EventCamera.shake(0.22F * near * (1 + t / 30));
			if (t >= 0 && t < 40) EventCamera.shake((t < 4 ? 1.7F : 0.75F) * near);
			if (t >= 0 && t < 3) EventCamera.kick(3 * near * (h.id % 2 == 0 ? 1 : -1));
		}
		if (HITS.isEmpty() && film == null && !GUN.holds(client.player)) {
			Orbit.close();
			Strike.close();
		}
	}

	/** A sound at a time. @param loud before the distance is counted */
	private record Cue(float at, String sound, float loud, float pitch) {
	}

	private static final List<Cue> FILM = List.of(new Cue(3, "rail.fly", 1, 1), new Cue(Orbit.RISE - 1, "rail.rise", 1, 1), new Cue(80, "rail.space", 1, 1), new Cue(Orbit.LOAD, "rail.load", 1, 1), new Cue(Orbit.FIRE - 1, "rail.shoot", 1, 1));
	private static final List<Cue> PLACE = List.of(new Cue(-Strikes.HIT + 4, "rail.alarm", 0.9F, 1), new Cue(-69, "rail.gather", 1, 1), new Cue(-12, "rail.suck", 1, 1), new Cue(-0.4F, "rail.hit", 1.6F, 1), new Cue(1, "rail.beam", 1.2F, 1), new Cue(44, "rail.end", 1, 1));

	private static int passed(float t, List<Cue> cues) {
		int i = 0;
		while (i < cues.size() && t >= cues.get(i).at) i++;
		return i;
	}

	private static int cues(Minecraft client, float t, int step, Vec3 at, List<Cue> cues) {
		int now = passed(t, cues);
		for (int i = step; i < now; i++) {
			Cue c = cues.get(i);
			if (t - c.at > 8 || client.player == null) continue;
			Vec3 ear = client.gameRenderer.mainCamera().position(), from = ear;
			float loud = c.loud;
			if (at != null) {
				// One hears it from far away, and from the right side.
				Vec3 way = at.subtract(ear);
				loud *= (float) Math.clamp(1.35 - way.length() / 260, 0.12, 1);
				from = way.length() > 10 ? ear.add(way.normalize().scale(10)) : at;
			}
			client.level.playLocalSound(from.x, from.y, from.z, HardwareView.sound(c.sound), net.minecraft.sounds.SoundSource.PLAYERS, loud * 1.6F, c.pitch, false);
		}
		return Math.max(now, Math.min(step, cues.size()));
	}

	// ------------------------------------------------------------------ camera

	static void frame(float seconds) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer p = client.player;
		boolean wants = ready(p) && client.options.keyUse.isDown() && client.gui.screen() == null && EventView.now() - shot > Orbit.END;
		boolean before = aim > THROUGH;
		aim = Mth.approach(aim, wants ? 1 : 0, seconds / (wants ? 0.22F : 0.13F));
		if (aim > THROUGH != before && p != null && ready(p)) HardwareView.play(p, before ? "rail.scope_off" : "rail.scope_on", 0.7F, 1);
		target = scoped() ? look(p) : null;
	}

	private static BlockPos look(LocalPlayer p) {
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Vec3 eye = p.getEyePosition(partial), look = p.getViewVector(partial);
		BlockHitResult hit = p.level().clip(new ClipContext(eye, eye.add(look.scale(Railgun.RANGE)), ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, p));
		return hit.getType() == HitResult.Type.MISS || p.level().getBlockState(hit.getBlockPos()).is(net.minecraft.world.level.block.Blocks.VOID_AIR) ? null : hit.getBlockPos();
	}

	static float zoom() {
		if (aim <= 0 || !GUN.holds(Minecraft.getInstance().player) || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return 1;
		return Mth.lerp(Style.easeInOut(aim), 1, NEAR);
	}

	public static float mouse() {
		return filming() ? 0 : scoped() ? 0.7F : 1;
	}

	static boolean locked() {
		return filming();
	}

	/** First to the place, then up. As soon as the picture from space hides the world, the camera may stay where it is. */
	static CameraRig.Shot shot(LocalPlayer player) {
		if (!filming() || player == null) return null;
		float t = EventView.now() - film.start;
		float usual = Minecraft.getInstance().options.fov().get();
		if (t < Orbit.RISE) {
			float k = Style.easeInOut(Math.clamp(t / (Orbit.RISE - 1), 0, 1)), turn = Style.easeInOut(Math.clamp((t - 5) / (Orbit.RISE - 5), 0, 1));
			Vec3 to = film.at.add(0, Math.min(14, Math.max(1.5, film.roof - 0.5)), 0);
			return new CameraRig.Shot(film.eye.lerp(to, k), Mth.rotLerp(turn, film.yaw, 180), Mth.lerp(turn, film.pitch, 90), Mth.lerp(k, usual, Orbit.fov()));
		}
		double high = Math.min(Orbit.height(t), 420);
		return new CameraRig.Shot(film.at.add(0, high, 0), 180, 90, Orbit.fov());
	}

	// ------------------------------------------------------------------ the picture

	/** After the world has been drawn and before anything is laid over it. */
	public static void picture(Matrix4f projection, Matrix4f lens, Matrix4f view, Vec3 camera) {
		if (film == null && HITS.isEmpty() && aim <= 0 || !ClientMatch.present || !ClientMatch.isEvents()) return;
		Minecraft client = Minecraft.getInstance();
		var main = client.gameRenderer.mainRenderTarget();
		float now = EventView.now();
		boolean calm = EventView.calm();
		if (filming()) {
			float day = client.level.dimension() == net.minecraft.world.level.Level.OVERWORLD ? Math.clamp(client.gameRenderer.mainCamera().attributeProbe().getValue(net.minecraft.world.attribute.EnvironmentAttributes.SKY_LIGHT_FACTOR, 1), 0.1F, 1) : 0.6F;
			Orbit.draw(main, now - film.start, film.at.x, film.at.z, day, film.roof, calm);
			return;
		}
		List<Strike.Place> places = new ArrayList<>();
		for (Hit h : HITS) {
			float t = h.since(now), since = now - h.start;
			double far = camera.distanceTo(h.at);
			if (far > 420 || t > 190) continue;
			float seen = (float) Math.clamp((420 - far) / 120, 0, 1), dark;
			if (t < 0) {
				// The others see it coming for a long time. The shooter comes back from space and has to get used to it.
				float slow = h.own ? 0.10F : 0.52F * Style.easeInOut(Math.clamp(since / 130, 0, 1));
				dark = Mth.lerp(Style.easeInOut(Math.clamp((t + (h.own ? 66 : 72)) / 50, 0, 1)), slow, 0.97F);
			} else dark = 0.95F * (1 - Style.easeInOut(Math.clamp((t - 34) / 50, 0, 1)));
			dark *= (float) Math.clamp((330 - far) / 150, 0, 1);
			places.add(new Strike.Place(h.at, dark, t / 20, since / 20, Strikes.CRATER, calm ? seen * 0.7F : seen));
		}
		places.sort(Comparator.comparingDouble(p -> p.at().distanceToSqr(camera) * (p.since() > 3 ? 100 : 1)));
		boolean scope = scoped();
		if (places.isEmpty() && !scope) return;
		Strike.draw(main, projection, lens, view, camera, places, scope ? new Strike.Scope(target == null ? null : Vec3.atCenterOf(target), Math.clamp((aim - THROUGH) / (1 - THROUGH), 0, 1), Strikes.REACH, loaded()) : null, now / 20 % 1000);
	}

	/** Words in the scope, and the white moment between space and the own eyes. */
	public static void scope(Draw d) {
		float now = EventView.now(), w = d.width(), h = d.height();
		if (film != null) {
			float back = now - film.start - Orbit.END;
			if (back >= 0 && back < 14) d.rect(0, 0, w, h, Style.alpha(0xFFCCFFDB, (1 - back / 14) * (EventView.calm() ? 0.5F : 1)));
		}
		if (!scoped() || aim < 0.9F) return;
		boolean good = target != null;
		int green = good ? 0xFFB8FFC0 : 0xFFFFB0A0, dim = Style.alpha(green, 0.75F);
		float y = h * 0.055F + 10, right = w - h * 0.055F - 12;
		// The events have the corner on the left.
		d.centeredShadowed(Component.translatable("event.lockout.railgun.scope"), w / 2, y, 1, green);
		d.centeredShadowed(Component.literal("SAT-07"), w / 2, y + 11, 0.8F, dim);
		if (now % 20 < 13) d.rect(w / 2 + 16, y + 12, 4, 4, good ? 0xFF6CFF7C : 0xFFFF5A48);
		LocalPlayer p = Minecraft.getInstance().player;
		if (good) {
			d.right(Component.literal((int) Math.round(Vec3.atCenterOf(target).distanceTo(p.getEyePosition())) + " m"), right, y, 1, green);
			d.right(Component.literal(target.getX() + " / " + target.getY() + " / " + target.getZ()), right, y + 11, 0.8F, dim);
		}
		float loaded = loaded();
		Component state = !good ? Component.translatable("event.lockout.railgun.far") : loaded < 1 ? Component.translatable("event.lockout.railgun.wait") : Component.translatable("event.lockout.railgun.ready");
		d.centeredShadowed(state, w / 2, h * 0.5F + h * 0.17F, 1, now - lost < 12 ? 0xFFFF5A48 : green);
		if (loaded < 1) {
			d.rect(w / 2 - 40, h * 0.67F + 12, 80, 2, 0x80000000);
			d.rect(w / 2 - 40, h * 0.67F + 12, 80 * loaded, 2, green);
		}
	}

	static void hints(List<EventKeys.Hint> list) {
		if (!GUN.holds(Minecraft.getInstance().player)) return;
		var o = Minecraft.getInstance().options;
		list.add(new EventKeys.Hint(o.keyUse, "rail_aim"));
		list.add(new EventKeys.Hint(o.keyAttack, "rail_fire"));
	}

	/** Next to the hotbar: how long until the station can shoot again. */
	static boolean draw(Draw d, EventView.Live l) {
		if (!l.id().equals("railgun")) return false;
		LocalPlayer p = Minecraft.getInstance().player;
		if (CameraRig.onStage() || !GUN.holds(p) || filming()) return true;
		float x = d.width() / 2F + 97, y = d.height() - 9, loaded = loaded();
		for (int i = 0; i < 8; i++) {
			float full = Math.clamp(loaded * 8 - i, 0, 1);
			d.rect(x + i * 5, y - 6, 4, 7, 0x90000000);
			if (full > 0) d.rect(x + i * 5, y + 1 - 7 * full, 4, 7 * full, loaded >= 1 ? 0xFF6CFF7C : 0xFF2E8C46);
		}
		return true;
	}
}
