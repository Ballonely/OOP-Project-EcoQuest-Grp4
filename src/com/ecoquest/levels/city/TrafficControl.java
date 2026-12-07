package com.ecoquest.levels.city;

import java.awt.image.BufferedImage;

/**
 * The city traffic the Gridlock Golem plays with. The level hands itself to the golem as a
 * {@code TrafficControl}, so the golem talks to an interface instead of checking which level it
 * is in.
 */
public interface TrafficControl {
    /** Gridlock (phase 3): every car drives faster while on. */
    void setRushHour(boolean on);

    /** The golem's traffic jam: every car stops where it is while on. */
    void setTrafficJam(boolean on);

    /** Smashes every car within {@code radius} of (x, y), flinging it along (dirX, dirY); returns how many. */
    int wreckCarsNear(double x, double y, double radius, double dirX, double dirY);

    /** A car sprite (east-facing) for the golem's stalled jam cars. */
    BufferedImage carSprite(int index);
}
