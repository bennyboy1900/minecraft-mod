package dev.lockout.client.ui;

import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.client.ClientMatch;
import dev.lockout.client.Style;
import dev.lockout.client.events.EventView;
import dev.lockout.client.events.GeneView;
import dev.lockout.events.Gene;
import dev.lockout.events.GeneChair;
import dev.lockout.events.GeneLab;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** The menu of the gene doctor: a strand of DNA that turns, a gene on some of its steps, and what each of them would make of the patient. */
public final class GeneScreen extends BaseScreen {
	private static final float W = 430, H = 252, LEFT = 118, MIDDLE = 196, RIGHT = 274, TOP = 34, LOW = 222;
	private static final float ICON = 24;

	private final List<Gene> offer;
	private final int[] colors;
	private float scale = 1, left, top;
	private float turn = 0.6F, pace = 1;
	/** The icon under the mouse, and the last one that was. */
	private Gene over, shown;
	private float since, tried;
	private boolean chosen;

	private GeneScreen(List<Gene> offer) {
		super(Component.translatable("event.lockout." + GeneLab.ID));
		this.offer = offer;
		colors = offer.stream().mapToInt(g -> g.color).toArray();
	}

	public static void open(int[] offer) {
		List<Gene> genes = Arrays.stream(offer).mapToObj(Gene::of).filter(Objects::nonNull).toList();
		if (genes.isEmpty()) return;
		Minecraft.getInstance().gui.setScreen(new GeneScreen(genes));
		UiSounds.play(Sounds.GENE_OPEN, 1, 0.9F);
	}

	private static Component text(String key, Object... args) {
		return Component.translatable("lockout.gene." + key, args);
	}

	private void leave() {
		chosen = true;
		onClose();
	}

	@Override
	public void tick() {
		GeneView.Case c = GeneView.own();
		if (minecraft.player == null || !minecraft.player.isAlive() || !EventView.active(GeneLab.ID) || !(minecraft.player.getVehicle() instanceof GeneChair) || c == null || c.phase() > GeneLab.CHOOSES) leave();
	}

	/** Whoever only closes the menu gets up again. */
	@Override
	public void onClose() {
		if (!chosen) ClientMatch.send("event", "gene_no", 0);
		chosen = true;
		super.onClose();
	}

	@Override
	public void extractBackground(net.minecraft.client.gui.GuiGraphicsExtractor graphics) {
		graphics.fill(0, 0, width, height, Style.alpha(0x8C0B0C0F, Style.easeOut(age * 5)));
	}

	@Override
	protected float widget(String id, float x, float y, float w, float h, Panel.Click action, Component... lines) {
		return super.widget(id, left + x * scale, top + y * scale, w * scale, h * scale, action, lines);
	}

	@Override
	protected void draw() {
		scale = Math.min(Math.min(width / (W + 12), height / (H + 10)), 2);
		left = (width - W * scale) / 2;
		top = (height - H * scale) / 2;
		float in = EventView.calm() ? 1 : Style.easeBack(age / 0.3F);
		d.at(width / 2F, height / 2F, Math.max(0.05F, in), () -> d.at(-W * scale / 2, -H * scale / 2, scale, this::content));
	}

	private void content() {
		d.rect(0, 0, W, H, Style.PANEL);
		d.frame(0, 0, W, H, Style.LINE);
		d.rect(0, 0, W, 2, Style.GOLD);
		d.text(text("title"), 12, 10, 1.5F, Style.GOLD);
		float after = 18 + d.font.width(text("title")) * 1.5F;
		d.fitted(text("motto"), after, 14, 0.85F, W - after - 60, Style.MUTED);
		EventView.Live live = EventView.get(GeneLab.ID);
		if (live != null) d.right(Component.literal(Style.time(Math.max(0, live.left()))), W - 12, 12, 1.1F, live.left() < 200 ? Style.BAD : Style.WARM);
		d.rect(LEFT, TOP, 1, H - TOP - 10, Style.LINE);
		d.rect(RIGHT, TOP, 1, H - TOP - 10, Style.LINE);
		strand();
		patient();
		card();
	}

	// ------------------------------------------------------------------ the strand

	private void strand() {
		float x = MIDDLE, high = H - TOP - 12, y = TOP + high / 2;
		int steps = GeneStrand.steps(high);
		// It waits as long as somebody looks at one of the icons.
		pace += ((over != null ? 0 : 1) - pace) * (1 - (float) Math.exp(-frame * 9));
		turn += frame * pace * (EventView.calm() ? 0.25F : 0.75F);
		d.g.fillGradient((int) LEFT + 1, (int) TOP, (int) RIGHT, (int) (TOP + high / 2), 0x00000000, 0x2650D8C8);
		d.g.fillGradient((int) LEFT + 1, (int) (TOP + high / 2), (int) RIGHT, (int) (TOP + high), 0x2650D8C8, 0x00000000);
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < offer.size(); i++) order.add(i);
		order.sort((a, b) -> Float.compare(near(a, steps), near(b, steps)));
		Gene before = over;
		over = null;
		// First the ones behind the strand, then the strand, then the ones in front of it. The one in front also gets the mouse.
		for (int i : order) if (near(i, steps) < 0) icon(i, steps, x, y - high / 2, before);
		GeneStrand.draw(d.g, x, y, RIGHT - LEFT - 4, high, turn, colors, before == null ? -1 : offer.indexOf(before), before == null ? 0 : 1);
		for (int i : order) if (near(i, steps) >= 0) icon(i, steps, x, y - high / 2, before);
		if (over != before && over != null) {
			UiSounds.play(Sounds.GENE_HOVER, 0.9F + 0.05F * offer.indexOf(over), 0.8F);
			if (over != shown) since = age;
			shown = over;
		}
	}

	/** 1 right in front, -1 right behind. */
	private float near(int i, int steps) {
		return Mth.sin(GeneStrand.angle(GeneStrand.step(i, offer.size(), steps), turn));
	}

	private void icon(int i, int steps, float cx, float topY, Gene before) {
		Gene gene = offer.get(i);
		int step = GeneStrand.step(i, offer.size(), steps);
		float a = GeneStrand.angle(step, turn), z = Mth.sin(a), x = cx + Mth.cos(a) * (GeneStrand.RADIUS + 15), y = topY + (step + 0.5F) * GeneStrand.STEP;
		float size = ICON * (0.86F + 0.14F * z), in = Style.easeBack((age - 0.15F - i * 0.05F) / 0.3F);
		if (in <= 0) return;
		float o = widget("gene" + i, x - size / 2, y - size / 2, size, size, b -> take(gene));
		if (hot("gene" + i)) over = gene;
		int color = 0xFF000000 | gene.color;
		float dim = 0.55F + 0.45F * (z + 1) / 2, bright = Math.max(dim, o);
		d.at(x, y, Math.max(0.05F, in) * size / ICON * (1 + 0.22F * o), () -> {
			float h = ICON / 2;
			if (o > 0) d.round(-h - 2, -h - 2, ICON + 4, ICON + 4, 4, Style.alpha(color, 0.35F * o));
			d.round(-h, -h, ICON, ICON, 3, Style.mix(Style.INK, color, 0.25F + 0.75F * bright));
			d.round(-h + 1, -h + 1, ICON - 2, ICON - 2, 3, Style.mix(Style.CARD, Style.CARD_HOVER, o));
			d.at(-h + 2, -h + 2, 20 / 32F, () -> picture(gene));
			if (bright < 0.98F) d.round(-h, -h, ICON, ICON, 3, Style.alpha(0xFF191B20, 1 - bright));
		});
	}

	private void picture(Gene gene) {
		d.g.blit(GuiPipeline.TEXTURED, Lockout.id("textures/gui/gene/" + gene.id + ".png"), 0, 0, 0, 0, 32, 32, 32, 32);
	}

	private void take(Gene gene) {
		if (chosen) return;
		UiSounds.play(Sounds.GENE_PICK, 1, 1);
		ClientMatch.send("event", "gene", gene.ordinal());
		leave();
	}

	// ------------------------------------------------------------------ the patient

	/** The own body, with the gene that is being looked at. */
	private void patient() {
		float x = 12, w = LEFT - 22;
		tried = over != null ? Math.min(1, tried + frame * 4.5F) : Math.max(0, tried - frame * 5);
		d.rect(x, TOP + 2, w, 146, 0xFF14161A);
		d.g.fillGradient((int) x, (int) TOP + 2, (int) (x + w), (int) TOP + 148, 0x00000000, Style.alpha(shown == null ? Style.GOLD : 0xFF000000 | shown.color, 0.08F + 0.2F * tried));
		d.frame(x, TOP + 2, w, 146, Style.LINE);
		for (int i = 0; i < 6; i++) d.rect(x + 1, TOP + 22 + i * 24, w - 2, 1, 0x10FFFFFF);
		var player = minecraft.player;
		if (player != null && GeneView.mirror(player, tried > 0 ? shown : null, Math.max(0.01F, Style.easeBack(tried))) instanceof AvatarRenderState s) {
			float round = EventView.calm() ? 25 : 34 * Mth.sin(age * 0.9F) + (over != null && tail(over) ? 150 * Style.easeInOut(tried) : 0);
			s.bodyRot = 180 + round;
			s.yRot = 0;
			s.xRot = 4;
			s.isPassenger = s.isCrouching = false;
			s.walkAnimationSpeed = 0;
			s.nameTag = null;
			s.outlineColor = 0;
			s.lightCoords = LightCoordsUtil.FULL_BRIGHT;
			s.boundingBoxWidth /= s.scale;
			s.boundingBoxHeight /= s.scale;
			s.scale = 1 - 0.28F * (GeneView.genes(player.getUUID()).contains(Gene.MOUSE) ? 1 : shown == Gene.MOUSE ? Style.easeInOut(tried) : 0);
			Vector2f a = d.g.pose().transformPosition(x + 1, TOP + 3, new Vector2f()), b = d.g.pose().transformPosition(x + w - 1, TOP + 147, new Vector2f());
			d.g.entity(s, 46 * (b.y - a.y) / 144, new Vector3f(0, 1.32F, 0), new Quaternionf().rotationZ(Mth.PI).mul(new Quaternionf().rotationX(0.1F)), null, Math.round(a.x), Math.round(a.y), Math.round(b.x), Math.round(b.y));
		}
		d.text(text("owned"), x, TOP + 155, 0.85F, Style.MUTED);
		List<Gene> mine = player == null ? List.of() : GeneView.genes(player.getUUID());
		if (mine.isEmpty()) d.fitted(text("none"), x, TOP + 166, 0.85F, w, Style.WARM);
		for (int i = 0; i < Math.min(10, mine.size()); i++) {
			Gene gene = mine.get(i);
			float ix = x + i % 5 * 19, iy = TOP + 165 + i / 5 * 17;
			d.at(ix, iy, 0.5F, () -> picture(gene));
		}
		button("cancel", text("cancel"), x, LOW, w, 18, Style.LINE, this::onClose);
	}

	/** What hangs on the back can only be seen from there. */
	private static boolean tail(Gene gene) {
		return gene == Gene.TURTLE || gene == Gene.SHARK || gene == Gene.BIRD;
	}

	// ------------------------------------------------------------------ what it does

	private void card() {
		float x = RIGHT + 12, w = W - RIGHT - 24, y = TOP + 4;
		if (over == null) {
			float pulse = 0.5F + 0.5F * Mth.sin(age * 3);
			d.round(x + w / 2 - 17, y + 58, 34, 34, 4, Style.mix(Style.LINE, Style.GOLD, 0.25F + 0.4F * pulse));
			d.round(x + w / 2 - 16, y + 59, 32, 32, 4, Style.CARD);
			d.centered(Component.literal("?"), x + w / 2 + 1, y + 67, 2, Style.mix(Style.MUTED, Style.GOLD, pulse));
			float used = d.wrapped(text("hint"), x + w / 2, y + 102, 0.95F, w - 6, Style.WARM, true);
			d.wrapped(text("hint.sub"), x + w / 2, y + 106 + used, 0.8F, w - 6, Style.MUTED, true);
			return;
		}
		Gene gene = over;
		int color = 0xFF000000 | gene.color;
		float in = Style.easeOut((age - since) / 0.16F);
		d.rect(x, y, w, 46, Style.CARD);
		d.g.fillGradient((int) x, (int) y, (int) (x + w), (int) y + 46, Style.alpha(color, 0.28F), Style.alpha(color, 0.05F));
		d.frame(x, y, w, 46, Style.mix(Style.LINE, color, 0.7F));
		d.rect(x, y, 3, 46, color);
		d.at(x + 9, y + 7, 1, () -> picture(gene));
		d.fitted(text(gene.id), x + 48, y + 9, 1.15F, w - 54, Style.WARM);
		d.wrapped(text(gene.id + ".look"), x + 48, y + 22, 0.72F, w - 53, Style.MUTED, false);
		y += 56;
		for (boolean good : new boolean[]{true, false}) {
			int tone = good ? Style.GOOD : Style.BAD;
			for (Gene.Change c : gene.changes) {
				if (c.good() != good) continue;
				float slide = (1 - in) * 8;
				d.round(x + slide, y, 13, 13, 2, Style.alpha(tone, 0.22F * in));
				d.centered(Component.literal(good ? "+" : "-"), x + slide + 7, y + 2, 1.2F, Style.alpha(tone, in));
				Component line = c.number().isEmpty() ? Component.translatable(c.key()) : Component.translatable(c.key(), minecraft.getLanguageManager().getSelected().startsWith("de") ? c.number().replace('.', ',') : c.number());
				y += Math.max(18, 8 + d.wrapped(line, x + slide + 19, y + 2.5F, 0.92F, w - 21, Style.alpha(tone, in), false));
			}
			y += 3;
		}
		d.fittedCentered(text("take"), x + w / 2, LOW + 5, 0.95F, w, Style.mix(Style.GOLD, 0xFFFFFFFF, 0.5F + 0.5F * Mth.sin(age * 5)));
	}
}
