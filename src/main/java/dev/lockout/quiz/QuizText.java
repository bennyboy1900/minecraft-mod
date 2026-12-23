package dev.lockout.quiz;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Texts of the show are German, but names of things come as "{item.minecraft.diamond}" and are filled in by the client. */
public final class QuizText {
	private QuizText() {
	}

	public static Component of(String text) {
		int open = text.indexOf('{');
		if (open < 0) return Component.literal(text);
		MutableComponent all = Component.empty();
		int at = 0;
		while (open >= 0) {
			int close = text.indexOf('}', open);
			if (close < 0) break;
			if (open > at) all.append(text.substring(at, open));
			all.append(Component.translatable(text.substring(open + 1, close)));
			at = close + 1;
			open = text.indexOf('{', at);
		}
		if (at < text.length()) all.append(text.substring(at));
		return all;
	}
}
