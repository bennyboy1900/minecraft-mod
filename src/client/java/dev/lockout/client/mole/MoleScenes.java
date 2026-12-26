package dev.lockout.client.mole;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.Sounds;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.Puppets;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.mole.Town;
import dev.lockout.quiz.Tags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/** The moments everybody remembers: four ways to die, the trapdoor under the table, a role, and who has won. */
final class MoleScenes {
	/** One crime. The victim stands at a point, the mole comes from behind. */
	static final class Kill {
		final String style;
		final Vec3 at, ahead, side;
		final float yaw, from;
		final int killer, victim, as, ticks;
		int told = -1;

		Kill(CompoundTag tag) {
			style = tag.getStringOr("style", "pickaxe");
			at = Tags.vec(tag, "at");
			yaw = tag.getFloatOr("yaw", 0);
			double r = Math.toRadians(yaw);
			ahead = new Vec3(-Math.sin(r), 0, Math.cos(r));
			Vec3 left = new Vec3(ahead.z, 0, -ahead.x);
			side = room(left) >= room(left.scale(-1)) ? left : left.scale(-1);
			killer = tag.getIntOr("killer", -1);
			victim = tag.getIntOr("victim", -1);
			as = tag.getIntOr("as", killer);
			ticks = tag.getIntOr("ticks", 46);
			from = MoleView.now();
		}

		/** How well the scene can be seen from there: posts and walls in between count against it. */
		private double room(Vec3 to) {
			double sum = 0;
			for (int i = -1; i <= 1; i++) for (double h : new double[] {0.4, 1.6}) {
				Vec3 middle = at.add(0, h, 0).add(ahead.scale(i * 0.6));
				sum += MoleCamera.free(middle, middle.add(to.scale(3.7)).add(ahead.scale(1.1)).add(0, 0.4, 0)).distanceTo(middle);
			}
			return sum;
		}

		float age() {
			return MoleView.now() - from;
		}

		boolean mine() {
			int me = MoleView.data().getIntOr("me", -2);
			return me == killer || me == victim;
		}

		CameraRig.Goal camera(boolean calm) {
			float t = age();
			Vec3 middle = at.add(0, 1, 0);
			double turn = calm ? 0 : t * 0.013;
			Vec3 from = side.scale(Math.cos(turn) * 3.7).add(ahead.scale(1.1 - Math.sin(turn) * 3)).add(0, 0.75, 0);
			Vec3 look = middle;
			if (style.equals("dynamite") && t > 27) {
				look = middle.add(0, Math.sin(Math.clamp((t - 28) / 16, 0, 1) * Math.PI) * 1.8, 0);
				from = from.scale(1.25);
			} else if (style.equals("cart") && t > 15) look = middle.add(0, Math.sin(Math.clamp((t - 16) / 20, 0, 1) * Math.PI) * 1.5, 0);
			else if (style.equals("ground") && t > 20) look = middle.add(0, -Math.min(0.8, (t - 20) * 0.05), 0);
			// Two blows shake the picture.
			double shake = calm ? 0 : jolt(t) * 0.09;
			Vec3 wish = MoleCamera.free(middle, middle.add(from)).add(Math.sin(t * 9) * shake, Math.cos(t * 7) * shake, 0);
			return new CameraRig.Goal(wish, look, 58 - (calm ? 0 : Math.min(8, t * 0.18F)), 0);
		}

		private double jolt(float t) {
			double s = 0;
			for (float hit : switch (style) {
				case "pickaxe" -> new float[] {12, 24};
				case "ground" -> new float[] {12, 34};
				case "dynamite" -> new float[] {28};
				default -> new float[] {16, 36};
			}) if (t >= hit) s = Math.max(s, 1 - (t - hit) / 9);
			return s;
		}
	}

	private record Dirt(Vec3 at, float yaw, int who, float from) {
	}

	private record Smoke(Vec3 at, float until) {
	}

	private record Bolt(Vec3 from, Vec3 to, float at, boolean good) {
	}

	private static final List<Kill> KILLS = new ArrayList<>();
	private static final List<Dirt> GRAVES = new ArrayList<>();
	private static final List<Smoke> CLOUDS = new ArrayList<>();
	private static final List<Bolt> SHOTS = new ArrayList<>();
	private static final Dolls.Pose POSE = new Dolls.Pose();
	private static Entity cart;
	private static float diedAt = -1000;
	private static String told = "";

	private MoleScenes() {
	}

	static void clear() {
		KILLS.clear();
		GRAVES.clear();
		CLOUDS.clear();
		SHOTS.clear();
		Dolls.clear();
		cart = null;
		diedAt = -1000;
		told = "";
	}

	/** The scene this player has a part in. */
	static Kill own() {
		for (Kill k : KILLS) if (k.mine() && k.age() < k.ticks) return k;
		return null;
	}

	static boolean busy() {
		return own() != null;
	}

	/** Somebody a double stands in for the whole time. */
	static boolean stands(int index) {
		return MoleView.phase().equals("over") || MoleView.meeting().getStringOr("phase", "").equals("verdict") && MoleView.meeting().getIntOr("out", -1) == index;
	}

	static CompoundTag body(int who) {
		for (CompoundTag b : Tags.compounds(MoleView.data(), "bodies")) if (b.getIntOr("who", -1) == who) return b;
		return null;
	}

	private static Vec3 lies(CompoundTag body) {
		Vec3 at = Tags.vec(body, "at");
		return Town.vec(at.x, at.y, at.z);
	}

	static boolean aims(int who) {
		CompoundTag b = body(who);
		if (b == null) return false;
		var me = Minecraft.getInstance().player;
		Vec3 way = lies(b).add(0, 0.25, 0).subtract(me.getEyePosition());
		double along = way.dot(me.getViewVector(1));
		return along > 0 && along < 5 && way.subtract(me.getViewVector(1).scale(along)).length() < 1.1;
	}

	static void accept(String what, CompoundTag tag) {
		float now = MoleView.now();
		switch (what) {
			case "kill" -> {
				Kill k = new Kill(tag);
				KILLS.add(k);
				MoleView.stage(k.victim, k.ticks + 4);
				MoleView.stage(k.killer, k.ticks);
				if (k.killer != k.as && !k.mine()) MoleView.stage(k.as, 0);
				if (!k.mine()) return;
				Tablet.clear();
				if (k.victim == MoleView.data().getIntOr("me", -2)) diedAt = now + k.ticks - 12;
			}
			case "died" -> diedAt = now;
			case "bury" -> GRAVES.add(new Dirt(Tags.vec(tag, "at"), tag.getFloatOr("yaw", 0), tag.getIntOr("who", -1), now));
			case "smoke" -> CLOUDS.add(new Smoke(Tags.vec(tag, "at"), now + tag.getIntOr("ticks", 100)));
			case "shot" -> {
				SHOTS.add(new Bolt(Tags.vec(tag, "from"), Tags.vec(tag, "to"), now, tag.getBooleanOr("good", false)));
				if (tag.getBooleanOr("good", false)) spray(ParticleTypes.CRIT, Tags.vec(tag, "to"), 24, 0.3, 0.5);
			}
			case "meeting" -> {
				KILLS.clear();
				CLOUDS.clear();
				Tablet.clear();
				UiSounds.play(tag.getIntOr("victim", -1) < 0 ? Sounds.MOLE_BELL : Sounds.MOLE_BODY, 1, 1);
			}
			case "finale" -> UiSounds.play(Sounds.MOLE_FINALE, 1, 1);
			case "lift" -> UiSounds.play(Sounds.MOLE_FIXED, 0.7F, 1);
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ what happens on a certain tick

	/** Sounds that belong to a moment play once, however the snapshots arrive. */
	private static void once(String id, Runnable what) {
		if (told.contains("|" + id + "|")) return;
		told += "|" + id + "|";
		what.run();
	}

	static void tick() {
		if (!MoleView.active()) return;
		String phase = MoleView.phase();
		float age = MoleView.age();
		if (phase.equals("intro")) {
			if (age < 20) once("start", () -> UiSounds.play(Sounds.MOLE_START, 1, 0.9F));
			if (age >= MoleCamera.FLIGHT) once("role", () -> UiSounds.play(MoleView.mole() ? Sounds.MOLE_REVEAL_MOLE : Sounds.MOLE_REVEAL_CREW, 1, 1));
		} else if (phase.equals("over")) once("end", () -> UiSounds.play(won() ? Sounds.MOLE_WIN : Sounds.MOLE_LOSE, 1, 1));
		else told = told.replace("|start|", "").replace("|role|", "").replace("|end|", "");
		CompoundTag m = MoleView.meeting();
		if (!m.isEmpty()) {
			String part = m.getStringOr("phase", ""), id = part + m.getIntOr("since", 0);
			if (part.equals("count")) once(id, () -> UiSounds.play(Sounds.MOLE_BALLOTS, 1, 1));
			if (part.equals("verdict") && m.getIntOr("out", -1) >= 0 && MoleView.since(m, "since") >= 64) once(id, () -> UiSounds.play(Sounds.MOLE_FALL, 1, 1));
		} else if (told.length() > 200) told = "";
		KILLS.removeIf(k -> {
			int now = (int) k.age();
			for (int t = k.told + 1; t <= Math.min(now, k.ticks); t++) beat(k, t);
			k.told = now;
			return now > k.ticks + 2;
		});
		GRAVES.removeIf(g -> MoleView.now() - g.from > 40);
		SHOTS.removeIf(s -> MoleView.now() - s.at > 12);
		CLOUDS.removeIf(c -> {
			RandomSource r = Minecraft.getInstance().level.getRandom();
			for (int i = 0; i < 9; i++) {
				double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * 5;
				add(r.nextBoolean() ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.LARGE_SMOKE, c.at.add(Math.sin(a) * d, r.nextDouble() * 2, Math.cos(a) * d), new Vec3(0, 0.01, 0));
			}
			return MoleView.now() > c.until;
		});
		for (Dirt g : GRAVES) if (MoleView.now() - g.from < 26) spray(dirt(Blocks.DIRT), Town.vec(g.at.x, g.at.y + 0.3, g.at.z), 5, 0.6, 0.12);
		if (phase.equals("over") && !MoleView.calm() && (int) age % 9 == 0 && won()) {
			RandomSource r = Minecraft.getInstance().level.getRandom();
			spray(ParticleTypes.FIREWORK, Town.vec(r.nextInt(13) - 6, 5 + r.nextInt(3), 2 + r.nextInt(4)), 22, 0.1, 0.22);
		}
	}

	private static BlockParticleOption dirt(Block block) {
		return new BlockParticleOption(ParticleTypes.BLOCK, block.defaultBlockState());
	}

	private static void add(ParticleOptions what, Vec3 at, Vec3 speed) {
		Minecraft.getInstance().level.addParticle(what, at.x, at.y, at.z, speed.x, speed.y, speed.z);
	}

	private static void spray(ParticleOptions what, Vec3 at, int count, double wide, double fast) {
		RandomSource r = Minecraft.getInstance().level.getRandom();
		for (int i = 0; i < count; i++) add(what, at.add(r.nextGaussian() * wide * 0.5, r.nextGaussian() * wide * 0.5, r.nextGaussian() * wide * 0.5), new Vec3(r.nextGaussian() * fast, Math.abs(r.nextGaussian()) * fast, r.nextGaussian() * fast));
	}

	private static void beat(Kill k, int t) {
		Vec3 chest = k.at.add(0, 1.1, 0);
		float loud = k.mine() ? 1.2F : 0.8F;
		switch (k.style) {
			case "pickaxe" -> {
				if (t == 3) UiSounds.playAt(SoundEvents.ARMOR_EQUIP_LEATHER.value(), k.at, 0.7F, loud);
				if (t == 9 || t == 21) UiSounds.playAt(SoundEvents.PLAYER_ATTACK_SWEEP, k.at, 0.7F, loud);
				if (t == 12 || t == 24) {
					UiSounds.playAt(SoundEvents.PLAYER_ATTACK_CRIT, k.at, t == 12 ? 0.9F : 0.7F, loud);
					UiSounds.playAt(SoundEvents.PLAYER_HURT, k.at, t == 12 ? 1.1F : 0.8F, loud);
					spray(ParticleTypes.CRIT, chest, 16, 0.4, 0.4);
					spray(ParticleTypes.DAMAGE_INDICATOR, chest, 4, 0.4, 0.2);
				}
				if (t == 36) thud(k, loud);
			}
			case "ground" -> {
				if (t % 3 == 0 && t < 40) {
					spray(dirt(Blocks.ROOTED_DIRT), k.at.add(0, 0.15, 0), 14, 1, 0.1);
					UiSounds.playAt(SoundEvents.COMPOSTER_FILL_SUCCESS, k.at, 0.6F + t * 0.01F, loud * 0.7F);
				}
				if (t == 12) UiSounds.playAt(SoundEvents.PLAYER_HURT, k.at, 0.9F, loud);
				if (t == 34) {
					UiSounds.playAt(SoundEvents.WARDEN_DIG, k.at, 1.5F, loud * 0.6F);
					spray(ParticleTypes.CLOUD, k.at.add(0, 0.2, 0), 12, 0.8, 0.05);
				}
			}
			case "dynamite" -> {
				if (t == 9) {
					UiSounds.playAt(SoundEvents.FLINTANDSTEEL_USE, k.at, 1, loud);
					UiSounds.playAt(SoundEvents.TNT_PRIMED, k.at, 1.2F, loud);
				}
				if (t > 9 && t < 28) spray(ParticleTypes.SMOKE, chest.subtract(k.ahead.scale(0.35)).add(0, 0.35, 0), 2, 0.1, 0.02);
				if (t == 28) {
					UiSounds.playAt(SoundEvents.GENERIC_EXPLODE.value(), k.at, 1.1F, loud * 1.4F);
					add(ParticleTypes.EXPLOSION_EMITTER, chest, Vec3.ZERO);
					spray(ParticleTypes.LARGE_SMOKE, chest, 26, 0.9, 0.1);
					spray(ParticleTypes.FLAME, chest, 20, 0.4, 0.14);
				}
				if (t == 44) thud(k, loud);
			}
			default -> {
				if (t == 2) UiSounds.playAt(SoundEvents.MINECART_RIDING, k.at, 1.4F, loud);
				if (t == 16) {
					UiSounds.playAt(SoundEvents.ANVIL_LAND, k.at, 1.2F, loud * 0.5F);
					UiSounds.playAt(SoundEvents.PLAYER_HURT, k.at, 0.8F, loud);
					spray(ParticleTypes.CRIT, chest, 24, 0.5, 0.5);
				}
				if (t > 6 && t < 28) spray(ParticleTypes.ELECTRIC_SPARK, k.at.add(k.ahead.scale((t - 16) * 1.05)).add(0, 0.1, 0), 3, 0.4, 0.2);
				if (t == 37) thud(k, loud);
			}
		}
		if (k.mine() && t == k.ticks - 12) UiSounds.play(Sounds.MOLE_KILL, 1, 0.9F);
	}

	private static void thud(Kill k, float loud) {
		UiSounds.playAt(SoundEvents.PLAYER_BIG_FALL, k.at, 0.8F, loud);
		spray(ParticleTypes.POOF, k.at.add(0, 0.1, 0), 12, 0.7, 0.05);
	}

	// ------------------------------------------------------------------ in the world

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		for (Kill k : KILLS) if (k.age() <= k.ticks + 2) kill(pose, out, camera, k);
		corpses(pose, out, camera);
		for (Dirt g : GRAVES) {
			float t = (MoleView.now() - g.from) / 30;
			Dolls.Pose p = reset();
			p.at(Town.vec(g.at.x, g.at.y - 0.7 * Style.easeInOut(t), g.at.z), g.yaw).fall = 1;
			if (t < 1) Dolls.draw(pose, out, camera, g.who, p);
		}
		for (Bolt s : SHOTS) {
			float a = 1 - (MoleView.now() - s.at) / 12;
			int color = Style.alpha(s.good ? 0xFFFFE08A : Style.BAD, Math.max(0, a));
			World3D.lights(pose, out, camera, to -> World3D.ray(to, camera, s.from.add(0, -0.3, 0), s.to, 0.09, color, color));
			World3D.flare(pose, out, camera, s.to, 0.9F * (1.4F - a), color, 0);
		}
		CompoundTag m = MoleView.meeting();
		if (m.getStringOr("phase", "").equals("verdict") && m.getIntOr("out", -1) >= 0) fall(pose, out, camera, m);
		if (MoleView.phase().equals("over")) ending(pose, out, camera);
	}

	private static Dolls.Pose reset() {
		Dolls.Pose p = POSE;
		p.pitch = p.walk = p.stride = p.swing = p.fall = 0;
		p.size = 1;
		p.crouch = p.hurt = p.sit = false;
		p.turn = null;
		p.hand = ItemStack.EMPTY;
		return p;
	}

	private static float span(float t, float from, float to) {
		return Math.clamp((t - from) / (to - from), 0, 1);
	}

	/** Around the hips instead of the feet. */
	private static void spin(Dolls.Pose p, Kill k, float degrees) {
		Vec3 axis = k.side;
		p.turn = new Quaternionf().rotateAxis((float) Math.toRadians(degrees), (float) axis.x, 0, (float) axis.z);
		var hip = p.turn.transform(new org.joml.Vector3f(0, 0.9F, 0));
		p.at = p.at.add(-hip.x, 0.9 - hip.y, -hip.z);
	}

	private static void kill(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Kill k) {
		float t = k.age();
		Dolls.Pose v = reset();
		v.at(k.at, k.yaw);
		switch (k.style) {
			case "pickaxe" -> {
				v.hurt = t > 12 && t < 18 || t > 24 && t < 31;
				v.at = k.at.add(k.ahead.scale(0.25 * span(t, 12, 15)));
				v.head = k.yaw + 60 * span(t, 14, 19) * (1 - span(t, 24, 27));
				v.pitch = 30 * span(t, 12, 14) * (1 - span(t, 15, 18));
				v.fall = span(t, 25, 36);
				Dolls.draw(pose, out, camera, k.victim, v);
				Dolls.Pose a = reset();
				a.at(k.at.subtract(k.ahead.scale(2.6 - 1.4 * Style.easeInOut(t / 9) - 0.15 * span(t, 20, 24))), k.yaw);
				a.hand = Panel.stack("iron_pickaxe");
				a.crouch = t < 9 || t > 40;
				a.walk = t * 0.9F;
				a.stride = t < 9 ? 0.5F : 0;
				a.swing = t < 8 ? 0 : t < 16 ? span(t, 8, 16) : t < 20 ? 0 : span(t, 20, 28);
				a.pitch = 25 * span(t, 28, 36);
				Dolls.draw(pose, out, camera, k.as, a);
			}
			case "ground" -> {
				float down = Style.easeInOut(span(t, 20, 36));
				v.at = k.at.add(Math.sin(t * 2.2) * 0.04 * span(t, 8, 12), -2 * down, Math.cos(t * 1.9) * 0.04 * span(t, 8, 12));
				v.head = k.yaw + (float) Math.sin(t * 0.8) * 50 * span(t, 6, 10);
				v.pitch = 45 * span(t, 9, 13) - 80 * span(t, 22, 28);
				v.hurt = t > 12 && t < 17;
				v.swing = t > 20 ? t * 0.22F % 1 : 0;
				if (down < 1) Dolls.draw(pose, out, camera, k.victim, v);
				Dolls.Pose a = reset();
				float up = Style.easeBack(span(t, 8, 15)) * (1 - down);
				a.at(k.at.subtract(k.ahead.scale(0.75)).add(0, -2 + 1.05 * up, 0), k.yaw);
				a.swing = t > 12 ? 0.35F + 0.1F * Mth.sin(t) : 0;
				if (t > 8 && down < 1) Dolls.draw(pose, out, camera, k.as, a);
				float open = Style.easeOut(span(t, 0, 10)) * (1 - span(t, 38, 46));
				hole(pose, out, camera, k.at.subtract(k.ahead.scale(0.3)), 1.25F * open);
			}
			case "dynamite" -> {
				float air = span(t, 28, 44);
				v.at = k.at.add(0, Math.sin(air * Math.PI) * 3.4, 0);
				v.head = k.yaw + (t > 12 && t < 28 ? Mth.sin(t * 0.6F) * 70 : 0);
				v.hurt = t >= 28 && t < 34;
				if (air >= 1) v.fall = 1;
				else if (air > 0) spin(v, k, -450 * air);
				Dolls.draw(pose, out, camera, k.victim, v);
				if (t > 8 && t < 28) {
					Vec3 stick = k.at.add(0, 1.15, 0).subtract(k.ahead.scale(0.36));
					float blink = (int) (t * (0.2F + t * 0.02F)) % 2 == 0 ? 1 : 0;
					World3D.block(pose, out, camera, stick, "tnt", 0.34F, 0.34F, 0.34F, -k.yaw, 0);
					World3D.flare(pose, out, camera, stick.add(0, 0.25, 0), 0.24F + 0.2F * blink, 0xE0FFE9A0, 0x00FF8A2A);
				}
				if (t >= 28 && t < 34) World3D.flare(pose, out, camera, k.at.add(0, 1.1, 0), 1 + (t - 28) * 0.8F, Style.alpha(0xFFFFF0C0, 1 - (t - 28) / 6), 0x00FF7A1A);
				Dolls.Pose a = reset();
				boolean away = t > 12;
				double far = away ? 0.9 + Style.easeInOut(span(t, 12, 27)) * 4 : 2.6 - 1.7 * Style.easeInOut(t / 8);
				a.at(k.at.subtract(k.ahead.scale(far)), away && t < 29 ? k.yaw + 180 : k.yaw);
				a.crouch = !away || t > 27;
				a.walk = t * (away ? 1.7F : 0.9F);
				a.stride = t < 8 ? 0.5F : away && t < 27 ? 1 : 0;
				a.swing = span(t, 7, 12) % 1;
				if (t < 9) a.hand = Panel.stack("tnt");
				Dolls.draw(pose, out, camera, k.as, a);
			}
			default -> {
				float air = span(t, 16, 37), along = (t - 16) * 1.05F;
				v.at = k.at.add(0, Math.sin(air * Math.PI) * 2.7, 0);
				v.head = k.yaw + (t > 8 && t < 16 ? 130 * span(t, 8, 12) : 0);
				v.hurt = t >= 16 && t < 24;
				if (air >= 1) v.fall = 1;
				else if (air > 0) spin(v, k, 540 * air);
				Dolls.draw(pose, out, camera, k.victim, v);
				if (t > 1 && t < 30) {
					Vec3 at = k.at.add(k.ahead.scale(along));
					if (cart == null || cart.level() != Minecraft.getInstance().level) cart = Puppets.make(EntityTypes.MINECART);
					// Carts run along their side.
					Puppets.place(cart, at, k.yaw + 90, 0);
					Puppets.place(cart, at, k.yaw + 90, 0);
					Puppets.draw(pose, out, camera, cart, at, 1, 1, 0);
					Dolls.Pose a = reset();
					a.at(at.add(0, -0.1, 0), k.yaw);
					a.sit = true;
					a.pitch = -10;
					a.swing = 0.4F;
					a.hand = Panel.stack("iron_pickaxe");
					Dolls.draw(pose, out, camera, k.as, a);
				}
				// Rails that are only there for this one ride.
				float show = Math.min(1, t / 6) * (1 - span(t, 30, 42));
				if (show > 0) for (int i = -9; i <= 9; i++) if (Math.abs(i) < 10 * show) World3D.block(pose, out, camera, k.at.add(k.ahead.scale(i)).add(0, 0.02, 0), "iron_block", 1, 0.05F, 0.07F, -k.yaw + 90, 0);
				if (show > 0) for (int i = -9; i <= 9; i++) if (Math.abs(i) < 10 * show) World3D.block(pose, out, camera, k.at.add(k.ahead.scale(i)), "oak_planks", 0.95F, 0.05F, 0.2F, -k.yaw, 0);
			}
		}
	}

	private static void hole(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, float size) {
		if (size <= 0.02F) return;
		World3D.block(pose, out, camera, at.add(0, 0.004, 0), "black_concrete", 1.4F * size, 0.02F, 1.4F * size, 0, 0);
		for (int i = 0; i < 10; i++) {
			double a = Math.PI * 2 * i / 10;
			World3D.block(pose, out, camera, at.add(Math.sin(a) * size * 0.95, 0.06, Math.cos(a) * size * 0.95), i % 3 == 0 ? "coarse_dirt" : "rooted_dirt", 0.42F, 0.26F, 0.42F, i * 47, 12);
		}
	}

	private static void corpses(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		for (CompoundTag b : Tags.compounds(MoleView.data(), "bodies")) {
			Vec3 at = lies(b);
			if (at.distanceToSqr(camera) > 4600) continue;
			Dolls.Pose p = reset();
			p.at(at, b.getFloatOr("yaw", 0)).fall = 1;
			Dolls.draw(pose, out, camera, b.getIntOr("who", -1), p);
			World3D.ring(pose, out, camera, at.add(0, 0.02, 0), 0.2, 1.35, 0x40FF3A2A, 0);
			World3D.item(pose, out, camera, at.add(0.7, 0.04, 0.5), Panel.stack("iron_pickaxe"), 0.6F, 40);
		}
	}

	private static void fall(PoseStack pose, SubmitNodeCollector out, Vec3 camera, CompoundTag m) {
		float t = MoleView.since(m, "since");
		Vec3 at = Town.vec(Town.TABLE);
		Dolls.Pose p = reset();
		float down = Math.max(0, t - 65) / 20;
		p.at(at.add(0, -9 * down * down * 1.2, 0), 0);
		p.head = t < 40 ? Mth.sin(t * 0.16F) * 55 : 0;
		p.pitch = t > 44 && t < 65 ? 45 * span(t, 44, 50) : 0;
		if (down > 0) {
			p.pitch = -70;
			p.swing = t * 0.3F % 1;
			p.walk = t * 2;
			p.stride = 1;
		}
		if (down < 1.05F) Dolls.draw(pose, out, camera, m.getIntOr("out", -1), p);
		if (down > 0.98F && t < 104) World3D.flare(pose, out, camera, at.add(0, -8.6, 0), 1 + (t - 85) * 0.22F, Style.alpha(0xFFFFD27A, 1 - (t - 85) / 19), 0x00FF5A1A);
	}

	private static boolean won() {
		return MoleView.filmed() || MoleView.me() != null && MoleView.mole() == MoleView.data().getStringOr("winner", "").equals("mole");
	}

	/** The winners in a row before the bell, everybody else behind them, each in the mood of the evening. */
	private static void ending(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		boolean moles = MoleView.data().getStringOr("winner", "").equals("mole");
		List<MoleView.Person> first = MoleView.people().stream().filter(p -> p.mole() == moles).toList(), second = MoleView.people().stream().filter(p -> p.mole() != moles).toList();
		float t = MoleView.now();
		for (int i = 0; i < first.size(); i++) {
			Dolls.Pose p = reset();
			float beat = (t * 0.16F + i * 0.37F) % 1;
			double hop = MoleView.calm() ? 0 : Math.max(0, Math.sin(beat * Math.PI * 2)) * 0.5;
			p.at(Town.vec((i - (first.size() - 1) / 2.0) * 1.35, hop, 6.2 + (i & 1) * 0.35), 0);
			p.swing = MoleView.calm() ? 0 : beat;
			p.hand = Panel.stack(moles ? "netherite_shovel" : i % 2 == 0 ? "lantern" : "iron_pickaxe");
			Dolls.draw(pose, out, camera, first.get(i).index(), p);
		}
		for (int i = 0; i < second.size(); i++) {
			Dolls.Pose p = reset();
			p.at(Town.vec((i - (second.size() - 1) / 2.0) * 1.5, 0, 2.6), 0);
			if (moles) p.fall = 1;
			else {
				p.pitch = 40;
				p.crouch = true;
			}
			Dolls.draw(pose, out, camera, second.get(i).index(), p);
		}
	}

	// ------------------------------------------------------------------ over the picture

	private static Component t(String key, Object... args) {
		return Component.translatable("lockout.mole." + key, args);
	}

	private static void bars(Draw d, float in) {
		float h = d.height() * 0.1F * in;
		d.rect(0, 0, d.width(), h, 0xFF000000);
		d.rect(0, d.height() - h, d.width(), h + 1, 0xFF000000);
	}

	/** Letters that drop in one after the other. */
	private static void title(Draw d, Component text, float x, float y, float size, float age, int color, float alpha) {
		String s = text.getString();
		float fit = d.fit(text, size, d.width() * 0.86F), at = x - d.font.width(text) * fit / 2;
		for (int i = 0; i < s.length(); i++) {
			Component letter = Component.literal(s.substring(i, i + 1));
			float in = MoleView.calm() ? 1 : Math.clamp((age - i * 0.9F) / 7, 0, 1), w = d.font.width(letter) * fit;
			if (in > 0) d.centeredShadowed(letter, at + w / 2, y - (1 - Style.easeOut(in)) * 16, fit * (1 + 0.6F * (1 - Style.easeOut(in))), Style.alpha(color, alpha * in));
			at += w;
		}
	}

	static void overlay(Draw d) {
		String phase = MoleView.phase();
		float age = MoleView.age();
		if (phase.equals("intro")) intro(d, age);
		else if (phase.equals("over")) end(d, age);
		else if (phase.equals("meeting")) meeting(d);
		Kill k = own();
		if (k != null) {
			bars(d, Style.easeOut(k.age() / 6) * (1 - span(k.age(), k.ticks - 6, k.ticks)));
			boolean victim = k.victim == MoleView.data().getIntOr("me", -2);
			if (victim) MoleHud.vignette(d, 0xFFC02020, 0.5F * span(k.age(), 10, 26));
		}
		death(d);
	}

	private static void death(Draw d) {
		float t = MoleView.now() - diedAt;
		if (t < 0 || t > 90 || !MoleView.playing() && !MoleView.phase().equals("meeting")) return;
		float a = Math.min(1, t / 8) * (1 - span(t, 70, 90));
		d.rect(0, 0, d.width(), d.height(), Style.alpha(0xFF14060A, 0.55F * a));
		title(d, t("dead"), d.width() / 2F, d.height() * 0.36F, 2.6F, t, Style.BAD, a);
		d.centeredShadowed(t(MoleView.mole() ? "dead.mole" : "dead.crew"), d.width() / 2F, d.height() * 0.36F + 32, 0.95F, Style.alpha(Style.WARM, a * span(t, 14, 24)));
	}

	private static void intro(Draw d, float age) {
		float x = d.width() / 2F, h = d.height();
		bars(d, 1 - span(age, 226, 240));
		if (age < MoleCamera.FLIGHT) {
			if (age < 14) d.rect(0, 0, d.width(), h, Style.alpha(0xFF000000, 1 - age / 14));
			float a = 1 - span(age, 84, 98);
			title(d, t("title"), x, h * 0.3F, 3, age - 14, MoleView.PINK, a);
			d.centeredShadowed(t("title.below"), x, h * 0.3F + 34, 1.1F, Style.alpha(Style.WARM, a * span(age, 34, 46)));
			return;
		}
		MoleView.Person me = MoleView.me();
		float t = age - MoleCamera.FLIGHT, gone = 1 - span(age, MoleCamera.REVEAL + 4, MoleCamera.REVEAL + 20);
		if (me == null) {
			d.centeredShadowed(t("watching"), x, h * 0.75F, 1, Style.WARM);
			return;
		}
		boolean mole = me.mole();
		int color = mole ? MoleView.PINK : me.job().isEmpty() ? Style.GOLD : MoleView.CREW;
		if (t < 8) d.rect(0, 0, d.width(), h, Style.alpha(mole ? 0xFFFF2A6A : 0xFFFFF0C8, 0.8F * (1 - t / 8)));
		MoleHud.vignette(d, mole ? 0xFF60002A : 0xFF1A2A48, 0.75F * gone);
		d.centeredShadowed(t("role.you"), x, h * 0.14F, 1, Style.alpha(Style.MUTED, gone * span(t, 2, 8)));
		title(d, t(mole ? "role.mole" : me.job().isEmpty() ? "role.crew" : "role." + me.job()), x, h * 0.14F + 13, 3.2F, t - 4, color, gone);
		float a = gone * span(t, 26, 36);
		d.wrapped(t(mole ? "role.mole.desc" : me.job().isEmpty() ? "role.crew.desc" : "role." + me.job() + ".desc").copy().withColor(Style.WARM), x, h * 0.75F, 0.95F, Math.min(320, d.width() * 0.8F), Style.alpha(Style.WARM, a), true);
		if (!mole || a <= 0) {
			int count = MoleView.data().getIntOr("count", 0);
			if (count > 0) d.centeredShadowed(t(count == 1 ? "role.one" : "role.many", count), x, h * 0.75F + 30, 0.85F, Style.alpha(MoleView.PINK, a));
			return;
		}
		List<MoleView.Person> mates = MoleView.people().stream().filter(p -> p.told() && p.mole() && p.index() != me.index()).toList();
		if (mates.isEmpty()) return;
		d.centeredShadowed(t("role.mates"), x, h * 0.75F + 27, 0.75F, Style.alpha(Style.MUTED, a));
		for (int i = 0; i < mates.size(); i++) {
			float px = x + (i - (mates.size() - 1) / 2F) * 74;
			if (a > 0.5F) MoleHud.head(d, mates.get(i).index(), px, h * 0.75F + 45, 14);
			d.centeredShadowed(mates.get(i).title(), px, h * 0.75F + 55, 0.8F, Style.alpha(MoleView.PINK, a));
		}
	}

	private static void meeting(Draw d) {
		CompoundTag m = MoleView.meeting();
		float t = MoleView.since(m, "since"), x = d.width() / 2F, h = d.height();
		switch (m.getStringOr("phase", "")) {
			case "alarm" -> alarm(d, m, t);
			case "count" -> count(d, m, t);
			case "verdict" -> {
				bars(d, 1);
				int out = m.getIntOr("out", -1);
				MoleView.Person p = MoleView.person(out);
				if (p == null) {
					title(d, t(m.getBooleanOr("tie", false) ? "verdict.tie" : "verdict.none"), x, h * 0.2F, 1.8F, t - 4, Style.GOLD, 1);
					d.centeredShadowed(t("verdict.back"), x, h * 0.2F + 24, 0.9F, Style.alpha(Style.WARM, span(t, 26, 36)));
					return;
				}
				boolean told = m.contains("was"), was = m.getBooleanOr("was", false);
				if (t < 100) title(d, t("verdict.out", p.name()), x, h * 0.16F, 1.7F, t - 6, Style.WARM, 1 - span(t, 60, 70));
				if (t < 104) return;
				float in = MoleView.calm() ? 1 : Style.easeBack((t - 104) / 9);
				d.at(x, h * 0.36F, in, () -> {
					d.centeredShadowed(Component.literal(p.name()), 0, -14, 1.6F, p.light());
					if (told) d.centeredShadowed(t(was ? "verdict.mole" : "verdict.crew"), 0, 4, 2, was ? Style.GOOD : Style.BAD);
					else d.centeredShadowed(t("verdict.secret"), 0, 6, 1.4F, Style.MUTED);
				});
				int left = m.getIntOr("left", -1);
				if (left >= 0) d.centeredShadowed(t(left == 0 ? "verdict.last" : left == 1 ? "verdict.one" : "verdict.more", left), x, h * 0.36F + 34, 1, Style.alpha(MoleView.PINK, span(t, 122, 132)));
			}
			default -> {
			}
		}
	}

	private static void alarm(Draw d, CompoundTag m, float t) {
		float x = d.width() / 2F, h = d.height(), w = d.width();
		boolean body = m.getIntOr("victim", -1) >= 0;
		int color = body ? Style.BAD : Style.GOLD;
		if (t < 5) d.rect(0, 0, w, h, Style.alpha(0xFFFFFFFF, 0.8F * (1 - t / 5)));
		float in = MoleView.calm() ? 1 : Style.easeOut(t / 7), out = span(t, 58, 70), high = 62 * in * (1 - out), y = h * 0.62F - high / 2;
		if (high > 2) {
			d.rect(0, y, w, high, 0xE014151B);
			d.rect(0, y, w, 2, color);
			d.rect(0, y + high - 2, w, 2, color);
			// Warning tape that never stops moving.
			float shift = MoleView.calm() ? 0 : t * 1.6F % 24;
			for (float i = -24; i < w + 24; i += 24) {
				d.rect(i + shift, y + 3, 12, 3, color);
				d.rect(i - shift + 24, y + high - 6, 12, 3, color);
			}
		}
		if (high > 50) {
			title(d, t(body ? "alarm.body" : "alarm.bell"), x, y + 12, 2.2F, t - 5, color, 1);
			MoleView.Person caller = MoleView.person(m.getIntOr("caller", -1)), victim = MoleView.person(m.getIntOr("victim", -1));
			if (caller != null && t > 14) {
				Component line = victim == null ? t("alarm.rang", caller.title()) : t("alarm.found", caller.title(), victim.title());
				float s = d.fit(line, 0.95F, w * 0.8F), lw = d.font.width(line) * s;
				MoleHud.head(d, caller.index(), x - lw / 2 - 12, y + 43, 14);
				if (victim != null) MoleHud.head(d, victim.index(), x + lw / 2 + 12, y + 43, 14);
				d.centeredShadowed(line, x, y + 39, s, Style.WARM);
			}
		}
		// The way to the table happens in the dark.
		float dark = t < 32 ? span(t, 25, 31) : 1 - span(t, 33, 42);
		if (dark > 0) d.rect(0, 0, w, h, Style.alpha(0xFF000000, dark));
	}

	private static void count(Draw d, CompoundTag m, float t) {
		List<int[]> ballots = new ArrayList<>();
		for (var entry : m.getListOrEmpty("ballots")) entry.asIntArray().filter(a -> a.length == 2).ifPresent(ballots::add);
		List<Integer> seats = new ArrayList<>();
		for (int s : Tags.ints(m, "seats")) seats.add(s);
		seats.add(-1);
		float x = d.width() / 2F, cell = Math.min(54, d.width() * 0.94F / seats.size()), y = d.height() * 0.6F, w = cell * seats.size();
		float in = Style.easeOut(t / 10);
		d.rect(x - w / 2 - 6, y - 8 + 30 * (1 - in), w + 12, 82, Style.alpha(Style.PANEL, in));
		d.rect(x - w / 2 - 6, y - 8 + 30 * (1 - in), w + 12, 1.5F, Style.alpha(Style.GOLD, in));
		d.centeredShadowed(t("count"), x, y - 24, 1.4F, Style.alpha(Style.GOLD, in));
		if (in < 0.9F) return;
		int most = 0;
		int[] sums = new int[seats.size()];
		for (int i = 0; i < ballots.size(); i++) if (t >= 20 + i * 16) most = Math.max(most, ++sums[seats.indexOf(ballots.get(i)[1])]);
		int[] laid = new int[seats.size()];
		boolean done = t > 20 + ballots.size() * 16;
		for (int i = 0; i < seats.size(); i++) {
			float cx = x - w / 2 + cell * (i + 0.5F);
			MoleView.Person p = MoleView.person(seats.get(i));
			boolean top = done && sums[i] == most && most > 0;
			if (top) d.rect(cx - cell / 2 + 1, y - 4, cell - 2, 74, Style.alpha(Style.GOLD, 0.16F + 0.08F * Mth.sin(t * 0.4F)));
			if (p == null) d.item("barrier", cx, y + 8, 16);
			else MoleHud.head(d, p.index(), cx, y + 8, 18);
			d.fittedCentered(p == null ? t("count.skip") : Component.literal(p.name()), cx, y + 20, 0.7F, cell - 4, p == null ? Style.MUTED : p.light());
			if (sums[i] > 0) d.centeredShadowed(Component.literal(String.valueOf(sums[i])), cx, y + 56, 1.5F, top ? Style.GOLD : Style.WARM);
		}
		for (int i = 0; i < ballots.size(); i++) {
			float age = t - 12 - i * 16;
			int to = seats.indexOf(ballots.get(i)[1]), voter = ballots.get(i)[0], n = laid[to]++;
			if (age < 0) continue;
			float fly = MoleView.calm() ? 1 : Style.easeOut(age / 8), cx = x - w / 2 + cell * (to + 0.5F), step = Math.min(11, (cell - 10) / Math.max(1, ballots.size() / 2F));
			float gx = cx - cell / 2 + 9 + n * step, gy = y + 40;
			float px = Mth.lerp(fly, x, gx), py = Mth.lerp(fly, -14, gy) - Mth.sin(fly * Mth.PI) * 16;
			if (voter < 0) d.item("paper", px, py, 13);
			else {
				d.rect(px - 6, py - 6, 12, 12, 0xFFF4EFE3);
				MoleHud.head(d, voter, px, py, 10);
			}
		}
	}

	private static void end(Draw d, float age) {
		float x = d.width() / 2F, h = d.height();
		CompoundTag data = MoleView.data();
		boolean moles = data.getStringOr("winner", "").equals("mole");
		int color = moles ? MoleView.PINK : Style.GOLD;
		bars(d, 1);
		if (age < 10) d.rect(0, 0, d.width(), h, Style.alpha(0xFF000000, 1 - age / 10));
		MoleHud.vignette(d, moles ? 0xFF60002A : 0xFF5A3A08, 0.6F);
		title(d, t(moles ? "end.mole" : "end.crew"), x, h * 0.14F, 2.6F, age - 6, color, 1);
		d.centeredShadowed(t("end." + data.getStringOr("reason", "")), x, h * 0.14F + 28, 1, Style.alpha(Style.WARM, span(age, 26, 36)));
		if (MoleView.me() != null) d.centeredShadowed(t(won() ? "end.won" : "end.lost"), x, h * 0.14F + 42, 0.9F, Style.alpha(won() ? Style.GOOD : Style.BAD, span(age, 34, 44)));
		float a = span(age, 60, 72);
		if (a <= 0) return;
		List<MoleView.Person> list = MoleView.people().stream().filter(MoleView.Person::mole).toList();
		d.centeredShadowed(t(list.size() == 1 ? "end.was" : "end.were"), x, h * 0.79F, 0.8F, Style.alpha(Style.MUTED, a));
		for (int i = 0; i < list.size(); i++) {
			float px = x + (i - (list.size() - 1) / 2F) * 84;
			if (a > 0.5F) MoleHud.head(d, list.get(i).index(), px, h * 0.79F + 18, 15);
			d.centeredShadowed(Component.literal(list.get(i).name()), px, h * 0.79F + 28, 0.9F, Style.alpha(MoleView.PINK, a));
		}
	}

}
