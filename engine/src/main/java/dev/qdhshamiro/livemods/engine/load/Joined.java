package dev.qdhshamiro.livemods.engine.load;

import java.util.List;
import java.util.Set;

/**
 * @param on       new mods that run now
 * @param broken   new mods that failed at their start and stay off, they need a restart
 * @param woken    mods that were off and went on because a new one needs them
 * @param nanos    how long the game had to wait
 * @param problems empty if everything worked
 */
public record Joined(Set<String> on, Set<String> broken, Set<String> woken, long nanos, List<String> problems) {
}
