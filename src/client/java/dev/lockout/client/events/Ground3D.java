package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** What opens in the ground: jets of water. */
final class Ground3D {
	private record Vent(Vec3 at, float bursts) {
	}

	private static final List<Vent> VENTS = new ArrayList<>();
	/** In these something heavy comes down from the sky. */
	private static final List<String> RAINS = List.of("anvil_rain", "creeper_rain", "chicken_rain", "item_rain", "fish_rain", "food_drop", "arrow_rain", "tnt_snake", "jackpot_drops");

	private Ground3D() {
	}

	static void clear() {
		VENTS.clear();
	}

	static void vent(Vec3 at, float bursts) {
		Vec3 floor = World3D.ground(at.add(0, 0.4, 0), 3);
		VENTS.add(new Vent(floor == null ? at : floor, bursts));
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		VENTS.removeIf(v -> now > v.bursts + 22);
		for (Vent v : VENTS) jet(pose, out, camera, v, now);
		for (String id : RAINS) if (EventView.active(id)) {
			falling(pose, out, camera);
			break;
		}
	}

	/** A shadow that gets smaller and darker the closer it is, so everybody can see where to step aside. */
	private static void falling(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		var client = Minecraft.getInstance();
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		int count = 0;
		for (var e : client.level.entitiesForRendering()) {
			if (e.onGround() || e instanceof net.minecraft.world.entity.player.Player || e.distanceToSqr(camera) > 48 * 48 || e.yo - e.getY() < 0.05) continue;
			Vec3 at = e.getPosition(partial), floor = World3D.ground(at, 40);
			if (floor == null || at.y - floor.y < 0.8) continue;
			double high = at.y - floor.y;
			boolean anvil = e instanceof net.minecraft.world.entity.item.FallingBlockEntity;
			World3D.shadow(pose, out, camera, floor.add(0, 0.01, 0), (anvil ? 0.95 : Math.max(0.4, e.getBbWidth())) * (1 + high * 0.03), (float) Math.clamp((anvil ? 0.85 : 0.65) - high * 0.018, 0.15, 0.85));
			if (++count > 60) return;
		}
	}

	/** First a puddle that boils, then a column that shoots up, falls over at the top and collapses. */
	private static void jet(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vent v, float now) {
		float t = now - v.bursts, warn = Math.clamp(1 + t / 36, 0, 1), gone = t > 12 ? Style.easeOut((t - 12) / 10) : 0;
		Vec3 at = v.at.add(0, 0.04, 0);
		int deep = World3D.tone(at.add(0, 1, 0), 0xFF2C6FC4), foam = World3D.tone(at.add(0, 1, 0), 0xFFE8F6FF);
		World3D.tints(pose, out, camera, 2, to -> {
			double r = 1.15 * warn * (1 - gone) * (1 + 0.05 * Math.sin(now * 0.9));
			for (int i = 0; i < 20; i++) {
				double a = Math.PI * i / 10, b = Math.PI * (i + 1) / 10, ra = r * (1 + 0.1 * Math.sin(a * 5 + now * 0.4)), rb = r * (1 + 0.1 * Math.sin(b * 5 + now * 0.4));
				Vec3 da = new Vec3(Math.sin(a), 0, Math.cos(a)), db = new Vec3(Math.sin(b), 0, Math.cos(b));
				to.quad(at, at, at.add(db.scale(rb)), at.add(da.scale(ra)), Style.alpha(deep, 0.9F), Style.alpha(deep, 0.75F));
				to.quad(at.add(da.scale(ra)), at.add(db.scale(rb)), at.add(db.scale(rb + 0.14)), at.add(da.scale(ra + 0.14)), Style.alpha(foam, 0.85F), Style.alpha(foam, 0));
			}
			for (int i = 0; i < 5; i++) {
				// Bubbles that open to rings.
				float q = (now / 9 + i * 0.37F) % 1;
				double a = i * 2.4 + Math.floor(now / 9 + i * 0.37), off = r * 0.6;
				Vec3 mid = at.add(Math.sin(a) * off, 0.02, Math.cos(a) * off);
				double w = 0.3 * q * warn;
				for (int k = 0; k < 8; k++) {
					Vec3 da = new Vec3(Math.sin(k * Math.PI / 4), 0, Math.cos(k * Math.PI / 4)), db = new Vec3(Math.sin((k + 1) * Math.PI / 4), 0, Math.cos((k + 1) * Math.PI / 4));
					to.quad(mid.add(da.scale(w)), mid.add(db.scale(w)), mid.add(db.scale(w + 0.06)), mid.add(da.scale(w + 0.06)), Style.alpha(foam, 0.9F * (1 - q)), Style.alpha(foam, 0.9F * (1 - q)));
				}
			}
		});
		if (t < 0) return;
		double high = 9.5 * Style.easeOut(t / 5) * (1 - gone);
		if (high < 0.1) return;
		World3D.tints(pose, out, camera, 3, to -> {
			for (int layer = 0; layer < 2; layer++) {
				int rows = 16, columns = 12;
				for (int j = 0; j < rows; j++) for (int i = 0; i < columns; i++) {
					double y0 = j / (double) rows, y1 = (j + 1) / (double) rows, a = Math.PI * 2 * i / columns + now * 0.12, b = a + Math.PI * 2 / columns;
					// White water runs up in stripes.
					float stripe = (float) Math.pow(0.5 + 0.5 * Math.sin(i * 2.4 + j * 0.7 - now * 1.5), 2), body = layer == 0 ? 0.75F : 0.5F;
					int low = Style.alpha(Style.mix(deep, foam, Math.min(1, (float) y0 * 0.45F + stripe * 0.75F)), body), up = Style.alpha(Style.mix(deep, foam, Math.min(1, (float) y1 * 0.45F + stripe * 0.75F)), y1 > 0.95 ? 0 : body);
					to.quad(at.add(water(a, y0, high, layer, now)), at.add(water(b, y0, high, layer, now)), at.add(water(b, y1, high, layer, now)), at.add(water(a, y1, high, layer, now)), low, up);
				}
			}
			for (int i = 0; i < 14; i++) {
				// Drops that fly out at the top and come down again.
				float q = (now / 13 + i * 0.23F) % 1;
				double a = i * 2.4, r = 0.5 + q * 2.6;
				Vec3 drop = at.add(Math.sin(a) * r, high + 1.6 * q - 7 * q * q, Math.cos(a) * r);
				if (drop.y > at.y) World3D.ray(to, camera, drop, drop.add(Math.sin(a) * 0.12, 0.25 - 0.5 * q, Math.cos(a) * 0.12), 0.09, Style.alpha(foam, 0.95F * (1 - gone)), Style.alpha(foam, 0.95F * (1 - gone)));
			}
		});
	}

	private static Vec3 water(double angle, double up, double high, int layer, float now) {
		double r = (0.42 + 0.12 * Math.sin(up * 9 - now * 1.3)) * (layer == 0 ? 0.7 : 1) + (up < 0.12 ? (0.12 - up) * 5 : 0) + Math.pow(Math.max(0, up - 0.72) / 0.28, 2) * 1.5;
		return new Vec3(Math.sin(angle) * r, high * (up - Math.pow(Math.max(0, up - 0.8) / 0.2, 2) * 0.09), Math.cos(angle) * r);
	}

}
