package dev.lockout.client.quiz;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lockout.client.ui.Panel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

/** Animals, blocks and items as a picture on the screen, in colour or only as a shadow. */
final class Shapes {
	private static final Map<String, Entity> MOBS = new HashMap<>();
	private static final int SHADOW = 0xFF0A0A0E;

	private Shapes() {
	}

	static void clear() {
		MOBS.clear();
	}

	/** @param spec "mob:cow", "item:anvil" or "block:tnt" */
	static void draw(Panel p, String spec, float x, float y, float size, boolean shadow, int layer) {
		String[] parts = spec.split(":");
		if (parts.length < 2) return;
		if (parts[0].equals("mob") || parts[0].equals("ruler") || parts[0].equals("herd")) mob(p, parts[1], x, y, size, shadow, layer);
		else if (shadow) {
			PoseStack pose = p.pose();
			var state = new net.minecraft.client.renderer.item.ItemStackRenderState();
			Minecraft client = Minecraft.getInstance();
			client.getItemModelResolver().updateForTopItem(state, Panel.stack(parts[1]), net.minecraft.world.item.ItemDisplayContext.GUI, client.level, null, 0);
			pose.pushPose();
			pose.translate(x, y, (layer + 1) * p.gap() * 16);
			pose.scale(size, -size, size * 0.02F);
			state.submit(pose, black(p.out()), 0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		} else {
			p.item(parts[1], x, y, size, layer);
		}
	}

	private static void mob(Panel p, String id, float x, float y, float size, boolean shadow, int layer) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) return;
		Entity entity = MOBS.computeIfAbsent(id, k -> {
			Entity made = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(k)).create(client.level, EntitySpawnReason.EVENT);
			// Some renderers ask for the number, and only entities in the world get one by themselves.
			if (made != null) made.setId(-900000 - MOBS.size());
			return made;
		});
		if (entity == null) return;
		if (entity.level() != client.level) {
			MOBS.clear();
			return;
		}
		if (entity instanceof LivingEntity living) {
			living.yBodyRot = living.yBodyRotO = living.yHeadRot = living.yHeadRotO = 0;
		}
		state(p, client, entity, x, y, size, shadow, layer);
	}

	private static <E extends Entity> void state(Panel p, Minecraft client, E entity, float x, float y, float size, boolean shadow, int layer) {
		EntityRenderer<? super E, ?> renderer = client.getEntityRenderDispatcher().getRenderer(entity);
		submit(p, renderer, entity, x, y, size, shadow, layer);
	}

	private static <E extends Entity, S extends EntityRenderState> void submit(Panel p, EntityRenderer<E, S> renderer, Entity entity, float x, float y, float size, boolean shadow, int layer) {
		@SuppressWarnings("unchecked") S state = renderer.createRenderState((E) entity, 0);
		state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
		state.shadowPieces.clear();
		if (state instanceof LivingEntityRenderState living) living.nameTag = null;
		// Small animals stick their heads out of their boxes.
		float scale = size / Math.max(entity.getBbHeight() * (entity.getBbHeight() < 1.5F ? 1.45F : 1.08F), entity.getBbWidth() * 1.6F);
		PoseStack pose = p.pose();
		pose.pushPose();
		pose.translate(x, y + entity.getBbHeight() * scale / 2, (layer + 2) * p.gap() * 16);
		// Pressed flat, or a dragon would look out of the screen.
		pose.scale(scale, -scale, scale * 0.02F);
		pose.rotate(Axis.YP.rotationDegrees(-32));
		renderer.submit(state, pose, shadow ? black(p.out()) : p.out(), new CameraRenderState());
		pose.popPose();
	}

	/** Passes everything on, but takes the colours away. */
	private static SubmitNodeCollector black(SubmitNodeCollector out) {
		InvocationHandler handler = new InvocationHandler() {
			@Override
			public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
				String name = method.getName();
				if (name.equals("order")) return proxy;
				if (method.isDefault() && !name.startsWith("fabric")) return InvocationHandler.invokeDefault(proxy, method, args);
				if (name.equals("submitModel") && args.length == 9) args[6] = SHADOW;
				if (name.equals("submitItem")) {
					args[2] = 0;
					args[5] = new int[] {SHADOW, SHADOW, SHADOW, SHADOW};
				}
				if (name.equals("submitShadow") || name.equals("submitNameTag") || name.equals("submitFlame")) return null;
				try {
					return method.invoke(out, args);
				} catch (InvocationTargetException e) {
					throw e.getCause();
				}
			}
		};
		return (SubmitNodeCollector) Proxy.newProxyInstance(Shapes.class.getClassLoader(), new Class<?>[] {SubmitNodeCollector.class}, handler);
	}
}
