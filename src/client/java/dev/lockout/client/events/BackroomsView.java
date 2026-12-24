package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.client.CameraRig;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.events.Backrooms;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Random;

/** Through the floor, along the corridors and back, all of it on an old tape. */
public final class BackroomsView {
	private static final Identifier FACE = Lockout.id("textures/entity/herobrine.png");

	/** The tubes. Never quiet, only sometimes louder. */
	private static final class Hum extends AbstractTickableSoundInstance {
		private final float loud;

		Hum(SoundEvent sound, float pitch, float loud) {
			super(sound, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
			this.loud = loud;
			this.pitch = pitch;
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
			if (!inside()) stop();
			volume = Math.max(0.01F, loud * (0.8F + 0.2F * Mth.sin(EventView.now() * 0.13F)) * (dark() ? 0.15F : 1));
		}
	}

	private static float fellAt = -1;
	private static float roseAt = -1;
	private static float fallYaw;
	private static Vec3 fallFrom = Vec3.ZERO;
	private static long scaredAt;
	private static ItemStack found = ItemStack.EMPTY;
	private static String foundKey = "";
	private static long foundAt;
	private static boolean humming;
	private static float steps;

	private BackroomsView() {
	}

	static void clear() {
		fellAt = roseAt = -1;
		scaredAt = 0;
		found = ItemStack.EMPTY;
		foundAt = 0;
		humming = false;
	}

	private static EventView.Live live() {
		EventView.Live l = EventView.get("backrooms");
		return l != null && l.started() ? l : null;
	}

	private static boolean dark() {
		EventView.Live l = live();
		return l != null && l.data().getBooleanOr("dark", false);
	}

	/** Really there, not only on the way. */
	public static boolean inside() {
		return live() != null && EventView.room();
	}

	private static float falling() {
		float t = EventView.now() - fellAt;
		return fellAt < 0 || t < 0 || t > Backrooms.FALL + Backrooms.LAND ? -1 : t;
	}

	private static float rising() {
		float t = EventView.now() - roseAt;
		return roseAt < 0 || t < 0 || t > Backrooms.RISE + Backrooms.HOME ? -1 : t;
	}

	/** While the camera is on its own way, the feet stand still. */
	static boolean busy() {
		return falling() >= 0 || rising() >= 0;
	}

	static boolean accept(String what, CompoundTag tag) {
		LocalPlayer player = Minecraft.getInstance().player;
		switch (what) {
			case "noclip" -> {
				fellAt = EventView.now();
				roseAt = -1;
				fallYaw = player.getYRot();
				fallFrom = player.getEyePosition();
				EventCamera.shake(0.5F);
			}
			case "escape" -> {
				roseAt = EventView.now();
				fellAt = -1;
				fallYaw = player.getYRot();
				fallFrom = player.getEyePosition();
				UiSounds.play(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1, 0.5F);
			}
			case "scare" -> {
				scaredAt = Util.getMillis();
				EventCamera.shake(1);
				EventCamera.kick(18);
			}
			case "found" -> {
				found = tag.read("item", ItemStack.CODEC, Minecraft.getInstance().level.registryAccess().createSerializationContext(NbtOps.INSTANCE)).orElse(ItemStack.EMPTY);
				foundKey = tag.getStringOr("key", "");
				foundAt = Util.getMillis();
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void tick() {
		if (!inside()) {
			humming = false;
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (!humming) {
			humming = true;
			client.getSoundManager().play(new Hum(SoundEvents.BEACON_AMBIENT, 1.75F, 0.32F));
			client.getSoundManager().play(new Hum(SoundEvents.CONDUIT_AMBIENT, 0.5F, 0.25F));
		}
		// Wet carpet under the own shoes.
		LocalPlayer player = client.player;
		float walked = (float) player.getDeltaMovement().horizontalDistance();
		steps += player.onGround() ? walked : 0;
		if (steps > (player.isSprinting() ? 0.62F : 0.5F) * 3) {
			steps = 0;
			UiSounds.play(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace("block.wet_grass.step")), 0.35F, 0.7F);
		}
		if (client.level.getRandom().nextInt(500) == 0) UiSounds.play(SoundEvents.AMBIENT_CAVE.value(), 0.6F, 0.6F + client.level.getRandom().nextFloat() * 0.4F);
	}

	static void pictures(List<Identifier> list) {
		if (rising() >= 0) list.add(Lockout.id("rewind"));
		else if (inside()) EventBends.level(list, "backrooms", scaredAt > Util.getMillis() - 900 ? 1 : 0.75F);
		else if (falling() >= 0) EventBends.level(list, "backrooms", Math.min(1, falling() / 20));
	}

	/** The fall and the way back are the same film, once forwards and once backwards. */
	static CameraRig.Shot shot(float partial) {
		LocalPlayer player = Minecraft.getInstance().player;
		float fov = Minecraft.getInstance().options.fov().get();
		float t = falling();
		if (t >= 0) {
			if (t < Backrooms.FALL && !EventView.room()) return through(fallFrom, fallYaw, t, fov);
			return land(player.getEyePosition(partial), player.getViewYRot(partial), Math.max(0, t - Backrooms.FALL), fov);
		}
		t = rising();
		if (t < 0) return null;
		if (t < Backrooms.RISE && EventView.room()) {
			// First flat on the floor again, then through the ceiling.
			if (t < 14) return land(fallFrom, fallYaw, 34 * (1 - Style.easeInOut(t / 14)), fov);
			float up = (t - 14) / (Backrooms.RISE - 14);
			roll(80 + up * 60);
			return new CameraRig.Shot(fallFrom.add(0, -1.3 + 1.2 + up * up * 16, 0), fallYaw + up * 40, 30 * (1 - up) + 60 * up, fov + 15 * up);
		}
		float back = Math.max(0, t - Backrooms.RISE) / Backrooms.HOME;
		return through(player.getEyePosition(partial), player.getViewYRot(partial), (1 - Style.easeOut(back)) * (Backrooms.FALL - 6), fov);
	}

	/** The floor gives way, and then there is nothing any more that could hold somebody. */
	private static CameraRig.Shot through(Vec3 eye, float yaw, float t, float fov) {
		float slip = Math.min(1, t / 9), drop = Math.max(0, t - 9);
		double deep = 0.55 * Style.easeInOut(slip) + drop * drop * 0.021 + drop * 0.1;
		float spin = EventView.calm() ? 0.25F : 1, turn = drop / 39;
		roll(spin * (Mth.sin(slip * 3) * 7 + turn * turn * 210));
		float pitch = Mth.lerp(Style.easeInOut(Math.min(1, drop / 16)), 14 * slip, -78 + 30 * turn);
		return new CameraRig.Shot(eye.subtract(0, deep, 0), yaw + spin * turn * 70, pitch, fov + 24 * turn);
	}

	/** Out of the ceiling, onto the carpet, lies there for a moment and gets up. */
	private static CameraRig.Shot land(Vec3 eye, float yaw, float t, float fov) {
		float floor = 1.36F;
		if (t < 7) {
			float f = t / 7;
			roll(-60 + 140 * f);
			return new CameraRig.Shot(eye.add(0, 1.1 - (1.1 + floor) * f * f, 0), yaw - 50 * (1 - f), -40 + 50 * f, fov + 15);
		}
		float bounce = Math.max(0, 1 - (t - 7) / 8), up = Style.easeInOut(Math.clamp((t - 30) / 26F, 0, 1));
		roll(80 * (1 - up) + Mth.sin(t * 1.4F) * 5 * bounce);
		return new CameraRig.Shot(eye.add(0, -floor * (1 - up) + Math.abs(Mth.sin(t * 0.8F)) * 0.09 * bounce, 0), yaw + 6 * Mth.sin(up * 3.14F), 6 * (1 - up) - 14 * Mth.sin(up * 3.14F), fov + 15 * (1 - up));
	}

	private static void roll(float degrees) {
		CameraRig.tilt(degrees, CameraRig.zoom());
	}

	static void draw(Draw d, EventView.Live l) {
		if (!l.started()) return;
		float w = d.width(), h = d.height(), mid = w / 2, now = EventView.now();
		float t = falling(), r = rising();
		if (t >= 0) {
			float black = t < Backrooms.FALL ? Math.clamp((t - Backrooms.FALL + 9) / 7F, 0, 1) : Math.clamp(1 - (t - Backrooms.FALL - 1) / 5F, 0, 1);
			if (!EventView.room() && t >= Backrooms.FALL) black = 1;
			d.rect(0, 0, w, h, Style.alpha(0xFF050400, black));
			noise(d, Math.max(t < 9 ? 0.5F : 0.12F, black * 0.8F), now);
		}
		if (r >= 0) {
			float cut = 1 - Math.abs(r - Backrooms.RISE) / 5F;
			if (cut > 0) d.rect(0, 0, w, h, Style.alpha(0xFFFFFFFF, cut));
			noise(d, 0.35F, now);
			for (int i = 0; i < 2; i++) for (int k = 0; k < 9; k++) d.rect(24 + i * 11 + 9 - k, 26 + 0 - k + 9, 1.2F, k * 2 + 1, (int) (now / 6) % 2 == 0 ? 0xFFFFFFFF : 0x90FFFFFF);
			d.text(Component.translatable("event.lockout.backrooms.rewind"), 52, 31, 1.2F, 0xFFFFFFFF);
			d.centeredShadowed(Component.translatable("event.lockout.backrooms.out"), mid, h * 0.3F, 1.8F, Style.GOOD);
			return;
		}
		if (!inside()) return;
		tape(d, l, now);
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (l.data().contains("he") && client.level.getEntity(l.data().getIntOr("he", -1)) instanceof LivingEntity he) {
			float near = Math.clamp(1 - (he.distanceTo(player) - 2) / 16, 0, 1);
			Figures.edge(d, 0xFF000000, near * 1.1F);
			if (near > 0.2F) noise(d, near * 0.3F, now);
		}
		if (l.data().getBooleanOr("dark", false)) Figures.edge(d, 0xFF000000, 0.9F);
		int until = l.data().getIntOr("compass", 0);
		if (until > now) needle(d, l, player, mid, (until - now) / 300F);
		float age = (Util.getMillis() - foundAt) / 1000F;
		if (!found.isEmpty() && age < 3.2F) {
			float in = Style.easeBack(Math.min(1, age / 0.35F)), out = Math.min(1, (3.2F - age) * 3);
			d.item(found, mid, h * 0.6F, 34 * in * out);
			d.centeredShadowed(Component.translatable("event.lockout.backrooms.found_" + foundKey), mid, h * 0.6F + 24, 1.1F, Style.alpha(Style.WARM, out));
		}
		if (t < 0 && now - l.begin() < Backrooms.FALL + Backrooms.LAND + 90) d.centeredShadowed(Component.translatable("event.lockout.backrooms.find"), mid, h * 0.28F, 1.5F, Style.GOLD);
		scare(d);
	}

	/** His face, for the blink of an eye. */
	private static void scare(Draw d) {
		float age = (Util.getMillis() - scaredAt) / 1000F;
		if (age > 0.75F) return;
		float w = d.width(), h = d.height(), size = h * (0.75F + age * 1.3F), shake = EventView.calm() ? 0 : 9 * Mth.sin(age * 90);
		d.rect(0, 0, w, h, Style.alpha(0xFF000000, Math.min(1, (0.75F - age) * 5)));
		if (age < 0.6F) {
			int s = (int) size, x = (int) (w / 2 - size / 2 + shake), y = (int) (h / 2 - size / 2);
			d.g.blit(GuiPipeline.TEXTURED, FACE, x, y, 8, 8, s, s, 8, 8, 64, 64);
			float cell = size / 8;
			for (int eye : new int[]{1, 5}) for (int ring = 5; ring >= 0; ring--) d.rect(x + eye * cell - ring * 4, y + 4 * cell - ring * 4, cell * 2 + ring * 8, cell + ring * 8, Style.alpha(0xFFFFFFFF, ring == 0 ? 1 : 0.13F));
		}
	}

	/** Somebody films this, and nobody knows who. */
	private static void tape(Draw d, EventView.Live l, float now) {
		float w = d.width(), h = d.height();
		int white = 0xD8FFFFFF, seconds = (int) ((now - l.begin()) / 20), frames = (int) (now * 1.5F) % 30;
		for (int i = 0; i < 4; i++) {
			float x = i % 2 == 0 ? 14 : w - 14 - 18, y = i < 2 ? 14 : h - 32;
			d.rect(x, i < 2 ? 14 : h - 15.2F, 18, 1.2F, white);
			d.rect(i % 2 == 0 ? 14 : w - 15.2F, y, 1.2F, 18, white);
		}
		if ((int) (now / 12) % 2 == 0) d.rect(w - 62, 22, 6, 6, 0xFFFF2A1E);
		d.text(Component.literal("REC"), w - 52, 21, 1, white);
		d.right(Component.literal(String.format("%02d:%02d:%02d", seconds / 60, seconds % 60, frames)), w - 22, 34, 0.9F, white);
		d.right(Component.literal("SEP 23 1996"), w - 22, h - 30, 0.9F, white);
		noise(d, 0.05F, now);
		if (seconds % 13 == 7) {
			float y = (now * 7) % h;
			d.rect(0, y, w, 3, 0x30FFFFFF);
			d.rect(0, y + 5, w, 1, 0x40FFFFFF);
		}
	}

	private static void noise(Draw d, float strength, float now) {
		if (strength < 0.02F) return;
		Random r = new Random((long) (now * 1.7F));
		for (int i = 0; i < 70 * strength + 4; i++) {
			float y = r.nextFloat() * d.height(), x = r.nextFloat() * d.width(), w = r.nextFloat() * 60 * (0.4F + strength);
			d.rect(x, y, w, 1, Style.alpha(r.nextBoolean() ? 0xFFFFFFFF : 0xFF000000, strength * (0.2F + r.nextFloat() * 0.5F)));
		}
	}

	private static void needle(Draw d, EventView.Live l, LocalPlayer player, float mid, float left) {
		Vec3 way = EventView.point(l.data().getCompoundOrEmpty("exit")).subtract(player.position());
		float angle = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-way.x, way.z)) - player.getYRot());
		float y = 30, wide = 74;
		d.rect(mid - wide, y, wide * 2, 14, 0x90101217);
		d.rect(mid - wide, y + 13, wide * 2 * left, 1, Style.GOLD);
		float x = mid + Math.clamp(angle / 90F, -1, 1) * (wide - 6);
		d.rect(x - 1, y - 2, 3, 16, Style.GOOD);
		d.centeredShadowed(Component.translatable("event.lockout.backrooms.exit", (int) way.horizontalDistance()), mid, y + 18, 0.9F, Style.GOOD);
	}

	static boolean render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live l, float now, float partial) {
		if (!l.id().equals("backrooms")) return false;
		if (!inside() || !l.data().contains("exit")) return true;
		Direction side = Direction.from2DDataValue(l.data().getIntOr("side", 0));
		Vec3 exit = EventView.point(l.data().getCompoundOrEmpty("exit")), in = new Vec3(-side.getStepX(), 0, -side.getStepZ()), across = new Vec3(in.z, 0, -in.x);
		// Light falls out of the open door.
		float beat = 0.8F + 0.2F * Mth.sin(now * 0.21F);
		Vec3 a = exit.add(across.scale(0.5)).add(in.scale(0.52)), b = exit.subtract(across.scale(0.5)).add(in.scale(0.52));
		World3D.glow(pose, out, camera, a.add(0, 0.02, 0), b.add(0, 0.02, 0), b.subtract(across.scale(1.3)).add(in.scale(6)).add(0, 0.02, 0), a.add(across.scale(1.3)).add(in.scale(6)).add(0, 0.02, 0), Style.alpha(0xFFFFFFFF, 0.55F * beat), Style.alpha(0xFFBFFFD8, 0));
		World3D.glow(pose, out, camera, a, b, b.add(0, 2, 0), a.add(0, 2, 0), Style.alpha(0xFFFFFFFF, 0.8F * beat), Style.alpha(0xFFFFFFFF, 0.8F * beat));
		World3D.flare(pose, out, camera, exit.add(in.scale(0.7)).add(0, 1.1, 0), 2.6F * beat, Style.alpha(0xFFE8FFF0, 0.5F), 0);
		World3D.label(pose, out, camera, exit.add(in.scale(0.8)).add(0, 2.75, 0), Component.translatable("event.lockout.backrooms.sign"), 0.045F, 0xFF3BFF7A);
		if (l.data().contains("he") && Minecraft.getInstance().level.getEntity(l.data().getIntOr("he", -1)) instanceof LivingEntity he) {
			// Nothing in them, and still they shine.
			Vec3 look = Vec3.directionFromRotation(he.getViewXRot(partial), he.getYHeadRot()), flat = new Vec3(-look.z, 0, look.x).normalize();
			Vec3 head = he.getPosition(partial).add(0, 1.62, 0).add(look.scale(0.27));
			for (int s = -1; s <= 1; s += 2) World3D.flare(pose, out, camera, head.add(flat.scale(0.12 * s)), 0.17F, 0xD0FFFFFF, 0x00FFFFFF);
		}
		return true;
	}
}
