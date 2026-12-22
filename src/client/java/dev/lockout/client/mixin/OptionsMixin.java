package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.lockout.client.events.EventCamera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The event "Third Person Only" answers for the setting and leaves the setting itself alone. */
@Mixin(Options.class)
abstract class OptionsMixin {
	@ModifyReturnValue(method = "getCameraType", at = @At("RETURN"))
	private CameraType lockout$camera(CameraType type) {
		return EventCamera.perspective(type);
	}
}
