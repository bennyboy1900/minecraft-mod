package dev.lockout.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** First the question whose pockets to look into, then the pockets. There is nothing to grab, only to see. */
public class InvseeScreen extends BaseScreen {
	private static final float SLOT = 20;
	private static final String[] EMPTY = {"helmet", "chestplate", "leggings", "boots", "shield"};

	private record Target(UUID id, String name, int team) {
		static Target of(CompoundTag tag) {
			return new Target(UUID.fromString(tag.getStringOr("id", "")), tag.getStringOr("name", ""), tag.getIntOr("team", -1));
		}
	}

	private List<Target> targets = List.of();
	private Target target;
	private boolean asked;
	private Map<Integer, ItemStack> items = Map.of();
	/** When a slot last changed, so that it lights up. */
	private final Map<Integer, Float> changed = new HashMap<>();
	private int selected;
	private int until;
	private float openedAt;

	private InvseeScreen() {
		super(Component.translatable("reward.lockout.invsee"));
	}

	private static InvseeScreen current() {
		return Minecraft.getInstance().gui.screen() instanceof InvseeScreen screen ? screen : null;
	}

	public static void pick(CompoundTag tag) {
		InvseeScreen screen = new InvseeScreen();
		screen.targets = tag.getListOrEmpty("players").stream().map(t -> Target.of((CompoundTag) t)).toList();
		Minecraft.getInstance().gui.setScreen(screen);
	}

	public static void view(CompoundTag tag) {
		InvseeScreen screen = current();
		// Closed in the meantime.
		if (screen == null || !screen.asked) {
			ClientMatch.send("invsee", "", 0);
			return;
		}
		screen.read(tag);
	}

	public static void end(boolean gone) {
		InvseeScreen screen = current();
		if (screen == null) return;
		screen.asked = false;
		screen.onClose();
		if (gone) Minecraft.getInstance().player.sendOverlayMessage(Component.translatable("lockout.error.invsee_gone").withColor(Style.BAD));
	}

	private void read(CompoundTag tag) {
		boolean first = target == null;
		target = Target.of(tag);
		until = tag.getIntOr("until", 0);
		selected = tag.getIntOr("selected", 0);
		var ops = minecraft.level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		Map<Integer, ItemStack> now = new HashMap<>();
		tag.getListOrEmpty("items").forEach(t -> {
			CompoundTag entry = (CompoundTag) t;
			entry.read("item", ItemStack.CODEC, ops).ifPresent(stack -> now.put(entry.getIntOr("slot", 0), stack));
		});
		if (first) {
			openedAt = age;
		} else {
			for (int slot = 0; slot < 105; slot++) {
				if (!ItemStack.matches(items.getOrDefault(slot, ItemStack.EMPTY), now.getOrDefault(slot, ItemStack.EMPTY))) changed.put(slot, age);
			}
		}
		items = now;
	}

	@Override
	protected void draw() {
		if (target == null) choose();
		else pockets();
	}

	// ------------------------------------------------------------------ whom?

	private void choose() {
		d.centered(Component.translatable("lockout.invsee.choose"), width / 2F, Math.max(10, height * 0.12F), 1.6F, Style.GOLD);
		int count = targets.size();
		int columns = Math.max(1, Math.min(count, Math.min(6, (int) ((width - 16F) / 82))));
		if (count > 6) columns = Math.max(1, Math.min(8, (int) ((width - 16F) / 82)));
		int rows = (count + columns - 1) / columns;
		float top = Math.max(10, height * 0.12F) + 26;
		float room = height - top - 34;
		float ch = Math.min(86, room / Math.max(1, rows));
		float y = top + Math.max(0, (room - rows * ch) / 2);
		for (int i = 0; i < count; i++) {
			Target t = targets.get(i);
			float in = Style.easeBack((age - i * 0.05F) / 0.3F);
			if (in <= 0) continue;
			int row = i / columns;
			int inRow = Math.min(columns, count - row * columns);
			float x = width / 2F + (i % columns - inRow / 2F) * 82 + 2;
			card(i, t, x, y + row * ch + 2, 78, ch - 4, in);
		}
		button("back", Component.translatable("gui.cancel"), width / 2F - 50, height - 26, 100, 18, Style.LINE, this::onClose);
	}

	private void card(int index, Target t, float x, float y, float w, float h, float in) {
		float over = widget("player" + t.id, x, y, w, h, b -> pick(index));
		int color = ClientMatch.teamColor(t.team);
		int face = (int) Math.clamp(h - 34, 8, 40);
		d.at(x + w / 2, y + h / 2 - 2 * over, 0.7F + 0.3F * in, () -> {
			d.card(-w / 2, -h / 2, w, h, over, color, 1);
			d.rect(-w / 2, -h / 2, w, 2.5F, color);
			face(t, -face / 2, (int) (-h / 2 + 8), face);
			d.fittedCentered(Component.literal(t.name), 0, h / 2 - 19, 1, w - 8, Style.mix(Style.WARM, 0xFFFFFFFF, over));
			if (index < 9) d.text(Component.literal(Integer.toString(index + 1)), -w / 2 + 4, -h / 2 + 6, 0.8F, Style.mix(Style.MUTED, Style.GOLD, over));
		});
	}

	private void face(Target t, int x, int y, int size) {
		PlayerInfo info = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(t.id);
		PlayerFaceExtractor.extractRenderState(d.g, info == null ? DefaultPlayerSkin.get(t.id) : info.getSkin(), x, y, size);
	}

	private void pick(int index) {
		if (asked || target != null || index >= targets.size()) return;
		asked = true;
		UiSounds.click();
		ClientMatch.send("invsee", targets.get(index).id.toString(), 0);
	}

	// ------------------------------------------------------------------ the pockets

	private void pockets() {
		float in = Style.easeOut((age - openedAt) / 0.25F);
		float w = SLOT * 9 + 20;
		float h = 176;
		float scale = Math.min(1.25F, Math.min((height - 16F) / h, (width - 16F) / w)) * (0.9F + 0.1F * in);
		float left = width / 2F - w * scale / 2;
		float top = height / 2F - h * scale / 2;
		int color = ClientMatch.teamColor(target.team);
		// In the coordinates of the panel, because hovering has to know the scale.
		float mx = (d.g.mouseX() - left) / scale;
		float my = (d.g.mouseY() - top) / scale;
		ItemStack[] over = {ItemStack.EMPTY};
		d.at(left, top, scale, () -> {
			d.rect(0, 0, w, h, 0xF014161B);
			d.frame(0, 0, w, h, Style.LINE);
			d.rect(0, 0, w, 2.5F, color);
			face(target, 10, 9, 20);
			d.fitted(Component.literal(target.name), 36, 10, 1.1F, w - 80, Style.WARM);
			d.text(Component.translatable("lockout.invsee.only_look"), 36, 22, 0.7F, Style.MUTED);
			int left20 = Math.max(0, until - ClientMatch.running);
			d.right(Component.literal((left20 + 19) / 20 + " s"), w - 10, 13, 1.1F, left20 < 100 ? Style.BAD : Style.GOLD);
			d.bar(10, 34, w - 20, 2, left20 / (float) duration(), left20 < 100 ? Style.BAD : color);
			for (int i = 0; i < 5; i++) slot(100 + i, 10 + i * SLOT + (i == 4 ? 6 : 0), 42, mx, my, over);
			for (int row = 0; row < 3; row++) for (int i = 0; i < 9; i++) slot(9 + row * 9 + i, 10 + i * SLOT, 70 + row * SLOT, mx, my, over);
			for (int i = 0; i < 9; i++) slot(i, 10 + i * SLOT, 138, mx, my, over);
			d.frame(10 + selected * SLOT, 138, SLOT, SLOT, Style.GOLD);
			ItemStack hand = items.getOrDefault(selected, ItemStack.EMPTY);
			if (!hand.isEmpty()) d.fitted(Component.translatable("lockout.invsee.hand", hand.getHoverName()), 10, 163, 0.8F, w - 20, Style.GOLD);
		});
		if (!over[0].isEmpty()) d.g.setTooltipForNextFrame(font, over[0], d.g.mouseX(), d.g.mouseY());
	}

	private static float duration() {
		return (float) dev.lockout.Lockout.data().rewards.get("invsee").param("duration", 20) * 20;
	}

	private void slot(int slot, float x, float y, float mx, float my, ItemStack[] over) {
		ItemStack stack = items.getOrDefault(slot, ItemStack.EMPTY);
		boolean hit = mx >= x && mx < x + SLOT && my >= y && my < y + SLOT;
		d.rect(x + 1, y + 1, SLOT - 2, SLOT - 2, hit ? 0xFF3A3E48 : 0xFF23262D);
		float glow = 1 - (age - changed.getOrDefault(slot, -9F)) / 1.2F;
		if (glow > 0) d.rect(x + 1, y + 1, SLOT - 2, SLOT - 2, Style.alpha(Style.GOLD, 0.55F * glow));
		if (stack.isEmpty()) {
			if (slot >= 100) d.g.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, net.minecraft.resources.Identifier.withDefaultNamespace("container/slot/" + EMPTY[slot - 100]), (int) x + 2, (int) y + 2, 16, 16);
			return;
		}
		d.g.item(stack, (int) x + 2, (int) y + 2);
		d.g.itemDecorations(font, stack, (int) x + 2, (int) y + 2);
		if (hit) over[0] = stack;
	}

	// ------------------------------------------------------------------ keys and closing

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (minecraft.options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		int index = event.key() - InputConstants.KEY_1;
		if (target == null && index >= 0 && index < 9) {
			pick(index);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void tick() {
		if (!ClientMatch.state.isPlaying()) onClose();
	}

	@Override
	public void removed() {
		super.removed();
		if (asked) ClientMatch.send("invsee", "", 0);
		asked = false;
	}
}
