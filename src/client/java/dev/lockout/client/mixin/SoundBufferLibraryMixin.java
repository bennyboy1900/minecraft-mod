package dev.lockout.client.mixin;

import com.mojang.blaze3d.audio.SoundBuffer;
import dev.lockout.client.events.DubView;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** The voices of the players have no file, they come out of the memory. */
@Mixin(SoundBufferLibrary.class)
abstract class SoundBufferLibraryMixin {
	@Shadow
	@Final
	private Map<Identifier, CompletableFuture<SoundBuffer>> cache;

	@Inject(method = "getCompleteBuffer", at = @At("HEAD"), cancellable = true)
	private void lockout$voice(Identifier file, CallbackInfoReturnable<CompletableFuture<SoundBuffer>> cir) {
		if (!cache.containsKey(file)) {
			SoundBuffer voice = DubView.buffer(file);
			if (voice == null) return;
			cache.put(file, CompletableFuture.completedFuture(voice));
		}
	}
}
