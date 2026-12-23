package dev.lockout.game;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;

/** Outside of the running round nobody can hurt anyone or change anything. */
final class Protection {
	private Protection() {
	}

	static void init() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!(entity instanceof ServerPlayer player) || (!blocked(player) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) && Hooks.ask(player, m -> m.allowHurt(player, source), true));
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !(player instanceof ServerPlayer p) || Hooks.ask(p, m -> m.allowBreak(p, pos, state), true));
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> result(player));
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> result(player));
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> result(player));
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> result(player));
		UseItemCallback.EVENT.register((player, level, hand) -> result(player));
	}

	private static InteractionResult result(Player player) {
		return player instanceof ServerPlayer p && blocked(p) ? InteractionResult.FAIL : InteractionResult.PASS;
	}

	static boolean blocked(ServerPlayer player) {
		Match match = Match.of(player);
		return match != null && !match.isPlaying(player);
	}
}
