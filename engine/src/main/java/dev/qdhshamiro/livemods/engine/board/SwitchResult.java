package dev.qdhshamiro.livemods.engine.board;

import java.util.List;
import java.util.Set;

/**
 * @param moved    the mods that changed, the asked one first
 * @param nanos    how long the game had to wait
 * @param problems parts of the game that did not follow, empty if everything worked
 */
public record SwitchResult(Set<String> moved, boolean on, long nanos, List<String> problems) {
}
