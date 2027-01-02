package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.lockout.client.hud.Room;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debug.DebugColumn;
import net.minecraft.client.gui.components.debug.DebugGroupContents;
import net.minecraft.client.renderer.Rect2i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DebugColumn.class)
abstract class DebugColumnMixin {
	/** The own HUD wants to know where F3 writes. If that ever changes, it only stays where it was. */
	@ModifyExpressionValue(method = "add", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/debug/DebugGroupContents;extract(Lnet/minecraft/client/gui/GuiGraphicsExtractor;ILnet/minecraft/client/gui/Font;Lnet/minecraft/client/gui/components/debug/DebugColumn$Side;I)Lnet/minecraft/client/renderer/Rect2i;"), require = 0)
	private Rect2i lockout$place(Rect2i place, @Local(argsOnly = true) DebugGroupContents group, @Local(argsOnly = true) GuiGraphicsExtractor g) {
		Room.debug(g, this + "/" + group.group(), place);
		return place;
	}
}
