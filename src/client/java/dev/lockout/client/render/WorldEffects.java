package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.Style;
import dev.lockout.market.Specials;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Marks in the survival world that only the user of an ability sees, and hook lines that everyone sees. */
public final class WorldEffects {
	private record Hook(Vec3 at, int until, boolean web) {
	}

	private static final Map<BlockPos, Integer> ORES = new HashMap<>();
	private static final Set<Integer> GLOWING = new HashSet<>();
	private static final Map<Integer, Hook> HOOKS = new HashMap<>();
	private static int glowUntil;
	private static int clock;

	private WorldEffects() {
	}

	public static void clear() {
		ORES.clear();
		GLOWING.clear();
		HOOKS.clear();
		Charges.clear();
		PowerView.clear();
	}

	public static void ores(long[] found, int ticks) {
		for (int i = 0; i < found.length; i++) ORES.put(BlockPos.of(found[i]), clock + ticks);
	}

	public static void glow(int[] entities, int ticks) {
		GLOWING.clear();
		for (int id : entities) GLOWING.add(id);
		glowUntil = clock + ticks;
	}

	public static boolean glows(int entity) {
		return clock < glowUntil && GLOWING.contains(entity);
	}

	public static void hook(int player, Vec3 at, int ticks, boolean web) {
		if (ticks <= 0) HOOKS.remove(player);
		else HOOKS.put(player, new Hook(at, clock + ticks, web));
	}

	public static void tick() {
		clock++;
		Charges.tick();
		PowerView.tick();
		ORES.values().removeIf(until -> until < clock);
		HOOKS.values().removeIf(h -> h.until < clock);
	}

	public static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		var level = Minecraft.getInstance().level;
		if (level == null) return;
		ORES.forEach((pos, until) -> {
			if (level.getBlockState(pos).isAir()) return;
			int color = level.getBlockState(pos).getMapColor(level, pos).col;
			float alpha = Math.min(1, (until - clock) / 25F);
			outline(pose, out, camera, pos, Style.alpha(0xFF000000 | oreColor(level.getBlockState(pos).getBlock().getDescriptionId(), color), alpha));
		});
		wideTool(pose, out, camera);
		Charges.render(pose, out, camera);
		PowerView.render(pose, out, camera);
		HOOKS.forEach((id, hook) -> {
			var player = level.getEntity(id);
			if (player == null) return;
			float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
			Vec3 hand = player.getPosition(partial).add(0, player.getBbHeight() * 0.6, 0).add(player.getViewVector(partial).scale(0.4));
			if (hook.web) {
				// A web comes out of the right hand. Straight from the eyes nobody would see it.
				float turn = (float) Math.toRadians(player.getViewYRot(partial));
				hand = hand.add(-Math.cos(turn) * 0.38, -0.05, -Math.sin(turn) * 0.38);
			}
			Vec3 side = hook.at.subtract(hand).cross(camera.subtract(hand)).normalize().scale(hook.web ? 0.045 : 0.03);
			World3D.quad(pose, out, camera, hand.add(side), hand.subtract(side), hook.at.subtract(side), hook.at.add(side), hook.web ? 0xFFF4F6FA : 0xFF6B4A2B, hook.web ? 0xFFDDE3EC : 0xFF8A6238);
			World3D.item(pose, out, camera, hook.at, dev.lockout.client.ui.Panel.stack(hook.web ? "cobweb" : "tripwire_hook"), 0.5F, 0);
		});
	}

	/** Shows which blocks a star tool takes along. */
	private static void wideTool(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.gui.screen() != null || !(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
		BlockPos pos = hit.getBlockPos();
		for (BlockPos next : Specials.around(client.player, pos, client.level.getBlockState(pos), client.player.getMainHandItem())) {
			outline(pose, out, camera, next, 0x907D73DD);
		}
	}

	private static int oreColor(String id, int fallback) {
		if (id.contains("diamond")) return 0x5CF0E8;
		if (id.contains("gold")) return 0xFFD84D;
		if (id.contains("iron")) return 0xE6B79A;
		if (id.contains("redstone")) return 0xFF3B30;
		if (id.contains("lapis")) return 0x3C6BFF;
		if (id.contains("emerald")) return 0x3BE070;
		if (id.contains("copper")) return 0xE8824A;
		if (id.contains("coal")) return 0x8A8D96;
		if (id.contains("quartz")) return 0xF4EFE3;
		if (id.contains("debris")) return 0xA0705A;
		return fallback;
	}

	/** Box edges that shine through stone. */
	private static void outline(PoseStack pose, SubmitNodeCollector out, Vec3 camera, BlockPos pos, int color) {
		pose.pushPose();
		// Pulled towards the eye and scaled down by the same factor: looks unchanged, but passes the depth test.
		float near = 0.02F;
		pose.scale(near, near, near);
		pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
		out.submitCustomGeometry(pose, RenderTypes.debugQuads(), (p, buffer) -> {
			float w = 0.035F;
			for (int axis = 0; axis < 3; axis++) {
				for (int k = 0; k < 4; k++) {
					float a = k & 1;
					float b = k >> 1;
					for (int turn = 0; turn < 2; turn++) {
						float[][] c = {{0, a - (turn == 0 ? w : 0), b - (turn == 1 ? w : 0)}, {0, a + (turn == 0 ? w : 0), b + (turn == 1 ? w : 0)},
								{1, a + (turn == 0 ? w : 0), b + (turn == 1 ? w : 0)}, {1, a - (turn == 0 ? w : 0), b - (turn == 1 ? w : 0)}};
						for (float[] v : c) buffer.addVertex(p, v[(3 - axis) % 3], v[(4 - axis) % 3], v[(5 - axis) % 3]).setColor(color);
					}
				}
			}
		});
		pose.popPose();
	}
}
