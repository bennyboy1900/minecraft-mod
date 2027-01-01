package dev.lockout.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.ClientOptions;
import dev.lockout.client.Style;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.events.MusicalChairs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Light, song and signs of the game with the chairs. */
public final class ChairsView {
	/** The song. Stops at once, that is the whole point. */
	private static final class Song extends AbstractTickableSoundInstance {
		private final String key;

		Song(SoundEvent sound, String key) {
			super(sound, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
			this.key = key;
			relative = true;
			attenuation = Attenuation.NONE;
			volume = 0.85F;
		}

		@Override
		public void tick() {
			if (!key.equals(wanted())) stop();
		}

		void end() {
			stop();
		}
	}

	private static final int[] COLOURS = {0xFFFF4FA3, 0xFF4DB8FF, 0xFFFFD23D, 0xFF5CE08A};
	private static Song song;
	private static String part = "";
	private static String out = "";
	private static long outSince;

	private ChairsView() {
	}

	static void clear() {
		if (song != null) song.end();
		song = null;
		part = "";
		outSince = 0;
	}

	private static EventView.Live live() {
		EventView.Live l = EventView.get("musical_chairs");
		return l != null && l.started() && EventView.room() ? l : null;
	}

	/** The disco plays the same songs, and they stop there just as suddenly. */
	private static String wanted() {
		EventView.Live disco = EventView.get("disco_floor");
		if (disco != null && disco.started() && dev.lockout.client.ClientMatch.running < disco.data().getIntOr("change", 0)) return "disco" + disco.data().getIntOr("change", 0);
		EventView.Live l = live();
		return l == null || !l.data().getStringOr("part", "").equals("music") ? "" : l.data().getIntOr("round", 0) + "";
	}

	public static boolean seated(Entity e) {
		EventView.Live l = EventView.get("musical_chairs");
		if (l == null) return false;
		for (int id : l.data().getIntArray("seated_ids").orElse(new int[0])) if (id == e.getId()) return true;
		return false;
	}

	static boolean accept(String what, CompoundTag tag) {
		if (what.equals("chair_out")) {
			out = tag.getStringOr("name", "");
			outSince = Util.getMillis();
			return true;
		}
		if (what.equals("chair_won")) {
			EventsHud.flash(0xFFFFE27A, 500);
			return true;
		}
		return false;
	}

	static void tick() {
		String key = wanted();
		if (!key.isEmpty() && (song == null || song.isStopped() || !song.key.equals(key))) {
			if (song != null) song.end();
			song = new Song(Sounds.JERUSALEM.get(Math.floorMod((key.startsWith("disco") ? EventView.get("disco_floor") : live()).data().getIntOr("song", 0), 5)), key);
			Minecraft.getInstance().getSoundManager().play(song);
		} else if (key.isEmpty() && song != null) {
			Minecraft.getInstance().getSoundManager().stop(song);
			song = null;
		}
		EventView.Live l = live();
		String now = l == null ? "" : l.data().getStringOr("part", "");
		if (now.equals("rush") && !part.equals("rush")) {
			UiSounds.play(SoundEvents.NOTE_BLOCK_SNARE.value(), 0.5F, 1);
			EventsHud.flash(0xFFFF3B30, 420);
			EventCamera.shake(0.5F);
		}
		part = now;
	}

	static void draw(Draw d, EventView.Live l) {
		if (!EventView.room()) return;
		CompoundTag t = l.data();
		float mid = d.width() / 2F, now = EventView.now();
		boolean playing = t.getBooleanOr("playing", false);
		int left = t.getIntOr("until", 0) - (int) now;
		switch (t.getStringOr("part", "")) {
			case "intro" -> {
				d.centeredShadowed(Component.translatable("event.lockout.musical_chairs.count", t.getIntOr("in", 0), t.getIntOr("chairs", 0)), mid, 28, 1.3F, Style.GOLD);
				if (left <= 60 && left > 0) {
					float beat = 1 - left % 20 / 20F;
					d.at(mid, d.height() * 0.34F, 3 + (1 - beat) * 1.5F, () -> d.centeredShadowed(Component.literal(Integer.toString((left + 19) / 20)), 0, -4, 1, Style.WARM));
				}
			}
			case "music" -> {
				float hop = Math.abs(Mth.sin(now * 0.33F));
				d.centeredShadowed(Component.translatable("event.lockout.musical_chairs.music"), mid, 28 - 3 * hop, 1.5F, Style.mix(0xFFFF8AD0, Style.GOLD, hop));
			}
			case "rush" -> {
				if (!playing) return;
				boolean seated = t.getBooleanOr("seated", false);
				float shake = seated || EventView.calm() ? 0 : Mth.sin(now * 3) * 2;
				d.centeredShadowed(Component.translatable(seated ? "event.lockout.musical_chairs.seated" : "event.lockout.musical_chairs.sit"), mid + shake, d.height() * 0.28F, seated ? 1.6F : 2.6F, seated ? Style.GOOD : Style.BAD);
				if (!seated) d.bar(mid - 60, d.height() * 0.28F + 28, 120, 3, left / 160F, Style.BAD);
			}
			case "won" -> {
				d.centeredShadowed(Component.translatable("event.lockout.musical_chairs.winner", t.getStringOr("winner", "")), mid, d.height() * 0.2F, 1.9F, Style.GOLD);
				var ops = Minecraft.getInstance().level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
				var loot = t.getListOrEmpty("loot");
				float x = mid - loot.size() * 27;
				for (var e : loot) {
					ItemStack stack = ((CompoundTag) e).read("item", ItemStack.CODEC, ops).orElse(ItemStack.EMPTY);
					float cx = x + 27;
					d.rect(x + 2, d.height() * 0.2F + 28, 50, 46, 0xD0101217);
					d.at(cx, d.height() * 0.2F + 46, 1.7F, () -> {
						d.g.item(stack, -8, -8);
						d.g.itemDecorations(d.font, stack, -8, -8);
					});
					d.fittedCentered(Component.literal(((CompoundTag) e).getStringOr("name", "")), cx, d.height() * 0.2F + 63, 0.8F, 46, Style.MUTED);
					x += 54;
				}
			}
			default -> {
			}
		}
		float gone = (Util.getMillis() - outSince) / 2600F;
		if (gone < 1) d.centeredShadowed(Component.translatable("event.lockout.musical_chairs.out", out), mid, d.height() * 0.44F, 1.3F, Style.alpha(Style.BAD, Math.min(1, (1 - gone) * 3)));
	}

	static boolean render(PoseStack pose, SubmitNodeCollector out, Vec3 camera, EventView.Live l, float now) {
		if (!l.id().equals("musical_chairs")) return false;
		if (!EventView.room() || !l.started()) return true;
		CompoundTag t = l.data();
		boolean music = part.equals("music"), rush = part.equals("rush");
		boolean calm = ClientOptions.get().reducedMotion;
		Vec3 c = MusicalChairs.MIDDLE;
		// Beams of the big ball wander over the floor, as long as there is music.
		if (music || part.equals("won")) for (int i = 0; i < 12; i++) {
			double a = i * Math.PI / 6 + now * (calm ? 0.004 : 0.021) * (i % 2 == 0 ? 1 : -1), r = 7 + 4.5 * Math.sin(now * 0.03 + i * 1.7);
			Vec3 from = c.add(0, 7.2, 0), to = c.add(Math.sin(a) * r, 0.03, Math.cos(a) * r);
			Vec3 side = new Vec3(Math.cos(a), 0, -Math.sin(a));
			int colour = COLOURS[i % 4];
			World3D.glow(pose, out, camera, from.add(side.scale(0.06)), from.subtract(side.scale(0.06)), to.subtract(side.scale(0.7)), to.add(side.scale(0.7)), Style.alpha(colour, 0.42F), Style.alpha(colour, 0.05F));
			World3D.ring(pose, out, camera, to, 0, 0.95, Style.alpha(colour, 0.6F), Style.alpha(colour, 0));
		}
		double keep = t.getDoubleOr("keep", 4);
		if (music || part.equals("intro")) {
			float pulse = 0.35F + 0.2F * Mth.sin(now * 0.2F);
			World3D.ring(pose, out, camera, c.add(0, 0.04, 0), keep - 0.35, keep, Style.alpha(0xFFFF3B30, 0), Style.alpha(0xFFFF3B30, pulse + 0.2F));
			// Arrows run around and show the way.
			for (int i = 0; i < 8; i++) {
				double a = i * Math.PI / 4 + now * 0.028;
				Vec3 at = c.add(Math.sin(a) * 9, 0.05, Math.cos(a) * 9), ahead = new Vec3(Math.cos(a), 0, -Math.sin(a)), side = new Vec3(Math.sin(a), 0, Math.cos(a));
				for (int k = -1; k <= 1; k += 2) World3D.glow(pose, out, camera, at.add(ahead.scale(0.55)), at.add(ahead.scale(0.15)), at.subtract(ahead.scale(0.65)).add(side.scale(0.55 * k)), at.subtract(ahead.scale(0.25)).add(side.scale(0.55 * k)), 0xC0FFFFFF, 0x30FFFFFF);
			}
		}
		if (rush) for (var e : t.getListOrEmpty("seats")) {
			CompoundTag seat = (CompoundTag) e;
			Vec3 at = EventView.point(seat);
			int colour = seat.getBooleanOr("taken", false) ? 0xFFFF3B30 : 0xFF5CE08A;
			float beat = 0.5F + 0.3F * Mth.sin(now * 0.6F);
			for (int k = 0; k < 2; k++) {
				double a = k * Math.PI / 2;
				Vec3 side = new Vec3(Math.sin(a) * 0.45, 0, Math.cos(a) * 0.45);
				World3D.glow(pose, out, camera, at.add(side), at.subtract(side), at.subtract(side).add(0, 5, 0), at.add(side).add(0, 5, 0), Style.alpha(colour, beat), Style.alpha(colour, 0));
			}
		}
		return true;
	}
}
