package dev.lockout.game;

import dev.lockout.core.GameState;
import dev.lockout.net.ActionPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** What makes the modes different. The match owns lobby, teams, spawns, timers and the ceremony. */
public abstract class Mode {
	protected final Match match;

	protected Mode(Match match) {
		this.match = match;
	}

	/** The mode that belongs to an option of the "mode" setting. */
	static Mode create(String id, Match match) {
		return switch (id) {
			case "events" -> new dev.lockout.events.EventsMode(match);
			case "swap" -> new dev.lockout.swap.SwapMode(match);
			case "market" -> new dev.lockout.market.MarketMode(match);
			case "force" -> new dev.lockout.force.ForceMode(match);
			case "pillars" -> new dev.lockout.pillars.PillarsMode(match);
			case "quiz" -> new dev.lockout.quiz.QuizMode(match);
			case "speedrun" -> new dev.lockout.manhunt.Race(match);
			case "warlord" -> new dev.lockout.manhunt.Warlord(match);
			case "battle" -> new dev.lockout.manhunt.War(match);
			case "manhunt" -> new dev.lockout.manhunt.ManhuntMode(match);
			case "mole" -> new dev.lockout.mole.MoleMode(match);
			default -> new LockoutMode(match);
		};
	}

	/** Length of the round in ticks, or -1 when only the mode itself knows the end. */
	public int roundTicks() {
		return -1;
	}

	/** The host changed something while the round is on. Needed only for what the mode does not look up every time. */
	public void onSetting(String id, String before) {
	}

	/** Moves something that is due at a certain tick along with its interval, all in ticks. */
	protected static int reschedule(int due, int now, int before, int after, int least) {
		return Math.clamp(due + after - before, now + least, now + Math.max(least, after));
	}

	/** False when everybody plays together against the game. */
	public boolean versus() {
		return true;
	}

	/** Where the teams begin, or null for what the host has set. */
	public String spawnType() {
		return null;
	}

	/** The dragon is dead, whoever or whatever it was. */
	public void dragonDefeated() {
	}

	/** Blocks between the world centre and the area of this round. Every round moves further out. */
	public int distance(int round) {
		return 2500 + round * 1500;
	}

	/** @return where a round begins, for a mode that is picky about it. The region has been chosen already. */
	public BlockPos start(net.minecraft.server.level.ServerLevel level, BlockPos chosen) {
		return chosen;
	}

	/** True when the mode builds its own place instead of using the survival world. The next four methods are only for those. */
	public boolean ownsPlace() {
		return false;
	}

	/** Starts to build in the background. May be called more than once for a round. */
	public void prepare(long seed, int round) {
	}

	public boolean placeReady() {
		return true;
	}

	/** Everything is built and everybody is about to arrive: time for rules and borders. */
	public void setUp() {
	}

	/** Brings a player to where they start or watch. */
	public void arrive(ServerPlayer player, PlayerData data) {
	}

	/** Length of the countdown before the round in ticks. */
	public int countdown() {
		return 20 * 5;
	}

	/** True when the mode has its own opening and wants neither ticking nor "Go!". */
	public boolean quiet() {
		return false;
	}

	/** Ticks between the end of the round and the ceremony. */
	public int farewell() {
		return 20 * 6;
	}

	/** Brings a player to their place in a mode that holds its ceremony somewhere else. @return true when that is so */
	public boolean stage(ServerPlayer player, PlayerData data) {
		return false;
	}

	public boolean locatorBar() {
		return false;
	}

	/** What a player of the running round is: usually in survival, but some modes have players who are out. */
	public GameType gameType(PlayerData data) {
		return GameType.SURVIVAL;
	}

	/** The host ends an open round early. */
	public void endRun() {
	}

	/**
	 * True when everybody meets at a place of the mode before the round, for as long as the host wants. The countdown is
	 * that time: nobody is frozen, whoever joins takes part, and the settings still count for this round.
	 */
	public boolean gathers() {
		return false;
	}

	/** Called once when the host starts, moves the match into its first state. */
	public abstract void begin();

	/** The match just changed into this state. */
	public void enter(GameState state) {
	}

	public void tick(GameState state) {
	}

	/** The timer of the state ran out. */
	public void timeUp(GameState state) {
	}

	/** Applies everything that belongs on a player of this match: after joining, spawning, respawning or a team change. */
	public void apply(ServerPlayer player, PlayerData data) {
	}

	/** Removes everything {@link #apply} did. Must work in every state. */
	public void remove(ServerPlayer player) {
	}

	/** @return true when the action belonged to this mode */
	public boolean onAction(ServerPlayer player, PlayerData data, ActionPayload action) {
		return false;
	}

	/** Mode specific part of the snapshot every client gets. */
	public void write(CompoundTag tag, ServerPlayer viewer, PlayerData data) {
	}

	public CompoundTag save() {
		return new CompoundTag();
	}

	public void load(CompoundTag tag) {
	}

	/** The server stops in the middle of the round. Last chance to put something back into the world. */
	public void closing() {
	}

	public void end() {
	}

	// ---- things the game reports or asks while the round is running

	public void onStat(ServerPlayer player, Stat<?> stat, int amount) {
	}

	public void onKill(ServerPlayer player, LivingEntity victim, DamageSource source) {
	}

	public void onHurt(ServerPlayer player, DamageSource source, float damage) {
	}

	public void onInteract(ServerPlayer player, Entity entity, ItemStack used, boolean fed) {
	}

	/** @param type tame, breed or summon */
	public void onEntity(ServerPlayer player, String type, Entity entity) {
	}

	public void onEat(ServerPlayer player, ItemStack food) {
	}

	/** @param type anvil, ignite_tnt, egg_hatch, explode_bed or use_totem */
	public void onHappening(ServerPlayer player, String type) {
	}

	public void onBlockBroken(ServerPlayer player, BlockPos pos, BlockState state) {
	}

	/** @return false to keep the player alive; the mode then has to heal them */
	public boolean allowDeath(ServerPlayer player, DamageSource source) {
		return true;
	}

	/** Somebody leaves the game. Pockets are saved right after this. */
	public void onLeave(ServerPlayer player) {
	}

	/** Any creature dies, players included, whoever is to blame. */
	public void onFallen(LivingEntity victim) {
	}

	/** Any creature has been hurt and is still alive, players included. */
	public void onHarmed(LivingEntity victim, DamageSource source, float taken) {
	}

	/** A player hits something. Asked before the game decides whether that hurts. */
	public void onStrike(ServerPlayer player, Entity target) {
	}

	/** One click of the attack button, whether it hits something or not. Holding it down to mine counts once. */
	public void onPunch(ServerPlayer player) {
	}

	/** False while nobody may throw things out of the inventory. */
	public boolean allowDrop(ServerPlayer player) {
		return true;
	}

	/** An empty slot that waits for something and must not be filled by what is picked up. */
	public boolean reserved(ServerPlayer player, int slot) {
		return false;
	}

	public void onDeath(ServerPlayer player, DamageSource source) {
	}

	/** Damage a player is about to take. */
	public float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return amount;
	}

	/** Damage a player is about to deal to something. */
	public float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
		return amount;
	}

	public float exhaustion(ServerPlayer player, float amount) {
		return amount;
	}

	public float naturalHealing(ServerPlayer player, float amount) {
		return amount;
	}

	public int experience(ServerPlayer player, int amount) {
		return amount;
	}

	/** Any creature is hit, players included. Asked after {@link #damageDealt} and {@link #damageTaken}. */
	public float harm(LivingEntity victim, DamageSource source, float amount) {
		return amount;
	}

	/** Something in the pockets has just been moved, or another slot is in the hand. */
	public void onInventory(ServerPlayer player) {
	}

	/** What a crafting grid is about to offer. */
	public ItemStack crafted(ServerPlayer player, net.minecraft.world.item.crafting.CraftingRecipe recipe, ItemStack result) {
		return result;
	}

	public int durability(ServerPlayer player, ItemStack stack, int amount) {
		return amount;
	}

	/** @param drops may be changed or replaced */
	public List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, ItemStack tool, List<ItemStack> drops) {
		return drops;
	}

	/** @return false when this must not hurt the player at all */
	public boolean allowHurt(ServerPlayer player, DamageSource source) {
		return true;
	}

	/** How hard a hit throws somebody. */
	public double knockback(LivingEntity victim, DamageSource source, double power) {
		return power;
	}

	public boolean allowBreak(ServerPlayer player, BlockPos pos, BlockState state) {
		return true;
	}

	public boolean allowPlace(ServerPlayer player, BlockPos pos) {
		return true;
	}

	/** A player has put a block somewhere. @param face the side that was clicked */
	public void placed(ServerPlayer player, BlockPos pos, ItemStack stack, net.minecraft.core.Direction face) {
	}

	/** How well mobs see the player, 1 is normal. */
	public double visibility(ServerPlayer player, Entity looker) {
		return 1;
	}

	/** @return false when the player may not use this item or block now */
	public boolean useBlock(ServerPlayer player, BlockPos pos) {
		return false;
	}

	public boolean allowUse(ServerPlayer player, ItemStack stack, BlockState block) {
		return true;
	}

	/** Air supply, 1 is normal. */
	public float lungs(ServerPlayer player) {
		return 1;
	}
}
