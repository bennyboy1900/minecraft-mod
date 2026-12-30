package dev.lockout.game;

import dev.lockout.events.Run;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** The one place where mixins and Fabric events reach the running mode. In ordinary worlds every call falls through. */
public final class Hooks {
	private static final java.util.Map<ServerPlayer, Integer> PUNCHES = new java.util.WeakHashMap<>();

	private Hooks() {
	}

	static void init() {
		dev.lockout.quiz.QuizMode.init();
		dev.lockout.mole.MoleMode.init();
		ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, killer, victim, source) -> {
			if (killer instanceof ServerPlayer player) run(player, m -> m.onKill(player, victim, source));
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (entity instanceof ServerPlayer player) run(player, m -> m.onHurt(player, source, taken));
			Match match = Match.of(entity);
			if (taken > 0 && match != null && match.mode() != null && match.state().isPlaying()) match.mode().onHarmed(entity, source, taken);
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) ->
				!(entity instanceof ServerPlayer player) || ask(player, m -> m.allowDeath(player, source), true));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player) run(player, m -> m.onDeath(player, source));
			Match match = Match.of(entity);
			if (match != null && match.mode() != null && match.state().isPlaying()) match.mode().onFallen(entity);
		});
		AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
			if (player instanceof ServerPlayer p) run(p, m -> m.onStrike(p, target));
			return InteractionResult.PASS;
		});
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (player instanceof ServerPlayer p) run(p, m -> m.onBlockBroken(p, pos, state));
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(player instanceof ServerPlayer p)) return InteractionResult.PASS;
			BlockState state = level.getBlockState(hit.getBlockPos());
			// First what the mode itself has put there: its chests open even where hands are not allowed to do anything else.
			if (hand == net.minecraft.world.InteractionHand.MAIN_HAND && ask(p, m -> m.useBlock(p, hit.getBlockPos()), false)) return InteractionResult.SUCCESS_SERVER;
			if (!ask(p, m -> m.allowUse(p, p.getItemInHand(hand), state), true)) return InteractionResult.FAIL;
			if (state.getBlock() instanceof BedBlock && level.dimension() == net.minecraft.world.level.Level.NETHER) happened(p, "explode_bed");
			return InteractionResult.PASS;
		});
		UseItemCallback.EVENT.register((player, level, hand) -> player instanceof ServerPlayer p
				&& !ask(p, m -> m.allowUse(p, p.getItemInHand(hand), Blocks.AIR.defaultBlockState()), true) ? InteractionResult.FAIL : InteractionResult.PASS);
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			// Neither locked slots nor the watch may lie around. Should one ever reach the ground, it is gone.
			if (entity instanceof ItemEntity item && Marks.fixed(item.getItem())) {
				ItemStack inside = dev.lockout.events.Mixer.inside(item.getItem());
				if (inside.isEmpty()) item.discard();
				else item.setItem(inside);
			}
			if (entity instanceof ItemEntity item && item.getItem().has(Marks.TRACKER)) item.discard();
			if (Run.orphan(entity)) entity.discard();
			else dev.lockout.events.MogBattle.wake(entity);
		});
	}

	private static Mode mode(ServerPlayer player) {
		Match match = Match.of(player);
		return match != null && match.mode() != null && match.isPlaying(player) ? match.mode() : null;
	}

	public static void run(ServerPlayer player, Consumer<Mode> action) {
		Mode mode = mode(player);
		if (mode != null) action.accept(mode);
	}

	public static <T> T ask(ServerPlayer player, Function<Mode, T> question, T fallback) {
		Mode mode = mode(player);
		return mode == null ? fallback : question.apply(mode);
	}

	public static void happened(ServerPlayer player, String type) {
		run(player, m -> m.onHappening(player, type));
	}

	/** Drops of temporary blocks do not exist, and blocks won in an auction stay marked when they are picked up again. */
	public static List<ItemStack> drops(ServerLevel level, Entity breaker, BlockState state, BlockPos pos, ItemStack tool, List<ItemStack> drops) {
		Match match = Match.of(level.getServer());
		if (match == null) return drops;
		if (match.temp.contains(level, pos)) return List.of();
		List<ItemStack> result = drops;
		if (breaker instanceof ServerPlayer player) {
			result = ask(player, m -> m.drops(player, state, pos, tool, new ArrayList<>(drops)), drops);
		}
		if (match.markedBlocks.remove(GlobalPos.of(level.dimension(), pos.immutable()))) result.forEach(s -> s.set(Marks.AUCTIONED, true));
		return result;
	}

	/** Mining sends a punch every tick, so only one after a pause is a click of its own. */
	public static void punched(ServerPlayer player) {
		int now = player.level().getServer().getTickCount();
		Integer before = PUNCHES.put(player, now);
		if (before == null || now - before > 1) run(player, m -> m.onPunch(player));
	}

	public static double knockback(LivingEntity victim, DamageSource source, double power) {
		Match match = Match.of(victim);
		return match == null || match.mode() == null || !match.state().isPlaying() ? power : match.mode().knockback(victim, source, power);
	}

	/** The last word on how much a hit hurts, whoever is hit. */
	public static float harm(LivingEntity victim, DamageSource source, float amount) {
		Match match = Match.of(victim);
		return match == null || match.mode() == null || !match.state().isPlaying() ? amount : match.mode().harm(victim, source, amount);
	}

	/** Remembers where a block from an auction was placed. */
	public static void placed(ServerPlayer player, BlockPos pos, ItemStack stack, net.minecraft.core.Direction face) {
		Match match = Match.of(player);
		if (match != null && match.mode() != null && match.state().isPlaying() && match.isPlaying(player)) match.mode().placed(player, pos.immutable(), stack, face);
		if (match != null && stack.getItem() instanceof BlockItem && Marks.auctioned(stack)) {
			match.markedBlocks.add(GlobalPos.of(player.level().dimension(), pos.immutable()));
		}
	}
}
