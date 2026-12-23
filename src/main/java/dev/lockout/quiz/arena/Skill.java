package dev.lockout.quiz.arena;

import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Props;
import dev.lockout.quiz.Stagecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Falls, jumps and flights. */
final class Skill extends Game {
	enum Trick {FALL, WATER, WATERS, SLIME, PARKOUR, GAPS, PEARLS, BRIDGE, RINGS, HAY, LADDER}

	private final Trick trick;
	private final String kit;
	private final int seconds;
	private final List<Vec3> marks = new ArrayList<>();
	private int next, landed = -1;
	private boolean jumped;
	private double highest;

	Skill(Trick trick, String kit, int seconds) {
		this.trick = trick;
		this.kit = kit;
		this.seconds = seconds;
	}

	private boolean tower() {
		return trick == Trick.FALL || trick == Trick.WATER || trick == Trick.SLIME || trick == Trick.HAY;
	}

	/** Falls are measured in blocks, up to the ceiling. The candidate starts on a plank at exactly that height. */
	private int height() {
		return trick == Trick.WATERS ? 14 : target;
	}

	@Override
	public Stagecraft set() {
		int h = height();
		return switch (trick) {
			case FALL, WATER, WATERS, SLIME, HAY -> Sets.of(trick == Trick.FALL ? "workshop" : "yard", "drop" + trick + h, s -> s.step(() -> {
				s.box(-1, h - 1, 2, 1, h - 1, 5, "spruce_planks");
				for (int y = 0; y < h - 1; y++) {
					s.set(-2, y, 5, "iron_block");
					s.set(2, y, 5, "iron_block");
					if (y % 5 == 4) s.set(-3, y, 5, "yellow_concrete");
				}
				s.disc(0, -1, 4, (x, z) -> s.set(x, -1, z, (x + z) % 2 == 0 ? "red_concrete" : "white_concrete"));
				if (trick == Trick.SLIME) s.box(-1, 0, -2, 1, 0, 0, "slime_block");
				if (trick == Trick.HAY) s.box(-1, 0, -2, 1, 0, 0, "hay_block");
			}));
			case PARKOUR, GAPS -> Sets.of("clouds", "jumps" + trick, s -> s.step(() -> {
				String[] c = {"red_concrete", "orange_concrete", "yellow_concrete", "lime_concrete", "light_blue_concrete", "purple_concrete"};
				for (int i = 0; i < 22; i++) {
					Vec3 p = pillar(i);
					int x = (int) p.x, y = (int) p.y - 1, z = (int) p.z;
					s.set(x, y, z, i == 0 ? "gold_block" : c[i % 6]);
					if (trick == Trick.PARKOUR) {
						s.set(x + 1, y, z, i == 0 ? "gold_block" : c[i % 6]);
						s.set(x, y, z + 1, i == 0 ? "gold_block" : c[i % 6]);
						s.set(x + 1, y, z + 1, i == 0 ? "gold_block" : c[i % 6]);
					}
				}
			}));
			case PEARLS -> Sets.of("end", "pearls", s -> s.step(() -> {
				for (int i = 0; i < 12; i++) {
					Vec3 p = circle(Math.PI + (i % 5 - 2) * 0.42, 9 + i * 1.1, 0);
					int y = 2 + i % 4 * 2;
					s.cylinder((int) p.x, (int) p.z, 1.3, y, y, "purpur_block");
					s.box((int) p.x, -1, (int) p.z, (int) p.x, y - 1, (int) p.z, "purpur_pillar");
				}
			}));
			case BRIDGE -> Sets.of("clouds", "bridge", s -> s.step(() -> {
				s.box(-2, -1, 14, 2, -1, 18, "smooth_quartz");
				s.box(-2, -1, -29, 2, -1, -27, "gold_block");
			}));
			case RINGS -> Sets.of("clouds", "rings", s -> s.step(() -> {
				s.box(-2, 25, 25, 2, 25, 28, "smooth_quartz");
				s.disc(0, 0, 14, (x, z) -> s.set(x, -6, z, "white_wool"));
			}));
			case LADDER -> Sets.of("yard", "ladder", s -> s.step(() -> {
				s.box(-1, 0, -1, 1, 34, 1, "bricks");
				for (int y = 0; y < 34; y++) {
					int side = y / 5 % 4;
					int x = side == 1 ? 2 : side == 3 ? -2 : 0, z = side == 0 ? 2 : side == 2 ? -2 : 0;
					for (int w = -1; w <= 1; w++) {
						int xx = x + (z != 0 ? w : 0), zz = z + (x != 0 ? w : 0);
						s.set(xx, y, zz, "ladder[facing=" + new String[] {"south", "east", "north", "west"}[side] + "]");
					}
					if (y % 5 == 4) for (int i = -2; i <= 2; i++) for (int k = -2; k <= 2; k++) if ((Math.abs(i) == 2) != (Math.abs(k) == 2)) s.add(i, y - 4, k, "oak_slab");
				}
			}));
		};
	}

	/** A round course that climbs a little. The gaps get wider. */
	private Vec3 pillar(int i) {
		double a = Math.PI * 2 * i / (trick == Trick.PARKOUR ? 24.0 : 25.0), r = 13;
		return new Vec3(Math.round(Math.sin(a) * r), 2 + i / 2, Math.round(Math.cos(a) * r));
	}

	@Override
	public int length() {
		return seconds * 20;
	}

	@Override
	protected Vec3 spawn(int index, int count) {
		return switch (trick) {
			case PARKOUR -> pillar(0).add(0.5, 0, 0.5);
			case GAPS -> pillar(0);
			case PEARLS -> new Vec3(0, 0, 6);
			case BRIDGE -> new Vec3(0, 0, 16);
			case RINGS -> new Vec3(0, 26, 27);
			case LADDER -> new Vec3(0, 0, 6);
			default -> new Vec3(0, height(), 4);
		};
	}

	@Override
	protected Vec3 look() {
		return new Vec3(0, 0, -20);
	}

	@Override
	protected void equip(Candidate c, ServerPlayer p) {
		give(p, kit);
	}

	@Override
	protected void begin() {
		if (trick == Trick.PEARLS) for (int i = 0; i < 12; i++) {
			Vec3 p = circle(Math.PI + (i % 5 - 2) * 0.42, 9 + i * 1.1, 0);
			int y = 2 + i % 4 * 2;
			Vec3 m = new Vec3((int) p.x, y + 1, (int) p.z);
			marks.add(m);
			show("ender_eye", m.x, m.y + 1.6, m.z, 0.8);
		}
		if (trick == Trick.RINGS) for (int i = 0; i < 10; i++) {
			double a = i * 0.62;
			Vec3 m = new Vec3(Math.sin(a) * 14, 22 - i * 1.9, 14 * Math.cos(a) + (i == 0 ? 4 : 0));
			marks.add(m);
			for (int k = 0; k < 10; k++) {
				double b = k * Math.PI / 5;
				// Rings stand across the direction of flight.
				showBlock(i % 2 == 0 ? "gold_block" : "light_blue_concrete", m.x + Math.cos(b) * 2.6 * Math.sin(a), m.y + Math.sin(b) * 2.6, m.z + Math.cos(b) * 2.6 * Math.cos(a), 0.7, 0.7, 0.7);
			}
		}
	}

	@Override
	protected boolean hurts(Candidate c, ServerPlayer p, DamageSource source) {
		return tower();
	}

	@Override
	protected double floor() {
		return trick == Trick.PEARLS || tower() || trick == Trick.LADDER ? -5 : trick == Trick.RINGS ? -14 : -9;
	}

	@Override
	protected void onDown(Candidate c, ServerPlayer p) {
		if (trick == Trick.PEARLS || trick == Trick.RINGS) back(c, 10);
		else super.onDown(c, p);
	}

	@Override
	public GameType type() {
		return trick == Trick.BRIDGE || trick == Trick.WATER || trick == Trick.WATERS ? GameType.SURVIVAL : GameType.ADVENTURE;
	}

	@Override
	public boolean mayPlace(Candidate c, ServerPlayer p, BlockPos pos) {
		return trick == Trick.BRIDGE || trick == Trick.WATER || trick == Trick.WATERS;
	}

	@Override
	public boolean onBreak(Candidate c, ServerPlayer p, BlockPos pos, BlockState state) {
		return false;
	}

	@Override
	protected void run() {
		Candidate c = players.getFirst();
		ServerPlayer p = body(c);
		if (p == null || isAway(c)) return;
		Vec3 me = local(p.position());
		switch (trick) {
			case FALL, WATER, WATERS, SLIME, HAY -> {
				if (me.y > height() - 1.5) return;
				jumped = true;
				boolean ground = p.onGround() || p.isInWater();
				if (!ground) {
					landed = -1;
					return;
				}
				// Standing on the frame of the tower is not a landing.
				if (me.y > 2.2) {
					failed = true;
					return;
				}
				if (landed < 0) landed = age;
				if (age - landed < 12) return;
				if (trick == Trick.WATERS) {
					add(c, 1);
					landed = -1;
					if (score(c) >= target) return;
					site.disc(0, 0, 8, (x, z) -> {
						for (int y = 0; y < 3; y++) if (site.get(x, y, z).getFluidState().isSource()) site.set(x, y, z, "air");
					});
					back(c, 1);
				} else {
					add(c, target);
				}
			}
			case PARKOUR, GAPS -> {
				for (int i = next + 1; i < 22; i++) {
					Vec3 m = pillar(i);
					double off = trick == Trick.PARKOUR ? 0.5 : 0;
					if (p.onGround() && Math.abs(me.x - m.x - off) < 1.4 && Math.abs(me.z - m.z - off) < 1.4 && Math.abs(me.y - m.y) < 0.6) {
						add(c, i - next);
						next = i;
						break;
					}
				}
			}
			case PEARLS -> {
				for (int i = 0; i < marks.size(); i++) {
					Vec3 m = marks.get(i);
					if (m != null && p.onGround() && me.distanceTo(m) < 1.9) {
						marks.set(i, null);
						add(c, 1);
						Props.puff(level, ParticleTypes.PORTAL, p.position(), 40, 0.4, 0.3);
						back(c, 1);
						break;
					}
				}
				if (age % 40 == 0 && p.getInventory().countItem(net.minecraft.world.item.Items.ENDER_PEARL) < 4) p.getInventory().add(item(level, "ender_pearl*4"));
			}
			case BRIDGE -> {
				int built = (int) Math.max(0, 13.5 - me.z);
				if (p.onGround() && built > highest) {
					add(c, built - (int) highest);
					highest = built;
				}
				if (age % 40 == 0 && p.getInventory().countItem(Props.stack("white_wool").getItem()) < 32) p.getInventory().add(item(level, "white_wool*32"));
			}
			case RINGS -> {
				for (int i = 0; i < marks.size(); i++) {
					Vec3 m = marks.get(i);
					if (m != null && me.add(0, 0.4, 0).distanceTo(m) < 2.7) {
						marks.set(i, null);
						add(c, 1);
					}
				}
				if (jumped && p.onGround() && me.y < 20) back(c, 20);
				if (!p.onGround()) jumped = true;
			}
			case LADDER -> {
				if (me.y > highest + 1) {
					int up = (int) (me.y - highest);
					highest += up;
					add(c, up);
				}
			}
		}
	}

	@Override
	public boolean onAttack(Candidate c, ServerPlayer p, Entity target) {
		return false;
	}
}
