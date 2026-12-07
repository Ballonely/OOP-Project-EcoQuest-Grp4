package com.ecoquest.levels.market;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import com.ecoquest.world.Entity;
import com.ecoquest.world.Garbage;
import com.ecoquest.world.GarbageType;
import com.ecoquest.world.Level;
import com.ecoquest.world.PixelCanvas;
import com.ecoquest.world.Player;
import com.ecoquest.world.TrashBin;
import com.ecoquest.world.boss.BossCore;
import com.ecoquest.world.boss.BossEvolution;
import com.ecoquest.world.boss.BossParticles;
import com.ecoquest.world.boss.TrashBoss;
import com.ecoquest.world.props.Car;
import com.ecoquest.world.props.LampPost;
import com.ecoquest.world.props.Puddle;
import com.ecoquest.world.props.RottenPile;
import com.ecoquest.world.props.StaticBlock;
import com.ecoquest.world.props.Tree;

import static com.ecoquest.world.Config.*;

/**
 * Level 3: Town Market, running on the shared engine like every other level.
 *
 * <p>The art and layout live in {@link MarketArt}, in world pixels on the shared 16 px tile grid,
 * using the same paving, trees, lamps and puddles as the other levels. The hand carts and the
 * Waste King (from its spritesheet, see {@link WasteKingSprites}) are drawn by their own classes.
 * Rules (the Level 1 boss rules, see {@link TrashBoss}):
 * <ul>
 *   <li>Litter keeps spawning while you work (enough to reach {@value #TARGET} sorts), scattered
 *       over the whole market, until the Waste King shows up at 60% clean. Cleanliness is the share
 *       of all trash sorted so far: new pieces, thrown bags and wrong sorts lower it.
 *       It rises in the plaza and dumps {@value #KING_DUMP} pieces around its heap.</li>
 *   <li>From then on its life is the trash left: every correct sort takes 1 HP, and it throws
 *       garbage bags (faster in phase 2 and 3) that cost 1 HP on a hit and burst into new trash.</li>
 *   <li>The market is saved once the Waste King is beaten and every piece is sorted. There is no
 *       time limit; you lose only when your health runs out.</li>
 *   <li>Every wrong bin drops one extra piece of trash (around the Waste King once it is out).</li>
 *   <li>Every 10 correct sorts clears an area for +{@value #AREA_BONUS} coins; defeating the Waste
 *       King pays +{@value #KING_REWARD} (+{@value #SPOTLESS_BONUS} more with at most 2
 *       wrong bins all run).</li>
 *   <li>Hand carts roll along three lanes: they stun you briefly and knock your selected item out of the bag.</li>
 *   <li>Puddles slow you down.</li>
 * </ul>
 */
public final class Level3Market extends Level {
    /** Layout space to world (both 512x288, so 1). */
    static final double S = (double) WORLD_W / MarketArt.W;
    /** Size of the cart and Waste King sprites (drawn for an 800 px wide map) in the world. */
    static final double SPRITE = 0.64;

    /** Correct sorts that count as a 100% clean market. */
    private static final int TARGET = 55;
    private static final int START_ITEMS = 55;
    private static final int AREA_BONUS = 10, KING_REWARD = 150, SPOTLESS_BONUS = 25;
    /** Pieces the Waste King dumps around its heap when it rises. */
    private static final int KING_DUMP = 6;
    /** Below this many pieces on the ground a new one trickles in (so the market never looks swept bare too early). */
    private static final int MIN_GROUND = 12;
    private static final double SPAWN_EVERY = 5.0;
    private static final double CART_COOLDOWN = 1.8, CART_STUN = 0.5;

    final MarketArt art = new MarketArt();
    private final BufferedImage background = scaleToWorld(art.paintBackground());
    private final List<Cart> carts = new ArrayList<>();
    private int mistakes;
    private double time, spawnClock, cartCooldown;
    /** Null until the market is 60% clean and the game panel summons it. */
    private WasteKing king;

    @Override public String getName() { return "Level 3: Town Market"; }

    @Override public String introMessage() {
        return "Town Market: sort the litter into the bins! Watch out for hand carts... "
                + "and for the Waste King once the market is 60% clean.";
    }

    @Override public com.ecoquest.ui.SoundFx.BossVoice bossVoice() { return com.ecoquest.ui.SoundFx.BossVoice.WASTE_KING; }
    @Override public String clearMessage() { return "The Waste King is defeated! Market saved!"; }
    @Override public boolean hasTrashBoss() { return true; }
    /** The Waste King rises once the market is 60% clean. */
    @Override public int bossSpawnCleanliness() { return 60; }
    /** One extra heart for the market (6 in total). */
    @Override public int bonusHearts() { return 1; }

    /**
     * The Waste King rises in the plaza and dumps a heap of trash. Waits (returns null) while the
     * player stands on its spot.
     */
    @Override public TrashBoss createTrashBoss(Player player) {
        if (king != null) return king;
        if (kingZone().intersects(playerFeet(player, player.getY()))) return null;
        StaticBlock body = block(kingBody());
        props.add(body);
        king = new WasteKing(this, body);
        for (int i = 0; i < KING_DUMP; i++) spawn(true, player.centerX(), player.centerY());
        return king;
    }

    /** Litter from boss bags and drops looks like market trash. */
    @Override protected Garbage createGarbage(double x, double y) {
        return new MarketGarbage(MarketTrash.pick(rng), x, y);
    }

    /** Every item in the market trash base (data/trash/market.csv). */
    @Override public List<Garbage> trashGuide() {
        List<Garbage> items = new ArrayList<>();
        for (MarketTrash.Def def : MarketTrash.catalog()) items.add(new MarketGarbage(def, 0, 0));
        return items;
    }

    /** Waste King bonus, plus more for a spotless market. */
    /** Spotless: at most 2 wrong bins all run (the meter itself always reads 100% once the market is clear). */
    @Override public int clearBonus() { return KING_REWARD + (mistakes <= 2 ? SPOTLESS_BONUS : 0); }

    @Override public int getSpawnX() { return (int) Math.round(art.start.x * S - Player.W / 2.0); }
    @Override public int getSpawnY() { return (int) Math.round(art.start.y * S - Player.H); }

    // ------------------------------------------------------------------ build

    @Override protected void buildTerrain() {
        spawnCol = getSpawnX() / TILE;
        spawnRow = getSpawnY() / TILE;
        mistakes = 0;
        time = spawnClock = cartCooldown = 0;
        king = null;
    }

    @Override protected void buildProps() {
        for (Rectangle r : art.solids) props.add(block(r));
        for (Rectangle r : art.scenery) noLitterZones.add(toWorld(r));
        // keep the Waste King's spot free of litter, so nothing is hidden or stuck when it rises
        noLitterZones.add(kingZone());
        for (Rectangle p : art.puddles) props.add(new Puddle(p.x, p.y, p.width, p.height));
        for (java.awt.Point t : art.trees) props.add(new Tree(t.x, t.y));
        for (java.awt.Point l : art.lamps) props.add(new LampPost(l.x, l.y));

        carts.clear();
        for (MarketArt.Lane lane : art.carts) {
            carts.add(new Cart(lane, lane.x1() + rng.nextInt(Math.max(1, lane.x2() - lane.x1()))));
        }
        for (Cart c : carts) addNpc(c);

        // market dressing: entrance arch, banderitas over the plaza, delivery cars on the street
        addNpc(new Arch());
        for (int row : MarketArt.BUNTING_ROWS) addNpc(new Bunting(row));
        props.add(new Car(40, TILE + 1, true, 0xE4E4E0, 0xFFFFFF));
        props.add(new Car(444, TILE + 1, true, 0x3E7D4A, 0x5A9E66));
    }

    /** One bin per tile on the plaza's south edge, in the BIO, REC, TRASH, HAZ order. */
    @Override protected void buildBins() {
        GarbageType[] order = {GarbageType.BIODEGRADABLE, GarbageType.RECYCLABLE,
                GarbageType.NON_RECYCLABLE, GarbageType.HAZARDOUS};
        for (int i = 0; i < order.length; i++) {
            java.awt.Point t = art.binTiles.get(i);
            bins.add(new TrashBin(order[i], t.x, t.y));
        }
    }

    @Override protected void buildGarbage() {
        double px = getSpawnX() + Player.W / 2.0, py = getSpawnY() + Player.H / 2.0;
        for (int i = 0; i < START_ITEMS; i++) spawn(false, px, py);
    }

    // ------------------------------------------------------------------ rules

    @Override public void registerCorrectSort() {
        super.registerCorrectSort();
        int sorted = getSortedCorrect();
        if (sorted % 10 == 0 && sorted < TARGET) {
            addBonusMoney(AREA_BONUS);
            announce("Area cleared! +₱" + AREA_BONUS);
        }
    }

    /** A mistake drops one more piece; once the Waste King is out, it shakes and throws it. */
    @Override public void onWrongSort(Garbage item, Player player) {
        mistakes++;
        if (king != null) king.enrage();
        spawn(king != null, player.centerX(), player.centerY());
    }

    @Override public void update(double dt, Player player) {
        time += dt;
        cartCooldown = Math.max(0, cartCooldown - dt);
        for (Cart c : carts) c.update(dt, player);
        if (king == null) spawnTick(dt, player);   // once the Waste King is out, its life is the trash left
    }

    /**
     * Keeps enough litter around to reach the target, plus a slow trickle while the ground is
     * nearly bare. It does not keep refilling a full market: every new piece lowers the
     * (trash-based) cleanliness, so endless refills could keep the Waste King from ever showing up.
     */
    private void spawnTick(double dt, Player player) {
        spawnClock += dt;
        int need = TARGET - getSortedCorrect();
        int have = garbage.size() + player.getBag().size();
        double every = have < need ? 1.0 : SPAWN_EVERY;
        if (spawnClock < every) return;
        spawnClock = 0;
        if (have < need || garbage.size() < MIN_GROUND) spawn(false, player.centerX(), player.centerY());
    }

    // ------------------------------------------------------------------ spawning

    /** Candidates tried per scattered piece; the one farthest from other litter wins. */
    private static final int SCATTER_CANDIDATES = 12;

    /**
     * Drops one piece: near the Waste King's heap, or scattered over the whole market (below the
     * street) at the best of several random spots, so litter spreads out evenly instead of clumping.
     */
    private void spawn(boolean nearPile, double playerX, double playerY) {
        double bestX = 0, bestY = 0, bestGap = -1;
        int found = 0;
        for (int tries = 0; tries < 160 && found < (nearPile ? 1 : SCATTER_CANDIDATES); tries++) {
            double cx, cy; // centre of the new piece, world pixels
            if (nearPile) {
                double a = rng.nextDouble() * Math.PI * 2, rad = (38 + rng.nextDouble() * 26) * SPRITE;
                cx = art.pile.x + Math.cos(a) * rad * 1.5;
                cy = art.pile.y - 3 + Math.sin(a) * rad * 0.8;
            } else {
                cx = 8 + rng.nextDouble() * (WORLD_W - 16);
                cy = 2 * TILE + 6 + rng.nextDouble() * (WORLD_H - 2 * TILE - 14);
            }
            double x = cx - Garbage.SIZE / 2.0, y = cy - Garbage.SIZE / 2.0;
            if (!spawnOk(x, y, nearPile, playerX, playerY)) continue;
            found++;
            double gap = nearestLitter(x, y);
            if (gap > bestGap) {
                bestGap = gap;
                bestX = x;
                bestY = y;
            }
        }
        if (found > 0) garbage.add(new MarketGarbage(MarketTrash.pick(rng), bestX, bestY));
    }

    private double nearestLitter(double x, double y) {
        double best = Double.MAX_VALUE;
        for (Garbage o : garbage) best = Math.min(best, Math.hypot(o.getX() - x, o.getY() - y));
        return best;
    }

    private boolean spawnOk(double x, double y, boolean nearPile, double playerX, double playerY) {
        Rectangle2D box = new Rectangle2D.Double(x - 2, y - 2, Garbage.SIZE + 4, Garbage.SIZE + 4);
        if (!isLitterSpotOk(x, y)) return false;   // solid, painted scenery, or out of the player's reach
        for (TrashBin b : bins) {   // keep the bins easy to reach
            Rectangle2D near = new Rectangle2D.Double(b.getX() - 22, b.getY() - 16, 12 + 44, 14 + 36);
            if (near.intersects(box)) return false;
        }
        double gapX = nearPile ? 8 : 16, gapY = nearPile ? 6 : 13;
        for (Garbage o : garbage) {
            if (Math.abs(o.getX() - x) < gapX && Math.abs(o.getY() - y) < gapY) return false;
        }
        return Math.hypot(x + Garbage.SIZE / 2.0 - playerX, y + Garbage.SIZE / 2.0 - playerY) > 24;
    }

    // ------------------------------------------------------------------ geometry helpers

    /** Where the Waste King sprite is drawn (90x76 at full size). */
    private Rectangle2D.Double kingZone() {
        return new Rectangle2D.Double(art.pile.x - 30, art.pile.y - 46, 60, 55);
    }

    private Rectangle kingBody() {
        return new Rectangle(art.pile.x - 17, art.pile.y - 13, 33, 15);
    }

    private static Rectangle2D.Double toWorld(Rectangle r) {
        return new Rectangle2D.Double(r.x * S, r.y * S, r.width * S, r.height * S);
    }

    private static StaticBlock block(Rectangle r) {
        int left = (int) Math.floor(r.x * S), top = (int) Math.floor(r.y * S);
        int right = (int) Math.ceil((r.x + r.width) * S), bottom = (int) Math.ceil((r.y + r.height) * S);
        return new StaticBlock(left, top, right - left, bottom - top);
    }

    static Rectangle2D playerFeet(Player p, double y) {
        return new Rectangle2D.Double(p.getX() + 3, y + Player.H - 5, Player.W - 6, 5);
    }

    private static BufferedImage scaleToWorld(BufferedImage src) {
        BufferedImage out = new BufferedImage(WORLD_W, WORLD_H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, WORLD_W, WORLD_H, null);
        g.dispose();
        return out;
    }

    /** Graphics with its origin at a sprite's anchor (world px), scaled to {@link #SPRITE}. */
    private static Graphics2D spriteGraphics(Graphics2D g, double x, double y) {
        Graphics2D c = (Graphics2D) g.create();
        c.translate(x, y);
        c.scale(SPRITE, SPRITE);
        return c;
    }

    /** Graphics scaled so layout-space art code can draw straight into the world frame. */
    private static Graphics2D marketGraphics(Graphics2D g) {
        Graphics2D c = (Graphics2D) g.create();
        c.scale(S, S);
        return c;
    }

    // ------------------------------------------------------------------ drawing

    @Override protected void drawGround(Graphics2D g) {
        g.drawImage(background, 0, 0, null);
        Graphics2D c = marketGraphics(g);
        art.paintDecor(c, cleanliness(), time);
        c.dispose();
    }

    /** Stall signs ("Fish", "Pork"...) drawn with a crisp screen font over the scaled world. */
    @Override public void drawOverlay(Graphics2D g, int screenW, int screenH) {
        double ux = screenW / (double) MarketArt.W, uy = screenH / (double) MarketArt.H;
        double u = Math.min(ux, uy);
        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, Math.max(7, (int) Math.round(4.6 * u))));
        FontMetrics fm = g.getFontMetrics();
        for (MarketArt.Label label : art.labels) {
            Rectangle a = label.area();
            int tw = fm.stringWidth(label.text());
            int cx = (int) (a.getCenterX() * ux), cy = (int) ((a.y + a.height * 0.62) * uy);
            int ph = Math.max(11, (int) (6.5 * u)), pw = tw + Math.max(6, (int) (3 * u));
            g.setColor(new Color(0x4a2e1a));
            g.fillRoundRect(cx - pw / 2 - 2, cy - ph / 2 - 2, pw + 4, ph + 4, 8, 8);
            g.setColor(new Color(0xf3e3bd));
            g.fillRoundRect(cx - pw / 2, cy - ph / 2, pw, ph, 6, 6);
            g.setColor(new Color(0x3a2616));
            g.drawString(label.text(), cx - tw / 2, cy + fm.getAscent() / 2 - 1);
        }
    }

    // ------------------------------------------------------------------ actors

    /** The wooden "Town Market" arch over the lane; you walk under its sign. */
    private static final class Arch extends Entity {
        Arch() {
            super(MarketArt.ARCH_X0 - 4, 0, MarketArt.ARCH_X1 - MarketArt.ARCH_X0 + 8, MarketArt.ARCH_BASE);
        }

        @Override public void draw(Graphics2D g) { MarketArt.arch(g); }
    }

    /** A string of banderitas between two lamps, hanging above everything in the plaza. */
    private static final class Bunting extends Entity {
        private final int row;

        Bunting(int row) {
            super(MarketArt.BUNTING_X0, row, MarketArt.BUNTING_X1 - MarketArt.BUNTING_X0, 16);
            this.row = row;
        }

        @Override public int sortY() { return Integer.MAX_VALUE / 2; }
        @Override public void draw(Graphics2D g) {
            MarketArt.bunting(g, MarketArt.BUNTING_X0, MarketArt.BUNTING_X1, row + 2);
        }
    }

    /** A hand cart rolling back and forth along its lane. */
    private final class Cart extends Entity {
        private final MarketArt.Lane lane;
        private double cx;
        private int dir = 1;

        Cart(MarketArt.Lane lane, double startX) {
            super(0, 0, (int) (36 * SPRITE), (int) (14 * SPRITE));
            this.lane = lane;
            this.cx = startX;
            sync();
        }

        void update(double dt, Player player) {
            cx += dir * lane.speed() * dt;
            if (cx > lane.x2()) dir = -1;
            if (cx < lane.x1()) dir = 1;
            sync();
            if (cartCooldown > 0 || !bounds().intersects(playerFeet(player, player.getY()))) return;

            cartCooldown = CART_COOLDOWN;
            player.applyStun(CART_STUN);
            if (!player.bagEmpty()) {
                Garbage dropped = player.removeSelectedGarbage();
                dropGarbage(dropped, player.centerX() + dir * 16, player.getY() + Player.H - 6);
                announce("A hand cart bumped you! You dropped " + dropped.getItemName() + ".");
            } else {
                announce("A hand cart bumped you!");
            }
            // push the player off the lane, away from the cart
            double laneY = lane.y();
            double ny = player.getY() + (player.getY() + Player.H > laneY - 5 ? 16 : -16);
            if (!isBlocked(playerFeet(player, ny))) player.setPosition(player.getX(), ny);
        }

        private void sync() {
            x = cx - 18 * SPRITE;
            y = lane.y() - 14 * SPRITE;
        }

        @Override public int sortY() { return lane.y(); }

        @Override public void draw(Graphics2D g) {
            Graphics2D c = spriteGraphics(g, cx, lane.y());
            MarketSprites.cart(c, 0, 0, dir);
            c.dispose();
        }
    }


}
