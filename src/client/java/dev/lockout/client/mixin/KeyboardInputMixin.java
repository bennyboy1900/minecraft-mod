package dev.lockout.client.mixin;

import dev.lockout.client.events.EventCamera;
import dev.lockout.client.tutorial.TutorialClient;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Events that swap or take away walking keys. The key settings themselves are never touched. */
@Mixin(KeyboardInput.class)
abstract class KeyboardInputMixin extends ClientInput {
	@Inject(method = "tick", at = @At("TAIL"))
	private void lockout$keys(CallbackInfo ci) {
		if (TutorialClient.active()) {
			keyPresses = Input.EMPTY;
			moveVector = net.minecraft.world.phys.Vec2.ZERO;
			return;
		}
		Input changed = dev.lockout.client.events.CouncilView.keys(EventCamera.keys(keyPresses));
		if (changed == keyPresses) return;
		keyPresses = changed;
		moveVector = EventCamera.move(changed);
	}
}
