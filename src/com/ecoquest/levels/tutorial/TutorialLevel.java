package com.ecoquest.levels.tutorial;

import com.ecoquest.ui.SoundFx;
import com.ecoquest.ui.SoundFx.Sound;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import com.ecoquest.world.Garbage;
import com.ecoquest.world.GarbageType;
import com.ecoquest.world.HudArt;
import com.ecoquest.world.Level;
import com.ecoquest.world.Player;
import com.ecoquest.world.TileType;
import com.ecoquest.world.TrashBin;
import com.ecoquest.world.props.FlowerBed;
import com.ecoquest.world.props.Hedge;
import com.ecoquest.world.props.House;
import com.ecoquest.world.props.LampPost;
import com.ecoquest.world.props.Mailbox;
import com.ecoquest.world.props.Tree;

import static com.ecoquest.world.Config.COLS;
import static com.ecoquest.world.Config.TILE;
import static com.ecoquest.world.props.House.Style.SLATE;

/**
 * Tutorial - the Training Yard. A small, quiet map (no boss, no timer) that walks a first-time
 * player through the game one step at a time, with an instruction card in the bottom-left corner
 * and bouncing arrows over whatever to use next:
 * <ol>
 *   <li>walk (WASD / arrows) and run (Shift, the Run bar);</li>
 *   <li>pick up litter (E / Space), the four bins and their colours, sort into the right bin;</li>
 *   <li>carry several items, switch the selected one (Q / Tab), hazardous waste;</li>
 *   <li>hearts and healing potions (H), the scanner (F), how a level is won (Clean meter, boss);</li>
 *   <li>a final test: clean the whole yard.</li>
 * </ol>
 * Info steps wait for Enter. The tutorial cannot be lost: hearts are refilled before they run out.
 * Finishing it ends the level like any other (the game then pays the potion reward).
 */
public class TutorialLevel extends Level {

    /** Litter scattered for the final test. */
    public static final int FINAL_LITTER = 6;
    /** Seconds a finished step stays on screen (with "Nice!") before the next one. */
    private static final double STEP_PAUSE = 0.9;
    private static final double MOVE_DISTANCE = 56;   // world px to walk in the first step
    private static final double RUN_SECONDS = 0.8;

    private static final int HOUSE_COL = 2, HOUSE_ROW = 2;
    private static final int PATH_ROW = 9;
    /** The bins stand on a small stone plaza: biodegradable, recyclable, non-recyclable, hazardous. */
    private static final int BIN_COL = 21, BIN_ROW = 7;

    private enum Step {
        MOVE("Walking", false),
        RUN("Running", false),
        PICK_UP("Picking up litter", false),
        BINS("The four bins", true),
        SORT("Sorting", false),
        BAG("Your bag", false),
        SWITCH("Switching items", false),
        HEALTH("Hearts and potions", true),
        SCANNER("The scanner", true),
        GOAL("How a level works", true),
        FINAL("Final test", false);

        final String title;
        final boolean info;   // waits for Enter instead of an action

        Step(String title, boolean info) {
            this.title = title;
            this.info = info;
        }
    }

    private Step step;
    private double doneTimer;          // >0 while a finished step shows "Nice!"
    private double moved, runTime;
    private double lastX = Double.NaN, lastY;
    private int finalPlaced = FINAL_LITTER;
    private boolean confirmRequested;
    private double clock;              // animation time for the arrows
    private Player lastPlayer;

    @Override public String getName() { return "Tutorial: Training Yard"; }
    /** The training card already teaches the bins, so no trash guide here. */
    @Override public boolean hasTrashGuide() { return false; }
    @Override public String introMessage() { return "Welcome to the Training Yard! Follow the card in the corner."; }
    @Override public String clearMessage() { return "Training complete!"; }
    /** Practice only: no level-clear coins. The reward (healing potions) is paid by the game. */
    @Override public int clearReward() { return 0; }
    @Override public boolean canFinish() { return step == Step.FINAL && doneTimer <= 0; }

    /** The Clean meter follows the training litter: 1 bottle, 3 mixed pieces, then the final test. */
    @Override
    public int cleanliness() {
        int total = 4 + finalPlaced;
        return Math.max(0, Math.min(100, getSortedCorrect() * 100 / total));
    }

    // ------------------------------------------------------------------ map

    @Override
    protected void buildTerrain() {
        step = Step.MOVE;
        doneTimer = 0;
        moved = runTime = 0;
        lastX = Double.NaN;
        finalPlaced = FINAL_LITTER;
        confirmRequested = false;

        fill(TileType.PATH, 1, PATH_ROW, COLS - 2, PATH_ROW);               // main stone path
        fill(TileType.PATH, BIN_COL - 1, BIN_ROW - 1, BIN_COL + 4, PATH_ROW + 1);   // bin plaza
        spawnCol = 6;
        spawnRow = PATH_ROW;

        // Keep litter out from under the instruction card (bottom-left), the bag (bottom-centre)
        // and the top HUD chips, so every piece stays visible.
        noLitterZones.add(new Rectangle2D.Double(0, 11 * TILE, 13 * TILE, 7 * TILE));
        noLitterZones.add(new Rectangle2D.Double(12 * TILE, 15 * TILE, 8 * TILE, 3 * TILE));
        noLitterZones.add(new Rectangle2D.Double(0, 0, COLS * TILE, 3 * TILE));
    }

    @Override
    protected void buildProps() {
        // fence along the back, trees behind it
        props.add(new Hedge(0, 0, COLS, true));
        for (int x : new int[] {-6, 120, 236, 380, 470}) props.add(new Tree(x, -8));

        // the training hut, with a path from its door down to the main path
        House hut = new House(HOUSE_COL, HOUSE_ROW, 5, SLATE, false);
        props.add(hut);
        props.add(new FlowerBed(HOUSE_COL * TILE + 3, hut.baseY() + 1, 16));
        props.add(new FlowerBed(hut.doorPixelX() + 10, hut.baseY() + 1, 14));
        fill(TileType.PATH, hut.doorTileCol(), HOUSE_ROW + 4, hut.doorTileCol(), PATH_ROW - 1);
        props.add(new Mailbox((hut.doorTileCol() + 1) * TILE + 2, (HOUSE_ROW + 4) * TILE + 3, 0x2F6FD0));

        // a few trees and lamps around the yard (none on the path or the plaza)
        props.add(new Tree(150, 50));
        props.add(new Tree(410, 30));
        props.add(new Tree(470, 170));
        props.add(new Tree(330, 200));
        props.add(new Tree(20, 120));
        for (int c : new int[] {10, 16, 28}) props.add(new LampPost(c * TILE + 5, (PATH_ROW - 1) * TILE - 2));
        props.add(new FlowerBed(BIN_COL * TILE - 4, (BIN_ROW - 1) * TILE - 2, 70));
        props.add(new Hedge(27, 13, 4, false));
        props.add(new Hedge(15, 13, 3, false));
    }

    @Override
    protected void buildBins() {
        bins.add(new TrashBin(GarbageType.BIODEGRADABLE, BIN_COL, BIN_ROW));
        bins.add(new TrashBin(GarbageType.RECYCLABLE, BIN_COL + 1, BIN_ROW));
        bins.add(new TrashBin(GarbageType.NON_RECYCLABLE, BIN_COL + 2, BIN_ROW));
        bins.add(new TrashBin(GarbageType.HAZARDOUS, BIN_COL + 3, BIN_ROW));
    }

    /** The yard starts clean; each step drops the litter it needs. */
    @Override
    protected void buildGarbage() { }

    private void place(GarbageType type, int variant, double x, double y) {
        double[] spot = litterSpotNear(x, y, 40);
        garbage.add(new Garbage(type, variant, spot[0], spot[1]));
    }

    // ------------------------------------------------------------------ steps

    @Override
    public void onConfirm() {
        confirmRequested = true;
    }

    @Override
    public void update(double dt, Player player) {
        lastPlayer = player;
        clock += dt;
        boolean confirm = confirmRequested;
        confirmRequested = false;

        // the tutorial can't be lost: refill the hearts before the last one goes
        if (player.getHealth() < 2) {
            player.heal(player.getMaxHealth());
            announce("Training rule: your hearts were refilled. In a real level you would lose them!");
        }

        if (Double.isNaN(lastX)) {
            lastX = player.getX();
            lastY = player.getY();
        }
        double stepMoved = Math.hypot(player.getX() - lastX, player.getY() - lastY);
        lastX = player.getX();
        lastY = player.getY();

        if (doneTimer > 0) {
            doneTimer -= dt;
            if (doneTimer <= 0) advance();
            return;
        }

        boolean done = switch (step) {
            case MOVE -> (moved += stepMoved) >= MOVE_DISTANCE;
            case RUN -> (runTime += player.isRunning() && stepMoved > 0 ? dt : 0) >= RUN_SECONDS;
            case PICK_UP -> !player.bagEmpty() || getSortedCorrect() >= 1;
            case SORT -> getSortedCorrect() >= 1;
            case BAG -> garbageLeft() == 0;
            case SWITCH -> getSortedCorrect() >= 4;
            case FINAL -> false;     // finished by the game once the yard is clean
            default -> step.info && confirm;
        };
        if (done) {
            doneTimer = STEP_PAUSE;
            SoundFx.play(step.info ? Sound.BLIP : Sound.COIN);
        }
    }

    private void advance() {
        step = Step.values()[Math.min(Step.values().length - 1, step.ordinal() + 1)];
        switch (step) {
            case PICK_UP -> place(GarbageType.RECYCLABLE, 1, 12 * TILE + 4, PATH_ROW * TILE + 4);    // bottle
            case BAG -> {
                place(GarbageType.BIODEGRADABLE, 0, 14 * TILE + 4, 12 * TILE + 4);   // banana peel
                place(GarbageType.NON_RECYCLABLE, 1, 18 * TILE + 4, 4 * TILE + 4);   // chip bag
                place(GarbageType.HAZARDOUS, 0, 28 * TILE + 4, 11 * TILE + 4);       // battery
            }
            case FINAL -> finalPlaced = Math.max(1, addWaveLitter(FINAL_LITTER));
            default -> { }
        }
    }

    // ------------------------------------------------------------------ card text

    private String body() {
        return switch (step) {
            case MOVE -> "Walk around the yard with W A S D or the ARROW keys.";
            case RUN -> "Hold SHIFT while walking to run. Running drains the RUN bar (top left); "
                    + "it refills when you walk. Run out and you must rest before running again.";
            case PICK_UP -> "Litter is lying on the path. Walk up to the bottle (follow the arrow) and press O "
                    + "or LEFT CLICK to pick it up. Every piece picked up pays a coin.";
            case BINS -> "Every piece of litter belongs in one of four bins. Match the litter to the bin colour:";
            case SORT -> "A bottle is RECYCLABLE. Walk next to the BLUE bin and press P or RIGHT CLICK to throw it in. "
                    + "A wrong bin costs 1 heart and the item falls back out.";
            case BAG -> "Your BAG (bottom of the screen) holds up to " + (lastPlayer == null ? 5 : lastPlayer.getCapacity())
                    + " items. Pick up all 3 new pieces of litter before sorting them.";
            case SWITCH -> "Press Q or TAB to choose which item to throw - the selected slot is outlined. "
                    + "The arrow shows its bin. Batteries are HAZARDOUS (red bin) and pay double!";
            case HEALTH -> "HEARTS (top left) are your health. Wrong bins and boss attacks cost hearts; lose them all "
                    + "and the level is lost. Press H to drink a HEALING POTION (+1 heart). Potions are sold in the SHOP.";
            case SCANNER -> "Can't find the last pieces? Press F to use a SCANNER: it marks the litter around you for "
                    + "10 seconds. Litter Pickers get one free scan per level; scanners are also sold in the SHOP.";
            case GOAL -> "In every level, sort ALL the litter to fill the CLEAN meter (top). Near the end a BOSS "
                    + "appears - its HP is the litter left, so keep sorting while you dodge it. "
                    + "Clear a level to earn coins and up to 3 stars.";
            case FINAL -> "Final test: clean the whole yard! Pick up and sort every piece of litter. "
                    + "Finish your first training to earn 2 HEALING POTIONS.";
        };
    }

    /** Key caps shown under the text, as {key, label} pairs. */
    private String[][] keys() {
        return switch (step) {
            case MOVE -> new String[][] {{"W", ""}, {"A", ""}, {"S", ""}, {"D", "Walk"}, {"Arrows", "Walk"}};
            case RUN -> new String[][] {{"Shift", "Hold to run"}};
            case PICK_UP -> new String[][] {{"O", "Pick up"}, {"L-Click", "Pick up"}};
            case SORT -> new String[][] {{"P", "Throw in bin"}, {"R-Click", "Throw in bin"}};
            case BAG, SWITCH -> new String[][] {{"O", "Get"}, {"P", "Throw"}, {"Q", "Switch"}, {"Tab", "Switch"}};
            case HEALTH -> new String[][] {{"H", "Healing potion"}};
            case SCANNER -> new String[][] {{"F", "Scanner"}};
            case FINAL -> new String[][] {{"O", "Get"}, {"P", "Throw"}, {"Q", "Switch"}, {"F", "Scan"}, {"Esc", "Menu"}};
            default -> new String[0][];
        };
    }

    private String progress() {
        return switch (step) {
            case MOVE -> "Walked " + Math.min(100, (int) (moved * 100 / MOVE_DISTANCE)) + "%";
            case RUN -> "Ran " + Math.min(100, (int) (runTime * 100 / RUN_SECONDS)) + "%";
            case PICK_UP -> "Bottle picked up: 0/1";
            case SORT -> lastPlayer != null && lastPlayer.bagEmpty() ? "Pick the bottle up again" : "Sorted: 0/1";
            case BAG -> "Picked up: " + (3 - garbageLeft()) + "/3";
            case SWITCH -> "Sorted: " + Math.max(0, getSortedCorrect() - 1) + "/3";
            case FINAL -> "Litter left: " + garbageLeft() + (lastPlayer != null && !lastPlayer.bagEmpty()
                    ? "  (+" + lastPlayer.getBag().size() + " in bag)" : "");
            default -> "";
        };
    }

    // ------------------------------------------------------------------ drawing

    private static final int CARD_W = 390, PAD = 14;
    private static final double TXT = 1.5;
    private static final int LINE = 15;
    private static final String[][] LEGEND = {
        {"Green", "Biodegradable", "food scraps, peels, leaves"},
        {"Blue", "Recyclable", "cans, bottles, paper, boxes"},
        {"Gray", "Non-recyclable", "wrappers, chip bags, foam"},
        {"Red", "Hazardous", "batteries, paint, chemicals"},
    };
    private static final GarbageType[] LEGEND_TYPES = {
        GarbageType.BIODEGRADABLE, GarbageType.RECYCLABLE, GarbageType.NON_RECYCLABLE, GarbageType.HAZARDOUS
    };

    /** World: the level, then bouncing arrows over whatever to use next. */
    @Override
    public void draw(Graphics2D g, Player player) {
        super.draw(g, player);
        if (doneTimer > 0) return;
        for (double[] t : arrowTargets(player)) arrow(g, t[0], t[1]);
    }

    private List<double[]> arrowTargets(Player player) {
        List<double[]> out = new ArrayList<>();
        switch (step) {
            case BINS -> { for (TrashBin b : bins) out.add(new double[] {b.centerX(), b.getY()}); }
            case PICK_UP, BAG -> { for (Garbage gb : garbage) out.add(new double[] {gb.centerX(), gb.getY()}); }
            case SORT, SWITCH -> {
                if (!player.bagEmpty()) {
                    for (TrashBin b : bins) {
                        if (b.getType() == player.selectedItem()) out.add(new double[] {b.centerX(), b.getY()});
                    }
                } else {
                    for (Garbage gb : garbage) out.add(new double[] {gb.centerX(), gb.getY()});
                }
            }
            case FINAL -> {   // a nudge for the last pieces
                if (garbage.size() <= 2) for (Garbage gb : garbage) out.add(new double[] {gb.centerX(), gb.getY()});
            }
            default -> { }
        }
        return out;
    }

    /** A small yellow arrow pointing down at (x, topY), bobbing. */
    private void arrow(Graphics2D g, double x, double topY) {
        int bob = (int) Math.round(Math.sin(clock * 6) * 1.5);
        int cx = (int) Math.round(x), tip = (int) Math.round(topY) - 3 + bob;
        g.setColor(new Color(40, 24, 6));            // dark outline: shaft, head, point
        g.fillRect(cx - 4, tip - 9, 9, 4);
        g.fillRect(cx - 2, tip - 13, 5, 5);
        g.fillRect(cx - 1, tip - 5, 3, 5);
        g.setColor(new Color(255, 214, 60));
        g.fillRect(cx - 3, tip - 8, 7, 2);
        g.fillRect(cx - 2, tip - 6, 5, 1);
        g.fillRect(cx - 1, tip - 5, 3, 1);
        g.fillRect(cx, tip - 4, 1, 2);
        g.fillRect(cx - 1, tip - 12, 3, 4);
    }

    /** Screen: the instruction card in the bottom-left corner. */
    @Override
    public void drawOverlay(Graphics2D g, int screenW, int screenH) {
        Graphics2D c = (Graphics2D) g.create();
        int textW = CARD_W - PAD * 2;
        List<String> lines = wrap(body(), textW);
        String[][] keys = keys();
        String prog = progress();

        int h = PAD + 14 + 8 + HudArt.textH(2) + 10 + lines.size() * LINE;
        if (step == Step.BINS) h += 6 + LEGEND.length * 32;
        if (keys.length > 0) h += 10 + 24;
        h += 12 + 18 + PAD;
        int x = 12, y = screenH - 12 - h;

        HudArt.plate(c, x, y, CARD_W, h, false);
        int ty = y + PAD;
        // header: "Training 3/11" and step dots
        int index = step.ordinal() + 1, count = Step.values().length;
        HudArt.text(c, "Training " + index + "/" + count, x + PAD, ty, TXT, HudArt.TEAL_TEXT);
        for (int i = 0; i < count; i++) {
            int dx = x + CARD_W - PAD - (count - i) * 12 + 4;
            c.setColor(i < step.ordinal() || (i == step.ordinal() && doneTimer > 0) ? HudArt.TEAL
                    : i == step.ordinal() ? new Color(250, 204, 21) : new Color(52, 64, 82));
            c.fillRect(dx, ty + 2, 8, 8);
        }
        ty += 14 + 8;
        HudArt.text(c, step.title, x + PAD, ty, 2, HudArt.GOLD_TEXT);
        ty += HudArt.textH(2) + 10;
        for (String line : lines) {
            HudArt.text(c, line, x + PAD, ty, TXT, HudArt.LIGHT);
            ty += LINE;
        }

        if (step == Step.BINS) {
            ty += 6;
            for (int i = 0; i < LEGEND.length; i++) {
                Color col = new Color(LEGEND_TYPES[i].getColor());
                c.setColor(new Color(10, 16, 26));
                c.fillRect(x + PAD, ty, 20, 20);
                c.setColor(col);
                c.fillRect(x + PAD + 2, ty + 2, 16, 16);
                c.setColor(col.brighter());
                c.fillRect(x + PAD + 2, ty + 2, 16, 3);
                HudArt.text(c, LEGEND[i][0] + ": " + LEGEND[i][1], x + PAD + 30, ty + 1, TXT, HudArt.WHITE);
                HudArt.text(c, LEGEND[i][2], x + PAD + 30, ty + 15, TXT, HudArt.DIM);
                ty += 32;
            }
        }

        if (keys.length > 0) {
            ty += 10;
            int kx = x + PAD;
            for (String[] k : keys) {
                kx += HudArt.key(c, k[0], kx, ty, TXT) + 5;
                if (!k[1].isEmpty()) {
                    HudArt.text(c, k[1], kx, ty + 4, TXT, HudArt.LIGHT);
                    kx += HudArt.width(k[1], TXT, HudArt.LIGHT) + 12;
                }
            }
            ty += 24;
        }

        // footer: progress, "press Enter", or "Nice!"
        ty += 12;
        c.setColor(new Color(71, 85, 105));
        c.fillRect(x + PAD, ty - 6, CARD_W - PAD * 2, 1);
        if (doneTimer > 0) {
            HudArt.text(c, "Nice! " + (step == Step.FINAL ? "" : "Next step..."), x + PAD, ty + 2, TXT, HudArt.TEAL_TEXT);
        } else if (step.info) {
            int kx = x + PAD;
            HudArt.text(c, "Press", kx, ty + 4, TXT, HudArt.LIGHT);
            kx += HudArt.width("Press", TXT, HudArt.LIGHT) + 6;
            kx += HudArt.key(c, "Enter", kx, ty, TXT) + 6;
            HudArt.text(c, "to continue", kx, ty + 4, TXT, HudArt.LIGHT);
        } else {
            HudArt.text(c, prog, x + PAD, ty + 2, TXT, HudArt.GOLD_TEXT);
        }
        c.dispose();
    }

    private static List<String> wrap(String text, int maxW) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (word.isEmpty()) continue;
            String attempt = line.length() == 0 ? word : line + " " + word;
            if (HudArt.width(attempt, TXT, HudArt.LIGHT) > maxW && line.length() > 0) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(attempt);
            }
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }
}
