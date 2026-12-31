package dev.kilabor.sim;

/** Somebody to practise with who follows rules instead of learning. */
public interface Partner {
	/** Fills in what to press, in the same way as a network does. @param foe null if nobody is left */
	void act(Arena arena, Fighter me, Fighter foe, int[] a);
}
