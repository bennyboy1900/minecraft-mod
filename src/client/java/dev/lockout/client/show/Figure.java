package dev.lockout.client.show;

import dev.lockout.client.render.Puppets;
import dev.lockout.client.ui.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/** Somebody from the show as he looks right now, turning slowly in a frame of a screen. He may be anywhere, so it is a double. */
final class Figure {
	private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND, EquipmentSlot.MAINHAND};
	private Entity doll;
	private String who = "";

	/** What a skin looks like, without waiting for anybody. */
	static void dress(Mannequin m, String face) {
		m.setComponent(DataComponents.PROFILE, dev.lockout.events.Faces.skin(face));
		if (m instanceof dev.lockout.client.mixin.ClientMannequinMixin doll) doll.lockout$dress(new net.minecraft.world.entity.player.PlayerSkin(new net.minecraft.core.ClientAsset.ResourceTexture(dev.lockout.Lockout.id("entity/" + face)), null, null, net.minecraft.world.entity.player.PlayerModelType.WIDE, true));
	}

	/** @return false if there is nothing to show */
	boolean draw(Draw d, String face, List<ItemStack> worn, boolean out, float x, float y, float w, float h) {
		var level = Minecraft.getInstance().level;
		if (level == null) return false;
		if (!face.equals(who) || doll == null || doll.level() != level) {
			who = face;
			doll = face.startsWith("mob:") ? Puppets.make(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(face.substring(4)))) : Puppets.make(EntityTypes.MANNEQUIN);
			if (doll instanceof Mannequin m) dress(m, face);
		}
		if (doll == null) return false;
		if (doll instanceof LivingEntity l) for (int i = 0; i < WORN.length; i++) {
			ItemStack now = i < worn.size() ? worn.get(i) : ItemStack.EMPTY;
			if (!ItemStack.matches(l.getItemBySlot(WORN[i]), now)) l.setItemSlot(WORN[i], now);
		}
		Puppets.place(doll, Vec3.ZERO, 180, 0);
		picture(d, doll, out, x, y, w, h);
		return true;
	}

	@SuppressWarnings("unchecked")
	private static <E extends Entity, S extends EntityRenderState> void picture(Draw d, E doll, boolean out, float x, float y, float w, float h) {
		EntityRenderer<E, S> renderer = (EntityRenderer<E, S>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(doll);
		S state = renderer.createRenderState(doll, 1);
		state.shadowPieces.clear();
		state.outlineColor = 0;
		float time = Util.getMillis() / 1000F, turn = 180 + 28 * Mth.sin(time * 0.9F);
		if (state instanceof LivingEntityRenderState l) {
			l.nameTag = null;
			l.bodyRot = turn;
			l.yRot = -10 * Mth.sin(time * 0.9F);
			l.xRot = 0;
			l.ageInTicks = time * 20;
			l.isInvisible = false;
			l.hasRedOverlay = out;
			l.deathTime = 0;
		}
		float high = doll.getBbHeight(), size = Math.min(h * 0.8F / Math.max(0.6F, high), w * 0.75F / Math.max(0.6F, doll.getBbWidth()));
		d.g.entity(state, size, new Vector3f(0, high / 2 + 0.06F, 0), new Quaternionf().rotationZ(Mth.PI), new Quaternionf(), Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h));
	}
}
