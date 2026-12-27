package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.CameraRig;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.Puppets;
import dev.lockout.client.render.World3D;
import dev.lockout.client.render.WorldEffects;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.events.Stuff;
import dev.lockout.game.Tracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

import net.minecraft.util.LightCoordsUtil;
import dev.lockout.Lockout;
import java.util.ArrayList;
import java.util.List;

/** How the world looks after a visit to the dealer: pictures, things that are not there, and the floor from close up. */
public final class Trip {
	/** Same clock as on the server, in ticks since it was too much. */
	private static final int DROP = 45;
	private static final int MOVE = 115;
	private static final int WAKE = 215;
	private static final int CLEAR = 330;

	private static final class Ghost {
		final Creeper body;
		Vec3 at;
		int age;

		Ghost(Creeper body, Vec3 at) {
			this.body = body;
			this.at = at;
		}
	}

	private static final RandomSource RANDOM = RandomSource.create();
	private static final Identifier PUFF = Lockout.id("textures/event/puff.png");

	private static final class Puff {
		final int colour, life;
		final float size, turn;
		Vec3 at, last, speed;
		int age;
		/** Shines by itself, also at night. */
		boolean bright;
		float thick = 0.5F;
		/** Something else than smoke. It stays upright. */
		net.minecraft.resources.Identifier picture;

		Puff(Vec3 at, Vec3 speed, int colour, float size, float turn, int life) {
			this.at = last = at;
			this.speed = speed;
			this.colour = colour;
			this.size = size;
			this.turn = turn;
			this.life = life;
		}

		boolean tick(ClientLevel level) {
			last = at;
			speed = speed.scale(0.9).add(0, 0.0012, 0);
			Vec3 to = at.add(speed);
			// Smoke does not go through walls, it stays in front of them.
			if (level.getBlockState(BlockPos.containing(to)).isSolidRender()) speed = Vec3.ZERO;
			else at = to;
			return ++age >= life;
		}
	}

	private static final List<Puff> PUFFS = new ArrayList<>();
	private static final List<Ghost> GHOSTS = new ArrayList<>();
	private static Frog frog;
	private static Vec3 frogAt;
	private static Vec3 frogFrom;
	private static Vec3 frogTo;
	private static int hop;
	private static int steps;
	private static int nextStep;
	private static int nextGhost;
	private static int clock;

	private Trip() {
	}

	static void clear() {
		GHOSTS.clear();
		frog = null;
		frogAt = null;
		steps = 0;
	}

	private static CompoundTag tag() {
		return ClientMatch.present && ClientMatch.isEvents() && ClientMatch.state.isPlaying() ? ClientMatch.raw.getCompoundOrEmpty("events").getCompoundOrEmpty("trip") : new CompoundTag();
	}

	/** 0 to 1, comes slowly and goes slowly. */
	static float strength(String kind) {
		int[] t = tag().getCompoundOrEmpty("high").getIntArray(kind).orElse(null);
		return t == null || t.length < 6 ? 0 : dev.lockout.events.Drugs.strength(t, EventView.now());
	}

	/** One of twelve steps, so that nobody sees how it gets stronger. */
	private static void picture(List<Identifier> list, String name, float strength) {
		int step = Math.min(12, Math.round(strength * 12));
		if (step > 0) list.add(Lockout.id(name + "_" + step));
	}

	private static float fall(float t) {
		float in = Math.clamp(t, 0, 1);
		return in * in;
	}

	static boolean any() {
		return !tag().isEmpty();
	}

	/** Ticks since it was too much, or below 0. */
	private static float out() {
		int since = tag().getIntOr("out", -1);
		return since < 0 ? -1 : EventView.now() - since;
	}

	/** Flat on the back. No walking, no looking around, no hitting. */
	public static boolean lying() {
		float t = out();
		return t >= DROP && t < WAKE;
	}

	/** Also other players: whoever sleeps it off lies on the floor. */
	public static boolean lies(int entity) {
		if (!ClientMatch.present || !ClientMatch.isEvents()) return false;
		for (int id : ClientMatch.raw.getCompoundOrEmpty("events").getIntArray("lying").orElse(new int[0])) if (id == entity) return true;
		return false;
	}

	// ------------------------------------------------------------------ picture

	static float waves() {
		float now = EventView.now();
		return Math.max(strength("blotter") * (0.75F + 0.25F * Mth.sin(now * 0.05F)), strength("shrooms") * 0.6F);
	}

	static void pictures(List<Identifier> list) {
		if (!any()) return;
		float t = out();
		// What was too much hits with full force once more.
		String last = tag().getStringOr("last", "");
		float wave = t < 0 || t > WAKE ? 0 : Math.min(1, t / DROP);
		picture(list, "joint", Math.max(strength("joint"), last.equals("joint") || last.equals("vape") ? wave : 0));
		picture(list, "tipsy", Math.max(strength("beer"), last.equals("beer") ? wave : 0));
		picture(list, "lsd", Math.max(strength("blotter"), last.equals("blotter") ? wave : 0));
		picture(list, "shrooms", Math.max(strength("shrooms"), last.equals("shrooms") ? wave : 0));
		picture(list, "energy", Math.max(strength("white_monster"), last.equals("white_monster") ? wave : 0));
		picture(list, "crash", strength("crash"));
		if (t >= 0) EventBends.level(list, "dizzy", t < DROP ? 0.25F + t / DROP : t < WAKE ? 1 : 1 - (t - WAKE) / (CLEAR - WAKE));
	}

	/** Swaying of the head: roll in degrees and a factor for the field of view. */
	static float roll() {
		float now = EventView.now(), calm = EventView.calm() ? 0.25F : 1;
		float roll = strength("beer") * 7 * Mth.sin(now * 0.045F) + strength("blotter") * 4 * Mth.sin(now * 0.03F) + strength("joint") * 2 * Mth.sin(now * 0.025F);
		float t = out();
		if (t >= 0 && t < DROP) roll += 16 * (t / DROP) * Mth.sin(now * 0.16F);
		if (t >= WAKE) roll += 11 * (1 - (t - WAKE) / (CLEAR - WAKE)) * Mth.sin(now * 0.12F);
		if (lying()) return 74 - 60 * Style.easeInOut((t - WAKE + 22) / 22);
		return roll * calm;
	}

	static float zoom() {
		float now = EventView.now(), calm = EventView.calm() ? 0.3F : 1;
		return 1 + calm * (strength("beer") * 0.07F * Mth.sin(now * 0.035F) + strength("blotter") * 0.12F * Mth.sin(now * 0.04F) + strength("shrooms") * 0.05F * Mth.sin(now * 0.045F)) + 0.12F * strength("white_monster");
	}

	/** One eye on the grass, looking up at the sky. */
	static CameraRig.Shot floor(LocalPlayer player, float partial) {
		if (!lying()) return null;
		float t = out(), up = Style.easeInOut((t - WAKE + 22) / 22), down = fall((t - DROP) / 7);
		Vec3 feet = player.getPosition(partial);
		float yaw = player.getViewYRot(partial);
		Vec3 head = feet.add(Vec3.directionFromRotation(0, yaw + 180).scale(1.1 * (1 - up) * down));
		double height = t < DROP + 7 ? Mth.lerp(down, 1.6F, 0.24F) : 0.24 + 1.36 * up;
		return new CameraRig.Shot(head.add(0, height, 0), yaw, Mth.lerp(up, -24 + 3 * Mth.sin(t * 0.05F), 10), 78);
	}

	/** Whoever is drunk does not walk where they want to. */
	static Input stagger(Input in) {
		if (lying()) return Input.EMPTY;
		float beer = strength("beer");
		if (beer < 0.15F || !(in.forward() || in.backward() || in.left() || in.right())) return in;
		// A new idea every one and a half seconds.
		long step = ClientMatch.running / 26;
		double idea = Mth.frac(Math.sin(step * 12.9898) * 43758.5453), within = ClientMatch.running % 26 / 26.0;
		if (idea > 0.3 + beer * 0.4 || within > 0.3 + beer * 0.4) return in;
		boolean left = idea < 0.15 + beer * 0.2;
		return new Input(in.forward(), in.backward(), in.left() || left, in.right() || !left, in.jump(), in.shift(), in.sprint());
	}

	/** Eyelids, and what is still in the blood. */
	static void draw(Draw d) {
		if (!any()) return;
		glow(d);
		float t = out();
		if (t >= 0 && t < WAKE + 30) {
			// They open and close now and then, and it is dark while the body is carried away.
			float open;
			if (t < DROP - 6) open = 1;
			else if (t < DROP) open = 1 - fall((t - DROP + 6) / 6);
			else if (t < DROP + 14) open = 0;
			else if (t < MOVE - 8) open = peek(t, DROP + 18, 34);
			else if (t < MOVE + 14) open = 0;
			else if (t < WAKE - 22) open = Math.max(peek(t, MOVE + 16, 26), peek(t, MOVE + 48, 26));
			else open = Style.easeInOut((t - WAKE + 22) / 26) * (0.85F + 0.15F * Mth.sin(t * 0.6F));
			if (open < 0.99F) {
				float h = d.height() / 2F * (1 - open);
				int bands = 12;
				d.rect(0, 0, d.width(), h, 0xFF000000);
				d.rect(0, d.height() - h, d.width(), h, 0xFF000000);
				for (int i = 0; i < bands; i++) {
					int soft = Style.alpha(0xFF000000, 0.8F * (1 - i / (float) bands));
					d.rect(0, h + i * 4, d.width(), 4, soft);
					d.rect(0, d.height() - h - (i + 1) * 4, d.width(), 4, soft);
				}
			}
			if (lying()) return;
		}
		CompoundTag high = tag().getCompoundOrEmpty("high");
		float x = d.width() - 14;
		for (Stuff.Treat treat : Stuff.ALL) {
			int[] time = high.getIntArray(treat.kind).orElse(null);
			if (time == null || time.length < 6) continue;
			float left = Math.clamp((time[1] - EventView.now()) / (time[1] - time[4]), 0, 1);
			float pop = 1 + 0.5F * Math.max(0, 1 - (EventView.now() - time[4]) / 8);
			d.rect(x - 10, d.height() - 27, 20, 24, 0xB0101217);
			if (treat == Stuff.VAPE && time.length > 6) d.item(Stuff.vape(time[6]), x, d.height() - 16, 16 * pop);
			else d.item("lockout:" + treat.kind, x, d.height() - 16, 16 * pop);
			d.rect(x - 9, d.height() - 5, 18 * left, 1.5F, left < 0.2F ? Style.BAD : Style.GOLD);
			if (time[5] > 1) d.right(net.minecraft.network.chat.Component.literal("×" + time[5]), x + 9, d.height() - 26, 0.7F, Style.WARM);
			x -= 22;
		}
	}

	private static float peek(float t, float from, float length) {
		float p = (t - from) / length;
		return p <= 0 || p >= 1 ? 0 : 0.42F * Mth.sin((float) Math.PI * p) * (0.9F + 0.1F * Mth.sin(t * 1.3F));
	}

	// ------------------------------------------------------------------ world

	static boolean accept(String what, CompoundTag tag) {
		if (!what.equals("vape_cloud")) return false;
		Entity who = Minecraft.getInstance().level.getEntity(tag.getIntOr("who", -1));
		if (who != null) cloud(who, tag.getIntOr("colour", 0xFFFFFF), tag.getBooleanOr("big", false));
		return true;
	}

	/** Comes out of the mouth, slows down and hangs in the air. */
	private static void cloud(Entity who, int colour, boolean big) {
		Vec3 look = who.getViewVector(1), mouth = who.getEyePosition().add(0, -0.16, 0).add(look.scale(0.35));
		float r = (colour >> 16 & 255) / 255F, g = (colour >> 8 & 255) / 255F, b = (colour & 255) / 255F;
		int amount = big ? 40 : 16;
		for (int i = 0; i < amount; i++) {
			double fast = 0.04 + RANDOM.nextDouble() * (big ? 0.26 : 0.14), wide = big ? 0.035 : 0.02;
			float light = 0.3F + RANDOM.nextFloat() * 0.5F;
			int tone = 0xFF000000 | (int) (255 * Mth.lerp(light, r, 1)) << 16 | (int) (255 * Mth.lerp(light, g, 1)) << 8 | (int) (255 * Mth.lerp(light, b, 1));
			if (colour == dev.lockout.events.Drugs.RAINBOW) tone = 0xFF000000 | dev.lockout.events.Flavour.rainbow(RANDOM.nextFloat());
			PUFFS.add(new Puff(mouth.add(look.scale(RANDOM.nextDouble() * 0.3)),
					look.scale(fast).add(RANDOM.nextGaussian() * wide, RANDOM.nextGaussian() * wide, RANDOM.nextGaussian() * wide),
					tone, (big ? 1.1F : 0.7F) + RANDOM.nextFloat() * (big ? 0.9F : 0.5F), RANDOM.nextFloat() * 6.28F, (big ? 50 : 30) + RANDOM.nextInt(30)));
		}
		while (PUFFS.size() > 1600) PUFFS.removeFirst();
	}

	/** Thick, soft, slow: every breath hangs in the air for a while. */
	private static void puffs(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float partial) {
		if (PUFFS.isEmpty()) return;
		ClientLevel level = Minecraft.getInstance().level;
		PUFFS.sort(java.util.Comparator.comparingDouble(p -> -p.at.distanceToSqr(camera)));
		for (Puff p : PUFFS) {
			float age = p.age + partial, t = age / p.life;
			if (t >= 1) continue;
			Vec3 at = p.last.lerp(p.at, partial);
			float near = Math.clamp(((float) at.distanceTo(camera) - 0.35F) / 0.7F, 0, 1);
			float size = p.size * (0.22F + 0.78F * (1 - (1 - t) * (1 - t))), seen = p.thick * (p.picture == null ? Math.min(1, age / 3) : 1) * (p.thick > 0.5F ? Math.min(1, 2.2F * (1 - t)) : 1 - t) * near;
			if (seen < 0.02F) continue;
			World3D.sprite(pose, out, camera, p.picture == null ? PUFF : p.picture, at, size, p.picture == null ? p.turn + age * 0.008F : 0.25F * Mth.sin(age * 0.18F + p.turn), (int) (seen * 255) << 24 | p.colour & 0xFFFFFF, p.bright ? LightCoordsUtil.FULL_BRIGHT : LightCoordsUtil.getLightCoords(level, BlockPos.containing(at)));
		}
	}

	private static Particle particle(ParticleOptions type, Vec3 at, Vec3 speed) {
		Particle p = Minecraft.getInstance().particleEngine.createParticle(type, at.x, at.y, at.z, speed.x, speed.y, speed.z);
		if (p != null) p.setParticleSpeed(speed.x, speed.y, speed.z);
		return p;
	}

	static void tick(ClientLevel level) {
		clock++;
		LocalPlayer me = Minecraft.getInstance().player;
		for (AbstractClientPlayer p : level.players()) {
			smoke(level, p);
			aura(level, p);
		}
		PUFFS.removeIf(p -> p.tick(level));
		if (!any()) {
			if (frog != null || !GHOSTS.isEmpty()) clear();
			return;
		}
		if (strength("blotter") > 0.12F && clock % 15 == 0) ores(level, me);
		float shrooms = strength("shrooms");
		ghosts(level, me, shrooms);
		if (shrooms > 0.1F && tag().contains("chest")) frog(level, me, BlockPos.of(tag().getLongOr("chest", 0)));
		else frog = null;
		if (shrooms > 0.4F) footsteps(level, me);
	}

	/** 0 to 1, how much of the rainbow is still around this player. */
	private static float aura(int entity) {
		if (!ClientMatch.present || !ClientMatch.isEvents()) return 0;
		int end = ClientMatch.raw.getCompoundOrEmpty("events").getCompoundOrEmpty("aura").getIntOr(Integer.toString(entity), -1);
		return end < 0 ? 0 : Math.clamp((end - EventView.now()) / 40F, 0, 1);
	}

	/** Two ribbons of light wind around the body, and thick smoke in all colours rises from the feet and hides it. */
	private static void aura(ClientLevel level, AbstractClientPlayer p) {
		float strength = aura(p.getId());
		if (strength <= 0 || p.isInvisible()) return;
		boolean own = p == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		double tall = p.getBbHeight(), wide = p.getBbWidth();
		Vec3 feet = p.position(), along = p.getDeltaMovement().scale(0.5);
		for (int ribbon = 0; ribbon < 2; ribbon++) {
			for (int i = 0; i < 2; i++) {
				double t = clock + i * 0.5, angle = t * 0.42 + ribbon * Math.PI, up = tall * (0.5 + 0.55 * Math.sin(t * 0.11 + ribbon * Math.PI));
				Vec3 at = feet.add(Math.cos(angle) * wide * 1.35, up, Math.sin(angle) * wide * 1.35);
				shine(at, along.add(0, 0.01, 0), (float) (t * 0.02 + ribbon * 0.5), 0.42F, 16);
			}
		}
		// In first person most of it stays below the eyes, one still has to see something.
		for (int i = 0; i < (own ? 2 : 4) * strength; i++) {
			double angle = RANDOM.nextDouble() * Math.PI * 2, far = wide * (own ? 1.4 : 0.6 + RANDOM.nextDouble() * 0.7);
			Vec3 at = feet.add(Math.cos(angle) * far, RANDOM.nextDouble() * tall * (own ? 0.35 : 0.8), Math.sin(angle) * far);
			shine(at, along.add(-Math.sin(angle) * 0.05, 0.035 + RANDOM.nextDouble() * 0.03, Math.cos(angle) * 0.05), (float) (angle / (Math.PI * 2) + clock * 0.01), 0.9F + RANDOM.nextFloat() * 0.6F, 26 + RANDOM.nextInt(16));
		}
		if (clock % 3 == 0) {
			double angle = RANDOM.nextDouble() * Math.PI * 2;
			particle(ParticleTypes.END_ROD, feet.add(Math.cos(angle) * wide * 1.5, RANDOM.nextDouble() * tall, Math.sin(angle) * wide * 1.5), new Vec3(0, 0.05, 0));
		}
	}

	private static void shine(Vec3 at, Vec3 speed, float hue, float size, int life) {
		Puff puff = new Puff(at, speed, 0xFF000000 | dev.lockout.events.Flavour.rainbow(hue), size, RANDOM.nextFloat() * 6.28F, life);
		puff.bright = true;
		PUFFS.add(puff);
		while (PUFFS.size() > 1600) PUFFS.removeFirst();
	}

	/** Smoke from something else. */
	static void puff(Vec3 at, Vec3 speed, int colour, float size, int life, float thick) {
		Puff puff = new Puff(at, speed, colour, size, RANDOM.nextFloat() * 6.28F, life);
		puff.thick = thick;
		PUFFS.add(puff);
		while (PUFFS.size() > 1600) PUFFS.removeFirst();
	}

	/** A little picture that floats away. */
	static void picture(Vec3 at, Vec3 speed, net.minecraft.resources.Identifier id, float size, int life) {
		Puff puff = new Puff(at, speed, 0xFFFFFFFF, size, RANDOM.nextFloat() * 6.28F, life);
		puff.picture = id;
		puff.bright = true;
		puff.thick = 1;
		PUFFS.add(puff);
		while (PUFFS.size() > 1600) PUFFS.removeFirst();
	}

	static void shine(Vec3 at, Vec3 speed, int colour, float size, int life) {
		Puff puff = new Puff(at, speed, colour, size, RANDOM.nextFloat() * 6.28F, life);
		puff.bright = true;
		puff.thick = 0.8F;
		PUFFS.add(puff);
		while (PUFFS.size() > 1600) PUFFS.removeFirst();
	}

	/** The own aura from the inside: a soft rainbow around the edge of the screen. */
	private static void glow(Draw d) {
		LocalPlayer me = Minecraft.getInstance().player;
		float strength = me == null ? 0 : aura(me.getId());
		if (strength <= 0) return;
		float now = EventView.now(), w = d.width(), h = d.height(), deep = 3.5F + 0.8F * Mth.sin(now * 0.12F);
		int parts = 28;
		for (int i = 0; i < parts; i++) {
			int colour = 0xFF000000 | dev.lockout.events.Flavour.rainbow(i / (float) parts + now * 0.006F), other = 0xFF000000 | dev.lockout.events.Flavour.rainbow(0.5F - i / (float) parts + now * 0.006F);
			for (int band = 0; band < 6; band++) {
				float seen = 0.34F * strength * (1 - band / 6F);
				float x = w * i / parts, y = h * i / parts;
				d.rect(x, band * deep, w / parts, deep, Style.alpha(colour, seen));
				d.rect(x, h - (band + 1) * deep, w / parts, deep, Style.alpha(other, seen));
				d.rect(band * deep, y, deep, h / parts, Style.alpha(colour, seen));
				d.rect(w - (band + 1) * deep, y, deep, h / parts, Style.alpha(other, seen));
			}
		}
	}

	/** Ticks since somebody lit a joint that now burns by itself, or below 0. */
	private static float burning(int entity) {
		if (!ClientMatch.present || !ClientMatch.isEvents()) return -1;
		int since = ClientMatch.raw.getCompoundOrEmpty("events").getCompoundOrEmpty("smoke").getIntOr(Integer.toString(entity), -1);
		return since < 0 ? -1 : EventView.now() - since;
	}

	private static Vec3 aside(LivingEntity p) {
		return Vec3.directionFromRotation(0, p.getYRot() + 90);
	}

	/** Where it glows. In first person it hangs in the corner of the mouth, at the lower edge of the picture. */
	private static Vec3 tip(LivingEntity p, boolean own, float partial) {
		return mouth(p, own, partial).add(p.getViewVector(partial).scale(own ? 0.12 : 0.2));
	}

	private static Vec3 mouth(LivingEntity p, boolean own, float partial) {
		Vec3 look = p.getViewVector(partial), up = Vec3.directionFromRotation(p.getViewXRot(partial) - 90, p.getViewYRot(partial)), right = look.cross(up);
		return p.getEyePosition(partial).add(look.scale(own ? 0.42 : 0.36)).add(up.scale(own ? -0.25 : -0.13)).add(right.scale(own ? 0.1 : 0.05));
	}

	/** Nobody holds it any more, it is just there and gets shorter. */
	private static void joints(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		Minecraft client = Minecraft.getInstance();
		for (AbstractClientPlayer p : client.level.players()) {
			float t = burning(p.getId());
			if (t < 0) continue;
			boolean own = p == client.player && client.options.getCameraType().isFirstPerson();
			if (own && CameraRig.shot() != null) continue;
			// Every few seconds a pull, then the end glows.
			float pull = Math.max(0, Mth.sin(t * 0.143F));
			Vec3 at = mouth(p, own, partial);
			pose.pushPose();
			pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
			pose.rotate(com.mojang.math.Axis.YP.rotationDegrees(-p.getViewYRot(partial)));
			pose.rotate(com.mojang.math.Axis.XP.rotationDegrees(p.getViewXRot(partial) + 78 + 3 * Mth.sin(t * 0.3F)));
			float size = (own ? 0.24F : 0.45F) * (1 - 0.35F * Math.min(1, t / dev.lockout.events.Drugs.BURNS));
			pose.scale(size, size, size);
			World3D.part(pose, out, new net.minecraft.world.item.ItemStack(Stuff.JOINT), 0, 0, 0, 1, 1, 1, LightCoordsUtil.getLightCoords(client.level, BlockPos.containing(at)));
			pose.popPose();
			World3D.flare(pose, out, camera, tip(p, own, partial), 0.03F + 0.05F * pull, Style.alpha(0xFFFF8A30, 0.5F + 0.5F * pull), 0x00FF5010);
		}
	}

	/** The glowing end of what somebody has in the mouth. */
	private static void smoke(ClientLevel level, LivingEntity p) {
		if (burning(p.getId()) < 0 && (!p.isUsingItem() || !p.getUseItem().is(Stuff.JOINT) || p.getTicksUsingItem() < 12)) return;
		boolean own = p == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
		Vec3 look = p.getViewVector(1), tip = burning(p.getId()) >= 0 ? tip(p, own, 1) : p.getEyePosition().add(look.scale(own ? 0.95 : 0.8)).add(0, own ? -0.3 : -0.2, 0);
		if (clock % (own ? 5 : 2) == 0) {
			Particle s = particle(ParticleTypes.CAMPFIRE_COSY_SMOKE, tip, new Vec3(RANDOM.nextGaussian() * 0.004, 0.025, RANDOM.nextGaussian() * 0.004));
			if (s != null) {
				s.scale(own ? 0.07F : 0.13F);
				s.setLifetime(24 + RANDOM.nextInt(14));
			}
		}
	}

	private static void ores(ClientLevel level, LocalPlayer me) {
		List<BlockPos> found = new ArrayList<>();
		BlockPos.betweenClosedStream(me.blockPosition().offset(-15, -13, -15), me.blockPosition().offset(15, 13, 15))
				.filter(p -> Tracker.isOre(level.getBlockState(p))).limit(260).forEach(p -> found.add(p.immutable()));
		WorldEffects.ores(found.stream().mapToLong(BlockPos::asLong).toArray(), 24);
	}

	/** Outline colour of a creature while everything glows, 0 for none. */
	public static int aura(Entity entity) {
		if (!(entity instanceof LivingEntity) || entity == Minecraft.getInstance().player || strength("blotter") < 0.12F) return 0;
		return 0xFF000000 | Mth.hsvToRgb(Mth.frac(EventView.now() * 0.008F + entity.getId() * 0.137F), 0.75F, 1);
	}

	/** Creepers that nobody else can see. They come closer, hiss, and are gone. */
	private static void ghosts(ClientLevel level, LocalPlayer me, float shrooms) {
		if (shrooms > 0.6F && clock >= nextGhost && GHOSTS.size() < 2) {
			nextGhost = clock + 90 + RANDOM.nextInt(110);
			double angle = Math.toRadians(-me.getYRot()) + (RANDOM.nextDouble() - 0.5) * 1.5, far = 7 + RANDOM.nextDouble() * 4;
			Vec3 at = floor(level, me.position().add(Math.sin(angle) * far, 0, Math.cos(angle) * far));
			Creeper body = at == null ? null : Puppets.make(EntityTypes.CREEPER);
			if (body != null) {
				GHOSTS.add(new Ghost(body, at));
				Puppets.place(body, at, 0, 0);
				Puppets.place(body, at, 0, 0);
			}
		}
		GHOSTS.removeIf(g -> {
			g.age++;
			Vec3 way = me.position().subtract(g.at).multiply(1, 0, 1);
			double far = way.length();
			boolean hiss = far < 3;
			if (!hiss) {
				Vec3 next = floor(level, g.at.add(way.normalize().scale(0.16)));
				if (next == null) return true;
				g.at = new Vec3(next.x, Mth.lerp(0.35, g.at.y, next.y), next.z);
			}
			Puppets.place(g.body, g.at, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), 0);
			g.body.walkAnimation.update(hiss ? 0 : 0.8F, 0.4F, 1);
			g.body.tickCount++;
			if (hiss && g.age < 1000) {
				UiSounds.playAt(SoundEvents.CREEPER_PRIMED, g.at.add(0, 1, 0), 0.7F, 0.9F);
				g.age = 1000;
			}
			boolean gone = g.age > 1000 ? g.age > 1026 : g.age > 240;
			if (gone) for (int i = 0; i < 26; i++) level.addParticle(ParticleTypes.WITCH, g.at.x + RANDOM.nextGaussian() * 0.35, g.at.y + RANDOM.nextDouble() * 1.7, g.at.z + RANDOM.nextGaussian() * 0.35, 0, 0.05, 0);
			return gone || shrooms < 0.1F;
		});
	}

	private static Vec3 floor(ClientLevel level, Vec3 at) {
		for (int y = 3; y >= -4; y--) {
			BlockPos pos = BlockPos.containing(at.x, at.y + y, at.z);
			if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) return new Vec3(at.x, pos.getY(), at.z);
		}
		return null;
	}

	/** Always two blocks behind, always as many steps as the own feet make. */
	private static void footsteps(ClientLevel level, LocalPlayer me) {
		if (steps == 0 && RANDOM.nextInt(110) == 0) steps = 4 + RANDOM.nextInt(4);
		if (steps == 0 || clock < nextStep) return;
		nextStep = clock + 6;
		steps--;
		Vec3 back = me.position().subtract(Vec3.directionFromRotation(0, me.getYRot()).scale(1.2 + steps * 0.55));
		BlockPos under = BlockPos.containing(back.x, me.getY() - 0.3, back.z);
		var state = level.getBlockState(under);
		if (!state.isAir()) state.getSounds(level).stepSound().ifPresent(s -> UiSounds.playAt(s.value(), back, 0.9F, 0.55F));
	}

	/** Hops ahead, waits, looks back. In the end it sits on the chest. */
	private static void frog(ClientLevel level, LocalPlayer me, BlockPos chest) {
		Vec3 goal = Vec3.atBottomCenterOf(chest).add(0, 0.9, 0);
		if (frog == null) {
			frog = Puppets.make(EntityTypes.FROG);
			if (frog == null) return;
			Vec3 way = goal.subtract(me.position()).multiply(1, 0, 1);
			Vec3 start = floor(level, me.position().add(way.normalize().scale(Math.min(2.5, way.length()))));
			frogAt = frogFrom = frogTo = start == null ? me.position() : start;
			hop = 100;
			Puppets.place(frog, frogAt, 0, 0);
			for (int i = 0; i < 30; i++) level.addParticle(ParticleTypes.HAPPY_VILLAGER, frogAt.x + RANDOM.nextGaussian() * 0.4, frogAt.y + RANDOM.nextDouble() * 0.8, frogAt.z + RANDOM.nextGaussian() * 0.4, 0, 0.05, 0);
			UiSounds.playAt(SoundEvents.FROG_AMBIENT, frogAt, 1.2F, 1);
		}
		hop++;
		frog.tickCount++;
		float yaw = frog.getYRot();
		if (hop < 9) {
			float t = hop / 8F;
			frogAt = frogFrom.lerp(frogTo, t).add(0, Math.sin(Math.PI * t) * 0.75, 0);
		} else {
			frogAt = frogTo;
			double mine = me.position().distanceTo(goal), its = frogAt.distanceTo(goal);
			if (me.distanceToSqr(frogAt) > 20 * 20) {
				frog = null;
				return;
			}
			boolean arrived = its < 0.6;
			if (!arrived && hop > 12 && its > mine - 5.5) {
				Vec3 way = goal.subtract(frogAt);
				Vec3 flat = way.multiply(1, 0, 1);
				Vec3 next = way.length() < 2.4 ? goal : frogAt.add(flat.length() < 1.5 ? new Vec3(0, Math.signum(way.y) * 2, 0) : flat.normalize().scale(2).add(0, 0, 0));
				Vec3 ground = next == goal || flat.length() < 1.5 ? next : floor(level, next);
				frogFrom = frogAt;
				// Walls do not stop something that is not there.
				frogTo = ground == null ? next.add(0, Math.clamp(way.y, -1.5, 1.5), 0) : ground;
				hop = 0;
				yaw = (float) Math.toDegrees(Math.atan2(-(frogTo.x - frogAt.x), frogTo.z - frogAt.z));
				UiSounds.playAt(SoundEvents.FROG_STEP, frogAt, 1, 0.9F);
			} else if (hop > 16) {
				// Looks back at whoever follows.
				Vec3 back = me.position().subtract(frogAt);
				yaw = (float) Math.toDegrees(Math.atan2(-back.x, back.z));
				if (hop % 45 == 0) UiSounds.playAt(SoundEvents.FROG_AMBIENT, frogAt, 1.1F, 1);
			}
		}
		Puppets.place(frog, frogAt, yaw, 0);
		if (clock % 2 == 0) level.addParticle(ParticleTypes.GLOW, frogAt.x + RANDOM.nextGaussian() * 0.25, frogAt.y + 0.3, frogAt.z + RANDOM.nextGaussian() * 0.25, 0, 0.02, 0);
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now, float partial) {
		joints(pose, out, camera, now, partial);
		puffs(pose, out, camera, partial);
		for (Ghost g : GHOSTS) {
			float swell = g.age >= 1000 ? 1 + (g.age - 1000 + partial) / 26F * 0.22F * (1 + 0.3F * Mth.sin(now * 2)) : 1;
			float in = Math.min(1, (g.age + partial) / 8);
			Puppets.draw(pose, out, camera, g.body, new Vec3(Mth.lerp(partial, g.body.xo, g.body.getX()), Mth.lerp(partial, g.body.yo, g.body.getY()), Mth.lerp(partial, g.body.zo, g.body.getZ())), swell * in, partial, 0);
		}
		if (frog != null) {
			Vec3 at = new Vec3(Mth.lerp(partial, frog.xo, frog.getX()), Mth.lerp(partial, frog.yo, frog.getY()), Mth.lerp(partial, frog.zo, frog.getZ()));
			Puppets.draw(pose, out, camera, frog, at, 1.15F, partial, 0xFF5CFF9A);
			World3D.flare(pose, out, camera, at.add(0, 0.3, 0), 0.9F + 0.1F * Mth.sin(now * 0.2F), 0x5078FFB0, 0);
		}
		if (strength("shrooms") > 0.35F) for (AbstractClientPlayer p : Minecraft.getInstance().level.players()) {
			if (p == Minecraft.getInstance().player || p.isSpectator() || p.isInvisible()) continue;
			chicken(pose, out, camera, p, partial, now);
		}
	}

	/** The head of a chicken, big enough to cover the one of a player. */
	private static void chicken(PoseStack pose, SubmitNodeCollector out, Vec3 camera, AbstractClientPlayer p, float partial, float now) {
		float yaw = -p.getViewYRot(partial), s = p.getScale();
		Vec3 ahead = Vec3.directionFromRotation(0, -yaw), side = new Vec3(ahead.z, 0, -ahead.x);
		Vec3 head = p.getPosition(partial).add(0, p.getBbHeight() * 0.92 + 0.02 * Mth.sin(now * 0.3F), 0).add(ahead.scale(0.06 * Math.max(0, Mth.sin(now * 0.45F))));
		World3D.block(pose, out, camera, head, "white_wool", 0.62F * s, 0.86F * s, 0.56F * s, yaw, 0);
		World3D.block(pose, out, camera, head.add(ahead.scale(0.42 * s)).add(0, 0.06 * s, 0), "orange_concrete", 0.52F * s, 0.24F * s, 0.32F * s, yaw, 0);
		World3D.block(pose, out, camera, head.add(ahead.scale(0.34 * s)).add(0, -0.18 * s, 0), "red_concrete", 0.24F * s, 0.26F * s, 0.2F * s, yaw, 0);
		World3D.block(pose, out, camera, head.add(0, 0.5 * s, 0), "red_concrete", 0.12F * s, 0.24F * s, 0.42F * s, yaw, 0);
		for (int i = -1; i <= 1; i += 2) World3D.block(pose, out, camera, head.add(side.scale(i * 0.31 * s)).add(ahead.scale(0.1 * s)).add(0, 0.16 * s, 0), "black_concrete", 0.04F * s, 0.13F * s, 0.13F * s, yaw, 0);
	}
}
