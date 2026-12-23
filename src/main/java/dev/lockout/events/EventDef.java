package dev.lockout.events;

import dev.lockout.core.EventPicker;

import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Everything known about an event before it happens.
 *
 * @param mood     good, bad or mixed; colours the announcement and balances the selection
 * @param warning  seconds between announcement and start, long for everything that can hurt
 * @param seconds  length, 0 for events that are over in a moment
 * @param channels systems the event takes over; two events never share one
 * @param when     situation in which the event makes sense
 */
public record EventDef(String id, String category, String icon, String mood, int warning, int seconds, double weight,
		Set<String> channels, Predicate<Scene> when, Supplier<Run> factory) {
	public EventPicker.Entry entry() {
		return new EventPicker.Entry(id, category, weight, channels, mood);
	}

	/** Starts without a word. The name only shows up in the list once everybody has noticed. */
	public boolean quiet() {
		return Catalog.QUIET.contains(id);
	}

	/** Can really kill, and says so beforehand. */
	public boolean deadly() {
		return Catalog.DEADLY.contains(id);
	}

	public boolean special() {
		return category.equals("special");
	}
}
