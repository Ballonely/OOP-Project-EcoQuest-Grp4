package com.ecoquest.world;

/** Global constants. The world is drawn at low resolution, then scaled up for the pixel-art look. */
public final class Config {
    private Config() {}

    public static final int TILE = 16;              // size of one tile in "pixel-art" pixels
    public static final int COLS = 32;              // map width  in tiles
    public static final int ROWS = 18;              // map height in tiles
    public static final int WORLD_W = COLS * TILE;  // 512
    public static final int WORLD_H = ROWS * TILE;  // 288
    public static final int SCALE = 2;              // window = 1024 x 576
    public static final int FPS = 60;

    // Coin rewards, balanced against the shop prices in ShopManager. Litter per level:
    // 35 / 45 / 55 / 65 / 75 (the beach adds 48 more in its boss waves).
    public static final int PICKUP_REWARD = 1;          // picking up a piece of litter
    public static final int SORT_REWARD = 3;            // a correct bin
    public static final int HAZARDOUS_SORT_REWARD = 6;  // a correct bin for hazardous waste
    public static final int LEVEL_CLEAR_REWARD = 50;    // clearing any level, before its boss bonus
}
