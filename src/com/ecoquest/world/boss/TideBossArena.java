package com.ecoquest.world.boss;

import java.util.List;

/**
 * A level that hosts a tide boss: a boss fought in timed waves of washed-up trash instead of one
 * whose life is the trash left (see {@link TrashBoss}). The beach's Sewage Morphling is one.
 * The game panel runs the fight through this interface, so it never needs to know which level
 * class it is talking to.
 */
public interface TideBossArena {
    /** The fight started (true) or ended (false): the level may change its look and rules. */
    void setBossArena(boolean active);

    /** Where the boss is now (it moves when it burrows); hazards avoid this spot. */
    void setBossSpot(double x, double y);

    /** Where the boss surfaces after burrowing: the top-left of its sprite, on dry ground. */
    double[] getBurrowTarget(double playerX, double playerFeetY, double currentX, double currentY);

    /** The burrow spot right under the player's feet, or null when the boss cannot surface there. */
    double[] burrowSpotAt(double feetX, double feetY);

    /** Washes {@code amount} pieces of wave trash ashore; returns how many were placed. */
    int scatterBossWaveTrash(int amount);

    /** The impact points of the boss's splash attack number {@code volley}. */
    List<double[]> getBossAttackPattern(int volley);
}
