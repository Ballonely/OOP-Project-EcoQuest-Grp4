package com.ecoquest.ui;

import com.ecoquest.core.InputHandler;
import com.ecoquest.data.LevelProgress;
import com.ecoquest.util.Constants;

import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Story cutscenes for "Time Loop Cleaner": Dr. Tala Reyes shows the cleaner the garbage wasteland
 * Malinis Town becomes in 2050, then sends them back to 2026 to clean it one district at a time.
 *
 * <p>Scenes: the opening animation, a briefing before each level's first play, a "timeline
 * shifted" sequence whenever a level earns more stars (first the district's 2050 future as it was
 * and how clean the player left it, then a time ripple sweeps across it, then the cleaner future
 * with its people back), and the finale once every district is cleared. The town is a 2.5D pixel diorama ({@link StoryWorld})
 * painted into a small canvas that is scaled up to cover the screen; the camera pans along it.
 * Text and the dialogue box are drawn on top at screen size.</p>
 *
 * <p>E, Enter, Space or a click: finish the typing / next line. Esc skips the whole scene.</p>
 */
public final class StoryManager {
    private static final int ART_W = StoryWorld.VIEW_W, ART_H = StoryWorld.VIEW_H;
    private static final double TYPE_SPEED = 55;   // characters per second
    private static final double FADE_IN = 0.35;

    private static final String TALA = "DR. TALA", YOU = "YOU";
    private static final String[] DISTRICTS = {
        "RESIDENTIAL STREET", "PUBLIC PARK", "TOWN MARKET", "COASTAL BEACH", "CITY CENTER"
    };
    private static final String[] DISTRICT_SHORT = {"STREET", "PARK", "MARKET", "BEACH", "CITY"};

    private record Line(String speaker, String text) {
    }

    private enum Scene { TOWN, PORTAL, WARP_FORWARD, WASTELAND, FALL, WARP_BACK, MISSION, LOGO, BRIEFING, BEFORE, RIPPLE, SHIFT, FINALE, THE_END }

    /**
     * One shot of a cutscene. With lines, the dialogue opens after {@code minTime} seconds and each
     * key press moves on. Without lines it ends after {@code auto} seconds, or when {@code auto} is
     * negative, on a key press after {@code minTime}. The last line does not close the shot before
     * {@code hold} seconds, so its animation is always seen to the end.
     */
    private record Shot(Scene scene, double minTime, double auto, MusicPlayer.Track music, List<Line> lines, double hold) {
        Shot(Scene scene, double minTime, double auto, MusicPlayer.Track music, List<Line> lines) {
            this(scene, minTime, auto, music, lines, 0);
        }
    }

    private final List<Shot> shots = new ArrayList<>();
    private int shot, line;
    private double shotTime, lineTime, time;
    private boolean finished = true;
    private final boolean[] fired = new boolean[8];

    private int district;                 // briefing / shift: the level (0-4)
    private int fromStars, toStars;       // shift: stars before and after the run
    private int cleanliness;              // shift: how clean the player left the district (%)
    private int[] stars = new int[5];     // stars of every level, for the 2050 skyline

    // art canvas, the town and the characters
    private final BufferedImage art = new BufferedImage(ART_W, ART_H, BufferedImage.TYPE_INT_ARGB);
    private final BufferedImage art2 = new BufferedImage(ART_W, ART_H, BufferedImage.TYPE_INT_ARGB);   // ripple: the new timeline
    private final StoryWorld town = new StoryWorld();        // the 2.5D diorama of the five districts
    private final BufferedImage[][] cleaner;      // [row][frame], null when the sheet is missing
    private final BufferedImage[] talaFrames = talaSprites();   // [0] standing, [1..4] walk cycle
    private final BufferedImage tala = talaFrames[0];

    // screen mapping of the art canvas, set every render
    private double sc = 1;
    private int ox, oy;

    public StoryManager(String spriteSheet) {
        cleaner = loadCleaner(spriteSheet == null ? "spritesheet.png" : spriteSheet);
    }

    // ------------------------------------------------------------------ public API

    public boolean isFinished() { return finished; }

    /** Background music of the current shot ({@code null} = silence). */
    public MusicPlayer.Track music() {
        return finished || shots.isEmpty() ? null : shots.get(shot).music();
    }

    /** The opening animation: 2026, the portal, the 2050 wasteland, the mission, the title. */
    public void playOpening() {
        List<Shot> s = new ArrayList<>();
        s.add(new Shot(Scene.TOWN, 2.6, 0, MusicPlayer.Track.HOME, List.of(
                new Line(null, "Malinis Town, 2026. Another normal day on the cleanup crew."),
                new Line(null, "Nobody really noticed how much trash was piling up. A wrapper here, a bottle there..."))));
        s.add(new Shot(Scene.PORTAL, 2.4, 0, MusicPlayer.Track.HOME, List.of(
                new Line(TALA, "You there! The one with the trash bag! Please, do not run!"),
                new Line(TALA, "My name is Dr. Tala Reyes. I built a time machine, and I need to show you something."),
                new Line(YOU, "A time machine...?"),
                new Line(TALA, "Hold on tight!"))));
        s.add(new Shot(Scene.WARP_FORWARD, 0, 3.0, null, List.of()));
        s.add(new Shot(Scene.WASTELAND, 2.6, 0, MusicPlayer.Track.BOSS, List.of(
                new Line(TALA, "This is Malinis Town in the year 2050."),
                new Line(TALA, "Garbage hills where houses stood. Brown water where children used to swim. Smog so thick the sun is gone."),
                new Line(YOU, "This... this is our town?"))));
        s.add(new Shot(Scene.FALL, 1.0, 0, MusicPlayer.Track.BOSS, List.of(
                new Line(TALA, "It did not happen in one day. It happened one district at a time."),
                new Line(TALA, "First the street. Then the park, the market, the beach... and finally the city."),
                new Line(TALA, "Every wrapper nobody picked up. Every bottle thrown in the wrong bin. It all added up.")), FALL_END));
        s.add(new Shot(Scene.WARP_BACK, 0, 2.6, null, List.of()));
        s.add(new Shot(Scene.MISSION, 1.2, 0, MusicPlayer.Track.HOME, List.of(
                new Line(TALA, "We are back in 2026, the day it all started. The future is not written yet."),
                new Line(TALA, "Clean each district and sort every piece of trash into the right bin. Each one you save changes 2050."),
                new Line(TALA, "The cleaner you leave a district, the brighter its future. Three stars means fully restored!"),
                new Line(YOU, "Then let us get to work."))));
        s.add(new Shot(Scene.LOGO, 1.6, -1, MusicPlayer.Track.HOME, List.of()));
        start(s);
    }

    /** Dr. Tala's briefing before a level is played for the first time. */
    public void playBriefing(int level, int[] allStars) {
        district = clampLevel(level);
        stars = copy(allStars);
        String[][] text = {
            {"District 1: Residential Street. In 2050, these houses are buried under their own garbage.",
             "It starts small: households that stopped sorting. And something is stirring under the road...",
             "Clean the street, sort every piece, and stop whatever is growing down there."},
            {"District 2: Public Park. In 2050 there is not one living tree left here.",
             "The old LitterBots that used to clean the park are broken. Now they spread trash instead.",
             "Avoid the bots and clean the paths. And watch the leaves: something big is hiding in them."},
            {"District 3: Town Market. In 2050 it is a mountain of rotten waste with a king on top.",
             "Vendors dump scraps and plastic bags everywhere. Watch out for the hand carts!",
             "Sort the food scraps, the packaging and the plastic, and dethrone the Waste King."},
            {"District 4: Coastal Beach. In 2050 the sea is brown and the fishermen are gone.",
             "Trash does not disappear. It flows down the canals and ends up right here.",
             "Take the boat for the floating trash. Something is moving in the sewage out there..."},
            {"District 5: City Center. The heart of the town, and the heart of the problem.",
             "In 2050 the traffic never moves and the smog never clears.",
             "This is the last district. Clean it, and the future of Malinis is ours to change."},
        };
        List<Line> lines = new ArrayList<>();
        for (String t : text[district]) lines.add(new Line(TALA, t));
        start(List.of(new Shot(Scene.BRIEFING, 1.0, 0, MusicPlayer.Track.HOME, lines)));
    }

    /**
     * A level earned more stars: first its 2050 district as it was and how clean the player left
     * it, then a time ripple sweeps across it, then the cleaner future with its people back.
     */
    public void playShift(int level, int before, int after, int cleanPercent, int[] allStars) {
        district = clampLevel(level);
        fromStars = Math.max(0, Math.min(3, before));
        toStars = Math.max(fromStars, Math.min(3, after));
        cleanliness = Math.max(0, Math.min(100, cleanPercent));
        stars = copy(allStars);
        String[] beforeDesc = {
            "Houses buried in garbage, windows boarded up, the fence falling apart.",
            "Not one living tree. The pond is sludge and the bench is rotting away.",
            "Rotten heaps where the stalls used to be. Nobody buys food here anymore.",
            "Bottles bobbing in brown water, dead fish on the sand, and no boats at all.",
            "A traffic jam that never moves, and smokestacks hiding the sun.",
        };
        String[] firstClear = {
            "Look! The houses of 2050 are standing clean again. The street is saved!",
            "The trees are growing back in 2050! Children are playing in the park again.",
            "The market of 2050 is full of fresh food and reusable baskets. No more king of waste!",
            "The water is blue again! The fishers of 2050 are back on the beach.",
            "The smog is lifting! Buses and bikes fill the streets of 2050.",
        };
        String[] afterDesc = {
            "Neighbours sweep their own sidewalks now, and the garbage goes out sorted.",
            "Kids fly kites by the pond, and people read on the benches again.",
            "Vendors wave from their stalls, and shoppers bring their own baskets.",
            "Swimmers in clear water, a sandcastle on the beach, and a boat out fishing.",
            "Bikes in their own lane, electric buses, and solar panels on every roof.",
        };

        List<Line> beforeLines = new ArrayList<>();
        if (fromStars == 0) {
            beforeLines.add(new Line(TALA, "Before we look at what changed, remember the " + DISTRICTS[district] + " of 2050 as it was."));
            beforeLines.add(new Line(TALA, beforeDesc[district]));
        } else {
            beforeLines.add(new Line(TALA, "This is the " + DISTRICTS[district] + " of 2050 after your last cleanup. Better, but not finished."));
        }
        beforeLines.add(new Line(YOU, "I left it " + cleanliness + "% clean back in 2026. Was that enough?"));
        beforeLines.add(new Line(TALA, "Watch. The timeline is catching up with you..."));

        List<Line> afterLines = new ArrayList<>();
        if (fromStars == 0) {
            afterLines.add(new Line(TALA, firstClear[district]));
            afterLines.add(new Line(TALA, afterDesc[district]));
        } else {
            afterLines.add(new Line(TALA, "Even cleaner than before! The future of this district is getting brighter."));
        }
        if (toStars < LevelProgress.MAX_STARS)
            afterLines.add(new Line(TALA, "Leave it " + LevelProgress.THREE_STAR_CLEANLINESS
                    + "% clean for three stars and it will be fully restored."));
        else
            afterLines.add(new Line(TALA, "Three stars. This district is fully restored!"));

        start(List.of(
                new Shot(Scene.BEFORE, 1.8, 0, MusicPlayer.Track.BOSS, beforeLines),
                new Shot(Scene.RIPPLE, 0, 3.0, null, List.of()),
                new Shot(Scene.SHIFT, 2.2, 0, MusicPlayer.Track.HOME, afterLines)));
    }

    /** Every district cleared: the new, clean 2050, then The End. */
    public void playFinale(int[] allStars) {
        stars = copy(allStars);
        boolean perfect = totalStars() == 5 * LevelProgress.MAX_STARS;
        start(List.of(
                new Shot(Scene.WARP_FORWARD, 0, 2.6, null, List.of()),
                new Shot(Scene.FINALE, 2.4, 0, MusicPlayer.Track.HOME, List.of(
                        new Line(TALA, "You did it. This is Malinis Town in 2050: the new timeline."),
                        new Line(TALA, "Clean streets. Green parks. A market without plastic. A blue sea. Clear skies over the city."),
                        new Line(YOU, "All that... just from picking up trash and sorting it right?"),
                        new Line(TALA, "The future was never fixed. It is built by what people do every single day."),
                        new Line(TALA, perfect ? "Every district fully restored. A perfect future! Thank you, cleaner."
                                : "Some districts could still shine brighter. Come back and earn three stars everywhere!"))),
                new Shot(Scene.THE_END, 1.5, -1, MusicPlayer.Track.HOME, List.of())));
    }

    private void start(List<Shot> list) {
        raise = 0;
        shots.clear();
        shots.addAll(list);
        shot = line = 0;
        shotTime = lineTime = 0;
        java.util.Arrays.fill(fired, false);
        finished = false;
    }

    private void finish() {
        finished = true;
        shots.clear();
    }

    // ------------------------------------------------------------------ update

    public void update(double dt, InputHandler input) {
        if (finished) return;
        lastDt = dt;
        time += dt;
        shotTime += dt;
        Shot s = shots.get(shot);
        if (shotTime >= s.minTime()) lineTime += dt;
        playShotSounds(s);

        Point click = input.consumeMouseClick();
        if (input.isKeyJustPressed(KeyEvent.VK_ESCAPE)) {
            finish();
            return;
        }
        boolean next = click != null || input.isKeyJustPressed(KeyEvent.VK_E)
                || input.isKeyJustPressed(KeyEvent.VK_ENTER) || input.isKeyJustPressed(KeyEvent.VK_SPACE);

        if (!s.lines().isEmpty()) {
            if (shotTime < s.minTime()) {
                if (next) shotTime = s.minTime();       // skip the lead-in animation
                return;
            }
            if (!next) return;
            if (visibleChars() < clean(s.lines().get(line).text()).length()) {
                lineTime = 1000;                        // finish typing first
            } else if (line + 1 < s.lines().size()) {
                line++;
                lineTime = 0;
                SoundFx.play(SoundFx.Sound.BLIP);
            } else if (shotTime >= s.hold()) nextShot();   // otherwise wait for the animation to finish
        } else if (s.auto() > 0) {
            if (shotTime >= s.auto() || (next && shotTime > 0.4)) nextShot();
        } else if (next && shotTime >= s.minTime()) nextShot();
    }

    private void nextShot() {
        if (shot + 1 >= shots.size()) {
            finish();
            return;
        }
        shot++;
        line = 0;
        shotTime = lineTime = 0;
        java.util.Arrays.fill(fired, false);
        SoundFx.play(SoundFx.Sound.TAB);
    }

    private int visibleChars() { return (int) (lineTime * TYPE_SPEED); }

    private void cue(int slot, double at, SoundFx.Sound sound) {
        if (!fired[slot] && shotTime >= at) {
            fired[slot] = true;
            SoundFx.play(sound);
        }
    }

    private void playShotSounds(Shot s) {
        switch (s.scene()) {
            case PORTAL -> cue(0, 0.5, SoundFx.Sound.BOSS_ENRAGE);
            case WARP_FORWARD, WARP_BACK -> cue(0, 0.05, SoundFx.Sound.BOSS_HEAL);
            case WASTELAND -> cue(0, 0.3, SoundFx.Sound.BOSS_ROAR);
            case FALL -> {
                for (int i = 0; i < 5; i++) cue(1 + i, fallDecay(i), SoundFx.Sound.BOSS_SPLAT);
            }
            case LOGO -> cue(0, 0.3, SoundFx.Sound.FANFARE);
            case BEFORE -> cue(0, 0.3, SoundFx.Sound.BOSS_ROAR);
            case RIPPLE -> cue(0, 0.1, SoundFx.Sound.BOSS_HEAL);
            case SHIFT -> {
                int gained = toStars - fromStars;
                for (int k = 0; k < gained && k < 5; k++) cue(1 + k, starPopTime(k), SoundFx.Sound.COIN);
                cue(0, starPopTime(gained) + 0.1, SoundFx.Sound.FANFARE);
            }
            case FINALE -> cue(0, 0.4, SoundFx.Sound.FANFARE);
            default -> { }
        }
    }

    // ------------------------------------------------------------------ render

    public void render(Graphics2D g, int W, int H) {
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, W, H);
        if (finished || shots.isEmpty()) return;
        Shot s = shots.get(shot);

        Graphics2D a = art.createGraphics();
        a.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        paintArt(a, s.scene(), shotTime);
        a.dispose();

        sc = Math.max(W / (double) ART_W, H / (double) ART_H);
        int dw = (int) Math.ceil(ART_W * sc), dh = (int) Math.ceil(ART_H * sc);
        ox = (W - dw) / 2;
        oy = (H - dh) / 2;
        // while the dialogue box is open the scene slides up, so the characters stand above the box
        boolean talking = !s.lines().isEmpty() && shotTime >= s.minTime();
        raise += ((talking ? 1 : 0) - raise) * Math.min(1, lastDt * 8);
        double feet = oy + (StoryWorld.BASE - 6) * sc;            // just below the front of the path
        int lift = (int) Math.round(raise * Math.min(30 * sc, Math.max(0, feet - (H - DIALOGUE_TOP - 6))));
        oy -= lift;
        Graphics2D c = (Graphics2D) g.create();
        c.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        c.drawImage(art, ox, oy, dw, dh, null);
        if (oy + dh < H)                                          // fill the strip below with more soil
            c.drawImage(art, ox, oy + dh, ox + dw, H, 0, ART_H - 12, ART_W, ART_H, null);

        drawOverlay(c, s, W, H);
        if (!s.lines().isEmpty() && shotTime >= s.minTime()) drawDialogue(c, s.lines().get(line), W, H, line + 1 == s.lines().size(), line + 1 < s.lines().size() || shotTime >= s.hold());
        text(c, "ESC SKIP", W - 24 - width("ESC SKIP", 2, false), 20, 2, DIM);

        double fade = 1 - shotTime / FADE_IN;
        if (fade > 0) {
            c.setColor(new Color(0, 0, 0, (int) (255 * Math.min(1, fade))));
            c.fillRect(0, 0, W, H);
        }
        c.dispose();
    }

    private static final int DIALOGUE_TOP = 156 + 28;   // the dialogue box's top, measured from the bottom of the screen
    private double raise, lastDt;                       // scene slide-up for the dialogue box (0..1)

    private int sx(double artX) { return ox + (int) Math.round(artX * sc); }
    private int sy(double artY) { return oy + (int) Math.round(artY * sc); }

    // ------------------------------------------------------------------ scenes (art space)

    private static final int DW = StoryWorld.DW;

    private void paintArt(Graphics2D a, Scene scene, double t) {
        switch (scene) {
            case TOWN -> {
                town.render(a, -30 + ease(clamp01(t / 6)) * 30, all(1), t, true);
                drawLitterbug(a, t);
                double x = Math.min(112, -16 + t * 44);
                boolean arrived = x >= 112, noticed = t > LITTER_DROP + 0.5;   // turns to look at the dropped can
                drawCleaner(a, x, 22, !arrived || noticed ? 3 : 0, arrived && noticed ? 0 : t);
                if (t > LITTER_DROP + 0.3 && t < LITTER_DROP + 1.6) drawBubble(a, x, 22, '?', t);
            }
            case PORTAL -> {
                town.render(a, 0, all(1), t, true);
                double open = clamp01((t - 0.45) / 0.9);
                if (open > 0) drawPortal(a, 192, 24, open, t);
                drawCleaner(a, 112, 22, 3, 0);
                if (t > 0.6 && t < 2.2) drawBubble(a, 112, 22, '!', t);
                double walk = clamp01((t - 1.3) / 1.2);
                if (walk > 0) drawTala(a, 192 - ease(walk) * 44, 22, walk < 1, t);
                if (t > 0.35 && t < 0.6) flash(a, 1 - (t - 0.35) / 0.25);
            }
            case WARP_FORWARD, WARP_BACK -> drawWarp(a, t, scene == Scene.WARP_FORWARD);
            case WASTELAND -> {                                           // they stay on the street; the camera looks around town and comes back
                town.render(a, wastelandCam(t), all(0), t, false);
                drawTala(a, 126, 24, false, t);
                drawCleaner(a, 104, 22, 0, t);
                if (t > 0.8 && t < 2.4) drawBubble(a, 104, 22, '!', t);
                drawAsh(a, t);
            }
            case FALL -> {                                                // each district: seen clean, then it falls, then "lost"
                double[] r = new double[5];
                for (int i = 0; i < 5; i++) r[i] = 1 - clamp01((t - fallDecay(i)) / FALL_DECAY);
                town.render(a, fallCam(t), r, t, false);
                drawAsh(a, t);
                int i = fallDistrict(t);
                double d = t - fallDecay(i);
                if (d > 0 && d < FALL_DECAY) dim(a, 0.18 * Math.sin(d / FALL_DECAY * Math.PI));   // a dark pulse as it falls
            }
            case MISSION -> {
                town.render(a, 12 + Math.sin(t * 0.4) * 4, all(1), t, true);
                drawPortal(a, 200, 24, 1, t);
                drawCleaner(a, 118, 22, 0, t);
                drawTala(a, 142, 24, false, t);
            }
            case LOGO -> {
                town.render(a, 380 + Math.sin(t * 0.3) * 40, all(0), t, false);
                drawAsh(a, t);
                dim(a, 0.6);
                drawClock(a, 160, 36, 27, t);
            }
            case BRIEFING -> {
                town.render(a, districtCam(district) + Math.sin(t * 0.5) * 6, restoreAll(), t, false);
                drawBeacon(a, t);
            }
            case BEFORE -> {                                              // the 2050 district as it was
                double[] r = restoreAll();
                r[district] = restoreFor(fromStars);
                town.render(a, districtCam(district) - 10 + ease(clamp01(t / 8)) * 14, r, t, false);
                drawShiftCast(a, t, false);
                if (fromStars == 0) drawAsh(a, t);
            }
            case RIPPLE -> {                                              // a wave of light rewrites the district
                double cam = districtCam(district) + 4;
                double[] before = restoreAll();
                before[district] = restoreFor(fromStars);
                town.render(a, cam, before, t, false);
                int edge = rippleEdge(t);
                if (edge > 0) {
                    Graphics2D b = art2.createGraphics();
                    b.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
                    town.render(b, cam, restoreAll(), t, false);
                    b.dispose();
                    int w = Math.min(ART_W, edge);
                    a.drawImage(art2, 0, 0, w, ART_H, 0, 0, w, ART_H, null);
                }
                drawShiftCast(a, t, false);
                drawRippleWave(a, edge, t);
                if (t > 2.45 && t < 2.75) flash(a, 0.6 * (1 - (t - 2.45) / 0.3));
            }
            case SHIFT -> {                                               // the new future, people back on the street
                town.render(a, districtCam(district) + 4 + Math.sin(t * 0.4) * 4, restoreAll(), t, false);
                if (t < 2.4) drawSparkles(a, town.sx(district * DW, 50), DW, t);
                drawShiftCast(a, t, true);
                if (totalStars() > 0 && toStars == LevelProgress.MAX_STARS) drawBirds(a, t);
            }
            case FINALE -> {                                              // the camera crosses the new town to them, waiting in the city
                double cam = -20 + ease(clamp01(t / 14)) * (StoryWorld.CAM_MAX + 20);
                town.render(a, cam, restoreAll(), t, false);
                if (totalStars() == 5 * LevelProgress.MAX_STARS) drawRainbow(a);
                drawBirds(a, t);
                double wx = StoryWorld.CAM_MAX + 124;
                boolean arrived = t > 13;
                int lift = arrived && t < 15 ? (int) Math.round(Math.abs(Math.sin((t - 13) * 7)) * 4) : 0;
                drawCleaner(a, wx, 22, 0, t, lift);
                drawTala(a, wx + 20, 24, false, t);
                drawConfetti(a, t);
            }
            case THE_END -> {
                town.render(a, 300 + t * 6, restoreAll(), t, false);
                drawBirds(a, t);
                dim(a, 0.6);
            }
        }
    }

    /** Camera that centres district {@code i} (its buildings stand ~60 deep, so 30 px right). */
    private static double districtCam(int i) { return i * DW + DW / 2.0 + 30 - ART_W / 2.0; }

    /** Wasteland: on the cast for 3 s, across town in 8 s, a look for 1.5 s, back in 6 s. */
    private static double wastelandCam(double t) {
        double span = StoryWorld.CAM_MAX + 20, home = -20;
        if (t < 3) return home;
        if (t < 11) return home + ease((t - 3) / 8) * span;
        if (t < 12.5) return home + span;
        return home + span - ease((t - 12.5) / 6) * span;
    }

    // Fall: per district, the camera moves there, holds on it clean, it decays, then holds on it lost.
    private static final double FALL_START = 0.3, FALL_SEG = 2.8, FALL_MOVE = 0.8, FALL_CLEAN = 0.5, FALL_DECAY = 0.9;
    private static final double FALL_END = FALL_START + 5 * FALL_SEG + 0.2;

    private static int fallDistrict(double t) { return (int) Math.max(0, Math.min(4, Math.floor((t - FALL_START) / FALL_SEG))); }

    /** When district {@code i} starts to decay. */
    private static double fallDecay(int i) { return FALL_START + i * FALL_SEG + FALL_MOVE + FALL_CLEAN; }

    private static double fallCam(double t) {
        int i = fallDistrict(t);
        if (i == 0 || t < FALL_START) return districtCam(0);
        double local = t - FALL_START - i * FALL_SEG;
        return districtCam(i - 1) + (districtCam(i) - districtCam(i - 1)) * ease(local / FALL_MOVE);
    }
    private static final double LITTER_DROP = 3.4;       // opening: when the passer-by drops a can
    private static final double LITTER_X = 290 - 34 * LITTER_DROP;   // ...and where it lands (world x)

    /** Shift: when the k-th new star pops in, after the dialogue box opens. */
    private static double starPopTime(int k) { return 0.5 + 0.45 * k; }

    /** Ripple: screen x of the wave; left of it the new timeline already shows. */
    private static int rippleEdge(double t) { return (int) Math.round(-14 + ease(clamp01((t - 0.25) / 2.2)) * (ART_W + 28)); }

    /** Opening: someone walks by and drops a can on the sidewalk without looking. */
    private void drawLitterbug(Graphics2D a, double t) {
        double x = 290 - t * 34;
        if (x > -20) {
            boolean holding = t < LITTER_DROP;
            town.townsperson(a, x, 28, 7, t, -1, true, holding ? StoryWorld.PROP_CAN : StoryWorld.PROP_NONE);
        }
        if (t < LITTER_DROP) return;
        double ft = t - LITTER_DROP;                               // falls, bounces once, then lies there
        double h = ft < 0.25 ? 6 * (1 - ft / 0.25) * (1 - ft / 0.25)
                : ft < 0.5 ? Math.sin((ft - 0.25) / 0.25 * Math.PI) * 2 : 0;
        int cx = town.sx(LITTER_X, 28), cy = StoryWorld.py(28, 0) - (int) Math.round(h);
        if (ft < 0.5) R(a, cx, cy - 2, 1, 2, 0xD9443A);
        else {
            R(a, cx - 1, cy - 1, 3, 1, 0xD9443A);
            R(a, cx + 1, cy - 1, 1, 1, 0xE8E8E8);
        }
    }

    /** Before / ripple / shift: the cleaner and Dr. Tala watching the district from the front. */
    private void drawShiftCast(Graphics2D a, double t, boolean cheer) {
        double wx = district * DW + 8;                            // left of the district, clear of its townsfolk
        drawTala(a, wx + 22, 24, false, t);
        int lift = 0;
        if (cheer && t > 0.4 && t < 2.2) lift = (int) Math.round(Math.abs(Math.sin((t - 0.4) * 7)) * 4);
        drawCleaner(a, wx, 20, 0, t, lift);
        if (cheer && t > 0.5 && t < 2.0) drawBubble(a, wx, 20, '!', t);
    }

    /** A speech bubble with "!" or "?" over a character standing at (wx, z). */
    private void drawBubble(Graphics2D a, double wx, double z, char mark, double t) {
        int x = town.sx(wx, z) - 3, y = StoryWorld.py(z, 0) - 27 - ((int) (t * 4) % 2);
        R(a, x - 1, y, 9, 9, 0x1E1A17);
        R(a, x, y + 1, 7, 7, 0xF4FAFF);
        R(a, x + 1, y + 9, 2, 1, 0x1E1A17);
        R(a, x + 2, y + 8, 1, 1, 0xF4FAFF);
        int ink = mark == '!' ? 0xD9443A : 0x3C7BC8;
        if (mark == '!') {
            R(a, x + 3, y + 2, 1, 3, ink);
            R(a, x + 3, y + 6, 1, 1, ink);
        } else {
            R(a, x + 2, y + 2, 3, 1, ink);
            R(a, x + 4, y + 3, 1, 1, ink);
            R(a, x + 3, y + 4, 1, 1, ink);
            R(a, x + 3, y + 6, 1, 1, ink);
        }
    }

    /** The front of the ripple: a glowing band with sparks rising off it. */
    private static void drawRippleWave(Graphics2D a, int edge, double t) {
        if (edge < -10 || edge > ART_W + 10) return;
        Composite old = a.getComposite();
        for (int k = 0; k < 10; k++) {
            a.setComposite(AlphaComposite.SrcOver.derive((float) (0.06 + 0.05 * (10 - k))));
            R(a, edge - k, 0, 1, ART_H, k < 3 ? 0xF4FAFF : 0x6FF0F0);
        }
        a.setComposite(AlphaComposite.SrcOver.derive(0.25f));
        R(a, edge, 0, 3, ART_H, 0xB070F0);
        a.setComposite(old);
        for (int i = 0; i < 26; i++) {
            double p = (t * 1.4 + i / 26.0) % 1;
            int x = edge - 6 + rnd(i, 21) % 12 + (int) Math.round(Math.sin(t * 5 + i) * 2);
            int y = (int) (ART_H - p * ART_H);
            int c = i % 3 == 0 ? 0xFFE070 : i % 3 == 1 ? 0xF4FAFF : 0x6FF0F0;
            R(a, x, y, 1, 1, c);
            if (i % 4 == 0) { R(a, x - 1, y, 3, 1, c); R(a, x, y - 1, 1, 3, c); }
        }
    }

    private void drawCleaner(Graphics2D a, double wx, double z, int row, double t) { drawCleaner(a, wx, z, row, t, 0); }

    private void drawCleaner(Graphics2D a, double wx, double z, int row, double t, int lift) {
        if (cleaner == null) {                                    // fallback figure
            int fx = town.sx(wx, z) - 8, fy = StoryWorld.py(z, 0) - 16 - lift;
            R(a, fx + 5, fy + 1, 6, 5, 0xE0A878);
            R(a, fx + 4, fy + 6, 8, 6, 0x3FB0A8);
            R(a, fx + 5, fy + 12, 6, 4, 0x3A3A48);
            return;
        }
        int frame = row == 0 ? (int) (t / 0.6) % 2 : (int) (t / 0.12) % 4;
        town.actor(a, cleaner[row][frame], wx, z, lift);
    }

    /** Dr. Tala: a four-frame walk cycle while walking, otherwise standing with a slow breath. */
    private void drawTala(Graphics2D a, double wx, double z, boolean walking, double t) {
        if (walking) {
            int f = (int) (t / 0.13) % 4;
            town.actor(a, talaFrames[1 + f], wx, z, f % 2);
        } else {
            town.actor(a, tala, wx, z, (int) (t / 0.8) % 2);
        }
    }

    private void drawPortal(Graphics2D a, double wx, double z, double open, double t) {
        int cx = town.sx(wx, z), cy = StoryWorld.py(z, 17);
        int rx = (int) Math.round(11 * open), ry = (int) Math.round(17 * open);
        if (rx <= 0) return;
        Composite old = a.getComposite();
        a.setComposite(AlphaComposite.SrcOver.derive((float) (0.35 + 0.1 * Math.sin(t * 6))));
        a.setColor(new Color(0xB070F0));
        a.fillOval(cx - rx - 6, StoryWorld.py(z, 0) - 4, (rx + 6) * 2, 7);       // glow on the ground
        a.setComposite(old);
        a.setColor(new Color(0x2A1048));
        a.fillOval(cx - rx, cy - ry, rx * 2, ry * 2);
        a.setColor(new Color(0x5A2A90));
        a.fillOval(cx - rx + 2, cy - ry + 3, rx * 2 - 4, ry * 2 - 6);
        int[] ring = {0x6FF0F0, 0xB070F0, 0xF4FAFF};
        for (int k = 0; k < 3; k++) {
            double r = 1 + k * 0.18;
            for (int p = 0; p < 26; p++) {
                double ang = p / 26.0 * Math.PI * 2 + t * (2.5 - k * 0.7) * (k % 2 == 0 ? 1 : -1);
                R(a, cx + (int) Math.round(Math.cos(ang) * rx * r), cy + (int) Math.round(Math.sin(ang) * ry * r), 1, 1, ring[(p + k) % ring.length]);
            }
        }
        for (int p = 0; p < 6; p++) {                             // swirl in the middle
            double ang = t * 4 + p, rr = (p % 3 + 1) / 4.0;
            R(a, cx + (int) (Math.cos(ang) * rx * rr), cy + (int) (Math.sin(ang) * ry * rr), 1, 1, 0xE8C8FF);
        }
    }

    /** Briefing: a pulsing beam of light marks the district on the 2050 map. */
    private void drawBeacon(Graphics2D a, double t) {
        int cx = town.sx(district * DW + DW / 2.0, 60), gy = StoryWorld.py(60, 0);
        Composite old = a.getComposite();
        float pulse = (float) (0.16 + 0.08 * Math.sin(t * 4));
        a.setComposite(AlphaComposite.SrcOver.derive(pulse));
        R(a, cx - 7, 0, 14, gy, 0xFFE070);
        a.setComposite(AlphaComposite.SrcOver.derive(pulse * 1.8f));
        R(a, cx - 2, 0, 4, gy, 0xFFF4C0);
        double ring = (t * 0.8) % 1;
        a.setComposite(AlphaComposite.SrcOver.derive((float) (0.8 * (1 - ring))));
        a.setColor(new Color(0xFFE070));
        int rw = (int) (16 + ring * 40), rh = rw / 3;
        a.drawOval(cx - rw / 2, gy - rh / 2, rw, rh);
        a.setComposite(old);
        int ay = 28 + (int) Math.round(Math.sin(time * 5) * 2);
        a.setColor(new Color(0x2A1E10));
        a.fillRect(cx - 4, ay - 1, 9, 1);
        a.setColor(new Color(0xFFE070));
        a.fillRect(cx - 3, ay, 7, 1);
        a.fillRect(cx - 2, ay + 1, 5, 1);
        a.fillRect(cx - 1, ay + 2, 3, 1);
        a.fillRect(cx, ay + 3, 1, 1);
    }

    /** Warp tunnel: turning squares rush past, star streaks, and a colour shift (blue = future, gold = past). */
    private void drawWarp(Graphics2D a, double t, boolean forward) {
        R(a, 0, 0, ART_W, ART_H, forward ? 0x0A0618 : 0x140A06);
        int cx = ART_W / 2, cy = ART_H / 2;
        int[] cols = forward ? new int[] {0x6FF0F0, 0xB070F0} : new int[] {0xFFE070, 0xF08A40};
        for (int k = 0; k < 7; k++) {
            double s = ((t * 0.9 + k / 7.0) % 1);
            double size = s * s * 300, ang = t * 0.7 * (k % 2 == 0 ? 1 : -1) + k * 0.4;
            int[] xs = new int[4], ys = new int[4];
            for (int c = 0; c < 4; c++) {
                double q = ang + c * Math.PI / 2;
                xs[c] = cx + (int) Math.round(Math.cos(q) * size);
                ys[c] = cy + (int) Math.round(Math.sin(q) * size * 0.6);
            }
            a.setColor(new Color(cols[k % 2]));
            a.drawPolygon(xs, ys, 4);
        }
        for (int i = 0; i < 70; i++) {
            double ang = rnd(i, 3) % 1000 / 1000.0 * Math.PI * 2;
            double speed = 0.6 + rnd(i, 5) % 100 / 100.0;
            double p = (t * speed + rnd(i, 7) % 100 / 100.0) % 1;
            double r1 = p * p * 220, r2 = r1 + 4 + p * 14;
            a.setColor(new Color(i % 5 == 0 ? cols[0] : 0xE8F4FF));
            a.drawLine(cx + (int) (Math.cos(ang) * r1), cy + (int) (Math.sin(ang) * r1),
                    cx + (int) (Math.cos(ang) * r2), cy + (int) (Math.sin(ang) * r2));
        }
        if (cleaner != null) {                                    // the cleaner tumbles through
            int bob = (int) Math.round(Math.sin(t * 5) * 3);
            a.drawImage(cleaner[0][(int) (t / 0.3) % 2], cx - 8, cy - 8 + bob, null);
        }
    }

    private void drawClock(Graphics2D a, int cx, int cy, int r, double t) {
        a.setColor(new Color(0x1A2A3A));
        a.fillOval(cx - r, cy - r, r * 2, r * 2);
        a.setColor(new Color(0x0E1824));
        a.fillOval(cx - r + 3, cy - r + 5, r * 2 - 4, r * 2 - 4);
        a.setColor(new Color(0x1E3448));
        a.fillOval(cx - r + 2, cy - r + 2, r * 2 - 4, r * 2 - 4);
        a.setColor(new Color(0x2DD4A5));
        a.setStroke(new BasicStroke(2));
        a.drawOval(cx - r, cy - r, r * 2, r * 2);
        a.setStroke(new BasicStroke(1));
        for (int h = 0; h < 12; h++) {
            double ang = h / 12.0 * Math.PI * 2;
            R(a, cx + (int) (Math.cos(ang) * (r - 5)) - 1, cy + (int) (Math.sin(ang) * (r - 5)) - 1, 2, 2, 0xFACC15);
        }
        double back = -t * 2.2;                                   // the hands run backwards: a time loop
        a.setColor(new Color(0xF4FAFF));
        a.drawLine(cx, cy, cx + (int) (Math.cos(back) * (r - 8)), cy + (int) (Math.sin(back) * (r - 8)));
        a.setColor(new Color(0xFACC15));
        a.drawLine(cx, cy, cx + (int) (Math.cos(back / 12) * (r - 14)), cy + (int) (Math.sin(back / 12) * (r - 14)));
        R(a, cx - 1, cy - 1, 3, 3, 0xF4FAFF);
    }

    /** Ash and soot drifting down over the 2050 wasteland. */
    private static void drawAsh(Graphics2D a, double t) {
        for (int i = 0; i < 40; i++) {
            int x = (int) Math.floorMod((long) (rnd(i, 11) % ART_W + t * (6 + i % 5) + Math.sin(t + i) * 4), ART_W);
            int y = (int) ((t * (10 + i % 7 * 2) + rnd(i, 12) % ART_H) % ART_H);
            R(a, x, y, 1, 1, i % 3 == 0 ? 0x9A8A7A : 0x5A4A40);
        }
    }

    private static void drawSparkles(Graphics2D a, int x0, int w, double t) {
        for (int i = 0; i < 22; i++) {
            double p = (t * 0.9 + i / 22.0) % 1;
            int x = x0 + rnd(i, 5) % w, y = (int) (StoryWorld.BASE - 20 - p * 110);
            int c = i % 3 == 0 ? 0xFFE070 : 0xF4FAFF;
            R(a, x, y, 1, 1, c);
            if (i % 2 == 0) { R(a, x - 1, y, 3, 1, c); R(a, x, y - 1, 1, 3, c); }
        }
    }

    private static void drawConfetti(Graphics2D a, double t) {
        int[] colors = {0xD9443A, 0xFFE070, 0x3C7BC8, 0x5FB33A, 0xF2A0C8, 0xF4FAFF};
        for (int i = 0; i < 50; i++) {
            int x = (i * 37) % ART_W + (int) Math.round(Math.sin(t * 2 + i) * 5);
            int y = (int) ((t * (18 + i % 7 * 3) + i * 13) % (StoryWorld.BASE));
            R(a, x, y, 1, (int) (t * 4 + i) % 2 + 1, colors[i % colors.length]);
        }
    }

    private static void drawBirds(Graphics2D a, double t) {
        for (int i = 0; i < 4; i++) {
            int x = (int) ((t * 22 + i * 90) % 360) - 20, y = 24 + i * 7 + (int) Math.round(Math.sin(t * 3 + i) * 2);
            int flap = (int) (t * 6 + i) % 2;
            R(a, x, y, 1, 1, 0x1E2A3A);
            R(a, x - 2, y - 1 + flap, 2, 1, 0x1E2A3A);
            R(a, x + 1, y - 1 + flap, 2, 1, 0x1E2A3A);
        }
    }

    private static void drawRainbow(Graphics2D a) {
        int[] bands = {0xE84A4A, 0xF09A30, 0xF2D23A, 0x5FB33A, 0x3C7BC8, 0x8A5AC8};
        Composite old = a.getComposite();
        a.setComposite(AlphaComposite.SrcOver.derive(0.4f));
        a.setStroke(new BasicStroke(2));
        int base = StoryWorld.py(80, 0);
        for (int k = 0; k < bands.length; k++) {
            int r = 120 - k * 2;
            a.setColor(new Color(bands[k]));
            a.drawArc(160 - r, base - r, r * 2, r * 2, 0, 180);
        }
        a.setStroke(new BasicStroke(1));
        a.setComposite(old);
    }

    private static void flash(Graphics2D a, double k) {
        Composite old = a.getComposite();
        a.setComposite(AlphaComposite.SrcOver.derive((float) clamp01(k)));
        R(a, 0, 0, ART_W, ART_H, 0xF4FAFF);
        a.setComposite(old);
    }

    private static void dim(Graphics2D a, double k) {
        Composite old = a.getComposite();
        a.setComposite(AlphaComposite.SrcOver.derive((float) k));
        R(a, 0, 0, ART_W, ART_H, 0x05080E);
        a.setComposite(old);
    }

    // ------------------------------------------------------------------ overlay text (screen space)

    private void drawOverlay(Graphics2D g, Shot s, int W, int H) {
        double t = shotTime;
        switch (s.scene()) {
            case TOWN -> caption(g, W, "MALINIS TOWN", "THE YEAR 2026", TITLE_GOLD);
            case WASTELAND -> caption(g, W, "MALINIS TOWN", "THE YEAR 2050", TITLE_RED);
            case MISSION -> caption(g, W, "BACK TO 2026", "THE DAY IT ALL STARTED", TITLE_GOLD);
            case WARP_FORWARD, WARP_BACK -> {
                boolean forward = s.scene() == Scene.WARP_FORWARD;
                double k = ease(clamp01(t / Math.max(0.1, s.auto() - 0.4)));
                int year = forward ? 2026 + (int) Math.round(24 * k) : 2050 - (int) Math.round(24 * k);
                String y = String.valueOf(year);
                text(g, y, (W - width(y, 10, true)) / 2, H / 2 - 150, 10, TITLE_GOLD);
                String sub = forward ? "TRAVELLING TO THE FUTURE..." : "RETURNING TO THE PRESENT...";
                text(g, sub, (W - width(sub, 2, false)) / 2, H / 2 - 64, 2, LIGHT);
            }
            case FALL -> {
                int year = 2026 + (int) Math.round(24 * clamp01((t - FALL_START) / (5 * FALL_SEG)));
                caption(g, W, "YEAR " + year, "ONE DISTRICT AT A TIME", TITLE_RED);
                for (int i = 0; i < 5; i++) {
                    int cx = sx(town.sx(i * DW + DW / 2.0, 60));
                    if (cx < -100 || cx > W + 100) continue;
                    boolean lost = t > fallDecay(i) + FALL_DECAY * 0.6;
                    String label = lost ? DISTRICT_SHORT[i] + " - LOST" : DISTRICT_SHORT[i];
                    text(g, label, cx - width(label, 3, true) / 2, 136, 3, lost ? RED : WHITE);
                }
            }
            case LOGO -> drawLogo(g, W, H, t);
            case BRIEFING -> {
                caption(g, W, "2050 FORECAST", "DISTRICT " + (district + 1) + " OF 5: " + DISTRICTS[district], TITLE_RED);
                drawTimelineMeter(g, W, 116);
            }
            case BEFORE -> {
                caption(g, W, "2050 - BEFORE", DISTRICTS[district] + (fromStars == 0 ? " - STILL LOST" : " - PARTLY RESTORED"), TITLE_RED);
                drawOutcomeCard(g, W, t);
            }
            case RIPPLE -> {
                String title = "THE TIMELINE IS SHIFTING";
                int dots = (int) (t * 3) % 4;
                text(g, title + ".".repeat(dots), (W - width(title, 4, true)) / 2, 40, 4, TITLE_GOLD);
                String sub = DISTRICTS[district] + " - 2050 IS BEING REWRITTEN";
                text(g, sub, (W - width(sub, 2, false)) / 2, 84, 2, LIGHT);
                drawTimelineMeter(g, W, 116);
            }
            case SHIFT -> {
                caption(g, W, "TIMELINE SHIFTED!", DISTRICTS[district] + " - 2050", TITLE_GOLD);
                int size = 4, gap = 10, iw = 9 * size;
                int total = 3 * iw + 2 * gap, x = (W - total) / 2, y = 112;
                for (int k = 0; k < 3; k++) {
                    boolean on = k < fromStars || (k < toStars && t >= starPopTime(k - fromStars));
                    int pop = 0;
                    if (k >= fromStars && k < toStars) {                  // a new star drops in with a bounce
                        double since = t - starPopTime(k - fromStars);
                        if (since >= 0 && since < 0.3) pop = (int) Math.round(Math.sin(since / 0.3 * Math.PI) * -10);
                    }
                    PixelFont.drawIcon(g, on ? PixelFont.STAR : PixelFont.STAR_EMPTY, x + k * (iw + gap), y + pop, size);
                }
                drawTimelineMeter(g, W, 162);
            }
            case FINALE -> caption(g, W, "MALINIS TOWN - 2050", "THE NEW TIMELINE", TITLE_GOLD);
            case THE_END -> drawTheEnd(g, W, H, t);
            default -> { }
        }
    }

    /** Before the shift: the run's result (how clean the district was left) as a small card. */
    private void drawOutcomeCard(Graphics2D g, int W, double t) {
        int cw = 360, ch = 92, x = (W - cw) / 2, y = 116;
        float in = (float) clamp01((t - 0.3) / 0.4);
        if (in <= 0) return;
        Graphics2D c = (Graphics2D) g.create();
        c.setComposite(AlphaComposite.SrcOver.derive(in));
        c.setColor(new Color(6, 10, 18, 200));
        c.fillRect(x - 3, y - 3, cw + 6, ch + 6);
        c.setColor(Constants.COLOR_PANEL_BORDER);
        c.fillRect(x - 1, y - 1, cw + 2, ch + 2);
        c.setColor(new Color(22, 32, 48, 240));
        c.fillRect(x, y, cw, ch);
        String head = "YOUR CLEANUP IN 2026";
        text(c, head, x + (cw - width(head, 2, true)) / 2, y + 12, 2, GOLD);
        int shownPct = (int) Math.round(cleanliness * ease(clamp01((t - 0.5) / 1.0)));
        String pct = shownPct + "% CLEAN";
        text(c, pct, x + (cw - width(pct, 3, true)) / 2, y + 36, 3, WHITE);
        int barW = cw - 48, bx = x + 24, by = y + 70;
        c.setColor(new Color(10, 16, 26));
        c.fillRect(bx - 2, by - 2, barW + 4, 12);
        c.setColor(new Color(60, 40, 30));
        c.fillRect(bx, by, barW, 8);
        c.setColor(shownPct >= LevelProgress.THREE_STAR_CLEANLINESS ? new Color(0x5FB33A) : new Color(0xE9C23A));
        c.fillRect(bx, by, barW * shownPct / 100, 8);
        int mark = bx + barW * LevelProgress.THREE_STAR_CLEANLINESS / 100;   // the three-star line
        c.setColor(Constants.COLOR_GOLD);
        c.fillRect(mark - 1, by - 3, 2, 14);
        c.dispose();
    }

    private void caption(Graphics2D g, int W, String title, String sub, PixelFont.Style style) {
        int tw = width(title, 4, true), y = 40;
        text(g, title, (W - tw) / 2, y, 4, style);
        text(g, sub, (W - width(sub, 2, false)) / 2, y + 44, 2, LIGHT);
    }

    /** "FUTURE RESTORED 47%" with a bar, from the stars earned (3 per district = 100%). */
    private void drawTimelineMeter(Graphics2D g, int W, int y) {
        double share = totalStars() / (5.0 * LevelProgress.MAX_STARS);
        Scene scene = shots.get(shot).scene();
        double gain = (toStars - fromStars) / (5.0 * LevelProgress.MAX_STARS);
        if (scene == Scene.BEFORE) share -= gain;                 // still the old future
        else if (scene == Scene.RIPPLE) share -= gain * (1 - ease(clamp01((shotTime - 0.25) / 2.2)));   // fills with the wave
        share = clamp01(share);
        String label = "FUTURE RESTORED " + (int) Math.round(share * 100) + "%";
        int barW = 320, barH = 14, x = (W - barW) / 2;
        text(g, label, (W - width(label, 2, true)) / 2, y, 2, WHITE);
        int by = y + 22;
        g.setColor(new Color(10, 16, 26));
        g.fillRect(x - 2, by - 2, barW + 4, barH + 4);
        g.setColor(new Color(60, 40, 30));
        g.fillRect(x, by, barW, barH);
        g.setColor(new Color(0x5FB33A));
        g.fillRect(x, by, (int) Math.round(barW * share), barH);
        g.setColor(new Color(0x8FD86A));
        g.fillRect(x, by, (int) Math.round(barW * share), 3);
        for (int i = 1; i < 5; i++) {
            g.setColor(new Color(10, 16, 26));
            g.fillRect(x + barW * i / 5 - 1, by, 2, barH);
        }
    }

    private void drawLogo(Graphics2D g, int W, int H, double t) {
        int scale = 10;
        String eco = "ECO", quest = "QUEST";
        int ew = width(eco, scale, true), qw = width(quest, scale, true), gap = scale * 3;
        int x = (W - ew - gap - qw) / 2, y = sy(36) + (int) Math.round(27 * sc) + 36;
        float reveal = (float) clamp01(t / 0.8);
        Graphics2D c = (Graphics2D) g.create();
        c.setComposite(AlphaComposite.SrcOver.derive(reveal));
        text(c, eco, x, y + (int) Math.round((1 - reveal) * 30), scale, TITLE_ECO);
        text(c, quest, x + ew + gap, y + (int) Math.round((1 - reveal) * 30), scale, TITLE_GOLD);
        String sub = "TIME LOOP CLEANER";
        text(c, sub, (W - width(sub, 4, true)) / 2, y + 7 * scale + 30, 4, WHITE);
        c.dispose();
        drawTimelineMeter(g, W, y + 7 * scale + 96);
        if (t > 1.6 && (int) (t * 2) % 2 == 0) {
            String go = "PRESS E TO BEGIN";
            text(g, go, (W - width(go, 3, true)) / 2, H - 140, 3, TITLE_GOLD);
        }
    }

    private void drawTheEnd(Graphics2D g, int W, int H, double t) {
        int y = H / 2 - 170;
        text(g, "THE END", (W - width("THE END", 9, true)) / 2, y, 9, TITLE_GOLD);
        String thanks = "THANK YOU FOR PLAYING ECOQUEST";
        text(g, thanks, (W - width(thanks, 3, true)) / 2, y + 100, 3, WHITE);
        int total = totalStars(), max = 5 * LevelProgress.MAX_STARS;
        String s = total + " / " + max;
        int iw = 9 * 4, sw = width(s, 3, true), sxp = (W - iw - 12 - sw) / 2;
        PixelFont.drawIcon(g, PixelFont.STAR, sxp, y + 150, 4);
        text(g, s, sxp + iw + 12, y + 158, 3, TITLE_GOLD);
        drawTimelineMeter(g, W, y + 210);
        String hint = total < max ? "REPLAY LEVELS FOR 3 STARS TO PERFECT THE FUTURE" : "A PERFECT FUTURE. MALINIS THANKS YOU!";
        text(g, hint, (W - width(hint, 2, false)) / 2, y + 280, 2, LIGHT);
        if (t > 1.5 && (int) (t * 2) % 2 == 0) {
            String go = "PRESS E TO CONTINUE";
            text(g, go, (W - width(go, 2, true)) / 2, H - 70, 2, GOLD);
        }
    }

    /** Dialogue box along the bottom: portrait, speaker, typed text, and the "next" key. */
    private void drawDialogue(Graphics2D g, Line l, int W, int H, boolean last, boolean ready) {
        int bw = Math.min(W - 80, 1100), bh = 156, bx = (W - bw) / 2, by = H - bh - 28;
        g.setColor(new Color(6, 10, 18, 200));
        g.fillRect(bx - 4, by - 4, bw + 8, bh + 8);
        g.setColor(Constants.COLOR_PANEL_BORDER);
        g.fillRect(bx - 2, by - 2, bw + 4, bh + 4);
        g.setColor(new Color(22, 32, 48, 245));
        g.fillRect(bx, by, bw, bh);

        int tx = bx + 24;
        BufferedImage portrait = TALA.equals(l.speaker()) ? tala
                : YOU.equals(l.speaker()) && cleaner != null ? cleaner[0][0] : null;
        if (portrait != null) {
            int ps = 112, px = bx + 20, py = by + (bh - ps) / 2;
            g.setColor(new Color(10, 16, 26));
            g.fillRect(px - 3, py - 3, ps + 6, ps + 6);
            g.setColor(TALA.equals(l.speaker()) ? new Color(0x3A2A5A) : new Color(0x1E4A3A));
            g.fillRect(px, py, ps, ps);
            g.drawImage(portrait, px + 8, py + 8, ps - 16, ps - 16, null);
            tx = px + ps + 24;
        }
        int ty = by + 20;
        if (l.speaker() != null) {
            text(g, l.speaker(), tx, ty, 2, GOLD);
            ty += 30;
        } else ty += 12;

        String full = clean(l.text());
        int shown = Math.min(full.length(), visibleChars());
        int maxW = bx + bw - 24 - tx, done = 0;
        for (String row : wrap(full, maxW)) {
            if (done >= shown) break;
            String part = row.substring(0, Math.min(row.length(), shown - done));
            text(g, part, tx, ty, 2, WHITE);
            done += row.length() + 1;
            ty += 24;
        }
        if (ready && shown >= full.length() && (int) (time * 2.5) % 2 == 0) {
            String hint = last ? "CONTINUE" : "NEXT";
            int hw = width(hint, 2, false), kx = bx + bw - 24 - hw - 30, ky = by + bh - 32;
            keyCap(g, "E", kx, ky);
            text(g, hint, kx + 30, ky + 4, 2, LIGHT);
        }
    }

    private static void keyCap(Graphics2D g, String key, int x, int y) {
        g.setColor(new Color(12, 18, 28));
        g.fillRect(x, y + 2, 22, 22);
        g.setColor(new Color(214, 224, 234));
        g.fillRect(x, y, 22, 21);
        g.setColor(new Color(160, 174, 192));
        g.fillRect(x, y + 17, 22, 3);
        text(g, key, x + (22 - width(key, 2, false)) / 2, y + 4, 2, DARK);
    }

    private static List<String> wrap(String s, int maxW) {
        List<String> rows = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        for (String word : s.split(" ")) {
            if (word.isEmpty()) continue;
            String tryRow = row.length() == 0 ? word : row + " " + word;
            if (width(tryRow, 2, true) > maxW && row.length() > 0) {
                rows.add(row.toString());
                row = new StringBuilder(word);
            } else row = new StringBuilder(tryRow);
        }
        if (row.length() > 0) rows.add(row.toString());
        return rows;
    }

    // ------------------------------------------------------------------ text

    private static final Color SHADOW = new Color(10, 16, 26);
    private static final PixelFont.Style WHITE = flat(new Color(236, 240, 228), true);
    private static final PixelFont.Style LIGHT = flat(Constants.COLOR_TEXT_LIGHT, false);
    private static final PixelFont.Style DIM = flat(Constants.COLOR_TEXT_DIM, false);
    private static final PixelFont.Style GOLD = flat(Constants.COLOR_GOLD, true);
    private static final PixelFont.Style RED = flat(new Color(255, 112, 103), true);
    private static final PixelFont.Style DARK = new PixelFont.Style(SHADOW, SHADOW, null, null, 0, null, false);
    private static final PixelFont.Style TITLE_ECO = new PixelFont.Style(
            new Color(178, 244, 120), new Color(36, 148, 82), new Color(220, 255, 170),
            new Color(22, 84, 52), 2, new Color(10, 28, 18), true);
    private static final PixelFont.Style TITLE_GOLD = new PixelFont.Style(
            new Color(255, 238, 118), new Color(244, 146, 36), new Color(255, 252, 200),
            new Color(140, 72, 22), 2, new Color(40, 20, 8), true);
    private static final PixelFont.Style TITLE_RED = new PixelFont.Style(
            new Color(255, 150, 120), new Color(200, 60, 44), new Color(255, 210, 190),
            new Color(100, 30, 20), 2, new Color(30, 8, 6), true);

    private static PixelFont.Style flat(Color c, boolean bold) {
        return new PixelFont.Style(c, c, null, SHADOW, 1, null, bold);
    }

    /** Upper case, keeping only the characters the pixel font has. */
    private static String clean(String s) {
        StringBuilder out = new StringBuilder();
        for (char ch : s.toCharArray()) {
            char up = Character.toUpperCase(ch);
            if ((up >= 'A' && up <= 'Z') || (up >= '0' && up <= '9') || " &-.,:!?/+()[]%_@<>=".indexOf(up) >= 0) out.append(up);
        }
        return out.toString();
    }

    private static void text(Graphics2D g, String s, int x, int y, int scale, PixelFont.Style st) {
        PixelFont.draw(g, clean(s), x, y, scale, st);
    }

    private static int width(String s, int scale, boolean bold) {
        return PixelFont.width(clean(s), scale, bold);
    }

    // ------------------------------------------------------------------ sprites

    /**
     * Dr. Tala Reyes: lab coat, goggles pushed up on her forehead, a glowing time remote in one
     * hand. 16x16 like the cleaner. [0] standing, [1..4] a walk cycle (legs and coat tails).
     */
    private static BufferedImage[] talaSprites() {
        String[] body = {
            "....kkkkkkk.....",
            "...khhhhhhhk....",
            "..khhhhhhhhhk...",
            "..khgggkgggkhk..",
            "..khsssssssshk..",
            "..khsesssseshk..",
            "...ksssssssk....",
            "....kssmssk.....",
            "...kwwkbbkwwk...",
            "..kwwwwbbwwwwk..",
            "..kwcwwbbwwcwk..",
            "..kscwwwwwwcsdk.",
            "...kwwwwwwwwkd..",
        };
        String[][] legs = {
            {"...kwwkppkwwk...", "....kpk..kpk....", "....kok..kok...."},   // standing
            {"...kwwkppkwwk...", "...kpk...kpk....", "..kok.....kok..."},   // stride
            {"...kwwkppkwk....", ".....kpkkpk.....", ".....kokkok....."},   // passing
            {"....kwkppkwwk...", "....kpk...kpk...", "...kok.....kok.."},   // other stride
            {"...kwkppkwwk....", ".....kpkkpk.....", ".....kokkok....."},   // passing
        };
        String keys = "khgsemwcbpod";
        int[] colors = {0x1E1A17, 0x2A1E18, 0x6FD0E0, 0xE0A878, 0x1E1A17, 0xB05040, 0xF4F4F0, 0xC8CCD0, 0x8A5AC8, 0x3A3A48, 0x222222, 0x6FF0F0};
        BufferedImage[] out = new BufferedImage[legs.length];
        for (int f = 0; f < legs.length; f++) {
            BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 16; y++) {
                String row = y < body.length ? body[y] : legs[f][y - body.length];
                for (int x = 0; x < row.length() && x < 16; x++) {
                    int k = keys.indexOf(row.charAt(x));
                    if (k >= 0) img.setRGB(x, y, 0xFF000000 | colors[k]);
                }
            }
            out[f] = img;
        }
        return out;
    }

    private static BufferedImage[][] loadCleaner(String sheetName) {
        String dir = System.getProperty("user.dir");
        for (String name : new String[] {sheetName, "spritesheet.png"}) {
            for (File f : new File[] {new File(dir, "assets/" + name), new File(dir, "bin/assets/" + name)}) {
                if (!f.isFile()) continue;
                try {
                    BufferedImage sheet = ImageIO.read(f);
                    if (sheet == null || sheet.getWidth() < 64 || sheet.getHeight() < 80) continue;
                    BufferedImage[][] frames = new BufferedImage[5][4];
                    for (int r = 0; r < 5; r++)
                        for (int c = 0; c < 4; c++) frames[r][c] = sheet.getSubimage(c * 16, r * 16, 16, 16);
                    return frames;
                } catch (IOException e) {
                    System.err.println("Story: could not read " + f + ": " + e.getMessage());
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ math

    /** How restored a district looks in 2050: nothing until cleared, then 70% / 85% / 100% by stars. */
    private static double restoreFor(int stars) { return stars <= 0 ? 0 : 0.55 + 0.15 * Math.min(3, stars); }

    private double[] restoreAll() {
        double[] r = new double[5];
        for (int i = 0; i < 5; i++) r[i] = restoreFor(stars[i]);
        return r;
    }

    private int totalStars() {
        int total = 0;
        for (int s : stars) total += s;
        return total;
    }

    private static double[] all(double v) { return new double[] {v, v, v, v, v}; }
    private static int clampLevel(int level) { return Math.max(0, Math.min(4, level)); }
    private static int[] copy(int[] s) {
        int[] out = new int[5];
        if (s != null) System.arraycopy(s, 0, out, 0, Math.min(5, s.length));
        return out;
    }
    private static double clamp01(double v) { return Math.max(0, Math.min(1, v)); }
    private static double ease(double v) { double t = clamp01(v); return t * t * (3 - 2 * t); }

    private static int rnd(int n, int seed) { return StoryWorld.rnd(n, seed); }

    private static void R(Graphics2D g, int x, int y, int w, int h, int rgb) {
        g.setColor(new Color(rgb));
        g.fillRect(x, y, w, h);
    }
}
