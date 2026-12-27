package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.objects.AtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.List;

import dev.lockout.quiz.Props;

/** Awnings, signs and menus for everybody who sells something. The models come from tools/make_stands.py, their front is the side of the customers. */
public final class Decor {
	private static final Identifier ITEMS = Identifier.withDefaultNamespace("items"), BLOCKS = Identifier.withDefaultNamespace("blocks");
	/** These are blocks and have no picture of their own as an item. */
	private static final List<String> SOLID = List.of("coal_block", "copper_block", "obsidian");

	private Decor() {
	}

	/**
	 * One model of a stand.
	 *
	 * @param at     where its middle is
	 * @param yaw    the way its front looks
	 * @param bright glows by itself
	 */
	public record Piece(String model, Vec3 at, float yaw, double size, boolean bright, int... colours) {
		public ItemStack stack() {
			return Decor.stack(model, colours);
		}

		CompoundTag save() {
			CompoundTag tag = Run.at(at);
			tag.putString("model", model);
			tag.putFloat("yaw", yaw);
			tag.putFloat("size", (float) size);
			tag.putBoolean("bright", bright);
			tag.putIntArray("colours", colours);
			return tag;
		}
	}

	public static ItemStack stack(String model, int... colours) {
		ItemStack stack = new ItemStack(Items.STICK);
		stack.set(DataComponents.ITEM_MODEL, Lockout.id(model));
		if (colours.length > 0) stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(), Arrays.stream(colours).boxed().toList()));
		return stack;
	}

	public static Entity spawn(ServerLevel level, Piece piece) {
		Entity display = Props.itemDisplay(level, "stick", piece.at, piece.size, piece.bright);
		display.setYRot(piece.yaw + 180);
		display.getSlot(0).set(piece.stack());
		return display;
	}

	/**
	 * Words that are written on something and do not turn to whoever reads them.
	 *
	 * @param at    the middle of the first line
	 * @param pitch how far the board leans back, in degrees
	 * @param width where a line has to end, in pixels of the font
	 */
	static Entity text(ServerLevel level, Component text, Vec3 at, float yaw, float pitch, double size, int width, boolean left) {
		CompoundTag tag = Props.parse("{id:\"minecraft:text_display\",billboard:\"fixed\",background:0,line_width:" + width + ",alignment:\"" + (left ? "left" : "center") + "\",brightness:{sky:15,block:15},view_range:0.6f,"
				+ Props.transformation(0, 0, 0, size, size, size, false) + "}");
		tag.put("text", ComponentSerialization.CODEC.encodeStart(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), text).getOrThrow());
		Entity display = Props.load(level, tag, at, yaw);
		display.setYRot(yaw);
		display.setXRot(-pitch);
		return display;
	}

	/** One of the small pictures for the döner menu. */
	static MutableComponent icon(String name) {
		return Component.object(new AtlasSprite(ITEMS, Lockout.id("item/menu/" + name))).withColor(0xFFFFFF);
	}

	/** So many of these, as short as it gets. */
	static MutableComponent price(ItemStack stack) {
		String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		boolean solid = SOLID.contains(id);
		return Component.empty().append(Component.literal(stack.getCount() + " ").withColor(0xFFFFFF)).append(Component.object(new AtlasSprite(solid ? BLOCKS : ITEMS, Identifier.withDefaultNamespace((solid ? "block/" : "item/") + id))).withColor(0xFFFFFF));
	}

	static MutableComponent lines(List<Component> lines) {
		MutableComponent all = Component.empty();
		for (int i = 0; i < lines.size(); i++) all.append(i == 0 ? "" : "\n").append(lines.get(i));
		return all;
	}
}
