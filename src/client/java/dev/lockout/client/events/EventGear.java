package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.Style;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.events.Weights;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Everything on the screen that has to do with tools, armour, weights and hits, and the trees that fall over. */
public final class EventGear {
	private static final List<String> TOOL_MATERIALS = List.of("wooden", "stone", "copper", "golden", "iron", "diamond", "netherite");
	private static final List<String> ARMOR_MATERIALS = List.of("leather", "copper", "golden", "chainmail", "iron", "diamond", "netherite");

	private record Wheel(String from, String to, String kind, int stop, List<String> all) {
	}

	private record Forged(String from, String to, int level, long since) {
	}

	private record Tree(BlockPos foot, Vec3 way, float at, int ticks, int[] spots, int[] states) {
	}

	private static final List<Wheel> WHEELS = new ArrayList<>();
	private static final List<Forged> FORGED = new ArrayList<>();
	private static final List<Tree> TREES = new ArrayList<>();
	private static float wheelsAt;
	private static int clicks;
	private static String doubled = "";
	private static int doubledCount;
	private static long doubledSince;
	private static int combo;
	private static long comboSince;
	private static int lost;
	private static long lostSince;

	private EventGear() {
	}

	static void clear() {
		WHEELS.clear();
		FORGED.clear();
		TREES.clear();
		combo = 0;
		lostSince = doubledSince = comboSince = 0;
	}

	static boolean accept(String what, CompoundTag tag, float now) {
		switch (what) {
			case "wheels" -> {
				WHEELS.clear();
				ListTag list = tag.getListOrEmpty("wheels");
				for (var e : list) {
					CompoundTag t = (CompoundTag) e;
					String kind = t.getStringOr("kind", "sword");
					boolean armor = List.of("helmet", "chestplate", "leggings", "boots").contains(kind);
					WHEELS.add(new Wheel(t.getStringOr("from", "iron"), t.getStringOr("to", "iron"), kind, t.getIntOr("stop", 40), armor ? ARMOR_MATERIALS : TOOL_MATERIALS));
				}
				wheelsAt = now;
			}
			case "forged" -> {
				if (tag.getIntOr("n", 0) == 0 || !FORGED.isEmpty() && Util.getMillis() - FORGED.getLast().since > 4000) FORGED.clear();
				FORGED.add(new Forged(tag.getStringOr("from", ""), tag.getStringOr("to", ""), tag.getIntOr("level", 0), Util.getMillis()));
			}
			case "doubled" -> {
				doubled = tag.getStringOr("item", "minecraft:stick");
				doubledCount = tag.getIntOr("n", 1);
				doubledSince = Util.getMillis();
			}
			case "combo" -> {
				int before = combo;
				combo = tag.getIntOr("n", 0);
				comboSince = Util.getMillis();
				if (combo == 0) {
					lost = tag.getIntOr("lost", before);
					lostSince = comboSince;
					EventCamera.kick(8);
				} else if (combo >= 10) EventCamera.shake(0.35F);
			}
			case "tree" -> {
				if (TREES.size() < 12) TREES.add(new Tree(BlockPos.containing(EventView.point(tag)), new Vec3(tag.getDoubleOr("wx", 1), 0, tag.getDoubleOr("wz", 0)), now, tag.getIntOr("ticks", 30),
						tag.getIntArray("spots").orElse(new int[0]), tag.getIntArray("states").orElse(new int[0])));
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void tick(ClientLevel level, float now) {
		TREES.removeIf(t -> {
			float age = now - t.at;
			if (age >= t.ticks) {
				LocalPlayer p = Minecraft.getInstance().player;
				if (p.distanceToSqr(Vec3.atCenterOf(t.foot)) < 400) EventCamera.shake(0.7F);
				return true;
			}
			return false;
		});
		if (EventView.get("combo") == null) combo = 0;
		// The rattle of the wheels, slower and slower.
		if (!WHEELS.isEmpty()) {
			float age = now - wheelsAt;
			if (age > WHEELS.getLast().stop + 60 || EventView.get("material_roulette") == null) WHEELS.clear();
			else {
				int sum = 0;
				for (Wheel w : WHEELS) if (age < w.stop) sum += (int) turned(w, age);
				if (sum != clicks && age < WHEELS.getLast().stop) UiSounds.play(SoundEvents.UI_BUTTON_CLICK.value(), 1.5F + (sum % 3) * 0.1F, 0.16F);
				clicks = sum;
			}
		}
	}

	// ------------------------------------------------------------------ screen

	static boolean draw(Draw d, EventView.Live l) {
		switch (l.id()) {
			case "material_roulette" -> wheels(d);
			case "armor_upgrade" -> forged(d);
			case "double_craft" -> doubled(d);
			case "combo" -> combo(d);
			case "heavy_load" -> load(d, false);
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Pictures that have passed the window. Ends exactly on the last one. */
	private static float turned(Wheel w, float age) {
		float t = Math.clamp(age / w.stop, 0, 1);
		return (w.stop * 0.42F) * (1 - (1 - t) * (1 - t) * (1 - 0.4F * t));
	}

	private static void wheels(Draw d) {
		if (WHEELS.isEmpty()) return;
		float age = EventView.now() - wheelsAt;
		int perRow = Math.min(6, WHEELS.size());
		int rows = (WHEELS.size() + perRow - 1) / perRow;
		float in = Math.min(Style.easeBack(age / 9F), Style.easeInOut((WHEELS.getLast().stop + 45 - age) / 8F));
		if (in <= 0.02F) return;
		float step = 40, w = perRow * step + 10, h = rows * step + 10;
		d.at(d.width() / 2F, d.height() * 0.36F, in, () -> {
			d.rect(-w / 2 - 3, -h / 2 - 3, w + 6, h + 6, 0xFF6E4A12);
			d.rect(-w / 2 - 1.5F, -h / 2 - 1.5F, w + 3, h + 3, 0xFFFFC83D);
			d.rect(-w / 2, -h / 2, w, h, 0xFF22140F);
			// Bulbs around the frame run in a circle.
			int bulbs = (int) (w / 9);
			for (int i = 0; i < bulbs; i++) {
				boolean on = (i + (int) (age / 3)) % 3 == 0;
				d.rect(-w / 2 + 4 + i * ((w - 8) / bulbs), -h / 2 - 3, 2, 2, on ? 0xFFFFF6C8 : 0xFF9A6A1A);
				d.rect(-w / 2 + 4 + i * ((w - 8) / bulbs), h / 2 + 1, 2, 2, on ? 0xFF9A6A1A : 0xFFFFF6C8);
			}
			for (int i = 0; i < WHEELS.size(); i++) wheel(d, WHEELS.get(i), -w / 2 + 5 + step / 2 + i % perRow * step, -h / 2 + 5 + step / 2 + i / perRow * step, age);
		});
	}

	private static void wheel(Draw d, Wheel w, float x, float y, float age) {
		boolean done = age >= w.stop;
		d.rect(x - 18, y - 18, 36, 36, 0xFFF1E7D0);
		d.rect(x - 18, y - 18, 36, 5, 0x50000000);
		d.rect(x - 18, y + 13, 36, 5, 0x50000000);
		if (done) {
			float pop = 1 + 0.45F * Math.max(0, 1 - (age - w.stop) / 6F);
			int glow = tone(w.to);
			d.rect(x - 18, y - 18, 36, 36, Style.alpha(glow, 0.25F + 0.5F * Math.max(0, 1 - (age - w.stop) / 10F)));
			d.item(w.to + "_" + w.kind, x, y, 25 * pop);
			d.frame(x - 18, y - 18, 36, 36, glow);
			return;
		}
		// The wheel ends at the right picture, so everything before is counted backwards from it.
		float left = turned(w, w.stop) - turned(w, age);
		int whole = Mth.floor(left);
		float part = left - whole;
		int target = w.all.indexOf(w.to);
		d.g.enableScissor((int) x - 18, (int) y - 18, (int) x + 18, (int) y + 18);
		for (int k = -1; k <= 1; k++) d.item(w.all.get(Math.floorMod(target - whole - k, w.all.size())) + "_" + w.kind, x, y - (k + part) * 26, 23);
		d.g.disableScissor();
		d.rect(x - 18, y - 0.5F, 4, 1, 0xFFC0392B);
		d.rect(x + 14, y - 0.5F, 4, 1, 0xFFC0392B);
	}

	private static int tone(String material) {
		return switch (material) {
			case "wooden", "leather" -> 0xFF9A6B3A;
			case "stone", "chainmail" -> 0xFF8A8F98;
			case "copper" -> 0xFFE0824A;
			case "golden" -> 0xFFFFD84A;
			case "iron" -> 0xFFDDE3EA;
			case "diamond" -> 0xFF4DE8DC;
			default -> 0xFF7A5C78;
		};
	}

	private static void forged(Draw d) {
		if (FORGED.isEmpty()) return;
		long now = Util.getMillis();
		float out = Style.easeInOut((now - FORGED.getFirst().since - 3600) / 400F);
		float x = d.width() / 2F - 4 * 21 + 21, y = d.height() * 0.62F;
		for (int i = 0; i < FORGED.size(); i++) {
			Forged f = FORGED.get(i);
			float age = now - f.since;
			float in = Style.easeBack(age / 260F) * (1 - out);
			if (in <= 0.02F) continue;
			float cx = x + i * 42;
			boolean fresh = age > 330;
			d.at(cx, y, in, () -> {
				d.plate(-19, -19, 38, 38, 1);
				String shown = fresh ? f.to : f.from;
				float pop = fresh ? 1 + 0.5F * Math.max(0, 1 - (age - 330) / 260F) : 1 - 0.25F * Math.min(1, age / 330F);
				if (!shown.isEmpty()) d.item(shown, 0, 0, 25 * pop);
				if (fresh) d.rect(-19, -19, 38, 38, Style.alpha(0xFFFFFFFF, 0.75F * Math.max(0, 1 - (age - 330) / 280F)));
				d.frame(-19, -19, 38, 38, fresh ? Style.GOLD : Style.LINE);
				// Netherite stays netherite, so the picture alone would not tell what has changed.
				if (fresh && f.level > 0) d.fittedCentered(Component.translatable("enchantment.minecraft.protection").append(" " + f.level), 0, 22, 0.7F, 40, Style.GOLD);
			});
		}
	}

	private static void doubled(Draw d) {
		float age = (Util.getMillis() - doubledSince) / 1000F;
		if (age > 1.5F) return;
		float a = Style.easeOut((1.5F - age) / 0.35F), apart = 15 * Style.easeBack(age / 0.35F);
		float x = d.width() / 2F, y = d.height() * 0.4F - 14 * Style.easeOut(age / 1.5F);
		d.at(x, y, Math.max(0.05F, a), () -> {
			d.item(doubled, -apart, 0, 24);
			d.item(doubled, apart, 0, 24);
			d.centeredShadowed(Component.literal("+" + doubledCount), 0, 16, 1.1F, Style.GOOD);
		});
	}

	private static void combo(Draw d) {
		long now = Util.getMillis();
		float x = d.width() / 2F + 58, y = d.height() / 2F + 6;
		float gone = (now - lostSince) / 900F;
		if (combo == 0 && gone < 1 && lost > 1) {
			// Breaks into two halves that fall down.
			Component text = Component.literal("x" + lost);
			d.at(x - gone * 12, y + gone * gone * 60, 2.4F, () -> d.g.text(d.font, text, -d.font.width(text) / 2, -4, Style.alpha(Style.BAD, 1 - gone), true));
			return;
		}
		if (combo < 1) return;
		float hit = Math.max(0, 1 - (now - comboSince) / 190F);
		boolean storm = combo >= 10;
		int color = storm ? Style.mix(0xFF7FD8FF, 0xFFFFFFFF, 0.5F + 0.5F * Mth.sin(now / 60F)) : Style.mix(Style.WARM, 0xFFFF7A1E, combo / 9F);
		float size = 1.7F + Math.min(combo, 15) * 0.09F + hit * 1.1F;
		float shake = storm && !EventView.calm() ? Mth.sin(now / 23F) * 1.2F : 0;
		Component text = Component.literal("x" + combo);
		d.at(x + shake, y, size, () -> d.g.text(d.font, text, -d.font.width(text) / 2, -4, color, true));
		d.bar(x - 24, y + 12 + size * 2, 48, 2.5F, Math.min(1, combo / 10F), color);
	}

	// ------------------------------------------------------------------ weight

	/** Called for every screen that opens. The list of weights stands next to the inventory. */
	public static void watch(net.minecraft.client.gui.screens.Screen screen) {
		if (!(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)) return;
		ScreenEvents.afterExtract(screen).register((s, g) -> {
			if (EventView.get("heavy_load") != null) load(new Draw(g), true);
		});
	}

	/** What is heavy, next to the open inventory. Outside of it only the sum. */
	static void load(Draw d, boolean open) {
		LocalPlayer player = Minecraft.getInstance().player;
		int total = Weights.total(player);
		float share = Math.min(1, total / 1200F);
		int color = share < 0.35F ? Style.mix(Style.GOOD, Style.GOLD, share / 0.35F) : Style.mix(Style.GOLD, Style.BAD, (share - 0.35F) / 0.65F);
		if (!open) {
			float x = d.width() / 2F + 98, y = d.height() - 22;
			d.item("anvil", x + 8, y + 10, 15);
			d.shadowed(Component.literal(total + " kg"), x + 18, y + 6, 1.1F, color);
			return;
		}
		record Row(ItemStack stack, double kg, int count) {
		}
		List<Row> rows = new ArrayList<>();
		Inventory inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			double kg = Weights.of(s);
			if (kg < 0.05) continue;
			boolean merged = false;
			for (int k = 0; k < rows.size() && !merged; k++) if (ItemStack.isSameItemSameComponents(rows.get(k).stack, s)) {
				rows.set(k, new Row(rows.get(k).stack, rows.get(k).kg + kg, rows.get(k).count + s.getCount()));
				merged = true;
			}
			if (!merged) rows.add(new Row(s, kg, s.getCount()));
		}
		rows.sort((a, b) -> Double.compare(b.kg, a.kg));
		float w = Math.min(112, d.width() / 2F - 88 - 10);
		if (w < 60) return;
		int shown = Math.min(rows.size(), Math.max(4, (d.height() - 90) / 15));
		float h = 36 + shown * 15 + (rows.size() > shown ? 10 : 0);
		float x = d.width() / 2F - 88 - w - 6, y = Math.max(6, d.height() / 2F - h / 2);
		d.plate(x, y, w, h, 1);
		d.rect(x, y, w, 2, color);
		d.item("anvil", x + 11, y + 13, 14);
		d.text(Component.literal(total + " kg"), x + 21, y + 9, 1.2F, color);
		d.bar(x + 5, y + 24, w - 10, 3, share, color);
		double most = rows.isEmpty() ? 1 : rows.getFirst().kg;
		for (int i = 0; i < shown; i++) {
			Row r = rows.get(i);
			float ry = y + 32 + i * 15;
			d.rect(x + 20, ry + 11, (w - 26) * (float) (r.kg / most), 1.5F, Style.alpha(color, 0.75F));
			d.item(r.stack.copyWithCount(1), x + 11, ry + 6, 12);
			d.text(Component.literal("x" + r.count), x + 21, ry + 3, 0.75F, Style.MUTED);
			String kg = r.kg < 10 ? String.format(Locale.GERMANY, "%.1f", r.kg) : Long.toString(Math.round(r.kg));
			d.right(Component.literal(kg + " kg"), x + w - 6, ry + 2, 0.85F, Style.WARM);
		}
		if (rows.size() > shown) d.text(Component.translatable("event.lockout.heavy_load.more", rows.size() - shown), x + 6, y + h - 10, 0.75F, Style.MUTED);
	}

	// ------------------------------------------------------------------ world

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float now) {
		ClientLevel level = Minecraft.getInstance().level;
		for (Tree t : TREES) {
			float p = Math.clamp((now - t.at) / t.ticks, 0F, 1F);
			// Creaks for a moment, then gravity takes over.
			float lean = p < 0.25F ? 3 * p / 0.25F : 3 + 86 * (float) Math.pow((p - 0.25F) / 0.75F, 2.4);
			float yaw = (float) Math.toDegrees(Math.atan2(t.way.x, t.way.z));
			pose.pushPose();
			pose.translate(t.foot.getX() + 0.5 - camera.x, t.foot.getY() - camera.y, t.foot.getZ() + 0.5 - camera.z);
			pose.rotate(Axis.YP.rotationDegrees(yaw));
			pose.rotate(Axis.XP.rotationDegrees(lean));
			pose.rotate(Axis.YP.rotationDegrees(-yaw));
			for (int i = 0; i < t.spots.length && i < t.states.length; i++) {
				BlockState state = Block.stateById(t.states[i]);
				if (state.getRenderShape() != RenderShape.MODEL) continue;
				int x = (t.spots[i] & 63) - 32, y = (t.spots[i] >> 6 & 127) - 4, z = (t.spots[i] >> 13) - 32;
				BlockPos at = t.foot.offset(x, y, z);
				MovingBlockRenderState block = new MovingBlockRenderState();
				block.randomSeedPos = at;
				block.blockPos = at;
				block.blockState = state;
				block.biome = level.getBiome(at);
				block.cardinalLighting = level.cardinalLighting();
				block.lightEngine = level.getLightEngine();
				pose.pushPose();
				pose.translate(x - 0.5, y, z - 0.5);
				out.submitMovingBlock(pose, block, 0);
				pose.popPose();
			}
			pose.popPose();
		}
	}
}
