package dev.lockout.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.Texts;
import dev.lockout.client.hud.AuctionHud;
import dev.lockout.client.ui.Panel;
import dev.lockout.client.ui.ReportView;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.GameState;
import dev.lockout.core.HandicapDef;
import dev.lockout.core.RewardDef;
import dev.lockout.game.LockoutMode;
import dev.lockout.game.ObjectiveText;
import dev.lockout.game.TeamColors;
import dev.lockout.world.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The auction hall while a show runs: desks, floor lights, the reward, the big screen and the ceremony. */
public final class ArenaRenderer {
	private static final Vec3 C = Stage.ARENA_CENTER;
	private static final Panel SCREEN = new Panel(C.add(0, 10.6, 21.6), 180, 440, 176, 16.5F, 0.03F);
	private static final Panel CARD = new Panel(Vec3.ZERO, 0, 100, 46, 40, 0.015F);
	private static final Panel TITLE = new Panel(Vec3.ZERO, 0, 200, 40, 40, 0.015F);
	private static final Map<Integer, Float> PULSE = new HashMap<>();
	private static final Map<Integer, Float> DIM = new HashMap<>();
	private static float time;
	private static float light;
	private static int lightColor = Style.GOLD;

	private ArenaRenderer() {
	}

	public static boolean visible() {
		Minecraft client = Minecraft.getInstance();
		return ClientMatch.present && client.level != null && client.level.dimension() == Lockout.STAGE && client.player != null && client.player.getZ() > 200
				&& ClientMatch.state != GameState.LOBBY && !dev.lockout.client.pillars.PillarsView.here() && !dev.lockout.client.mole.MoleView.here() && !dev.lockout.client.quiz.QuizView.here() && !dev.lockout.client.events.EventView.room();
	}

	public static void bid(int team) {
		PULSE.put(team, 1F);
	}

	public static void passed(int team) {
		PULSE.put(team, 0.3F);
	}

	public static void clear() {
		PULSE.clear();
		DIM.clear();
	}

	/** The reels were turning in the tick before. */
	private static boolean spun;

	private static float ticks() {
		return ClientMatch.stateTicks + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	/** Time since the current reward began its entrance; negative while the reels still turn. */
	private static float shown() {
		// The entrance runs in the reveal; later phases only need to be past it.
		return ClientMatch.state == GameState.AUCTION_REVEAL ? ticks() - LockoutMode.REEL_TICKS : ticks() + 200;
	}

	/** The reels on the screen are still turning, so nothing may give the reward away yet. */
	private static boolean spinning() {
		return ClientMatch.state == GameState.AUCTION_REVEAL && shown() < 0;
	}

	private static List<CompoundTag> rewards() {
		return ClientMatch.auction.getListOrEmpty("rewards").stream().map(t -> (CompoundTag) t).toList();
	}

	private static RewardDef def(CompoundTag tag) {
		return Lockout.data().rewards.get(tag.getStringOr("id", ""));
	}

	private static Vec3 place(int index, int count) {
		return Stage.REWARD.add((count - 1) * 1.7 - index * 3.4, 0, 0);
	}

	private static boolean rewardOnStage() {
		return ClientMatch.state == GameState.AUCTION_REVEAL || ClientMatch.state == GameState.AUCTION_BIDDING || ClientMatch.state == GameState.AUCTION_RESULT;
	}

	private static int stageColor() {
		if (ClientMatch.state == GameState.CEREMONY) return ClientMatch.winner == null ? Style.GOLD : ClientMatch.teamColor(ClientMatch.winner);
		if (!rewardOnStage() || spinning() || rewards().isEmpty()) return Style.GOLD;
		RewardDef def = def(rewards().getFirst());
		return def == null ? 0xFFB45CFF : Texts.color(def);
	}

	// ------------------------------------------------------------------ once per tick

	public static void tick() {
		if (!visible()) return;
		if (spinning()) {
			reelSounds();
			spun = true;
		} else if (rewardOnStage()) {
			List<CompoundTag> list = rewards();
			int t = (int) shown();
			if (spun) entrances(list);
			spun = false;
			int soldTo = ClientMatch.auction.getIntOr("soldTo", -1);
			boolean gone = ClientMatch.state == GameState.AUCTION_RESULT && (soldTo < 0 || ClientMatch.auction.getIntOr("picked", -1) >= 0);
			for (int i = 0; i < list.size() && !gone; i++) {
				RewardDef def = def(list.get(i));
				Staging.particles(def == null ? "ender" : def.animation(), t, place(i, list.size()), def == null ? 0xB45CFF : Texts.color(def));
			}
			if (gone && soldTo >= 0 && ticks() < 46) {
				Vec3 at = flight(ticks(), 0, 1);
				for (int i = 0; i < 5; i++) Staging.spawn(ParticleTypes.WAX_ON, at.add(Staging.rnd(0.3), Staging.rnd(0.3), Staging.rnd(0.3)), Vec3.ZERO);
				Staging.spawn(new DustParticleOptions(ClientMatch.teamColor(soldTo) & 0xFFFFFF, 1.6F), at, Vec3.ZERO);
			}
			if (gone && soldTo >= 0 && (int) ticks() == 46) Staging.burst(ParticleTypes.FIREWORK, desk(soldTo).add(0, 2.6, 0), 40, 0.25);
		}
		if (ClientMatch.state == GameState.CEREMONY) {
			int t = ClientMatch.stateTicks;
			int color = stageColor() & 0xFFFFFF;
			if (t % 3 == 0) Staging.spawn(new DustParticleOptions(t % 2 == 0 ? color : 0xFFC83D, 1.5F), C.add(Staging.rnd(7), 9 + Staging.rnd(2), Staging.rnd(7)), Vec3.ZERO);
			if (t % (ClientOptions.get().reducedMotion ? 80 : 22) == 0 && t < 900) firework(color);
		}
	}

	private static void firework(int color) {
		var level = Minecraft.getInstance().level;
		double a = Staging.rnd(Math.PI);
		var burst = new net.minecraft.world.item.component.FireworkExplosion(net.minecraft.world.item.component.FireworkExplosion.Shape.LARGE_BALL,
				it.unimi.dsi.fastutil.ints.IntList.of(color, 0xFFC83D), it.unimi.dsi.fastutil.ints.IntList.of(0xFFFFFF), true, true);
		level.createFireworks(C.x + Math.sin(a) * 9, C.y + 8 + Staging.rnd(3), C.z + Math.cos(a) * 9, 0, 0, 0, List.of(burst), true);
	}

	// ------------------------------------------------------------------ every frame

	public static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		time += seconds;
		PULSE.replaceAll((k, v) -> Math.max(0, v - seconds * 1.1F));
		lightColor = Style.mix(lightColor, stageColor(), Math.min(1, seconds * 3));
		boolean hold = spinning();
		light = Mth.lerp(Math.min(1, seconds * 3), light, hold ? 0.25F : 1);
		lights(pose, out, camera);
		var teams = ClientMatch.activeTeams();
		if (ClientMatch.state != GameState.CEREMONY) {
			for (int i = 0; i < teams.size(); i++) desk(teams.get(i), i, teams.size(), pose, out, camera, seconds);
		}
		if (rewardOnStage() && !spinning()) reward(pose, out, camera);
		screen(pose, out, camera, seconds);
		if (ClientMatch.state == GameState.CEREMONY) ceremony(pose, out, camera);
	}

	/** Beams from the light rig and moving light on the floor. */
	private static void lights(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		boolean calm = ClientOptions.get().reducedMotion;
		int beams = 6;
		for (int i = 0; i < beams; i++) {
			double a = i * Math.PI * 2 / beams + (calm ? 0 : time * 0.12);
			double sway = calm ? 0 : Math.sin(time * 0.5 + i) * 1.6;
			Vec3 top = C.add(Math.sin(a) * 9.6, 15.4, Math.cos(a) * 9.6);
			Vec3 bottom = C.add(Math.sin(a) * (2 + sway * 0.5), 1.2, Math.cos(a) * (2 + sway * 0.5));
			Vec3 side = new Vec3(Math.cos(a), 0, -Math.sin(a));
			World3D.glow(pose, out, camera, top.add(side.scale(0.15)), top.subtract(side.scale(0.15)), bottom.subtract(side.scale(1.2)), bottom.add(side.scale(1.2)),
					Style.alpha(lightColor, 0.20F * light), Style.alpha(lightColor, 0.02F * light));
		}
		World3D.ring(pose, out, camera, C.add(0, 0.04, 0), 5.6, 9.4, Style.alpha(lightColor, 0.34F * light), Style.alpha(lightColor, 0));
		for (int i = 0; i < 3 && !calm; i++) {
			float p = (time * 0.09F + i / 3F) % 1;
			World3D.ring(pose, out, camera, C.add(0, 0.05, 0), 10 + p * 9, 10.12 + p * 9, Style.alpha(lightColor, 0.4F * (1 - p)), Style.alpha(lightColor, 0));
		}
	}

	private static Vec3 desk(int team) {
		var teams = ClientMatch.activeTeams();
		for (int i = 0; i < teams.size(); i++) if (teams.get(i).id() == team) return Stage.desk(i, teams.size());
		return C;
	}

	private static void desk(ClientMatch.TeamView team, int index, int count, PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		double angle = Stage.deskAngle(index, count);
		Vec3 at = Stage.desk(index, count);
		Vec3 outwards = new Vec3(Math.sin(angle), 0, Math.cos(angle));
		Vec3 side = new Vec3(Math.cos(angle), 0, -Math.sin(angle));
		float yaw = (float) Math.toDegrees(angle);
		float width = 2.3F + 0.8F * Math.clamp(team.members().size() - 1, 0, 3);
		String dye = TeamColors.dye(team.id());
		boolean bidding = ClientMatch.state == GameState.AUCTION_BIDDING || ClientMatch.state == GameState.AUCTION_RESULT;
		boolean passed = bidding && AuctionHud.contains("passed", team.id());
		int soldTo = ClientMatch.auction.getIntOr("soldTo", -1);
		boolean leads = bidding && (soldTo >= 0 ? soldTo == team.id() : AuctionHud.leader() == team.id());
		float dim = Mth.lerp(Math.min(1, seconds * 5), DIM.getOrDefault(team.id(), 1F), passed ? 0.35F : 1);
		DIM.put(team.id(), dim);
		float pulse = PULSE.getOrDefault(team.id(), 0F);

		World3D.block(pose, out, camera, at.add(0, 0.5, 0), "polished_blackstone_bricks", width - 0.24F, 1, 0.8F, yaw, 0);
		World3D.block(pose, out, camera, at.add(0, 0.05, 0), dye + "_concrete", width + 0.1F, 0.1F, 1.06F, yaw, 0);
		World3D.block(pose, out, camera, at.add(0, 1.04, 0), "black_concrete", width, 0.1F, 1, yaw, 0);
		World3D.block(pose, out, camera, at.add(0, 1.12, 0), leads ? "gold_block" : dye + "_concrete", width + 0.08F, 0.07F, 1.08F, yaw, 0);
		World3D.block(pose, out, camera, at.add(0, 1.15, 0), "smooth_quartz", width - 0.16F, 0.05F, 0.86F, yaw, 0);
		// Lit front with the team colour.
		Vec3 front = at.subtract(outwards.scale(0.42));
		Vec3 half = side.scale(width / 2 - 0.3);
		int glow = Style.alpha(team.color(), (0.5F + 0.5F * pulse) * dim);
		World3D.quad(pose, out, camera, front.add(half).add(0, 0.62, 0), front.subtract(half).add(0, 0.62, 0), front.subtract(half).add(0, 0.4, 0), front.add(half).add(0, 0.4, 0), glow, glow);

		// Line on the floor; a light runs to the middle with every bid.
		Vec3 from = at.subtract(outwards.scale(1.1)).add(0, 0.06, 0);
		Vec3 to = C.add(outwards.scale(5.7)).add(0, 0.06, 0);
		World3D.strip(pose, out, camera, from, to, leads ? 0.55F : 0.3F, Style.alpha(team.color(), 0.95F * dim), Style.alpha(leads ? Style.GOLD : team.color(), (leads ? 0.95F : 0.25F) * dim));
		if (pulse > 0.02F) {
			Vec3 head = from.lerp(to, Style.easeOut(1 - pulse));
			World3D.strip(pose, out, camera, head.add(outwards.scale(1.2)).add(0, 0.01, 0), head.add(0, 0.01, 0), 0.8F, 0x00FFFFFF, Style.alpha(0xFFFFFFFF, pulse));
			World3D.ring(pose, out, camera, at.add(0, 0.07, 0), 1.2, 2.6 + (1 - pulse) * 2, Style.alpha(team.color(), pulse * 0.8F), 0);
		}

		// Trophies on the desk: everything won so far.
		var won = ClientMatch.loadout(team.id()).defs();
		boolean arriving = ClientMatch.state == GameState.AUCTION_RESULT && soldTo == team.id() && ticks() < 46;
		for (int i = 0; i < won.size(); i++) {
			if (arriving && i == won.size() - 1) continue;
			Vec3 spot = at.add(side.scale((i - (won.size() - 1) / 2.0) * 0.48)).add(0, 1.42, 0).subtract(outwards.scale(0.2));
			World3D.item(pose, out, camera, spot, Panel.stack(won.get(i).icon()), 0.42F, yaw + 180 + Mth.sin(time + i) * 14);
		}
		if (ClientMatch.state != GameState.BOARD_PREVIEW && ClientMatch.state != GameState.WORLD_PREPARATION) card(team, at, leads, passed, dim, pulse, pose, out, camera);
	}

	/** Name and bid above the heads. */
	private static void card(ClientMatch.TeamView team, Vec3 desk, boolean leads, boolean passed, float dim, float pulse, PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		Panel p = CARD;
		Vec3 behind = desk.subtract(C).normalize().scale(1.4);
		p.beginFacing(pose, out, camera, desk.add(behind).add(0, 3.3 + 0.12 * pulse, 0), 1.55F + 0.25F * pulse);
		p.rect(0, 0, 100, 46, Style.alpha(leads ? 0xFF2E2710 : Style.INK, 0.94F * dim), 0);
		p.rect(0, 0, 100, 2.5F, Style.alpha(team.color(), dim), 1);
		if (leads) p.frame(0, 0, 100, 46, 1.6F, Style.GOLD, 2);
		Component name = team.name().isEmpty() && team.members().size() == 1 ? Component.literal(team.members().getFirst().name()) : team.displayName();
		p.fittedCentered(name, 50, 6, 1.3F, 92, Style.alpha(team.color(), dim), 3);
		Component line = null;
		int color = Style.WARM;
		String icon = null;
		List<CompoundTag> costs = ClientMatch.auction.getListOrEmpty("handicaps").stream().map(t -> (CompoundTag) t).toList();
		int soldTo = ClientMatch.auction.getIntOr("soldTo", -1);
		if (ClientMatch.state == GameState.AUCTION_RESULT) {
			int sealed = sealedStep(team.id());
			if (sealed >= 0) {
				line = price(costs, sealed);
			} else if (soldTo == team.id()) line = price(costs, ClientMatch.auction.getIntOr("soldStep", 0));
			if (soldTo == team.id()) color = Style.GOLD;
		} else if (ClientMatch.state == GameState.AUCTION_BIDDING) {
			if (AuctionHud.contains("hasSealed", team.id())) line = Component.translatable("lockout.desk.sealed");
			else if (leads) {
				line = price(costs, ClientMatch.auction.getIntOr("step", 0));
				color = Style.GOLD;
			} else if (passed) {
				line = Component.translatable("lockout.desk.passed");
				color = Style.MUTED;
			} else line = Component.translatable("lockout.desk.thinking");
		} else {
			int wins = ClientMatch.loadout(team.id()).wins;
			line = Component.translatable("lockout.desk.wins", wins);
			color = Style.MUTED;
		}
		if (line != null) {
			if (leads && !costs.isEmpty()) icon = Lockout.data().handicaps.get(costs.getFirst().getStringOr("id", "")).icon();
			if (icon != null) p.item(icon, 12, 31, 14, 3);
			p.fittedCentered(line, icon == null ? 50 : 58, 26, 1.2F, icon == null ? 92 : 74, Style.alpha(color, dim), 3);
		}
		p.end();
	}

	/** In a sealed round the bids turn over one after the other, from low to high. */
	private static int sealedStep(int team) {
		var bids = ClientMatch.auction.getListOrEmpty("sealedBids");
		for (int i = 0; i < bids.size(); i++) {
			CompoundTag bid = bids.getCompoundOrEmpty(i);
			if (bid.getIntOr("team", -1) == team && ticks() > 10 + i * 18) return bid.getIntOr("step", -1);
		}
		return -1;
	}

	private static Component price(List<CompoundTag> costs, int step) {
		if (costs.isEmpty()) return Component.translatable("lockout.bid.step", step + 1);
		var text = Component.empty();
		for (int i = 0; i < costs.size(); i++) {
			HandicapDef def = Lockout.data().handicaps.get(costs.get(i).getStringOr("id", ""));
			if (i > 0) text.append(" / ");
			text.append(Component.translatable("lockout.unit_short." + def.unit(), Texts.number(costs.get(i).getListOrEmpty("steps").getDoubleOr(step, 0))));
		}
		return text;
	}

	// ------------------------------------------------------------------ the reward

	private static Vec3 flight(float t, int index, int count) {
		float p = Style.easeInOut((t - 14) / 30F);
		Vec3 from = place(index, count);
		Vec3 to = desk(ClientMatch.auction.getIntOr("soldTo", -1)).add(0, 1.6, 0);
		return from.lerp(to, p).add(0, Math.sin(p * Math.PI) * 2.6, 0);
	}

	private static void reward(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		List<CompoundTag> list = rewards();
		float t = shown();
		boolean choice = ClientMatch.auction.getStringOr("format", "").equals("choice");
		int soldTo = ClientMatch.auction.getIntOr("soldTo", -1);
		int picked = ClientMatch.auction.getIntOr("picked", -1);
		boolean flying = ClientMatch.state == GameState.AUCTION_RESULT && soldTo >= 0 && picked >= 0;
		boolean unsold = ClientMatch.state == GameState.AUCTION_RESULT && soldTo < 0;
		for (int i = 0; i < list.size(); i++) {
			CompoundTag tag = list.get(i);
			RewardDef def = def(tag);
			Vec3 at = place(i, list.size());
			int color = def == null ? 0xFFB45CFF : Texts.color(def);
			ItemStack stack = def == null ? new ItemStack(Items.ENDER_CHEST) : Panel.stack(def.icon());
			String type = def == null ? "ender" : def.animation();
			float size = list.size() == 1 ? 2.3F : 1.7F;
			if (flying) {
				if (choice && i != picked) continue;
				float now = ticks();
				if (now > 46) continue;
				float shrink = Mth.lerp(Style.easeInOut((now - 14) / 30F), size, 0.6F);
				World3D.item(pose, out, camera, flight(now, i, list.size()), stack, shrink, now * 16);
				continue;
			}
			Staging.props(type, t, pose, out, camera, at, def == null ? "ender_chest" : def.icon(), color);
			Staging.Pose motion = Staging.item(type, t);
			float shrink = unsold ? 1 - Style.easeInOut(ticks() / 24F) : 1;
			if (motion.size() * shrink > 0.01F) World3D.item(pose, out, camera, at.add(motion.offset()), stack, size * motion.size() * shrink, motion.spin());
			// Kits show what is inside.
			if (def != null && def.kind().equals("kit") && t > Staging.LENGTH - 10 && shrink > 0.5F) {
				float open = Style.easeBack((t - Staging.LENGTH + 10) / 14F);
				for (int k = 0; k < def.items().size(); k++) {
					double a = k * Math.PI * 2 / def.items().size() + time * 0.7;
					World3D.item(pose, out, camera, at.add(Math.sin(a) * 1.7 * open, -0.15 + Math.sin(a * 2) * 0.15, Math.cos(a) * 1.7 * open), Panel.stack(def.items().get(k).get("id").getAsString()), 0.55F * open, time * 60);
				}
			}
			// The name comes last, once the entrance is over.
			float name = ClientMatch.state == GameState.AUCTION_REVEAL ? Style.easeBack((t - Staging.LENGTH + 14) / 9F) : shrink;
			if (name > 0.02F) {
				Panel p = TITLE;
				p.beginFacing(pose, out, camera, at.add(0, 1.95, 0), (list.size() == 1 ? 0.95F : 0.62F) * name);
				p.rect(0, 0, 200, 40, 0xD0101114, 0);
				p.rect(0, 37.5F, 200, 2.5F, color, 1);
				p.fittedCentered(def == null ? Component.translatable("lockout.auction.mystery") : Texts.reward(def.id()), 100, 6, 2, 188, Style.WARM, 2);
				p.fittedCentered(Component.translatable("lockout.kind." + tag.getStringOr("kind", "")).append(" · ").append(Component.translatable("lockout.rarity." + tag.getStringOr("rarity", ""))),
						100, 25, 1.1F, 188, Texts.rarityColor(tag.getStringOr("rarity", "")), 2);
				p.end();
			}
		}
	}

	// ------------------------------------------------------------------ the big screen

	private static void screen(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float seconds) {
		Panel p = SCREEN;
		p.begin(pose, out, camera, seconds, 0);
		p.rect(-4, -4, p.width + 8, p.height + 8, Style.alpha(lightColor, 0.8F), 0);
		p.rect(0, 0, p.width, p.height, Style.INK, 1);
		switch (ClientMatch.state) {
			case BOARD_GENERATION, AUCTION_INTRO -> intro(p);
			case AUCTION_REVEAL, AUCTION_BIDDING, AUCTION_RESULT -> lot(p);
			case LOADOUT_RECAP -> loadouts(p);
			case FINISHED, CEREMONY -> outcome(p);
			default -> board(p, 220, 8, 150, ticks());
		}
		p.end();
	}

	private static void logo(Panel p, float x, float y, float size, float progress) {
		String word = "LOCKOUT";
		float step = 9 * size;
		for (int i = 0; i < 7; i++) {
			float in = Style.easeBack(progress * 7 - i);
			if (progress * 7 < i) continue;
			boolean lit = word.charAt(i) == 'O';
			float left = x - step * 3.5F + i * step;
			float h = 12 * size * in;
			p.rect(left, y + (12 * size - h) / 2, step - size, h, lit ? Style.GOLD : Style.CARD, 2);
			if (in > 0.6F) p.centered(Component.literal(word.substring(i, i + 1)), left + (step - size) / 2 + size * 0.5F, y + 2.5F * size, size, lit ? Style.INK : Style.WARM, 4);
		}
	}

	private static void intro(Panel p) {
		float t = ticks();
		logo(p, 220, 44, 5, ClientMatch.state == GameState.BOARD_GENERATION ? 0 : t / 30F);
		if (t > 34) p.fittedCentered(Component.translatable("lockout.auction.intro", ClientMatch.auction.getIntOr("total", 0)), 220, 124, 1.8F, 400, Style.alpha(Style.WARM, Style.easeOut((t - 34) / 12F)), 3);
	}

	/** How many symbols a reel passes before it stops on the reward. */
	private static final int REEL_STEPS = 24;

	/** The tick a reel stops; with several rewards they stop one after the other. */
	private static float reelStop(int row, int count) {
		return LockoutMode.REEL_TICKS - 8 - (count - 1 - row) * 7;
	}

	/** Position of a reel in symbols. It ends exactly on {@link #REEL_STEPS}, where the reward sits. */
	private static float reelAt(float ticks, int row, int count) {
		if (ClientOptions.get().reducedMotion) return REEL_STEPS;
		float left = 1 - Math.clamp(ticks / reelStop(row, count), 0, 1);
		return REEL_STEPS * (1 - left * left * left);
	}

	/** One reel per reward. Everything but the symbol it stops on is random. */
	private static void reels(Panel p, List<CompoundTag> list, int lot) {
		List<String> icons = Lockout.data().rewards.values().stream().filter(r -> !r.pool().equals("swap")).map(RewardDef::icon).distinct().toList();
		int count = list.size();
		float height = Math.min(76, 124F / Math.max(1, count));
		float top = 110 - height * count / 2;
		float spacing = height * 0.84F;
		for (int row = 0; row < count; row++) {
			RewardDef def = def(list.get(row));
			float y = top + (row + 0.5F) * height;
			float at = reelAt(ticks(), row, count);
			float since = ticks() - reelStop(row, count);
			p.rect(14, y - height / 2 + 2, 412, height - 4, Style.CARD, 2);
			for (int k = Math.max(0, (int) at - 4); k <= at + 4; k++) {
				float away = Math.abs(k - at) * spacing;
				if (away > 206 - spacing / 3 || (since >= 0 && k != REEL_STEPS)) continue;
				String icon = k == REEL_STEPS ? def == null ? "ender_chest" : def.icon() : icons.get(new java.util.Random(lot * 7919L + row * 131L + k).nextInt(icons.size()));
				float pop = since >= 0 ? 1 + 0.35F * Math.max(0, 1 - since / 6F) : 1;
				p.item(icon, 220 + (k - at) * spacing, y, height * (0.38F + 0.24F * Math.max(0, 1 - away / spacing)) * pop, 3);
			}
			p.frame(220 - height / 2 + 3, y - height / 2 + 3, height - 6, height - 6, 2, since >= 0 ? Style.WARM : Style.GOLD, 4);
		}
	}

	private static SoundEvent fanfare() {
		if (ClientMatch.auction.getStringOr("format", "").equals("mystery")) return Sounds.REVEAL;
		int rarity = rewards().stream().map(ArenaRenderer::def).filter(java.util.Objects::nonNull).mapToInt(RewardDef::rarityLevel).max().orElse(0);
		return rarity < 1 ? Sounds.REVEAL : rarity < 3 ? Sounds.REVEAL_RARE : Sounds.REVEAL_LEGENDARY;
	}

	/** Every reward arrives with the sound of its own animation, a set only with the first two. */
	private static void entrances(List<CompoundTag> list) {
		list.stream().map(ArenaRenderer::def).map(def -> def == null ? "ender" : def.animation()).distinct().limit(2).forEach(type -> UiSounds.play(Sounds.entrance(type), 1, 0.8F));
	}

	private static void reelSounds() {
		int count = Math.max(1, rewards().size());
		int t = ClientMatch.stateTicks;
		boolean passed = false;
		for (int row = 0; row < count; row++) {
			int stop = Math.round(reelStop(row, count));
			if (t == stop) {
				UiSounds.play(Sounds.REEL_STOP, 1 + row * 0.12F, 0.8F);
				// The fanfare waits for the last reel, or it would give away how rare the reward is.
				if (row == count - 1) UiSounds.play(fanfare(), 1, 1);
			}
			if (t < stop && (int) (reelAt(t, row, count) + 0.5F) != (int) (reelAt(t - 1, row, count) + 0.5F)) passed = true;
		}
		if (passed) UiSounds.play(Sounds.REEL_TICK, 0.95F + 0.1F * (t % 2), 0.5F);
	}

	private static void lot(Panel p) {
		CompoundTag a = ClientMatch.auction;
		float t = shown();
		String format = a.getStringOr("format", "normal");
		p.text(Component.translatable("lockout.auction.number", a.getIntOr("index", 0) + 1, a.getIntOr("total", 0)), 14, 12, 2, Style.GOLD, 3);
		int total = Math.max(1, a.getIntOr("total", 1));
		for (int i = 0; i < total; i++) p.rect(15 + i * 14, 34, 11, 3, i <= a.getIntOr("index", 0) ? Style.GOLD : Style.LINE, 3);
		if (!format.equals("normal")) {
			Component label = Component.translatable("lockout.format." + format);
			float w = Panel.font().width(label) * 1.4F + 16;
			p.rect(426 - w, 10, w, 20, 0xFF3A2A55, 2);
			p.right(label, 418, 15, 1.4F, 0xFFE5C8FF, 3);
			p.right(Component.translatable("lockout.format." + format + ".desc"), 424, 34, p.fit(Component.translatable("lockout.format." + format + ".desc"), 0.95F, 240), Style.MUTED, 3);
		}
		List<CompoundTag> list = rewards();
		if (t < 0) {
			reels(p, list, a.getIntOr("index", 0));
			return;
		}
		float in = ClientMatch.state == GameState.AUCTION_REVEAL ? Style.easeOut(t / 8F) : 1;
		float cw = 412F / Math.max(1, list.size());
		for (int i = 0; i < list.size(); i++) {
			CompoundTag tag = list.get(i);
			RewardDef def = def(tag);
			float x = 14 + i * cw;
			p.rect(x, 48, cw - 6, 70, Style.alpha(Style.CARD, in), 2);
			p.rect(x, 48, 3, 70, def == null ? 0xFFB45CFF : Texts.color(def), 3);
			boolean wide = list.size() == 1;
			p.item(def == null ? "ender_chest" : def.icon(), x + (wide ? 34 : 20), 48 + (wide ? 35 : 16), wide ? 46 : 22, 3);
			float tx = x + (wide ? 68 : 36);
			p.fitted(def == null ? Component.translatable("lockout.auction.mystery") : Texts.reward(def.id()), tx, 56, wide ? 1.9F : 1.2F, cw - (tx - x) - 14, Style.WARM, 3);
			float dx = wide ? tx : x + 9;
			Component text = def == null ? Component.translatable("lockout.auction.mystery.desc", Component.translatable("lockout.kind." + tag.getStringOr("kind", "")), Component.translatable("lockout.rarity." + tag.getStringOr("rarity", "")))
					: Component.translatable("reward.lockout." + def.id() + ".desc");
			p.wrapped(text, dx, wide ? 76 : 76, wide ? 1.15F : 0.85F, cw - (dx - x) - 14, 0xFFC9C5BA, 3);
			if (def != null && !def.isAbility() && !def.kind().equals("strategic")) {
				p.fitted(Component.translatable(def.param("per_team", 0) > 0 ? "lockout.auction.per_team" : "lockout.auction.per_player"), dx, 107, 0.9F, cw - (dx - x) - 14, Style.GOLD, 3);
			}
		}
		var costs = a.getListOrEmpty("handicaps");
		float hw = 412F / Math.max(1, costs.size());
		for (int i = 0; i < costs.size(); i++) {
			String id = costs.getCompoundOrEmpty(i).getStringOr("id", "");
			float x = 14 + i * hw;
			p.item(Lockout.data().handicaps.get(id).icon(), x + 12, 140, 22, 3);
			p.fitted(Component.translatable("lockout.auction.pay", Texts.handicap(id)), x + 28, 129, 1.3F, hw - 34, 0xFFFFB37A, 3);
			p.fitted(Component.translatable("handicap.lockout." + id + ".desc"), x + 28, 143, 0.95F, hw - 34, Style.MUTED, 3);
		}
		if (ClientMatch.state == GameState.AUCTION_BIDDING) {
			float share = Math.clamp(ClientMatch.timer / (ClientMatch.settings.getInt("bid_time") * 20F + 60), 0, 1);
			boolean last = a.getBooleanOr("final", false);
			p.rect(0, 160, 440 * share, 16, last ? Style.BAD : 0xFF7A5E18, 2);
			p.centered(last ? Component.translatable("lockout.auction.final_call") : Component.literal(Style.time(ClientMatch.timer)), 220, 163.5F, 1.2F, Style.WARM, 4);
		} else if (ClientMatch.state == GameState.AUCTION_REVEAL) {
			p.fittedCentered(Component.translatable("lockout.auction.get_ready"), 220, 162, 1.1F, 400, Style.alpha(Style.WARM, 0.6F + 0.4F * Mth.sin(time * 5)), 3);
		}
	}

	private static void loadouts(Panel p) {
		p.centered(Component.translatable("lockout.loadout.title"), 220, 10, 2, Style.GOLD, 3);
		var teams = ClientMatch.activeTeams();
		float w = 424F / Math.max(1, Math.min(6, teams.size()));
		for (int i = 0; i < teams.size(); i++) {
			var team = teams.get(i);
			float x = 8 + (i % 6) * w;
			float y = 34 + (i / 6) * 70;
			float h = teams.size() > 6 ? 66 : 136;
			p.rect(x + 2, y, w - 4, h, Style.CARD, 2);
			p.rect(x + 2, y, w - 4, 2.5F, team.color(), 3);
			p.fittedCentered(team.displayName(), x + w / 2, y + 7, 1.2F, w - 12, team.color(), 3);
			var loadout = ClientMatch.loadout(team.id());
			float ly = y + 26;
			int k = 0;
			int columns = Math.max(1, (int) ((w - 12) / 22));
			for (var reward : loadout.defs()) {
				float in = Style.easeBack((ticks() - 10 - k * 4) / 8F);
				if (ticks() > 10 + k * 4) p.item(reward.icon(), x + 16 + (k % columns) * 22, ly + (k / columns) * 22, 18 * Math.max(0.01F, in), 3);
				k++;
			}
			for (var cost : loadout.handicaps.keySet()) {
				float cx = x + 16 + (k % columns) * 22;
				float cy = ly + (k / columns) * 22;
				p.rect(cx - 10, cy - 10, 20, 20, 0x55FF6B5E, 3);
				p.item(Lockout.data().handicaps.get(cost).icon(), cx, cy, 16, 4);
				k++;
			}
			if (k == 0) p.fittedCentered(Component.translatable("lockout.recap.nothing"), x + w / 2, ly, 0.9F, w - 12, Style.MUTED, 3);
		}
	}

	/** Fields turn over one after the other in a random looking order. */
	private static void board(Panel p, float x, float y, float total, float t) {
		int size = ClientMatch.boardSize();
		if (size == 0) return;
		float cell = total / size;
		p.fitted(Component.translatable("lockout.board.title"), 12, 12, 2, 120, Style.GOLD, 3);
		int count = size * size;
		boolean preview = ClientMatch.state == GameState.BOARD_PREVIEW;
		int shown = 0;
		for (int i = 0; i < count; i++) {
			ClientMatch.CellView view = ClientMatch.board.get(i);
			float left = x - total / 2 + (i % size) * cell;
			float top = y + (i / size) * cell;
			float order = Math.floorMod(i * 7 + 3, count);
			float turn = preview ? Math.clamp((t - 12 - order * 2.6F) / 9F, 0, 1) : 1;
			float flip = Math.max(0.03F, Math.abs(turn * 2 - 1));
			boolean face = turn > 0.5F && view.task() != null;
			float w = (cell - 2) * flip;
			int back = view.owner() >= 0 ? Style.mix(ClientMatch.teamColor(view.owner()), 0xFF000000, 0.35F) : face ? Style.CARD : 0xFF3A3115;
			p.rect(left + (cell - w) / 2, top + 1, w, cell - 2, back, 2);
			if (face) {
				p.item(view.task().icon(), left + cell / 2, top + cell / 2, cell * 0.68F * flip + 0.01F, 3);
				shown = i;
			} else p.fittedCentered(Component.literal("?"), left + cell / 2, top + cell / 2 - 6, 1.5F, Math.max(1, w - 2), Style.GOLD, 3);
		}
		// The side texts run through the tasks, so that nobody has to guess the symbols.
		if (preview || ClientMatch.state == GameState.WORLD_PREPARATION) {
			int page = (int) (t / 26);
			for (int k = 0; k < 6; k++) {
				var view = ClientMatch.board.get(Math.floorMod(page * 6 + k, count));
				if (view.task() == null || preview && t < 24 + Math.floorMod(Math.floorMod(page * 6 + k, count) * 7 + 3, count) * 2.6F) continue;
				float ly = 40 + (k % 3) * 36;
				float lx = k < 3 ? 12 : 306;
				p.item(view.task().icon(), lx + 9, ly + 10, 17, 3);
				p.wrapped(ObjectiveText.title(view.task()), lx + 21, ly + 2, 0.95F, 102, Style.WARM, 3);
			}
		}
	}

	/** Random Events: one group against everything. */
	private static void runOutcome(Panel p) {
		CompoundTag events = ClientMatch.raw.getCompoundOrEmpty("events");
		boolean dragon = events.getBooleanOr("won", false);
		boolean good = ClientMatch.winner != null;
		p.fittedCentered(Component.translatable("lockout.events." + (dragon ? "won" : good ? "survived" : "lost")), 220, 16, 2.6F, 410, good ? Style.GOLD : Style.BAD, 3);
		float grow = Math.max(0, Style.easeOut((ticks() - 10) / 50F));
		p.fittedCentered(Component.translatable("lockout.events.count", Math.round(events.getIntOr("happened", 0) * grow), Style.time(ClientMatch.running)), 220, 44, 1.2F, 400, Style.WARM, 3);
		List<CompoundTag> players = ClientMatch.raw.getCompoundOrEmpty("result").getListOrEmpty("players").stream().map(t -> (CompoundTag) t)
				.sorted((a, b) -> b.getIntOr("passed", 0) - a.getIntOr("passed", 0)).limit(6).toList();
		String[] stats = {"passed", "mined", "kills", "deaths"};
		String[] icons = {"golden_apple", "iron_pickaxe", "iron_sword", "bone"};
		for (int i = 0; i < 4; i++) p.item(icons[i], 232 + i * 48, 70, 14, 3);
		float row = Math.min(18, 86F / Math.max(1, players.size()));
		for (int i = 0; i < players.size(); i++) {
			if (ticks() < 20 + i * 6) continue;
			CompoundTag player = players.get(i);
			float y = 82 + i * row;
			p.rect(24, y, 392, row - 2, Style.CARD, 2);
			p.rect(24, y, 3, row - 2, ClientMatch.teamColor(player.getIntOr("team", -1)), 3);
			String name = player.getStringOr("name", "?");
			var title = ReportView.list("awards").stream().filter(t -> t.getStringOr("name", "").equals(name)).findFirst();
			p.fitted(Component.literal(name), 34, y + row / 2 - 5, 1.1F, title.isPresent() ? 88 : 170, Style.WARM, 3);
			title.ifPresent(t -> p.fitted(Component.translatable("lockout.award." + t.getStringOr("id", "")), 126, y + row / 2 - 4, 0.9F, 82, Style.GOLD, 3));
			for (int k = 0; k < 4; k++) p.centered(Component.literal(Integer.toString(player.getIntOr(stats[k], 0))), 232 + k * 48, y + row / 2 - 5, 1.1F, k == 0 ? Style.GOLD : Style.WARM, 3);
		}
	}

	/** Table for all modes that hand in a plain report. */
	private static void reportOutcome(Panel p) {
		p.fittedCentered(ReportView.headline(), 220, 14, 2.6F, 410, ClientMatch.winner == null ? Style.GOLD : ClientMatch.teamColor(ClientMatch.winner), 3);
		List<String[]> columns = ReportView.columns();
		List<CompoundTag> players = ReportView.list("players");
		float cw = Math.min(48, 250F / Math.max(1, columns.size()));
		float left = 416 - cw * columns.size();
		for (int i = 0; i < columns.size(); i++) p.item(columns.get(i)[1], left + cw * (i + 0.5F), 52, 15, 3);
		int count = Math.min(6, players.size());
		float row = Math.min(20, 104F / Math.max(1, count));
		for (int i = 0; i < count; i++) {
			// The winner comes last.
			float t = Style.easeOut((ticks() - 20 - (count - 1 - i) * 10) / 14F);
			if (t <= 0) continue;
			CompoundTag player = players.get(i);
			float y = 64 + i * row;
			float x = 24 - (1 - t) * 60;
			p.rect(x, y, 392, row - 2, i == 0 ? 0xFF3B3219 : Style.CARD, 2);
			p.rect(x, y, 3, row - 2, ClientMatch.teamColor(player.getIntOr("team", -1)), 3);
			p.text(Component.literal(i + 1 + "."), x + 8, y + row / 2 - 5, 1.1F, i == 0 ? Style.GOLD : Style.MUTED, 3);
			p.fitted(Component.literal(player.getStringOr("name", "?")), x + 24, y + row / 2 - 5, 1.1F, left - 60, Style.WARM, 3);
			for (int k = 0; k < columns.size(); k++) {
				p.fittedCentered(Component.literal(ReportView.number(player.getIntOr(columns.get(k)[0], 0))), left + cw * (k + 0.5F), y + row / 2 - 5, 1.1F, cw - 3, k == 0 ? Style.GOLD : Style.WARM, 3);
			}
		}
	}

	private static void outcome(Panel p) {
		if (ClientMatch.isEvents()) {
			runOutcome(p);
			return;
		}
		if (ClientMatch.isReport()) {
			reportOutcome(p);
			return;
		}
		Integer winner = ClientMatch.winner;
		int size = Math.max(1, ClientMatch.boardSize());
		float cell = 150F / size;
		for (int i = 0; i < Math.min(size * size, ClientMatch.board.size()); i++) {
			var view = ClientMatch.board.get(i);
			float left = 276 + (i % size) * cell;
			float top = 13 + (i / size) * cell;
			p.rect(left, top, cell - 1.5F, cell - 1.5F, view.owner() < 0 ? Style.CARD : Style.mix(ClientMatch.teamColor(view.owner()), 0xFF000000, 0.25F), 2);
			if (view.task() != null) p.item(view.task().icon(), left + cell / 2, top + cell / 2, cell * 0.66F, 3);
		}
		p.fitted(Component.translatable(winner == null ? "lockout.result.draw" : "lockout.result.champion"), 14, 14, 1.5F, 250, Style.GOLD, 3);
		if (winner != null) p.fitted(ClientMatch.teamName(winner), 14, 32, 3, 250, ClientMatch.teamColor(winner), 3);
		var ranking = ClientMatch.teams.stream().filter(t -> ClientMatch.scores.containsKey(t.id()))
				.sorted((a, b) -> ClientMatch.scores.get(b.id()) - ClientMatch.scores.get(a.id())).limit(6).toList();
		int best = Math.max(1, ClientMatch.scores.values().stream().mapToInt(Integer::intValue).max().orElse(1));
		float row = Math.min(19, 100F / Math.max(1, ranking.size()));
		for (int i = 0; i < ranking.size(); i++) {
			var team = ranking.get(i);
			int score = ClientMatch.scores.get(team.id());
			float grow = Style.easeOut((ticks() - 20 - i * 8) / 30F);
			float y = 66 + i * row;
			p.text(Component.literal(i + 1 + "."), 14, y + 3, 1.1F, i == 0 ? Style.GOLD : Style.MUTED, 3);
			p.rect(30, y, 200F * score / best * Math.max(0, grow) + 3, row - 3, Style.mix(team.color(), 0xFF000000, 0.3F), 2);
			p.fitted(team.displayName(), 37, y + row / 2 - 5, 1.1F, 120, Style.WARM, 4);
			p.right(Component.literal(Integer.toString(Math.round(score * Math.max(0, grow)))), 262, y + row / 2 - 5.5F, 1.3F, Style.WARM, 3);
		}
	}

	private static void ceremony(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		float t = ticks();
		int color = stageColor();
		if (ClientMatch.winner != null) {
			// A crown over the winners.
			World3D.item(pose, out, camera, C.add(0, 4.5 + Math.sin(time * 1.4) * 0.1, 0), Panel.stack("golden_helmet"), 1.3F * Math.max(0.01F, Style.easeBack(t / 20F)), time * 60);
			for (int i = 0; i < 8; i++) {
				double a = i * Math.PI / 4 + time * 0.3;
				World3D.glow(pose, out, camera, C.add(Math.sin(a) * 4.2, 1.1, Math.cos(a) * 4.2), C.add(Math.sin(a + 0.12) * 4.2, 1.1, Math.cos(a + 0.12) * 4.2),
						C.add(Math.sin(a + 0.12) * 4.6, 6.5, Math.cos(a + 0.12) * 4.6), C.add(Math.sin(a) * 4.6, 6.5, Math.cos(a) * 4.6), Style.alpha(color, 0.45F), 0);
			}
		}
	}
}
