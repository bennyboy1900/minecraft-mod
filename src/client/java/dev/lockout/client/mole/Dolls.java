package dev.lockout.client.mole;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.client.render.Puppets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientMannequin;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.Map;

/** Doubles of the people on the shift, for everything a real body cannot be asked to do. */
final class Dolls {
	/** How a double stands there. Everything is where it belongs until a scene says otherwise. */
	static final class Pose {
		Vec3 at = Vec3.ZERO;
		float yaw, head, pitch, size = 1;
		/** Steps taken, and how wide they are. */
		float walk, stride;
		/** 0 to 1, a blow with the right hand. */
		float swing;
		/** 0 to 1, falling over like everybody falls over in this game. */
		float fall;
		boolean crouch, hurt, sit;
		Quaternionf turn;
		ItemStack hand = ItemStack.EMPTY;

		Pose at(Vec3 to, float facing) {
			at = to;
			yaw = head = facing;
			return this;
		}
	}

	private static final Map<Integer, Mannequin> MADE = new HashMap<>();

	private Dolls() {
	}

	static void clear() {
		MADE.clear();
	}

	private static void wear(Mannequin body, EquipmentSlot slot, Item item, int rgb) {
		ItemStack now = body.getItemBySlot(slot);
		if (now.is(item) && DyedItemColor.getOrDefault(now, 0) == rgb) return;
		ItemStack stack = new ItemStack(item);
		stack.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb));
		body.setItemSlot(slot, stack);
	}

	/** @param index whose double */
	static void draw(PoseStack pose, SubmitNodeCollector out, Vec3 camera, int index, Pose how) {
		MoleView.Person p = MoleView.person(index);
		if (p == null || Minecraft.getInstance().level == null) return;
		Mannequin doll = MADE.get(index);
		if (doll == null || doll.level() != Minecraft.getInstance().level) MADE.put(index, doll = Puppets.make(EntityTypes.MANNEQUIN));
		if (doll == null) return;
		int rgb = MoleView.masked() ? 0x6E6E72 : p.color() & 0xFFFFFF;
		wear(doll, EquipmentSlot.HEAD, Items.LEATHER_HELMET, rgb);
		wear(doll, EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE, rgb);
		wear(doll, EquipmentSlot.LEGS, Items.LEATHER_LEGGINGS, rgb);
		wear(doll, EquipmentSlot.FEET, Items.LEATHER_BOOTS, 0x3A3530);
		if (!ItemStack.matches(doll.getMainHandItem(), how.hand)) doll.setItemSlot(EquipmentSlot.MAINHAND, how.hand);
		Puppets.place(doll, how.at, how.yaw, how.pitch);
		Puppets.place(doll, how.at, how.yaw, how.pitch);
		Puppets.draw(pose, out, camera, doll, how.at, how.size, 1, 0, how.turn, state -> {
			if (!(state instanceof AvatarRenderState s)) return;
			s.skin = MoleView.skin(index);
			s.showHat = s.showJacket = s.showLeftPants = s.showRightPants = s.showLeftSleeve = s.showRightSleeve = true;
			s.bodyRot = how.yaw;
			s.yRot = Mth.wrapDegrees(how.head - how.yaw);
			s.xRot = how.pitch;
			s.walkAnimationPos = how.walk;
			s.walkAnimationSpeed = how.stride;
			s.swingAnimation = how.swing;
			s.deathTime = how.fall <= 0 ? 0 : how.fall * how.fall * 20;
			s.hasRedOverlay = how.hurt;
			s.isCrouching = how.crouch;
			s.isPassenger = how.sit;
			s.ageInTicks = MoleView.now();
			s.isInvisible = false;
		});
	}
}
