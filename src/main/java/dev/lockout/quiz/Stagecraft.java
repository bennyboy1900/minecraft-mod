package dev.lockout.quiz;

/** A set in the hall behind the gates. */
public interface Stagecraft {
	/** Name on the screen. */
	String title();

	/** Lines up the building work. The floor is at height 0, x and z run from -32 to 31, the depth goes down to -28. */
	void build(Site s);

	/** Changes when the same set has to be built differently. */
	default String key() {
		return title();
	}
}
