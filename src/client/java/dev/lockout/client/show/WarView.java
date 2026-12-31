package dev.lockout.client.show;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.lockout.Lockout;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.hud.Announcements;
import dev.lockout.client.render.World3D;
import dev.lockout.client.ui.Draw;
import dev.lockout.client.ui.Table;
import dev.lockout.client.ui.UiSounds;
import dev.lockout.core.Wares;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** What a commander in the mode Warlord sees and does: his squads, his coins, and where he points. */
public final class WarView {
	/** Somebody in one of the two armies. The job and the squad are only known of the own ones. */
	record Man(int id, int team, boolean out, boolean alive, int squad, int job, int skill, float hp, int away, int x, int z, int body, String role) {
	}

	static final int[] SQUAD = {0xFFB8C4CC, 0xFFFFC23D, 0xFF5BE07A, 0xFFC48CFF};
	private static final String[] TOOLS = {"squad", "squad", "squad", "all", "power", "shop", "army", "map", "bots"};
	private static final Identifier MAP = Lockout.id("warlord_map");

	private static CompoundTag data = new CompoundTag();
	private static List<Man> men = List.of();
	private static TextureResources texture;
	private static int mapped, used = 100, switched, since, noted = 1000, alarm = 1000, earned;
	static int slot;
	static String power = "heal";
	private static Component note = Component.empty();
	/** Where powers are about to come down. */
	private static final List<Object[]> casts = new ArrayList<>();

	private WarView() {
	}

	static void clear() {
		data = new CompoundTag();
		men = List.of();
		mapped = 0;
		CommandScreen.plan = "balanced";
		noted = alarm = 1000;
		casts.clear();
	}

	static Component t(String key, Object... args) {
		return Component.translatable("lockout.warlord." + key, args);
	}

	// ------------------------------------------------------------------ news from the server

	public static void accept(String name, CompoundTag tag) {
		switch (name) {
			case "warlord" -> {
				int before = coins();
				boolean first = data.isEmpty();
				data = tag;
				since = 0;
				if (!first && coins() > before) earned = 12;
				read();
			}
			case "warlord_map" -> picture(tag);
			default -> hear(tag.getStringOr("what", ""), tag.getStringOr("text", ""), tag);
		}
	}

	private static void read() {
		int[] all = data.getIntArray("men").orElse(new int[0]);
		var roles = data.getListOrEmpty("roles");
		List<Man> list = new ArrayList<>();
		for (int i = 0; i * 5 + 4 < all.length; i++) {
			int a = all[i * 5], b = all[i * 5 + 1];
			list.add(new Man(i, a & 1, (a & 2) != 0, (a & 4) != 0, a >> 3 & 3, a >> 5 & 15, a >> 9 & 3, (b & 255) / 100F, b >> 8, all[i * 5 + 2], all[i * 5 + 3], all[i * 5 + 4], roles.getStringOr(i, "")));
		}
		men = list;
	}

	private static void hear(String what, String text, CompoundTag tag) {
		switch (what) {
			case "order" -> {
				int colon = text.indexOf(':');
				if (colon < 0) return;
				int squad = text.charAt(0) - '0';
				say(t("told", squad == 0 ? t("everybody") : t("squad", squad), order(text.substring(colon + 1))));
				UiSounds.play(SoundEvents.NOTE_BLOCK_BIT.value(), 1.5F, 0.5F);
			}
			case "alarm" -> {
				alarm = 0;
				Announcements.banner(t("alarm"), t("alarm.below"), Table.RED);
			}
			case "bed" -> {
				int team = text.equals("0") ? 0 : 1;
				Announcements.banner(t(team == side() ? "bed.ours" : "bed.theirs"), t(team == side() ? "bed.ours.below" : "bed.theirs.below"), team == side() ? Table.RED : Table.GREEN);
			}
			case "prize" -> {
				Announcements.banner(t("prize." + text), t("prize." + text + ".below"), text.equals("blood") ? Table.RED : Table.GOLD);
				UiSounds.play(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.8F, 0.8F);
			}
			case "crumble" -> {
				boolean own = text.equals(Integer.toString(side()));
				Announcements.banner(t(own ? "crumble.ours" : "crumble.theirs"), t(own ? "crumble.ours.below" : "crumble.theirs.below"), own ? Table.RED : Table.GREEN);
			}
			case "burst" -> Announcements.banner(t("burst"), t("burst.below"), Table.RED);
			case "burning" -> Announcements.banner(t("burning"), t("burning.below"), 0xFFFF7A3C);
			case "cast" -> casts.add(new Object[]{text, tag.getIntOr("team", 0), new Vec3(tag.getDoubleOr("x", 0), tag.getDoubleOr("y", 0), tag.getDoubleOr("z", 0)), 0});
			default -> {
			}
		}
	}

	private static void say(Component text) {
		note = text;
		noted = 0;
	}

	private static void picture(CompoundTag tag) {
		int size = tag.getIntOr("size", 0);
		int[] pixels = tag.getIntArray("data").orElse(new int[0]);
		if (size < 1 || pixels.length < size * size) return;
		if (texture == null) {
			var device = RenderSystem.getDevice();
			var made = device.createTexture(() -> "Map of the war", 5, com.mojang.renderpearl.api.GpuFormat.RGBA8_UNORM, size, size, 1, 1);
			texture = new TextureResources(made, device.createTextureView(made), RenderSystem.getSamplerCache().getRepeat(com.mojang.renderpearl.api.textures.FilterMode.NEAREST));
			Minecraft.getInstance().getTextureManager().registerProvider(MAP, new ExternalTextureProvider(texture));
		}
		try (NativeImage image = new NativeImage(size, size, false)) {
			for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) image.setPixel(x, y, pixels[x + y * size]);
			image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), texture.texture());
		}
		mapped = size;
	}

	// ------------------------------------------------------------------ what is known

	static CompoundTag data() {
		return data;
	}

	static int side() {
		return data.getIntOr("side", -1);
	}

	/** Whether this is somebody with an army of his own. */
	static boolean commands() {
		return ClientMatch.is("warlord") && side() >= 0;
	}

	static int coins() {
		return data.getIntOr("coins", 0);
	}

	static boolean truce() {
		return data.getIntOr("prep", 0) > 0;
	}

	static List<Man> men() {
		return men;
	}

	static List<Man> squad(int squad) {
		return men.stream().filter(m -> m.team == side() && !m.out && (squad < 0 || m.squad == squad)).toList();
	}

	static CompoundTag camp(int team) {
		return data.getListOrEmpty("camps").getCompoundOrEmpty(team);
	}

	static CompoundTag about(int squad) {
		return data.getListOrEmpty("squads").getCompoundOrEmpty(squad);
	}

	static int level(String ware) {
		return data.getCompoundOrEmpty("levels").getIntOr(ware, 0);
	}

	/** Seconds until a power can be used again. */
	static int wait(String power) {
		return Math.max(0, (data.getCompoundOrEmpty("ready").getIntOr(power, 0) - since + 19) / 20);
	}

	static int price(Wares.Ware w, int squad) {
		return w.price(w.id().equals("armor") ? about(squad).getIntOr("armor", 0) : w.id().equals("weapon") ? about(squad).getIntOr("weapon", 0) : level(w.id()));
	}

	static int[] flags() {
		return data.getIntArray("flags").orElse(new int[0]);
	}

	static Component order(String id) {
		return t("order." + id);
	}

	static String orderIcon(String id) {
		return switch (id) {
			case "bed" -> side() == 1 ? "red_bed" : "blue_bed";
			case "defend" -> "shield";
			case "back" -> "golden_apple";
			case "hunt" -> "iron_sword";
			case "hold" -> "campfire";
			default -> "white_banner";
		};
	}

	static String jobIcon(String job) {
		return switch (job) {
			case "wood" -> "oak_log";
			case "iron" -> "raw_iron";
			case "gems" -> "diamond";
			case "loot" -> "chest";
			case "smith" -> "anvil";
			case "build" -> "bricks";
			case "trap" -> "pointed_dripstone";
			default -> "compass";
		};
	}

	/** What there is to fight over right now, its kind is empty when there is nothing. */
	static CompoundTag prize() {
		return data.getCompoundOrEmpty("prize");
	}

	private static boolean prize(String kind) {
		return prize().getStringOr("kind", "").equals(kind);
	}

	static int flagColor(int owner) {
		return owner < 0 ? 0xFFFFD86A : ShowView.team(owner);
	}

	// ------------------------------------------------------------------ keys and mouse

	static void pick(int i) {
		if (i == slot) return;
		slot = i;
		switched = 0;
		UiSounds.play(SoundEvents.UI_BUTTON_CLICK.value(), 1.7F, 0.15F);
	}

	static void keys(Minecraft client) {
		for (int i = 0; i < 9; i++) while (client.options.keyHotbarSlots[i].consumeClick()) {
			// Menus open with one key, everything else is taken into the hand.
			if (i > 4) open(client, TOOLS[i]);
			else pick(i);
		}
		while (client.options.keyInventory.consumeClick()) open(client, "army");
		while (client.options.keyUse.consumeClick()) {
			used = 0;
			switch (TOOLS[slot]) {
				case "squad" -> ClientMatch.send("wl_point", "", slot + 1);
				case "all" -> ClientMatch.send("wl_point", "", 0);
				case "power" -> ClientMatch.send("wl_cast", power, 0);
				default -> open(client, TOOLS[slot]);
			}
		}
		while (client.options.keyAttack.consumeClick()) {
			switch (TOOLS[slot]) {
				case "squad" -> client.gui.setScreen(orders(slot + 1));
				case "all" -> client.gui.setScreen(orders(0));
				case "power" -> client.gui.setScreen(powers());
				default -> open(client, TOOLS[slot]);
			}
		}
	}

	private static void open(Minecraft client, String what) {
		if (what.equals("bots")) {
			ShowView.star = new CompoundTag();
			client.gui.setScreen(new ShowScreen(-1));
		} else client.gui.setScreen(new CommandScreen(what));
	}

	private static RingScreen orders(int squad) {
		return new RingScreen(new RingScreen.Wheel(squad == 0 ? t("everybody") : t("squad", squad), Wares.ORDERS, squad == 0 ? "" : about(squad).getStringOr("order", ""), WarView::order, id -> t("order." + id + ".desc"), WarView::orderIcon, id -> SQUAD[squad], id -> {
			ClientMatch.send("wl_order", id, squad);
			say(t("told", squad == 0 ? t("everybody") : t("squad", squad), order(id)));
		}));
	}

	private static RingScreen powers() {
		List<String> all = Wares.ALL.values().stream().filter(w -> w.shelf() == Wares.Shelf.POWER).map(Wares.Ware::id).toList();
		return new RingScreen(new RingScreen.Wheel(t("tool.power"), all, power, id -> t("ware." + id), id -> t("ware." + id + ".desc"), id -> Wares.ALL.get(id).icon(), id -> coins() >= Wares.ALL.get(id).price(0) ? Table.GOLD : 0xFF7A8790, id -> power = id));
	}

	static void tick() {
		since++;
		used++;
		switched++;
		noted++;
		alarm++;
		if (earned > 0) earned--;
		casts.forEach(c -> c[3] = (int) c[3] + 1);
		casts.removeIf(c -> (int) c[3] > (c[0].equals("heal") ? 100 : c[0].equals("meteors") ? 90 : 40));
	}

	// ------------------------------------------------------------------ on the screen

	/** Both camps with their beds, the flags in between. */
	static void score(Draw d) {
		if (data.isEmpty()) return;
		float w = Math.min(320, d.width() - 180), mid = d.width() / 2F, x = mid - w / 2, y = 5, side = w / 2 - 34;
		Table.plate(d, x - 4, y - 2, w + 8, 35, 0);
		for (int i = 0; i < 2; i++) {
			CompoundTag c = camp(i);
			boolean left = i == 0, own = i == side();
			int color = ShowView.team(i), most = Math.max(1, c.getIntOr("most", 100));
			float bed = c.getFloatOr("bed", 0), sx = left ? x : x + w - side;
			String names = c.getStringOr("names", "");
			Component who = names.isEmpty() ? t("computer") : Component.literal(names);
			Component many = Component.literal(c.getIntOr("alive", 0) + (c.getIntOr("away", 0) > 0 ? " +" + c.getIntOr("away", 0) : ""));
			float head = d.font.width(many) * 1.05F + 12;
			if (left) {
				d.fitted(who, sx + 2, y + 2, 0.9F, side - head - 6, own ? Table.TEXT : Table.GREY);
				ShowView.face(d, "tr_soldier_red", sx + side - head, y + 1, 9, -1);
				d.right(many, sx + side, y + 2, 1.05F, color);
			} else {
				ShowView.face(d, "tr_soldier_blue", sx + 1, y + 1, 9, -1);
				d.text(many, sx + 13, y + 2, 1.05F, color);
				float size = d.fit(who, 0.9F, side - head - 6);
				d.right(who, sx + side - 2, y + 2, size, own ? Table.TEXT : Table.GREY);
			}
			float bx = left ? sx + 14 : sx, bw = side - 14;
			d.item(left ? "red_bed" : "blue_bed", left ? sx + 6 : sx + side - 6, y + 18, 12);
			d.rect(bx, y + 14, bw, 7, 0xFF05090D);
			float full = bw * Math.clamp(bed / most, 0, 1);
			boolean hurt = own && alarm < 60 && alarm / 5 % 2 == 0;
			d.rect(left ? bx + bw - full : bx, y + 14, full, 7, hurt ? 0xFFFFFFFF : color);
			d.rect(left ? bx + bw - full : bx, y + 14, full, 2.5F, 0x48FFFFFF);
			Component below = bed > 0 && c.getBooleanOr("crumbles", false) ? t("crumbles", (int) Math.ceil(bed)) : bed > 0 ? t("bed_hp", (int) Math.ceil(bed), most) : t("bed_gone");
			int tone = bed > 0 && !c.getBooleanOr("crumbles", false) ? Table.GREY : Table.RED;
			if (left) d.fitted(below, sx + 2, y + 24, 0.7F, side - 4, tone);
			else d.right(below, sx + side - 2, y + 24, d.fit(below, 0.7F, side - 4), tone);
		}
		int prep = data.getIntOr("prep", 0), fuse = data.getIntOr("fuse", -1);
		Component time = Component.literal(Style.time(prep > 0 ? Math.max(0, prep - since) : ClientMatch.running));
		d.centered(time, mid, y + 2, 1.05F, prep > 0 ? Table.GOLD : Table.TEXT);
		int[] f = flags();
		for (int i = 0; i * 5 + 4 < f.length; i++) flag(d, mid - 21 + i * 21, y + 20, f, i);
		boolean burning = data.getBooleanOr("burning", false);
		Component line = prep > 0 ? t("prep") : burning ? t("burning") : fuse >= 0 && fuse < 20 * 120 ? t("fuse", Style.time(Math.max(0, fuse - since))) : null;
		boolean gold = prep > 0;
		String kind = prize().getStringOr("kind", "");
		if (line == null && !kind.isEmpty()) {
			int left = Math.max(0, prize().getIntOr("left", 0) - since), at = prize().getIntOr("flag", 0);
			line = kind.equals("drop") ? left > 0 ? t("prize.drop.soon", left / 20 + 1) : t("prize.drop.now") : t("prize." + kind + ".line", kind.equals("rich") ? String.valueOf((char) ('A' + at)) : left / 20 + 1, left / 20 + 1);
			gold = !kind.equals("blood");
		}
		if (line != null) {
			d.round(mid - 74, y + 35, 148, 12, 2, 0xF00C1720);
			d.fittedCentered(line, mid, y + 38, 0.75F, 142, gold ? Table.GOLD : 0xFFFF7A3C);
		}
	}

	/** A small round light with its letter, that fills up in the colour of whoever stands there. */
	static void flag(Draw d, float x, float y, int[] f, int i) {
		int owner = f[i * 5], pull = f[i * 5 + 1];
		// The one that pays a lot right now shines.
		if (prize("rich") && prize().getIntOr("flag", -1) == i) d.round(x - 11, y - 9, 22, 19, 4, Style.alpha(Table.GOLD, 0.55F + 0.35F * (float) Math.sin(ClientMatch.running * 0.3F)));
		d.round(x - 9, y - 7, 18, 15, 3, 0xFF05090D);
		d.round(x - 8, y - 6, 16, 13, 2, owner < 0 ? 0xFF22364A : Style.mix(0xFF0B141B, ShowView.team(owner), 0.55F));
		float full = 16 * Math.abs(pull) / 100F;
		d.rect(x - 8, y + 5, full, 2, ShowView.team(pull > 0 ? 0 : 1));
		d.centered(Component.literal(String.valueOf((char) ('A' + i))), x + 0.5F, y - 3.5F, 0.95F, owner < 0 ? Table.TEXT : 0xFFFFFFFF);
	}

	static void draw(Draw d) {
		squads(d);
		purse(d);
		hotbar(d);
		if (truce() && since < 40) steps(d);
	}

	/** The three squads on the right: how many are left, how they are, what they do. */
	private static void squads(Draw d) {
		float w = 112, x = d.width() - w - 5, y = 46;
		for (int s = 1; s <= 3; s++) {
			List<Man> all = squad(s);
			CompoundTag a = about(s);
			boolean on = slot == s - 1 || slot == 3;
			int color = SQUAD[s], alive = (int) all.stream().filter(Man::alive).count();
			Table.plate(d, x, y, w, 27, on ? color : 0);
			d.round(x + 4, y + 4, 13, 13, 2, on ? color : 0xFF0B141B);
			d.centered(Component.literal(Integer.toString(s)), x + 11, y + 7, 1, on ? 0xFF10181E : color);
			String order = a.getStringOr("order", "defend");
			boolean fights = a.getIntOr("fights", 0) > 0;
			if (fights) d.rect(x + 1, y + 2, 2, 22, Style.alpha(Table.RED, 0.55F + 0.45F * (float) Math.sin(ClientMatch.running * 0.4F)));
			d.item(orderIcon(order), x + 27, y + 10.5F, 12);
			d.fitted(all.isEmpty() ? t("empty") : alive == 0 ? t("squad_back", Math.max(1, all.stream().mapToInt(Man::away).min().orElse(20) / 20)) : fights ? t("fights") : order(order), x + 36, y + 4, 0.8F, w - 62, fights || alive == 0 && !all.isEmpty() ? Table.RED : all.isEmpty() ? Table.GREY : Table.TEXT);
			d.right(Component.literal(alive + "/" + all.size()), x + w - 5, y + 4, 0.8F, alive == 0 ? Table.RED : Table.GREY);
			// One small bar for everybody, so that one sees at once who is in trouble.
			float room = w - 41, one = Math.min(9, room / Math.max(1, all.size()));
			for (int i = 0; i < all.size(); i++) {
				Man m = all.get(i);
				float bx = x + 36 + i * one;
				d.rect(bx, y + 15, one - 1, 6, 0xFF05090D);
				if (m.alive) {
					float high = 6 * Math.clamp(m.hp, 0.15F, 1);
					d.rect(bx, y + 21 - high, one - 1, high, m.hp < 0.35F ? Table.RED : m.hp < 0.7F ? Table.GOLD : Table.GREEN);
				}
			}
			y += 30;
		}
	}

	private static void purse(Draw d) {
		float x = d.width() / 2F - 99 - 80, y = d.height() - 25;
		if (x < 4) return;
		Table.plate(d, x - 3, y - 3, 74, 27, Table.GOLD);
		d.item("gold_ingot", x + 8, y + 9, 15 + earned / 4F);
		d.text(Component.literal(Integer.toString(coins())), x + 19, y + 2, 1.35F, earned > 6 ? 0xFFFFFFFF : Table.GOLD);
		d.fitted(t("income", data.getIntOr("income", 0)), x + 19, y + 14, 0.7F, 50, Table.GREY);
	}

	private static void hotbar(Draw d) {
		float size = 22, x = d.width() / 2F - 4.5F * size, y = d.height() - 25, mid = d.width() / 2F;
		Table.plate(d, x - 3, y - 3, 9 * size + 6, 27, 0);
		for (int i = 0; i < 9; i++) {
			boolean on = i == slot;
			float left = x + i * size, up = on ? 3 : 0, pop = on ? Math.max(0, 1 - used / 6F) * 4 : 0;
			int color = i < 3 ? SQUAD[i + 1] : Table.GREEN;
			if (on) d.round(left - 0.5F, y - up - 1.5F, size + 1, 24, 3, Style.alpha(color, 0.3F));
			d.round(left + 1, y - up, size - 2, 21, 2, on ? Table.HOT : Table.HOLE);
			if (on) d.rect(left + 3, y - up + 19, size - 6, 2, color);
			String icon = switch (TOOLS[i]) {
				case "squad" -> orderIcon(about(i + 1).getStringOr("order", "defend"));
				case "all" -> "goat_horn";
				case "power" -> Wares.ALL.get(power).icon();
				case "shop" -> "emerald";
				case "army" -> truce() ? "iron_pickaxe" : "iron_sword";
				case "map" -> "filled_map";
				default -> "spyglass";
			};
			d.item(icon, left + size / 2, y + 10.5F - up, 15 + (on ? 2 : 0) - pop);
			d.shadowed(Component.literal(Integer.toString(i + 1)), left + 3, y + 1 - up, 0.6F, i < 3 ? color : on ? Table.GOLD : Table.GREY);
			if (i == 4) {
				int wait = wait(power), price = Wares.ALL.get(power).price(0);
				if (wait > 0 || truce()) d.rect(left + 1, y - up, size - 2, 21, 0xA00B141B);
				if (wait > 0) d.centeredShadowed(Component.literal(Integer.toString(wait)), left + size / 2, y + 7 - up, 1, Table.TEXT);
				else d.right(Component.literal(Integer.toString(price)), left + size - 2, y + 13 - up, 0.6F, coins() >= price ? Table.GOLD : Table.RED);
			}
		}
		String tool = TOOLS[slot];
		Component name = tool.equals("squad") ? t("squad", slot + 1) : tool.equals("power") ? t("ware." + power) : t("tool." + tool);
		if (noted < 60) d.centeredShadowed(note, mid, y - 26, 1, Table.GREEN);
		else d.centeredShadowed(name, mid, y - 26, 1, slot < 3 ? SQUAD[slot + 1] : Table.GOLD);
		if (switched < 160 || truce()) d.centeredShadowed(tool.equals("power") && truce() ? t("no.truce") : t("tool." + tool + ".how"), mid, y - 14, 0.75F, Table.TEXT);
	}

	/** What there is to do before the fight. */
	private static void steps(Draw d) {
		var o = Minecraft.getInstance().options;
		float w = 152, x = 5, y = 110;
		if (d.height() < 230) return;
		Table.plate(d, x, y, w, 62, Table.GOLD);
		d.fitted(t("todo"), x + 6, y + 5, 0.9F, w - 12, Table.GOLD);
		boolean set = camp(side()).getBooleanOr("set", false);
		Component[] lines = {t("todo.jobs", o.keyInventory.getTranslatedKeyMessage()), t("todo.shop", o.keyHotbarSlots[5].getTranslatedKeyMessage()), set ? t("ready.wait") : t("todo.ready")};
		String[] icons = {"iron_pickaxe", "emerald", set ? "clock" : "lime_dye"};
		for (int i = 0; i < 3; i++) {
			d.item(icons[i], x + 11, y + 22 + i * 14, 11);
			d.fitted(lines[i], x + 20, y + 18.5F + i * 14, 0.75F, w - 25, Table.TEXT);
		}
	}

	/** The place from above, with everybody on it. */
	static void map(Draw d, float x, float y, float size, float time) {
		d.rect(x, y, size, size, 0xFF0A1219);
		if (mapped > 0) d.at(x, y, size / mapped, () -> d.g.blit(GuiPipeline.TEXTURED, MAP, 0, 0, 0, 0, mapped, mapped, mapped, mapped));
		int[] f = flags();
		for (int i = 0; i * 5 + 4 < f.length; i++) {
			float fx = x + across(f[i * 5 + 2], 0) * size, fy = y + across(f[i * 5 + 4], 1) * size;
			flag(d, fx, fy, f, i);
		}
		for (int i = 0; i < 2; i++) {
			int[] at = camp(i).getIntArray("at").orElse(new int[0]);
			if (at.length < 3) continue;
			float cx = x + across(at[0], 0) * size, cy = y + across(at[2], 1) * size;
			d.round(cx - 9, cy - 9, 18, 18, 4, Style.alpha(ShowView.team(i), 0.5F));
			d.item(i == 0 ? "red_bed" : "blue_bed", cx, cy, 15);
			if (camp(i).getFloatOr("bed", 0) <= 0) d.centeredShadowed(Component.literal("✕"), cx, cy - 6, 1.6F, Table.RED);
		}
		int[] lies = prize().getIntArray("at").orElse(new int[0]);
		if (lies.length == 3) {
			float cx = x + across(lies[0], 0) * size, cy = y + across(lies[2], 1) * size, glow = 0.5F + 0.5F * (float) Math.sin(time * 5);
			d.round(cx - 9 - glow, cy - 9 - glow, 18 + 2 * glow, 18 + 2 * glow, 5, Style.alpha(Table.GOLD, 0.35F + 0.3F * glow));
			d.item("chest", cx, cy, 14);
		}
		for (Man m : men) {
			if (!m.alive) continue;
			float mx = x + across(m.x, 0) * size, my = y + across(m.z, 1) * size;
			boolean own = m.team == side();
			d.round(mx - 2.5F, my - 2.5F, 5, 5, 1, 0xFF05090D);
			d.rect(mx - 1.5F, my - 1.5F, 3, 3, ShowView.team(m.team));
			if (own && m.squad > 0) d.rect(mx - 0.5F, my - 0.5F, 1, 1, SQUAD[m.squad]);
		}
		// Where the squads are supposed to be, unless that is at home anyhow.
		for (int s = 1; s <= 3; s++) {
			int[] at = about(s).getIntArray("at").orElse(new int[0]);
			if (at.length < 3) continue;
			float px = x + across(at[0], 0) * size + (s - 2) * 9, py = y + across(at[2], 1) * size - 13 + (float) Math.sin(time * 4 + s) * 1.2F;
			d.round(px - 4.5F, py - 4.5F, 9, 9, 2, 0xFF05090D);
			d.round(px - 3.5F, py - 3.5F, 7, 7, 1, SQUAD[s]);
			d.centered(Component.literal(Integer.toString(s)), px + 0.3F, py - 2.6F, 0.65F, 0xFF10181E);
		}
	}

	/** Place on the map from 0 to 1. */
	private static float across(int at, int axis) {
		int[] mid = data.getIntArray("mid").orElse(new int[]{0, 0, 64});
		return Math.clamp((at + 0.5F - mid[axis] + mid[2]) / (2F * mid[2]), 0.02F, 0.98F);
	}

	// ------------------------------------------------------------------ in the world

	/** Where somebody points, on the ground. */
	private static Vec3 aim(Minecraft client, Vec3 camera) {
		Vec3 look = client.player.getViewVector(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		var hit = client.level.clip(new ClipContext(camera, camera.add(look.scale(170)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player));
		return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
	}

	static float reach(String power) {
		return switch (power) {
			case "heal", "freeze" -> 6;
			case "rage" -> 7;
			case "bolt" -> 3;
			case "wall" -> 4.5F;
			case "crate" -> 1.5F;
			default -> 5;
		};
	}

	static int tone(String power) {
		return switch (power) {
			case "heal" -> 0xFFFF7AB0;
			case "rage" -> 0xFFFFA030;
			case "freeze" -> 0xFF8AE0FF;
			case "bolt" -> 0xFFFFF08A;
			case "wall", "crate" -> 0xFFE0A070;
			default -> 0xFFFF5030;
		};
	}

	private static void circle(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, double r, int color) {
		// Two of them, the inner one weak, so that it reads as a place and not only as a line.
		World3D.ring(pose, out, camera, at.add(0, 0.08, 0), r * 0.2, r, Style.alpha(color, 0.02F), Style.alpha(color, 0.28F));
		World3D.ring(pose, out, camera, at.add(0, 0.1, 0), r - 0.14, r + 0.04, Style.alpha(color, 0.95F), Style.alpha(color, 0.95F));
	}

	private static void letter(PoseStack pose, SubmitNodeCollector out, Vec3 camera, Vec3 at, Component text, int color, float least) {
		float far = (float) at.distanceTo(camera);
		World3D.label(pose, out, camera, at, text, Math.max(least, far * 0.0014F), color);
	}

	static void render(PoseStack pose, SubmitNodeCollector out, Vec3 camera) {
		Minecraft client = Minecraft.getInstance();
		if (data.isEmpty() || ShowView.bare) return;
		float time = ClientMatch.running + client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		int[] f = flags();
		for (int i = 0; i * 5 + 4 < f.length; i++) {
			Vec3 at = new Vec3(f[i * 5 + 2] + 0.5, f[i * 5 + 3], f[i * 5 + 4] + 0.5);
			int owner = f[i * 5], pull = f[i * 5 + 1], color = flagColor(owner);
			if (prize("rich") && prize().getIntOr("flag", -1) == i) World3D.strip(pose, out, camera, at.add(0, 7, 0), at.add(0, 34, 0), 0.4F, Style.alpha(Table.GOLD, 0.7F), Style.alpha(Table.GOLD, 0));
			circle(pose, out, camera, at, 7, color);
			if (pull != 0 && Math.abs(pull) < 100) World3D.ring(pose, out, camera, at.add(0, 0.14, 0), 0.6, 0.6 + 6.3 * Math.abs(pull) / 100, Style.alpha(ShowView.team(pull > 0 ? 0 : 1), 0.05F), Style.alpha(ShowView.team(pull > 0 ? 0 : 1), 0.5F));
			letter(pose, out, camera, at.add(0, 8.2, 0), Component.literal(String.valueOf((char) ('A' + i))), color, 0.07F);
		}
		for (int i = 0; i < 2; i++) {
			int[] at = camp(i).getIntArray("at").orElse(new int[0]);
			float bed = camp(i).getFloatOr("bed", 0);
			if (at.length < 3) continue;
			letter(pose, out, camera, new Vec3(at[0] + 1, at[1] + 4.6, at[2] + 0.5), bed > 0 ? Component.literal("❤ " + (int) Math.ceil(bed)) : t("bed_gone"), bed > 0 ? ShowView.team(i) : Table.RED, 0.04F);
		}
		int[] lies = prize().getIntArray("at").orElse(new int[0]);
		if (lies.length == 3) {
			Vec3 at = new Vec3(lies[0] + 0.5, lies[1], lies[2] + 0.5);
			int pull = prize().getIntOr("pull", 0), left = Math.max(0, prize().getIntOr("left", 0) - since);
			circle(pose, out, camera, at, 5, Table.GOLD);
			if (pull != 0) World3D.ring(pose, out, camera, at.add(0, 0.14, 0), 0.6, 0.6 + 4.3 * Math.abs(pull) / 100, Style.alpha(ShowView.team(pull > 0 ? 0 : 1), 0.05F), Style.alpha(ShowView.team(pull > 0 ? 0 : 1), 0.5F));
			World3D.strip(pose, out, camera, at.add(0, 1, 0), at.add(0, 26, 0), 0.35F, Style.alpha(Table.GOLD, 0.7F), Style.alpha(Table.GOLD, 0));
			letter(pose, out, camera, at.add(0, 4.4, 0), left > 0 ? Component.literal(left / 20 + 1 + " s") : t("prize.drop"), Table.GOLD, 0.05F);
		}
		for (Object[] c : casts) {
			String id = (String) c[0];
			float beat = 0.5F + 0.5F * (float) Math.sin(time * 0.7F);
			World3D.ring(pose, out, camera, ((Vec3) c[2]).add(0, 0.16, 0), 0.1, reach(id) * (0.7 + 0.3 * beat), Style.alpha(tone(id), 0.05F), Style.alpha(tone(id), 0.7F));
		}
		if (!commands()) return;
		for (Man m : men) {
			if (m.team != side() || m.squad == 0 || !m.alive) continue;
			Entity e = client.level.getEntity(m.body);
			if (e == null || e == client.getCameraEntity() || e.position().distanceToSqr(camera) > 60 * 60) continue;
			boolean on = slot == 3 || slot == m.squad - 1;
			Vec3 at = e.getPosition(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
			World3D.label(pose, out, camera, at.add(0, e.getBbHeight() + 0.78, 0), Component.literal(Integer.toString(m.squad)), 0.022F, SQUAD[m.squad]);
			if (on) World3D.ring(pose, out, camera, at.add(0, 0.06, 0), 0.38, 0.55, Style.alpha(SQUAD[m.squad], 0.9F), Style.alpha(SQUAD[m.squad], 0.5F));
		}
		for (int s = 1; s <= 3; s++) {
			int[] at = about(s).getIntArray("at").orElse(new int[0]);
			String order = about(s).getStringOr("order", "");
			boolean on = slot == 3 || slot == s - 1;
			if (at.length < 3 || !on && !order.equals("hold")) continue;
			Vec3 to = new Vec3(at[0] + 0.5 + (s - 2) * 0.9, at[1], at[2] + 0.5);
			double hop = Math.sin(time * 0.2 + s) * 0.15;
			World3D.strip(pose, out, camera, to.add(0, 0.2, 0), to.add(0, 7 + hop, 0), 0.09F, Style.alpha(SQUAD[s], 0.9F), Style.alpha(SQUAD[s], 0.1F));
			letter(pose, out, camera, to.add(0, 7.6 + hop, 0), Component.literal(Integer.toString(s)), SQUAD[s], 0.05F);
		}
		if (client.gui.screen() != null || slot > 4 || truce() && slot == 4) return;
		Vec3 aim = aim(client, camera);
		if (aim == null) return;
		if (slot == 4) circle(pose, out, camera, aim, reach(power), coins() >= Wares.ALL.get(power).price(0) && wait(power) == 0 ? tone(power) : 0xFF6A747C);
		else circle(pose, out, camera, aim, 1.4 + 0.12 * Math.sin(time * 0.3), slot == 3 ? 0xFFFFFFFF : SQUAD[slot + 1]);
	}
}
