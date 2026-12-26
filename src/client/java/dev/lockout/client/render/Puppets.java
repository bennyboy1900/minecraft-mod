package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.function.Consumer;

/** Creatures that only exist on this screen. They are never added to the world, only drawn. */
public final class Puppets {
	private static int numbers = -800000;

	private Puppets() {
	}

	public static <T extends Entity> T make(EntityType<T> type) {
		T made = type.create(Minecraft.getInstance().level, EntitySpawnReason.EVENT);
		// Some renderers ask for the number, and only entities in the world get one by themselves.
		if (made != null) made.setId(--numbers);
		return made;
	}

	public static void place(Entity e, Vec3 at, float yaw, float pitch) {
		e.xo = e.xOld = e.getX();
		e.yo = e.yOld = e.getY();
		e.zo = e.zOld = e.getZ();
		e.setPos(at.x, at.y, at.z);
		e.yRotO = e.getYRot();
		e.xRotO = e.getXRot();
		e.setYRot(yaw);
		e.setXRot(pitch);
		if (e instanceof LivingEntity living) {
			living.yBodyRotO = living.yBodyRot;
			living.yHeadRotO = living.yHeadRot;
			living.yBodyRot = living.yHeadRot = yaw;
		}
	}

	/** @param outline 0 for none, else a colour that shines through walls */
	public static <E extends Entity> void draw(PoseStack pose, SubmitNodeCollector out, Vec3 camera, E entity, Vec3 at, float size, float partial, int outline) {
		draw(pose, out, camera, entity, at, size, partial, outline, null, state -> {
		});
	}

	/**
	 * @param turn around the feet, or null
	 * @param look last changes to what is drawn
	 */
	public static <E extends Entity> void draw(PoseStack pose, SubmitNodeCollector out, Vec3 camera, E entity, Vec3 at, float size, float partial, int outline, Quaternionf turn, Consumer<EntityRenderState> look) {
		EntityRenderer<? super E, ?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
		submit(pose, out, camera, renderer, entity, at, size, partial, outline, turn, look);
	}

	private static <E extends Entity, S extends EntityRenderState> void submit(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EntityRenderer<E, S> renderer, Entity entity, Vec3 at, float size, float partial, int outline, Quaternionf turn, Consumer<EntityRenderState> look) {
		@SuppressWarnings("unchecked") S state = renderer.createRenderState((E) entity, partial);
		var level = Minecraft.getInstance().level;
		BlockPos cell = BlockPos.containing(at.x, at.y + 0.5, at.z);
		state.lightCoords = LightCoordsUtil.pack(level.getBrightness(LightLayer.BLOCK, cell), level.getBrightness(LightLayer.SKY, cell));
		state.outlineColor = outline;
		state.shadowPieces.clear();
		if (state instanceof LivingEntityRenderState living) living.nameTag = null;
		look.accept(state);
		pose.pushPose();
		pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
		if (turn != null) pose.rotate(turn);
		pose.scale(size, size, size);
		renderer.submit(state, pose, out, new CameraRenderState());
		pose.popPose();
	}
}
