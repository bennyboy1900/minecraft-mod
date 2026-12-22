package dev.lockout.core;

import com.google.gson.JsonObject;

import java.util.List;

/**
 * One board task, loaded from JSON.
 *
 * @param minutes  expected time an average player needs, used to keep tasks out of short rounds
 * @param groups   no two tasks on a board may share a group
 * @param requires world features the task needs: nether, end, structures
 * @param tags     themes that rewards and handicaps are matched against
 * @param trigger  server side detection, interpreted by the objective tracker
 * @param named    has its own translation instead of a generated title
 */
public record ObjectiveDef(String id, String icon, String category, int difficulty, double minutes, double weight,
		List<String> groups, List<String> requires, List<String> tags, JsonObject trigger, int goal, boolean named) {
	public ObjectiveDef {
		groups = groups == null ? List.of() : List.copyOf(groups);
		requires = requires == null ? List.of() : List.copyOf(requires);
		tags = tags == null ? List.of() : List.copyOf(tags);
		if (weight <= 0) weight = 1;
		if (goal <= 0) goal = 1;
	}
}
