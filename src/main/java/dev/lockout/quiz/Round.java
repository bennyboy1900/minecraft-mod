package dev.lockout.quiz;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;

/** One item of the programme. {@link #play()} lines up its steps; everything else is there for those who need it. */
public abstract class Round {
	protected Show show;

	public Show show() {
		return show;
	}

	/** Called once, before anything else. */
	public void enter(Show show) {
		this.show = show;
	}

	/** Set this round needs in the hall behind the gates, or null. It is built while the round before is still running. */
	public Stagecraft set() {
		return null;
	}

	/** Lines up the steps of the round. Steps may line up more when they run. */
	public abstract void play();

	/** Every tick, whatever the step. */
	public void tick() {
	}

	/** Puts everything back, also when the round is broken off. */
	public void end() {
	}

	/** @return true when this belonged to the round itself */
	public boolean action(Candidate c, String what, String target, int value) {
		return false;
	}

	public void answered(Candidate c, Ask ask) {
	}

	public void left(Candidate c) {
	}

	/** Short text on the small display of a desk. */
	public String label(Candidate c) {
		return "";
	}

	/** An own view for somebody, for example while they are in the arena. Null for what all others see. */
	public CompoundTag camFor(Candidate c, ServerPlayer viewer) {
		return null;
	}

	public void write(CompoundTag tag, Candidate viewer, ServerPlayer player) {
	}

	public boolean skippable() {
		return true;
	}

	// ---- while players are in the arena

	public boolean active(Candidate c) {
		return false;
	}

	public GameType gameType(Candidate c) {
		return GameType.ADVENTURE;
	}

	/** @return false when nothing may hurt the player now */
	public boolean allowHurt(Candidate c, ServerPlayer player, DamageSource source) {
		return false;
	}

	/** The candidate would have died. They stay alive in any case. */
	public void down(Candidate c, ServerPlayer player, DamageSource source) {
	}

	public void hit(Candidate c, ServerPlayer player, DamageSource source, float damage) {
	}

	public void kill(Candidate c, LivingEntity victim) {
	}

	public boolean allowBreak(Candidate c, BlockPos pos, BlockState state) {
		return false;
	}

	public boolean allowPlace(Candidate c, BlockPos pos) {
		return false;
	}

	/** @return true when the click on something living meant something */
	public boolean use(Candidate c, Entity target) {
		return false;
	}

	public boolean useBlock(Candidate c, BlockPos pos, BlockState state) {
		return false;
	}

	/** @return true when it may be hit */
	public boolean attack(Candidate c, Entity target) {
		return false;
	}
}
