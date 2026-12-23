package dev.lockout.quiz;

import dev.lockout.core.GameState;
import dev.lockout.game.Match;
import dev.lockout.game.Mode;
import dev.lockout.game.PlayerData;
import dev.lockout.net.ActionPayload;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;

/** The seventh mode: a whole television show. The mode only connects the match with the {@link Show}. */
public final class QuizMode extends Mode {
	private final Hall hall;
	private Show show;
	private Director director;
	private long seed;

	public QuizMode(Match match) {
		super(match);
		hall = match.hall;
	}

	public Show show() {
		return show;
	}

	public Director director() {
		return director;
	}

	@Override
	public boolean ownsPlace() {
		return true;
	}

	@Override
	public void prepare(long seed, int round) {
		this.seed = seed;
		hall.open();
	}

	@Override
	public boolean placeReady() {
		return hall.standing();
	}

	@Override
	public void begin() {
		match.prepareWorld();
		match.go(GameState.WORLD_PREPARATION, -1);
	}

	@Override
	public void setUp() {
		GameRules rules = match.server.getGameRules();
		rules.set(GameRules.KEEP_INVENTORY, true, match.server);
		rules.set(GameRules.PVP, true, match.server);
		rules.set(GameRules.LOCATOR_BAR, false, match.server);
		rules.set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, match.server);
		show = new Show(match, hall, Bank.of(match.server), seed);
		director = new Director(show);
	}

	@Override
	public int countdown() {
		return 30;
	}

	@Override
	public boolean quiet() {
		return true;
	}

	@Override
	public int farewell() {
		return 10;
	}

	@Override
	public void arrive(ServerPlayer player, PlayerData data) {
		view(player, Studio.VIEW);
		show.seat(player);
	}

	/** The places of the show are the desks, until the end. */
	@Override
	public boolean stage(ServerPlayer player, PlayerData data) {
		if (show == null) return false;
		show.seat(player);
		return true;
	}

	@Override
	public GameType gameType(PlayerData data) {
		Candidate c = candidate(data);
		return c != null && busy(c) ? show.round().gameType(c) : GameType.ADVENTURE;
	}

	private Candidate candidate(PlayerData data) {
		return show == null ? null : show.candidates.stream().filter(c -> data.id.equals(c.id)).findFirst().orElse(null);
	}

	private boolean busy(Candidate c) {
		return show.round() != null && show.round().active(c);
	}

	@Override
	public void enter(GameState state) {
		if (state == GameState.RUNNING) director.start();
	}

	@Override
	public void tick(GameState state) {
		if (show == null) {
			hall.tick(true);
			return;
		}
		hall.tick(director.waiting() || show.hurry);
		if (state != GameState.RUNNING && state != GameState.FINISHED && state != GameState.CEREMONY) return;
		if (state == GameState.RUNNING) director.tick();
		show.tick();
		if (match.stateTicks() % 20 == 0) show.roll();
		for (ServerPlayer player : match.online()) hold(player);
		if (show.takeDirty()) match.markDirty();
	}

	/** Whoever has nothing to do in the arena stays behind the desk. */
	private void hold(ServerPlayer player) {
		Candidate c = show.of(player);
		boolean free = c != null && busy(c);
		boolean spectator = match.data(player).team == PlayerData.SPECTATOR;
		if (match.stateTicks() % 5 == 0) {
			Match.modifier(player, Attributes.MOVEMENT_SPEED, "quiz_desk", free || spectator ? 0 : -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			Match.modifier(player, Attributes.JUMP_STRENGTH, "quiz_desk", free || spectator ? 0 : -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		}
		GameType wanted = spectator ? GameType.SPECTATOR : free ? show.round().gameType(c) : GameType.ADVENTURE;
		if (player.gameMode() != wanted) player.setGameMode(wanted);
		if (match.stateTicks() % 100 == 0) view(player, Studio.VIEW);
		if (free) return;
		player.getFoodData().setFoodLevel(20);
		if (player.getHealth() < player.getMaxHealth()) player.setHealth(player.getMaxHealth());
		player.setRemainingFireTicks(0);
		if (!spectator && c != null && match.stateTicks() % 20 == 0 && player.position().distanceToSqr(show.place(c)) > 4) show.seat(player);
	}

	@Override
	public void timeUp(GameState state) {
		if (show != null) director.finish();
	}

	@Override
	public void apply(ServerPlayer player, PlayerData data) {
		if (show == null) return;
		show.joined(player);
		Candidate c = show.of(player);
		if (c == null || !busy(c)) {
			player.getInventory().clearContent();
			show.seat(player);
		}
		view(player, Studio.VIEW);
	}

	/** The game only keeps what lies within the distance the server told it. */
	private void view(ServerPlayer player, int least) {
		player.connection.send(new ClientboundSetChunkCacheRadiusPacket(Math.max(least, match.server.getPlayerList().getViewDistance())));
	}

	@Override
	public void remove(ServerPlayer player) {
		view(player, 0);
		for (var attribute : java.util.List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH)) {
			Match.modifier(player, attribute, "quiz_desk", 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		}
	}

	@Override
	public boolean onAction(ServerPlayer player, PlayerData data, ActionPayload action) {
		return show != null && match.state() == GameState.RUNNING && show.action(player, action);
	}

	@Override
	public void write(CompoundTag tag, ServerPlayer viewer, PlayerData data) {
		if (show != null) {
			show.write(tag, viewer);
			if (match.state() == GameState.FINISHED || match.state() == GameState.CEREMONY) tag.put("result", director.result());
		} else {
			tag.putFloat("built", hall.progress());
		}
	}

	/** A show cannot be continued after a restart: nobody could put the set, the mobs and the half finished question back. */
	@Override
	public void load(CompoundTag tag) {
		throw new IllegalStateException("a quiz show cannot be continued after a restart");
	}

	@Override
	public void end() {
		if (show != null) show.close();
		hall.close();
		match.server.getGameRules().set(GameRules.PVP, match.settings.on("pvp"), match.server);
	}

	// ---- what the arena rounds want to know

	private Round roundOf(ServerPlayer player) {
		Candidate c = show == null ? null : show.of(player);
		return c != null && busy(c) ? show.round() : null;
	}

	@Override
	public boolean allowHurt(ServerPlayer player, DamageSource source) {
		Round round = roundOf(player);
		return round != null && round.allowHurt(show.of(player), player, source);
	}

	@Override
	public void onHurt(ServerPlayer player, DamageSource source, float damage) {
		Round round = roundOf(player);
		if (round != null) round.hit(show.of(player), player, source, damage);
	}

	@Override
	public boolean allowDeath(ServerPlayer player, DamageSource source) {
		player.setHealth(player.getMaxHealth());
		player.setRemainingFireTicks(0);
		Round round = roundOf(player);
		if (round != null) round.down(show.of(player), player, source);
		return false;
	}

	@Override
	public void onKill(ServerPlayer player, LivingEntity victim, DamageSource source) {
		Round round = roundOf(player);
		if (round != null) round.kill(show.of(player), victim);
	}

	@Override
	public boolean allowBreak(ServerPlayer player, BlockPos pos, BlockState state) {
		Round round = roundOf(player);
		return round != null && round.allowBreak(show.of(player), pos, state);
	}

	@Override
	public boolean allowPlace(ServerPlayer player, BlockPos pos) {
		Round round = roundOf(player);
		return round != null && round.allowPlace(show.of(player), pos);
	}

	/** Clicks have to reach the round before the game makes something of them. */
	public static void init() {
		net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
			QuizMode mode = of(player);
			if (mode == null) return InteractionResult.PASS;
			if (hand != InteractionHand.MAIN_HAND) return InteractionResult.FAIL;
			Round round = mode.roundOf((ServerPlayer) player);
			return round == null || round.use(mode.show.of((ServerPlayer) player), target) ? InteractionResult.FAIL : InteractionResult.PASS;
		});
		net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			QuizMode mode = of(player);
			if (mode == null) return InteractionResult.PASS;
			Round round = mode.roundOf((ServerPlayer) player);
			if (round == null) return InteractionResult.FAIL;
			if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
			return round.useBlock(mode.show.of((ServerPlayer) player), hit.getBlockPos(), level.getBlockState(hit.getBlockPos())) ? InteractionResult.FAIL : InteractionResult.PASS;
		});
		net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
			QuizMode mode = of(player);
			if (mode == null) return InteractionResult.PASS;
			Round round = mode.roundOf((ServerPlayer) player);
			return round != null && round.attack(mode.show.of((ServerPlayer) player), target) ? InteractionResult.PASS : InteractionResult.FAIL;
		});
	}

	private static QuizMode of(net.minecraft.world.entity.player.Player player) {
		if (!(player instanceof ServerPlayer p)) return null;
		Match match = Match.of(p);
		return match != null && match.mode() instanceof QuizMode mode && mode.show != null && Studio.inside(p.position()) ? mode : null;
	}

	@Override
	public float exhaustion(ServerPlayer player, float amount) {
		return 0;
	}
}
