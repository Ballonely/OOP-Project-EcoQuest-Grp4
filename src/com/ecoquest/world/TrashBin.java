package com.ecoquest.world;

import java.awt.Color;
import java.awt.Graphics2D;

/**
 * A colour-coded wheelie bin. Throw the carried garbage in the bin that matches its type.
 *
 * <p>The bin is animated: its lid swings open when the player comes near with litter (or when an
 * item is flying in), it slams shut and bounces after a correct throw, flashes, and rattles red
 * when the wrong item goes in. Call {@link #update(double)} once per frame.</p>
 */
public class TrashBin extends Entity {
    private static final double LID_OPEN_SPEED = 7, LID_CLOSE_SPEED = 11;
    private static final double SQUASH_SECONDS = 0.45, FLASH_SECONDS = 0.4, SHAKE_SECONDS = 0.45;
    private static final int MOUTH = 0x17130F;

    private final GarbageType type;
    private boolean highlighted;

    /** Lid opening, 0 = shut, 1 = wide open. */
    private double lid;
    /** Seconds the lid is held open regardless of the player (an item is on its way in). */
    private double holdOpen;
    private double squash, flash, shake;
    /** Items sorted into this bin so far; shows as litter inside when the lid is open. */
    private int fill;

    public TrashBin(GarbageType type, int tx, int ty) {
        super(tx * Config.TILE + 2, ty * Config.TILE + 1, 12, 14);
        this.type = type;
    }

    /** A bin placed at exact world pixels instead of on the tile grid. */
    public static TrashBin atPixel(GarbageType type, double x, double y) {
        TrashBin bin = new TrashBin(type, 0, 0);
        bin.setPosition(x, y);
        return bin;
    }

    public GarbageType getType() { return type; }
    public void setHighlighted(boolean h) { this.highlighted = h; }

    /** World point where thrown litter enters the bin. */
    public double mouthX() { return x + w / 2.0; }
    public double mouthY() { return y + 3; }

    // ------------------------------------------------------------ animation

    public void update(double dt) {
        holdOpen = Math.max(0, holdOpen - dt);
        squash = Math.max(0, squash - dt);
        flash = Math.max(0, flash - dt);
        shake = Math.max(0, shake - dt);
        boolean open = highlighted || holdOpen > 0;
        lid = open ? Math.min(1, lid + LID_OPEN_SPEED * dt) : Math.max(0, lid - LID_CLOSE_SPEED * dt);
    }

    /** An item has been thrown at this bin: open the lid and keep it open until it lands. */
    public void expectDeposit() { holdOpen = Math.max(holdOpen, 0.6); }

    /** The item landed inside (correct bin): the lid slams, the bin bounces and flashes. */
    public void onDeposit() {
        holdOpen = 0.08;
        squash = SQUASH_SECONDS;
        flash = FLASH_SECONDS;
        fill++;
    }

    /** Wrong item: the bin rattles, flashes red and pops its lid to spit the item back out. */
    public void reject() {
        shake = SHAKE_SECONDS;
        holdOpen = Math.max(holdOpen, 0.25);
    }

    private static int shade(int rgb, double f) {
        int r = (int) (((rgb >> 16) & 255) * f), gr = (int) (((rgb >> 8) & 255) * f), b = (int) ((rgb & 255) * f);
        return (Math.min(255, r) << 16) | (Math.min(255, gr) << 8) | Math.min(255, b);
    }

    // ------------------------------------------------------------ drawing

    @Override
    public void draw(Graphics2D g) {
        int shakeX = shake > 0 ? (int) Math.round(Math.sin(shake * 70) * 1.5 * (shake / SHAKE_SECONDS)) : 0;
        int X = (int) x + shakeX, Y = (int) y;
        int c = type.getColor();

        g.setColor(new Color(0, 0, 0, 80));
        g.fillOval(X - 1, Y + h - 2, w + 2, 3);

        Graphics2D b = (Graphics2D) g.create();
        if (squash > 0) {   // wobbling squash around the bottom centre, fading out
            double k = squash / SQUASH_SECONDS;
            double amount = Math.sin((1 - k) * Math.PI * 2.5) * 0.16 * k;
            double cx = X + w / 2.0, bottom = Y + h;
            b.translate(cx, bottom);
            b.scale(1 + amount * 0.6, 1 - amount);
            b.translate(-cx, -bottom);
        }

        // wheels
        rect(b, X + 1, Y + 12, 3, 2, Palette.OUTLINE);
        rect(b, X + 8, Y + 12, 3, 2, Palette.OUTLINE);
        rect(b, X + 2, Y + 12, 1, 1, 0x6A6A6A);
        rect(b, X + 9, Y + 12, 1, 1, 0x6A6A6A);

        // body
        rect(b, X + 1, Y + 4, w - 2, 9, Palette.OUTLINE);
        rect(b, X + 2, Y + 5, w - 4, 7, c);
        rect(b, X + 2, Y + 5, 1, 7, shade(c, 1.3));              // lit side
        rect(b, X + 9, Y + 5, 1, 7, shade(c, 0.68));             // shaded side
        rect(b, X + 4, Y + 5, 1, 2, shade(c, 0.82));             // ribs
        rect(b, X + 7, Y + 5, 1, 2, shade(c, 0.82));
        rect(b, X + 2, Y + 11, w - 4, 1, shade(c, 0.72));        // kick band
        drawEmblem(b, X + 4, Y + 7, c);

        if (flash > 0) {     // correct throw: a white flash on the body
            b.setColor(new Color(255, 255, 255, (int) (150 * flash / FLASH_SECONDS)));
            b.fillRect(X + 2, Y + 5, w - 4, 7);
        }
        if (shake > 0) {     // wrong throw: red tint
            b.setColor(new Color(255, 40, 30, (int) (130 * shake / SHAKE_SECONDS)));
            b.fillRect(X + 2, Y + 5, w - 4, 7);
        }

        // rim (a lip slightly wider than the body)
        rect(b, X, Y + 3, w, 2, Palette.OUTLINE);
        rect(b, X + 1, Y + 4, w - 2, 1, shade(c, 0.9));

        drawLid(b, X, Y, c);
        b.dispose();

        if (highlighted) drawArrow(g, X + w / 2, Y, c);
    }

    private void drawLid(Graphics2D g, int X, int Y, int c) {
        if (lid < 0.12) {    // shut: flat lid with the hinge handle at the back
            rect(g, X, Y + 1, w, 3, Palette.OUTLINE);
            rect(g, X + 1, Y + 1, w - 2, 2, shade(c, 0.85));
            rect(g, X + 1, Y + 1, w - 2, 1, shade(c, 1.12));
            rect(g, X + 4, Y, 4, 1, Palette.OUTLINE);
            return;
        }
        // open mouth, with sorted litter showing inside
        rect(g, X, Y + 2, w, 2, Palette.OUTLINE);
        rect(g, X + 1, Y + 2, w - 2, 2, MOUTH);
        if (fill > 0) {
            int[] bits = {shade(c, 1.35), 0xE8E2CF, shade(c, 0.6), 0xD9A441};
            int n = Math.min(4, fill);
            for (int i = 0; i < n; i++) rect(g, X + 2 + i * 2, Y + 3 - (i % 2), 2, 1, bits[i]);
        }
        // lid swung up behind the bin: its darker underside faces the viewer
        int lidH = 2 + (int) Math.round(lid * 5);
        int top = Y + 2 - lidH;
        rect(g, X, top, w, lidH, Palette.OUTLINE);
        rect(g, X + 1, top + 1, w - 2, lidH - 1, shade(c, 0.62));
        if (lidH >= 4) rect(g, X + 3, top + lidH / 2, w - 6, 1, shade(c, 0.48));   // stiffening rib
        rect(g, X + 1, top + 1, w - 2, 1, shade(c, 0.78));
        rect(g, X + 4, top - 1, 4, 1, Palette.OUTLINE);                            // handle
    }

    /** 4x4 sticker on the front telling what goes in this bin. */
    private void drawEmblem(Graphics2D g, int ex, int ey, int c) {
        String[] icon;
        int panel, ink;
        switch (type) {
            case BIODEGRADABLE -> { icon = new String[] {"..##", ".###", "###.", "#..."}; panel = 0xF2EEDC; ink = c; }
            case RECYCLABLE -> { icon = new String[] {".##.", "#..#", "#..#", ".##."}; panel = 0xF2F2F2; ink = c; }
            case NON_RECYCLABLE -> { icon = new String[] {"#..#", ".##.", ".##.", "#..#"}; panel = 0xE6E6E6; ink = 0x3A3D42; }
            default -> { icon = new String[] {".##.", ".##.", "....", ".##."}; panel = 0xF2C230; ink = Palette.OUTLINE; }
        }
        rect(g, ex, ey, 4, 4, panel);
        for (int r = 0; r < 4; r++)
            for (int col = 0; col < 4; col++)
                if (icon[r].charAt(col) == '#') rect(g, ex + col, ey + r, 1, 1, ink);
        if (type == GarbageType.RECYCLABLE) rect(g, ex + 3, ey, 1, 1, ink);   // arrow tip on the loop
    }

    /** Bobbing arrow in the bin's colour: "throw it in here". */
    private void drawArrow(Graphics2D g, int cx, int Y, int c) {
        int bob = (int) Math.round(Math.sin(System.currentTimeMillis() / 140.0) * 1.5);
        int ay = Y - 13 + bob;
        rect(g, cx - 3, ay - 1, 7, 1, Palette.OUTLINE);
        rect(g, cx - 3, ay, 1, 1, Palette.OUTLINE);
        rect(g, cx + 3, ay, 1, 1, Palette.OUTLINE);
        rect(g, cx - 2, ay + 1, 1, 1, Palette.OUTLINE);
        rect(g, cx + 2, ay + 1, 1, 1, Palette.OUTLINE);
        rect(g, cx - 1, ay + 2, 1, 1, Palette.OUTLINE);
        rect(g, cx + 1, ay + 2, 1, 1, Palette.OUTLINE);
        rect(g, cx, ay + 3, 1, 1, Palette.OUTLINE);
        rect(g, cx - 2, ay, 5, 1, shade(c, 1.4));
        rect(g, cx - 1, ay + 1, 3, 1, shade(c, 1.4));
        rect(g, cx, ay + 2, 1, 1, shade(c, 1.4));
    }
}
