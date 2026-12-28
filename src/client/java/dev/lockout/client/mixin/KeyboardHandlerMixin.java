package dev.lockout.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.lockout.client.Keys;
import dev.lockout.client.quiz.QuizInput;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives the digits to the quiz while it asks. Also lets the narrator listen to a key from the controls screen instead of the fixed Ctrl+B. */
@Mixin(KeyboardHandler.class)
abstract class KeyboardHandlerMixin {
	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
	private void lockout$quiz(long window, int action, KeyEvent event, CallbackInfo ci) {
		if (QuizInput.key(event.key(), action) || dev.lockout.client.review.ReviewClient.key(event, action)) ci.cancel();
	}

	/** The second question for the control key in this method belongs to the narrator. */
	@ModifyExpressionValue(method = "keyPress", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/input/KeyEvent;hasControlDownWithQuirk()Z", ordinal = 1))
	private boolean lockout$narratorModifier(boolean control, @Local(argsOnly = true) KeyEvent event) {
		return Keys.NARRATOR.matches(event) && !event.repeat();
	}

	@ModifyExpressionValue(method = "keyPress", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/input/KeyEvent;shortcutKey()I"))
	private int lockout$narratorKey(int key) {
		return 'b';
	}
}
