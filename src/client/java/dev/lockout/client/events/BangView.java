package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.events.Bangs;
import dev.lockout.events.Boeller;
import dev.lockout.events.Cracker;
import dev.lockout.events.Flavour;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Fuses, flashes, smoke in the shape of a skull, and what it does to the ears. */
public final class BangView {
	private record Blast(Vec3 at, Boeller.Kind kind, float size, float since) {
	}

	private static final RandomSource RANDOM = RandomSource.create();
	private static final List<Blast> BLASTS = new ArrayList<>();
	private static final String[] SKULL = {
			"......##########......", "....##############....", "...################...", "..##################..", ".####################.", ".####################.", "######################", "######################",
			"####....######....####", "###......####......###", "###......####......###", "###......####......###", "####....##..##....####", ".########....########.", "..#######....#######..", "...######.##.######...",
			"....##############....", "....###.###.###.##....", "....###.###.###.##....", "....###.###.###.##...."};
	private static int deaf = -1;
	/** Set while a cracker that has left the hand is drawn. */
	private static float forced = -1;

	private BangView() {
	}

	public static void init() {
		Registry.register(BuiltInClientRegistries.RANGE_SELECT_ITEM_MODEL_PROPERTY_TYPE, Lockout.id("fuse"), Fuse.CODEC);
	}

	/** How many pieces of the fuse are gone: 0 as long as nobody has lit it. */
	public record Fuse() implements RangeSelectItemModelProperty {
		static final MapCodec<Fuse> CODEC = MapCodec.unit(new Fuse());

		@Override
		public float get(ItemStack stack, ClientLevel level, ItemOwner owner, int seed) {
			float lit = forced;
			LivingEntity holder = owner == null ? null : owner.asLivingEntity();
			if (lit < 0 && holder != null && holder.isUsingItem() && ItemStack.isSameItemSameComponents(holder.getUseItem(), stack)) lit = FeastView.lit(holder, 0);
			return lit < 0 ? 0 : 1 + Math.min(0.999F, lit) * Boeller.STEPS;
		}

		@Override
		public MapCodec<Fuse> type() {
			return CODEC;
		}
	}

	public static void burning(float lit, Runnable draw) {
		forced = lit;
		try {
			draw.run();
		} finally {
			forced = -1;
		}
	}

	static void clear() {
		BLASTS.clear();
	}

	// ------------------------------------------------------------------ bang

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		if (!what.equals("boeller")) return false;
		Boeller.Kind kind = Boeller.Kind.values()[Math.clamp(tag.getIntOr("kind", 0), 0, 4)];
		float power = tag.getFloatOr("power", 1), size = (float) Math.sqrt(power);
		BLASTS.add(new Blast(at, kind, size, now));
		Vec3 eye = Minecraft.getInstance().gameRenderer.mainCamera().position();
		float far = (float) eye.distanceTo(at), reach = new float[]{5, 12, 18, 34, 80}[kind.ordinal()] * size, near = Math.clamp(1 - far / reach, 0, 1);
		EventCamera.shake(near * new float[]{0.25F, 0.7F, 1, 1.9F, 2.6F}[kind.ordinal()]);
		if (near > 0.3F && kind.ordinal() > 1) EventCamera.kick((RANDOM.nextBoolean() ? 1 : -1) * near * (kind.ordinal() > 2 ? 9 : 4));
		if (near > 0.45F && kind != Boeller.Kind.LIL_POP) EventsHud.flash(kind == Boeller.Kind.SCREAMER ? 0xFFFFFFFF : 0xFFFFE9C0, kind == Boeller.Kind.SCREAMER ? 520 : 160 + 60 * kind.ordinal());
		smoke(at, kind, size, eye);
		confetti(at, kind, tag.getStringOr("rare", ""), size);
		if (tag.getIntOr("sauce", 0) != 0) FeastView.splash(at, tag.getIntOr("sauce", 0), 30 + 14 * kind.ordinal(), 0.12 + 0.05 * kind.ordinal());
		return true;
	}

	private static Vec3 ball() {
		return new Vec3(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian()).normalize();
	}

	/** Air slows it down, so the way it goes is ten times its speed. */
	private static void puff(Vec3 at, Vec3 way, int colour, float size, int life, float thick) {
		Trip.puff(at, way.scale(0.1), colour, size, life, thick);
	}

	private static int grey(int from, int to) {
		int g = from + RANDOM.nextInt(Math.max(1, to - from));
		return 0xFF000000 | g << 16 | g << 8 | g;
	}

	private static void smoke(Vec3 at, Boeller.Kind kind, float size, Vec3 eye) {
		int amount = new int[]{9, 26, 34, 130, 120}[kind.ordinal()];
		double wide = new double[]{0.7, 1.7, 2.3, 4.6, 7}[kind.ordinal()] * size;
		for (int i = 0; i < amount; i++) {
			Vec3 way = ball().multiply(wide, wide * 0.6, wide).scale(0.35 + 0.65 * RANDOM.nextDouble()).add(0, wide * 0.3, 0);
			boolean dense = kind == Boeller.Kind.NO_WARRANTY;
			puff(at, way, kind.ordinal() < 3 ? grey(150, 225) : dense ? grey(48, 110) : grey(26, 60), (float) (0.7 + wide * (0.45 + 0.35 * RANDOM.nextFloat())), 40 + 26 * kind.ordinal() + RANDOM.nextInt(40), dense ? 0.85F : 0.55F);
		}
		// Fire in the first moment.
		for (int i = 0; i < 6 + 9 * kind.ordinal(); i++) puff(at, ball().scale(wide * 0.4), RANDOM.nextBoolean() ? 0xFFFFC04A : 0xFFFF7A22, (float) (0.5 + wide * 0.4), 9 + RANDOM.nextInt(8), 0.9F);
		if (kind != Boeller.Kind.UNINSTALLER) return;
		// It looks at everybody at once: every screen has its own.
		Vec3 look = eye.subtract(at).multiply(1, 0, 1);
		look = look.lengthSqr() < 1 ? new Vec3(0, 0, 1) : look.normalize();
		Vec3 right = new Vec3(look.z, 0, -look.x);
		double cell = 0.62 * size, middle = 9.5 * size;
		for (int i = 0; i < 150; i++) {
			double a = RANDOM.nextDouble() * Math.PI * 2, r = Math.sqrt(RANDOM.nextDouble());
			Vec3 to = right.scale(Math.cos(a) * r * cell * 13.5).add(0, middle + Math.sin(a) * r * cell * 12.5, 0).add(look.scale(-1.6));
			puff(at, to, grey(14, 38), (float) (3.6 * size), 150 + RANDOM.nextInt(40), 0.8F);
		}
		for (int y = 0; y < SKULL.length; y++) for (int x = 0; x < SKULL[y].length(); x++) {
			if (SKULL[y].charAt(x) != '#') continue;
			Vec3 to = right.scale((x - 10.5 + (RANDOM.nextDouble() - 0.5) * 0.4) * -cell).add(0, middle + (9.5 - y + (RANDOM.nextDouble() - 0.5) * 0.4) * cell, 0).add(look.scale(1.2));
			puff(at, to, grey(205, 246), (float) (1.35 * size), 150 + RANDOM.nextInt(30), 0.95F);
		}
	}

	/** Red paper from the ordinary ones, sparks in gold or in all colours from the others. */
	private static void confetti(Vec3 at, Boeller.Kind kind, String rare, float size) {
		ClientLevel level = Minecraft.getInstance().level;
		double fast = 0.18 + 0.1 * kind.ordinal();
		for (int i = 0; i < 14 + 12 * kind.ordinal(); i++) {
			Vec3 v = ball().scale(fast * (0.4 + RANDOM.nextDouble()));
			level.addParticle(new DustParticleOptions(i % 3 == 0 ? 0xF4E6C0 : kind == Boeller.Kind.SCREAMER || kind == Boeller.Kind.UNINSTALLER ? 0x2A2322 : 0xC8202A, 1.1F), true, true, at.x + v.x * 3, at.y + 0.2 + Math.abs(v.y) * 3, at.z + v.z * 3, v.x, v.y, v.z);
			if (i % 2 == 0) level.addParticle(ParticleTypes.LAVA, true, true, at.x, at.y + 0.2, at.z, 0, 0, 0);
		}
		if (rare.isEmpty()) return;
		for (int i = 0; i < 70 + 40 * kind.ordinal(); i++) {
			Vec3 way = ball().scale((1.5 + 1.8 * kind.ordinal()) * size * (0.7 + 0.5 * RANDOM.nextDouble()));
			Trip.shine(at.add(0, 0.4, 0), way.scale(0.1), rare.equals("gold") ? 0xFF000000 | Style.mix(0xFFFFB31E, 0xFFFFF0A0, RANDOM.nextFloat()) : 0xFF000000 | Flavour.rainbow(RANDOM.nextFloat()), 0.35F + 0.1F * kind.ordinal(), 24 + RANDOM.nextInt(26));
		}
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		for (Blast b : BLASTS) {
			float t = now - b.since;
			int k = b.kind.ordinal();
			float flash = 1 - t / (4 + k);
			Vec3 at = b.at.add(0, 0.2, 0);
			if (flash > 0) {
				float r = new float[]{1.2F, 2.6F, 3.6F, 6, 14}[k] * b.size * (0.6F + 0.4F * (1 - flash));
				World3D.flare(pose, out, camera, at, r, Style.alpha(0xFFFFF6D8, flash), Style.alpha(0xFFFF8A2A, 0));
				World3D.flare(pose, out, camera, at, r * 0.5F, Style.alpha(0xFFFFFFFF, flash), Style.alpha(0xFFFFE08A, 0));
			}
			if (k == 0) continue;
			// Runs along the floor, and with the big ones once more through the air.
			float long_ = new float[]{0, 8, 12, 14, 26}[k], p = t / long_;
			if (p < 1) {
				double r = new double[]{0, 5, 8, 11, 30}[k] * b.size * Style.easeOut(p);
				int colour = b.kind == Boeller.Kind.SCREAMER ? 0xFFDDE8FF : 0xFFFFE2B8;
				World3D.ring(pose, out, camera, at, Math.max(0, r - 1 - k * 0.6), r, 0, Style.alpha(colour, 0.75F * (1 - p)));
				if (k >= 3) for (int i = 1; i < 4; i++) World3D.ring(pose, out, camera, at.add(0, r * 0.2 * i, 0), Math.max(0, r * (1 - 0.07 * i * i) - 1.2), r * (1 - 0.07 * i * i), 0, Style.alpha(colour, 0.32F * (1 - p)));
			}
			if (b.kind == Boeller.Kind.SCREAMER) for (int i = 0; i < 3; i++) {
				float w = (t - i * 3) / 12;
				if (w > 0 && w < 1) World3D.flare(pose, out, camera, at, 9 * w * b.size, 0, Style.alpha(0xFFBFD4FF, 0.35F * (1 - w)));
			}
		}
	}

	// ------------------------------------------------------------------ fuse

	static void tick(ClientLevel level, float now) {
		BLASTS.removeIf(b -> now - b.since > 30);
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) return;
		for (Cracker c : level.getEntitiesOfClass(Cracker.class, AABB.ofSize(client.player.position(), 96, 96, 96))) {
			spark(level, c.position().add(0, 0.34, 0));
			if (c.tickCount % 2 == 0) level.addParticle(ParticleTypes.SMOKE, c.getX(), c.getY() + 0.36, c.getZ(), 0, 0.02, 0);
		}
		for (AbstractClientPlayer p : level.players()) {
			float lit = FeastView.lit(p, 0);
			if (lit < 0) continue;
			boolean own = p == client.player && client.options.getCameraType().isFirstPerson(), right = (p.getUsedItemHand() == net.minecraft.world.InteractionHand.MAIN_HAND) == (p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
			Vec3 look = p.getViewVector(1), up = Vec3.directionFromRotation(p.getXRot() - 90, p.getYRot()), side = look.cross(up).scale(right ? 1 : -1);
			Vec3 at = own ? p.getEyePosition().add(look.scale(0.72)).add(side.scale(0.38)).add(up.scale(-0.05 - 0.12 * lit))
					: p.getEyePosition().add(0, 0.12 - 0.12 * lit, 0).add(look.scale(0.75)).add(side.scale(0.36));
			if (p.tickCount % (own ? 2 : 1) == 0) spark(level, at);
			if (p.tickCount % 3 == 0) level.addParticle(ParticleTypes.SMOKE, at.x, at.y, at.z, 0, 0.015, 0);
		}
		int since = since();
		if (since >= 0 && since != deaf) {
			deaf = since;
			var ring = BuiltInRegistries.SOUND_EVENT.getValue(Lockout.id("boeller.tinnitus"));
			if (ring != null) UiSounds.play(ring, 1, 0.8F);
		}
	}

	private static void spark(ClientLevel level, Vec3 at) {
		if (RANDOM.nextInt(5) == 0) level.addParticle(ParticleTypes.SMALL_FLAME, at.x, at.y, at.z, 0, 0.01, 0);
		level.addParticle(new DustParticleOptions(RANDOM.nextBoolean() ? 0xFFD257 : 0xFF8A2B, 0.3F), at.x, at.y, at.z, RANDOM.nextGaussian() * 0.03, 0.03, RANDOM.nextGaussian() * 0.03);
		for (int i = 0; i < 2; i++) level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, RANDOM.nextGaussian() * 0.5, 0.4, RANDOM.nextGaussian() * 0.5);
	}

	// ------------------------------------------------------------------ ears

	private static int since() {
		return ClientMatch.present && ClientMatch.isEvents() && ClientMatch.state.isPlaying() ? ClientMatch.raw.getCompoundOrEmpty("events").getIntOr("deaf", -1) : -1;
	}

	/** 0 to 1, how much of the bang is still in the head. */
	static float deaf() {
		int since = since();
		if (since < 0) return 0;
		float t = EventView.now() - since;
		return Math.min(1, t / 4) * Style.easeInOut((Bangs.DEAF - t) / 150);
	}

	static boolean any() {
		return since() >= 0;
	}

	/** Everything sounds as if through a wall. */
	public static float volume(SoundSource source) {
		return source == SoundSource.UI || !Minecraft.getInstance().isSameThread() ? 1 : 1 - 0.88F * deaf();
	}

	static void pictures(List<Identifier> list) {
		EventBends.level(list, "dizzy", deaf());
	}

	static float roll() {
		return 10 * deaf() * Mth.sin(EventView.now() * 0.14F) * (EventView.calm() ? 0.25F : 1);
	}

	/** The way straight ahead is not straight. */
	static Input stagger(Input in) {
		float strong = deaf();
		if (strong < 0.2F || !(in.forward() || in.backward() || in.left() || in.right())) return in;
		double sway = Math.sin(ClientMatch.running * 0.11);
		return new Input(in.forward(), in.backward(), in.left() || sway > 1.1 - strong, in.right() || sway < strong - 1.1, in.jump(), in.shift(), false);
	}

	/** White at the edges, like after looking into a lamp. */
	static void draw(Draw d) {
		float strong = deaf();
		if (strong <= 0.02F) return;
		float w = d.width(), h = d.height(), pulse = 0.85F + 0.15F * Mth.sin(EventView.now() * 0.35F);
		for (int i = 0; i < 14; i++) {
			float a = 0.2F * strong * pulse * (1 - i / 14F) * (1 - i / 14F), deep = 4;
			int colour = Style.alpha(0xFFFFFFFF, a);
			d.rect(i * deep, i * deep, w - 2 * i * deep, deep, colour);
			d.rect(i * deep, h - (i + 1) * deep, w - 2 * i * deep, deep, colour);
			d.rect(i * deep, (i + 1) * deep, deep, h - 2 * (i + 1) * deep, colour);
			d.rect(w - (i + 1) * deep, (i + 1) * deep, deep, h - 2 * (i + 1) * deep, colour);
		}
	}
}
