package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.CameraRig;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Looks of the fairground events: volcano, tax notice and commercials. */
final class EventCarnival {
	private record Bomb(Vec3 from, Vec3 to, float at, int ticks) {
	}

	private static final RandomSource RANDOM = RandomSource.create();
	private static final List<Bomb> BOMBS = new ArrayList<>();
	private static CompoundTag spot;
	private static float spotSince;
	private static float lagSince = -1000;
	private static int lagTicks;

	private EventCarnival() {
	}

	static void clear() {
		BOMBS.clear();
		spot = null;
		lagSince = -1000;
	}

	static boolean accept(String what, CompoundTag tag, Vec3 at, float now) {
		switch (what) {
			case "lavabomb" -> BOMBS.add(new Bomb(new Vec3(tag.getDoubleOr("fx", 0), tag.getDoubleOr("fy", 0), tag.getDoubleOr("fz", 0)), at, now, tag.getIntOr("ticks", 40)));
			case "ad" -> {
				spot = tag;
				spotSince = now;
			}
			case "lag" -> {
				lagSince = now;
				lagTicks = tag.getIntOr("ticks", 26);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void tick(ClientLevel level) {
		float now = EventView.now();
		BOMBS.removeIf(b -> now > b.at + b.ticks);
		if (EventView.get("ad_break") == null) spot = null;
		for (Bomb b : BOMBS) {
			Vec3 at = arc(b, now);
			level.addAlwaysVisibleParticle(ParticleTypes.FLAME, true, at.x, at.y, at.z, 0, 0, 0);
			level.addAlwaysVisibleParticle(ParticleTypes.LARGE_SMOKE, true, at.x + RANDOM.nextGaussian() * 0.2, at.y, at.z + RANDOM.nextGaussian() * 0.2, 0, 0.03, 0);
		}
	}

	/** @return true if the event has its own look here and needs no marker */
	static boolean render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, float now, float partial) {
		CompoundTag data = live.data();
		switch (live.id()) {
			case "tornado", "tsunami" -> {
				// TornadoView and TsunamiView draw them, also while they still fade away.
			}
			case "volcano" -> {
				Vec3 at = EventView.point(data.getCompoundOrEmpty("volcano"));
				if (at != null) volcano(pose, out, camera, live, at, now);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	private static Vec3 flat(double angle) {
		return new Vec3(Math.sin(angle), 0, Math.cos(angle));
	}

	// ------------------------------------------------------------------ volcano

	private static void volcano(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live live, Vec3 at, float now) {
		float age = now - live.begin();
		if (age < 0) {
			float pulse = 0.5F + 0.5F * Mth.sin(now * 0.5F);
			for (int i = 0; i < 3; i++) World3D.ring(pose, out, camera, at.add(0, 0.1 + i * 0.02, 0), 2.2 * i, 2.2 * i + 0.5, Style.alpha(0xFFFF6A20, 0.4F + 0.4F * pulse), 0);
			return;
		}
		float hot = Math.min(Style.easeOut((age - 90) / 20), Style.easeOut(live.left() / 20F));
		if (hot <= 0) return;
		Vec3 mouth = at.add(0, 10.1, 0);
		World3D.flare(pose, out, camera, mouth.add(0, 0.6, 0), 3.4F + 0.4F * Mth.sin(now * 0.4F), Style.alpha(0xFFFFB040, 0.75F * hot), 0x00FF3010);
		EventWorld.column(pose, out, camera, mouth, 1.2, 3, 15, 0xFFFF7A20, 0.3F * hot);
		// Glowing cracks run down the slope.
		for (int i = 0; i < 7; i++) {
			Vec3 way = flat(i * 0.9 + 0.3), before = mouth.add(0, -0.1, 0).add(way.scale(0.9));
			for (int k = 1; k <= 8; k++) {
				Vec3 next = mouth.add(0, -k * 1.12, 0).add(flat(i * 0.9 + 0.3 + 0.12 * Math.sin(k * 2.1 + i)).scale(1.5 + k * 0.78));
				float glow = (0.45F + 0.4F * Mth.sin(now * 0.18F - k * 0.8F + i)) * hot;
				Vec3 side = new Vec3(way.z, 0, -way.x).scale(0.2);
				World3D.glow(pose, out, camera, before.add(side), before.subtract(side), next.subtract(side), next.add(side), Style.alpha(0xFFFFA030, glow), Style.alpha(0xFFFF4A10, glow));
				before = next;
			}
		}
		for (Bomb b : BOMBS) {
			float t = (now - b.at) / b.ticks;
			Vec3 p = arc(b, now);
			World3D.block(pose, out, camera, p, "magma_block", 0.8F, 0.75F, 0.8F, now * 17, now * 13);
			World3D.flare(pose, out, camera, p, 1.3F, 0xB0FFA030, 0x00FF3010);
			World3D.ring(pose, out, camera, b.to.add(0, 0.12, 0), 2.5 * t, 2.5 * t + 0.2, 0xD0FF5020, 0xD0FF5020);
			World3D.ring(pose, out, camera, b.to.add(0, 0.1, 0), 2.4, 2.6, 0xA0FF5020, 0);
		}
	}

	private static Vec3 arc(Bomb b, float now) {
		double t = Math.clamp((now - b.at) / b.ticks, 0, 1);
		return b.from.lerp(b.to, t).add(0, Math.sin(Math.PI * t) * 11, 0);
	}




	// ------------------------------------------------------------------ on the screen

	/** @return true if the event draws something of its own */
	static boolean draw(Draw d, EventView.Live l) {
		if (CameraRig.onStage()) return false;
		float now = EventView.now();
		switch (l.id()) {
			case "tax_inspector" -> notice(d, l, now);
			case "ad_break" -> commercial(d, now);
			case "lag" -> connection(d, now);
			default -> {
				return false;
			}
		}
		return true;
	}

	/** A form with a stamp, as it should be. */
	private static void notice(Draw d, EventView.Live l, float now) {
		if (!l.data().contains("item")) return;
		boolean paid = l.data().getBooleanOr("paid", false);
		float in = Style.easeOut((now - l.begin()) / 10), w = 118, h = 74;
		float x = d.width() - (w + 8) * in, y = d.height() * 0.36F;
		d.rect(x + 2, y + 2, w, h, 0x60000000);
		d.rect(x, y, w, h, 0xFFF3EDDC);
		d.rect(x, y, w, 13, 0xFF2F4858);
		d.text(Component.translatable("event.lockout.tax_inspector.title"), x + 6, y + 3, 0.85F, 0xFFFFFFFF);
		d.text(Component.translatable("event.lockout.tax_inspector.due"), x + 6, y + 18, 0.7F, 0xFF7A2020);
		d.item(l.data().getStringOr("item", "paper"), x + 18, y + 40, 20);
		d.text(Component.literal(l.data().getIntOr("count", 1) + " ×"), x + 34, y + 30, 1.1F, 0xFF202020);
		d.fitted(dev.lockout.client.ui.Panel.stack(l.data().getStringOr("item", "paper")).getHoverName(), x + 34, y + 42, 0.8F, w - 40, 0xFF404040);
		d.rect(x + 6, y + 56, w - 12, 0.7F, 0xFFB8AE96);
		if (!paid) {
			d.fitted(Component.translatable("event.lockout.tax_inspector.how"), x + 6, y + 61, 0.7F, w - 12, 0xFF2F4858);
			return;
		}
		d.g.pose().pushMatrix();
		d.g.pose().translate(x + w / 2, y + h / 2 + 6);
		d.g.pose().rotate(-0.22F);
		d.frame(-34, -10, 68, 20, 0xFFC02A2A);
		d.frame(-32, -8, 64, 16, 0xFFC02A2A);
		d.fittedCentered(Component.translatable("event.lockout.tax_inspector.stamp"), 0, -5, 1.4F, 58, 0xFFC02A2A);
		d.g.pose().popMatrix();
	}

	private static final String[] ICONS = {"golden_carrot", "slime_block", "creeper_head", "torch", "ender_pearl", "bread", "poppy", "bee_nest"};
	private static final int[] BRANDS = {0xFFE09A20, 0xFF55B04A, 0xFF2E7D4F, 0xFFD9622B, 0xFF1F6E78, 0xFFB07A3C, 0xFFC64A5A, 0xFFE0B020};

	/** Whether the advertisement has been on long enough. */
	static boolean skippable() {
		return spot != null && spot.getIntOr("spot", -1) >= 0 && EventView.now() - spotSince >= spot.getIntOr("skip", 100);
	}

	/** Loud colours, big promise, small button. */
	private static void commercial(Draw d, float now) {
		if (spot == null || spot.getIntOr("spot", -1) < 0) return;
		int which = Math.clamp(spot.getIntOr("spot", 0), 0, ICONS.length - 1);
		float age = now - spotSince, w = Math.min(230, d.width() - 20), h = 92;
		float in = Style.easeBack(age / 9);
		float x = d.width() / 2F - w / 2, y = d.height() * 0.27F - (1 - in) * 150;
		int brand = BRANDS[which];
		d.rect(x + 3, y + 3, w, h, 0x70000000);
		d.rect(x, y, w, h, Style.mix(brand, 0xFF000000, 0.35F));
		// Rays behind the product.
		for (int i = 0; i < 6; i++) d.rect(x + 4 + i * 11, y + 14, 5.5F, h - 32, Style.alpha(Style.mix(brand, 0xFFFFFFFF, 0.35F), 0.35F + 0.2F * Mth.sin(now * 0.2F + i)));
		d.rect(x, y, w, 12, 0xFF101217);
		d.text(Component.translatable("event.lockout.ad_break.label", spot.getIntOr("number", 1)), x + 5, y + 2.5F, 0.75F, Style.GOLD);
		d.item(ICONS[which], x + 36, y + 45, 40 + 5 * Mth.sin(now * 0.22F));
		d.fitted(Component.translatable("event.lockout.ad_break.t" + which), x + 76, y + 19, 1.5F, w - 82, 0xFFFFFFFF);
		d.wrapped(Component.translatable("event.lockout.ad_break.d" + which), x + 76, y + 36, 0.85F, w - 84, 0xFFFFF4DC, false);
		int skip = (int) Math.ceil((spot.getIntOr("skip", 100) - age) / 20), free = (int) Math.ceil((spot.getIntOr("ticks", 190) - age) / 20);
		d.plate(x, y + h - 16, w, 16, 1);
		d.fitted(Component.translatable("event.lockout.ad_break.free", Math.max(0, free)), x + 5, y + h - 11, 0.8F, w / 2 - 8, Style.WARM);
		Component button = skip > 0 ? Component.translatable("event.lockout.ad_break.wait", skip) : Component.translatable("event.lockout.ad_break.skip");
		float bw = w / 2 - 6;
		d.rect(x + w - bw - 3, y + h - 14, bw, 12, skip > 0 ? 0xFF33363F : 0xFFF4EFE3);
		d.fittedCentered(button, x + w - bw / 2 - 3, y + h - 11, 0.8F, bw - 6, skip > 0 ? Style.MUTED : 0xFF101217);
	}

	private static void connection(Draw d, float now) {
		float age = now - lagSince;
		boolean bad = age >= 0 && age < lagTicks;
		// Bars of the connection, top right.
		float x = d.width() - 24;
		for (int i = 0; i < 5; i++) d.rect(x + i * 3.6F, 16 - i * 2, 2.6F, 3 + i * 2, bad ? i == 0 ? Style.BAD : 0x60FFFFFF : i < 2 + (int) (Util.getMillis() / 700 % 3) ? 0xFFFFC83D : 0x60FFFFFF);
		d.right(Component.literal((bad ? 9999 : 340 + (int) (Util.getMillis() / 300 % 7) * 61) + " ms"), x - 4, 10, 0.8F, bad ? Style.BAD : Style.GOLD);
		if (!bad) return;
		d.rect(0, 0, d.width(), d.height(), 0x50101217);
		d.centeredShadowed(Component.translatable("event.lockout.lag.lost"), d.width() / 2F, d.height() * 0.36F, 1.5F, 0xFFFFFFFF);
		d.centeredShadowed(Component.translatable("event.lockout.lag.wait"), d.width() / 2F, d.height() * 0.36F + 17, 0.9F, Style.MUTED);
		for (int i = 0; i < 8; i++) {
			double a = i * Math.PI / 4;
			float lit = 1 - (float) ((i - now * 0.6 % 8 + 8) % 8) / 8;
			d.rect((float) (d.width() / 2F + Math.sin(a) * 10 - 1.5), (float) (d.height() * 0.36F + 44 - Math.cos(a) * 10 - 1.5), 3, 3, Style.alpha(0xFFFFFFFF, 0.2F + 0.8F * lit));
		}
	}
}
