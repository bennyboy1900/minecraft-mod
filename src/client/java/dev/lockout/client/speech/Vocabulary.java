package dev.lockout.client.speech;

import java.util.List;

/** What the recognisers have to expect. Every voice event has its own, always the same object, so that the microphone stays on. */
public interface Vocabulary {
	/** Words and short phrases in lower case, also what people usually say and what means nothing here. @param language en or de */
	List<String> words(String language);
}
