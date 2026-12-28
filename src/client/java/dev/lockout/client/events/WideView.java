package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.events.Wide;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.DisplayEntityRenderState;
import net.minecraft.client.renderer.entity.state.EndCrystalRenderState;
import net.minecraft.client.renderer.entity.state.EnderDragonRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.FishingHookRenderState;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.client.renderer.entity.state.LightningBoltRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.PaintingRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** The side of it that can be seen: everything that is not a block gets pulled apart sideways. */
public final class WideView {
	private WideView() {
	}

	private static boolean on() {
		return ClientMatch.present && ClientMatch.isEvents() && ClientMatch.state.isPlaying() && EventView.active("wide") && !RailgunView.filming() && !dev.lockout.client.CameraRig.onStage();
	}

	static void tick() {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			Wide.client(false);
			return;
		}
		// Those who come into view later are born with the usual size.
		boolean changed = Wide.client(on());
		for (Entity e : client.level.entitiesForRendering()) {
			if (e instanceof LivingEntity && (changed || Wide.is(e) && e.getBbWidth() < e.getDimensions(e.getPose()).width() - 0.01F)) e.refreshDimensions();
		}
	}

	private static float factor() {
		return on() ? 1 + (Wide.FACTOR - 1) * Math.clamp(EventView.strength("wide", 14, 10), 0, 1) : 1;
	}

	/** Called in the middle of drawing a creature, so that its name, its leash and its beams stay as they are. */
	public static void creature(PoseStack pose) {
		float f = factor();
		if (f != 1) pose.scale(f, 1, f);
	}

	/** Everything else: items, boats, arrows, TNT. Displays are scenery of other events. */
	public static void thing(EntityRenderState state, PoseStack pose) {
		if (state instanceof LivingEntityRenderState || state instanceof EnderDragonRenderState || state instanceof EndCrystalRenderState
				|| state instanceof DisplayEntityRenderState || state instanceof FishingHookRenderState || state instanceof LightningBoltRenderState) return;
		float f = factor();
		if (f == 1) return;
		// What hangs on a wall only grows along the wall, otherwise it would end up inside.
		Direction wall = state instanceof ItemFrameRenderState frame ? frame.direction : state instanceof PaintingRenderState painting ? painting.direction : null;
		pose.scale(wall != null && wall.getAxis() == Direction.Axis.X ? 1 : f, 1, wall != null && wall.getAxis() == Direction.Axis.Z ? 1 : f);
	}
}
