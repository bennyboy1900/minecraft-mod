package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import dev.lockout.client.events.Forget;
import dev.lockout.client.events.HeroHud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Slots of the hotbar that have been forgotten look empty. */
@Mixin(Hud.class)
abstract class HudMixin {
	@WrapOperation(method = "extractItemHotbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;getItem(I)Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack lockout$forgotten(Inventory inventory, int slot, Operation<ItemStack> original, @Share("slot") LocalIntRef index) {
		boolean own = inventory.player == net.minecraft.client.Minecraft.getInstance().player;
		index.set(own ? slot : -1);
		ItemStack stack = original.call(inventory, slot);
		return own ? Forget.shown(slot, stack) : stack;
	}

	@WrapOperation(method = "extractItemHotbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Hud;extractSlot(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IILnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;I)V", ordinal = 0))
	private void lockout$slot(Hud hud, GuiGraphicsExtractor g, int x, int y, Player player, ItemStack stack, int seed, Operation<Void> original, @Share("slot") LocalIntRef index) {
		Forget.draw(g, index.get(), x, y, () -> original.call(hud, g, x, y, player, stack, seed));
		dev.lockout.client.events.HabitView.slot(g, x, y, stack);
	}

	/** Superheroes have their own one. */
	@ModifyArg(method = "extractItemHotbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"), index = 1, require = 0)
	private Identifier lockout$hero(Identifier sprite) {
		return HeroHud.hotbar(sprite);
	}

	/** No name above the hotbar either. It appears as soon as the item is back, as if it had just been picked. */
	@WrapOperation(method = "tick()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;getSelectedItem()Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack lockout$name(Inventory inventory, Operation<ItemStack> original) {
		return Forget.hand(original.call(inventory));
	}

	/** Hearts that pound, and new ones that jump into their place. */
	@WrapOperation(method = "extractHearts", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Hud;extractHeart(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Hud$HeartType;IIZZZ)V"), require = 0)
	private void lockout$heart(@org.spongepowered.asm.mixin.injection.Coerce Object hud, GuiGraphicsExtractor g, @org.spongepowered.asm.mixin.injection.Coerce Object type, int x, int y, boolean hardcore, boolean blinks, boolean half, Operation<Void> original,
			@com.llamalad7.mixinextras.sugar.Local(name = "containerIndex") int index) {
		dev.lockout.client.events.StatView.heart(index);
		dev.lockout.client.events.StatView.heart(g, x, y, () -> original.call(hud, g, type, x, y, hardcore, blinks, half));
	}

	@WrapOperation(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractExperienceLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;I)V"), require = 0)
	private void lockout$level(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, int level, Operation<Void> original) {
		dev.lockout.client.events.StatView.level(g, () -> original.call(g, font, level));
	}
}
