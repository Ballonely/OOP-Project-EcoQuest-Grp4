package com.ecoquest.core;

/** Top-level states the {@link Game} controller can be in. */
public enum GameState {
    MAIN_MENU,
    LEVEL_SELECT,
    SHOP,
    LEADERBOARD,
    SETTINGS,
    /** A story cutscene (opening, level briefing, timeline shift, finale). */
    STORY,
    PLAYING,
    PAUSED,
    GAME_OVER
}
