package dev.lockout.quiz;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.lockout.Lockout;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

/** Looks through all questions with the eyes of the running game: pictures that do not exist, numbers that are not true. */
public final class Check {
	private Check() {
	}

	public static List<String> run(Bank bank) {
		List<String> wrong = new ArrayList<>();
		int numbers = 0;
		for (String file : List.of("questions", "guesses")) for (JsonElement e : Bank.read(file).getAsJsonArray()) {
			JsonObject o = e.getAsJsonObject();
			if (!o.has("check")) continue;
			String[] p = o.get("check").getAsString().split("=");
			OptionalInt real = Facts.check(p[0]);
			numbers++;
			if (real.isEmpty() || real.getAsInt() != Integer.parseInt(p[1])) wrong.add(o.get("q").getAsString() + ": " + p[0] + " is " + real + ", not " + p[1]);
		}
		Set<String> ids = new HashSet<>();
		for (Bank.Question q : bank.questions) {
			if (!ids.add(q.id())) wrong.add("twice: " + q.id());
			for (String icon : q.icons()) item(wrong, q.id(), icon);
			demo(wrong, q.id(), q.show());
			if (q.type().equals("choice") && new HashSet<>(q.answers()).size() != q.answers().size()) wrong.add("equal answers: " + q.id() + " " + q.answers());
			if (q.type().equals("choice") && q.answers().size() < 3) wrong.add("too few answers: " + q.id());
		}
		for (Bank.Guess g : bank.guesses) {
			if (!ids.add(g.id())) wrong.add("twice: " + g.id());
			item(wrong, g.id(), g.icon());
			demo(wrong, g.id(), g.show());
			if (g.value() < g.min() || g.value() > g.max()) wrong.add("out of range: " + g.id() + " " + g.value() + " in " + g.min() + " to " + g.max());
		}
		wrong.forEach(w -> Lockout.LOGGER.warn("Quiz check: {}", w));
		Lockout.LOGGER.info("Quiz check: {} questions, {} guesses, {} numbers compared, {} problems", bank.questions.size(), bank.guesses.size(), numbers, wrong.size());
		return wrong;
	}

	private static void item(List<String> wrong, String id, String icon) {
		if (icon.isEmpty() || !BuiltInRegistries.ITEM.containsKey(Identifier.parse(icon))) wrong.add("no item '" + icon + "': " + id);
	}

	private static void demo(List<String> wrong, String id, String show) {
		String[] p = show.split(":");
		if (p.length < 2) return;
		boolean known = switch (p[0]) {
			case "mob", "ruler", "herd" -> BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.parse(p[1]));
			case "block", "tower" -> BuiltInRegistries.BLOCK.containsKey(Identifier.parse(p[1]));
			default -> BuiltInRegistries.ITEM.containsKey(Identifier.parse(p[1]));
		};
		if (!known) wrong.add("no demo '" + show + "': " + id);
	}
}
