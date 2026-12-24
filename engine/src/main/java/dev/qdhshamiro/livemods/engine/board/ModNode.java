package dev.qdhshamiro.livemods.engine.board;

import java.util.Set;

/**
 * What the switchboard has to know about a mod.
 *
 * @param names    its id and everything it says it can stand in for
 * @param needs    ids of the mods it does not work without
 * @param parent   id of the mod whose jar it came in, or null
 * @param shared   other mods bring the same jar along, so it does not belong to its parent alone
 * @param alwaysOn has no switch
 */
public record ModNode(String id, Set<String> names, Set<String> needs, String parent, boolean shared, boolean alwaysOn) {
}
