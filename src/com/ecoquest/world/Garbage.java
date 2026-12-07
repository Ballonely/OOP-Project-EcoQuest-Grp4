package com.ecoquest.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * A piece of litter lying on the ground. Each category has six little sprites (variants):
 * 0-1 are the original street items, 2-5 are the city items used by Level 5.
 *
 * <p>Every sprite is painted once into a small cached image that gets a dark outline, a lit top
 * edge and a shaded bottom edge, so all litter reads clearly on any ground. On the ground the
 * litter is animated: it pops in when dropped, glints now and then, and hops while it can be
 * picked up.</p>
 */
public class Garbage extends Entity {
    public static final int SIZE = 8;
    public static final int VARIANT_COUNT = 12;
    /** First variant index of the city-only items (pizza slice, newspaper, cigarette butt...). */
    public static final int FIRST_CITY_VARIANT = 2;
    /** First variant index of the Level 1 household items (orange peel, cereal box, diaper...). */
    public static final int FIRST_HOME_VARIANT = 6;
    /** First variant index of the Level 2 park items (dry leaves, egg carton, popped balloon...). */
    public static final int FIRST_PARK_VARIANT = 9;

    /** Empty border around a cached sprite, room for the outline and pixels drawn at the edge. */
    private static final int PAD = 2;
    private static final int SPRITE_SIZE = SIZE + PAD * 2;
    private static final int OUTLINE_ARGB = 0xE61E1A17;
    /** How long the "drop" pop lasts, in seconds. */
    private static final double POP_SECONDS = 0.35;
    private static final Map<String, BufferedImage> SPRITES = new HashMap<>();

    private final GarbageType type;
    private final int variant;
    private final long bornNanos = System.nanoTime();
    private boolean highlighted;
    private boolean bossWaveLitter;
    /** The pickup coin was already paid for this item (it went in a wrong bin and was dropped back). */
    private boolean pickupPaid;
    /** True while drawn as a HUD/flying icon: no shadow, no animation, no highlight. */
    private boolean iconMode;

    public Garbage(GarbageType type, int variant, double x, double y) {
        super(x, y, SIZE, SIZE);
        this.type = type;
        // Out-of-range values fall back to the two classic sprites, matching the old "% 2" behaviour.
        this.variant = variant >= 0 && variant < VARIANT_COUNT ? variant : Math.floorMod(variant, 2);
    }

    public GarbageType getType() { return type; }
    public String getItemName() {
        switch (type) {
            case BIODEGRADABLE:
                return new String[] {"banana peel", "apple core", "pizza slice", "chicken bone", "coffee grounds",
                        "half-eaten burger", "orange peel", "grass clippings", "used tea bag",
                        "dry leaves", "melted ice cream cone", "peanut shells"}[variant];
            case RECYCLABLE:
                return new String[] {"can", "bottle", "newspaper", "cardboard box", "glass bottle",
                        "milk carton", "cereal box", "detergent bottle", "junk mail",
                        "paper lunch bag", "aluminum foil", "egg carton"}[variant];
            case NON_RECYCLABLE:
                return new String[] {"wrapper", "chip bag", "cigarette butt", "foam food box", "face mask",
                        "paper coffee cup", "used diaper", "broken toy", "old toothbrush",
                        "popped balloon", "plastic fork", "chewing gum"}[variant];
            case HAZARDOUS:
                return new String[] {"battery", "toxic drum", "spray paint can", "broken phone", "motor oil jug",
                        "vape pen", "leftover paint can", "expired medicine", "fluorescent tube",
                        "used syringe", "hot BBQ coals", "broken thermometer"}[variant];
            default: throw new IllegalStateException("Unsupported garbage type: " + type);
        }
    }

    /** Litter washed ashore by the Level 4 boss; it counts toward the current wave, not stage progress. */
    public boolean isBossWaveLitter() { return bossWaveLitter; }
    public void markBossWaveLitter() { bossWaveLitter = true; }

    /** True once the player has been paid the pickup coin for this item; picking it up again pays nothing. */
    public boolean isPickupPaid() { return pickupPaid; }
    public void markPickupPaid() { pickupPaid = true; }

    /** Same item at a new position, keeping its boss-wave and pickup-paid flags. */
    public Garbage copyAt(double newX, double newY) {
        return copyFlagsTo(new Garbage(type, variant, newX, newY));
    }

    /** Copies the flags that must survive {@link #copyAt} onto {@code copy}; returns {@code copy}. */
    protected Garbage copyFlagsTo(Garbage copy) {
        if (bossWaveLitter) copy.markBossWaveLitter();
        if (pickupPaid) copy.markPickupPaid();
        return copy;
    }

    public void drawIcon(Graphics2D g, int iconX, int iconY, int iconSize) {
        double scale = iconSize / (double) SIZE;
        Graphics2D iconGraphics = (Graphics2D) g.create();
        AffineTransform transform = new AffineTransform();
        transform.translate(iconX - x * scale, iconY - y * scale);
        transform.scale(scale, scale);
        iconGraphics.transform(transform);
        iconMode = true;
        try {
            draw(iconGraphics);
        } finally {
            iconMode = false;
            iconGraphics.dispose();
        }
    }

    public void setHighlighted(boolean h) { this.highlighted = h; }
    protected boolean isHighlighted() { return highlighted; }
    /** True while {@link #drawIcon} is drawing this item (HUD bag, flying pickups). */
    protected boolean isIconMode() { return iconMode; }

    /** Short lesson shown when this item goes in the wrong bin; empty when there is none. */
    public String getTip() { return ""; }

    // ------------------------------------------------------------ animation helpers

    /** Seconds since this piece of litter appeared. */
    protected double age() { return (System.nanoTime() - bornNanos) / 1e9; }

    /** Size factor of the drop pop: grows from nothing, overshoots a little, settles at 1. */
    protected double popScale() {
        if (iconMode) return 1;
        double k = age() / POP_SECONDS;
        if (k >= 1) return 1;
        return 1 + Math.sin(k * Math.PI) * 0.35 - (1 - k) * (1 - k) * 0.9;
    }

    /** Pixels the item is lifted: a small arc while popping in, a hop while it can be picked up. */
    protected int liftPixels() {
        if (iconMode) return 0;
        double a = age();
        if (a < POP_SECONDS) return (int) Math.round(Math.sin(a / POP_SECONDS * Math.PI) * 4);
        if (highlighted) return (int) Math.round(Math.abs(Math.sin(System.currentTimeMillis() / 160.0)) * 2);
        return 0;
    }

    /** Soft ground shadow under an item whose bottom edge is at {@code bottom}; shrinks while lifted. */
    protected static void drawShadow(Graphics2D g, int cx, int bottom, int width, int lift) {
        int w = Math.max(3, width - lift);
        g.setColor(new Color(0, 0, 0, Math.max(30, 75 - lift * 10)));
        g.fillOval(cx - w / 2, bottom - 2, w, 3);
    }

    /**
     * A small diagonal glint that crosses the item every few seconds. Each item has its own timing
     * (from its position) so the litter does not all sparkle at once.
     */
    protected void drawGlint(Graphics2D g, int left, int top, int size) {
        if (iconMode) return;
        double period = 3.2;
        double t = (System.currentTimeMillis() / 1000.0 + (x * 0.37 + y * 0.61)) % period;
        if (t > 0.45) return;
        double k = t / 0.45;
        int gx = left + (int) Math.round(k * size), gy = top + (int) Math.round((1 - k) * size * 0.6);
        int alpha = (int) (230 * Math.sin(k * Math.PI));
        g.setColor(new Color(255, 255, 240, alpha));
        g.fillRect(gx, gy, 1, 1);
        g.setColor(new Color(255, 255, 240, alpha / 2));
        g.fillRect(gx - 1, gy, 3, 1);
        g.fillRect(gx, gy - 1, 1, 3);
    }

    /** Pulsing corner brackets plus a bobbing arrow: "you can pick this up". */
    protected void drawPickupMarker(Graphics2D g, int left, int top, int size) {
        if (iconMode || !highlighted) return;
        long ms = System.currentTimeMillis();
        int a = 150 + (int) (90 * Math.sin(ms / 120.0));
        g.setColor(new Color(255, 255, 255, Math.max(60, Math.min(255, a))));
        int l = left - 2, t = top - 2, r = left + size + 1, b = top + size + 1;
        g.fillRect(l, t, 3, 1); g.fillRect(l, t, 1, 3);
        g.fillRect(r - 2, t, 3, 1); g.fillRect(r, t, 1, 3);
        g.fillRect(l, b, 3, 1); g.fillRect(l, b - 2, 1, 3);
        g.fillRect(r - 2, b, 3, 1); g.fillRect(r, b - 2, 1, 3);
        int bob = (int) Math.round(Math.sin(ms / 140.0) * 1.2);
        int ax = left + size / 2, ay = top - 7 + bob;
        g.setColor(new Color(Palette.OUTLINE));
        g.fillRect(ax - 3, ay - 1, 7, 1);
        g.fillRect(ax - 3, ay, 1, 1); g.fillRect(ax + 3, ay, 1, 1);
        g.fillRect(ax - 2, ay + 1, 1, 1); g.fillRect(ax + 2, ay + 1, 1, 1);
        g.fillRect(ax - 1, ay + 2, 1, 1); g.fillRect(ax + 1, ay + 2, 1, 1);
        g.fillRect(ax, ay + 3, 1, 1);
        g.setColor(new Color(255, 236, 120));
        g.fillRect(ax - 2, ay, 5, 1);
        g.fillRect(ax - 1, ay + 1, 3, 1);
        g.fillRect(ax, ay + 2, 1, 1);
    }

    // ------------------------------------------------------------ cached sprites

    /** Key of this item's cached sprite. Subclasses with their own art return their own key. */
    protected String spriteKey() { return type.name() + ':' + variant; }

    /** The outlined, shaded sprite of this item (cached per {@link #spriteKey()}). */
    private BufferedImage sprite() {
        return SPRITES.computeIfAbsent(spriteKey(), k -> {
            BufferedImage img = new BufferedImage(SPRITE_SIZE, SPRITE_SIZE, BufferedImage.TYPE_INT_ARGB);
            Graphics2D ig = img.createGraphics();
            drawSprite(ig, PAD, PAD);
            ig.dispose();
            return finishSprite(img);
        });
    }

    /** Adds the dark outline, the lit top edge and the shaded bottom edge to a raw sprite. */
    private static BufferedImage finishSprite(BufferedImage raw) {
        int w = raw.getWidth(), h = raw.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int py = 0; py < h; py++) {
            for (int px = 0; px < w; px++) {
                int argb = raw.getRGB(px, py);
                if ((argb >>> 24) != 0) {
                    double f = 1;
                    if (!solid(raw, px, py - 1)) f = 1.22;        // top edge catches the light
                    else if (!solid(raw, px, py + 1)) f = 0.78;   // bottom edge in shade
                    out.setRGB(px, py, f == 1 ? argb : (argb & 0xFF000000) | shade(argb & 0xFFFFFF, f));
                } else if (solid(raw, px - 1, py) || solid(raw, px + 1, py)
                        || solid(raw, px, py - 1) || solid(raw, px, py + 1)) {
                    out.setRGB(px, py, OUTLINE_ARGB);
                }
            }
        }
        return out;
    }

    private static boolean solid(BufferedImage img, int px, int py) {
        return px >= 0 && py >= 0 && px < img.getWidth() && py < img.getHeight() && (img.getRGB(px, py) >>> 24) != 0;
    }

    private static int shade(int rgb, double f) {
        int r = (int) Math.min(255, ((rgb >> 16) & 255) * f + (f > 1 ? 10 : 0));
        int gr = (int) Math.min(255, ((rgb >> 8) & 255) * f + (f > 1 ? 10 : 0));
        int b = (int) Math.min(255, (rgb & 255) * f + (f > 1 ? 10 : 0));
        return (r << 16) | (gr << 8) | b;
    }

    @Override
    public void draw(Graphics2D g) {
        int X = (int) x, Y = (int) y;
        int lift = liftPixels();
        double scale = popScale();
        if (!iconMode) drawShadow(g, X + SIZE / 2, Y + SIZE, 7, lift);

        BufferedImage img = sprite();
        Object hint = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        if (scale == 1) {
            g.drawImage(img, X - PAD, Y - PAD - lift, null);
        } else if (scale > 0.05) {         // pop: scaled around the bottom centre
            int s = (int) Math.round(SPRITE_SIZE * scale);
            g.drawImage(img, X + SIZE / 2 - s / 2, Y + SIZE + PAD - s - lift, s, s, null);
        }
        if (hint != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, hint);

        drawGlint(g, X, Y - lift, SIZE);
        drawPickupMarker(g, X, Y, SIZE);
    }

    /**
     * Paints the raw 8x8 item with its top-left corner at (X, Y). Called once per sprite key to
     * fill the cache; the outline and edge shading are added afterwards.
     */
    protected void drawSprite(Graphics2D g, int X, int Y) {
        if (variant >= FIRST_PARK_VARIANT) drawParkItem(g, X, Y);
        else if (variant >= FIRST_HOME_VARIANT) drawHomeItem(g, X, Y);
        else if (variant >= FIRST_CITY_VARIANT) drawCityItem(g, X, Y);
        else switch (type) {
            case BIODEGRADABLE:
                if (variant == 0) {                       // banana peel, three flaps splayed open
                    rect(g, X + 3, Y + 3, 3, 3, 0xF2D54E);          // middle of the peel
                    rect(g, X + 1, Y + 1, 2, 3, 0xF2D54E);          // left flap
                    rect(g, X, Y + 1, 1, 1, 0xC9A42C);
                    rect(g, X + 5, Y + 1, 2, 2, 0xF2D54E);          // right flap
                    rect(g, X + 7, Y + 1, 1, 1, 0xC9A42C);
                    rect(g, X + 2, Y + 6, 2, 2, 0xE2C23C);          // bottom flap
                    rect(g, X + 4, Y + 4, 1, 1, 0xFFF4B8);          // pale inside
                    rect(g, X + 2, Y + 2, 1, 1, 0xFFF4B8);
                    rect(g, X + 5, Y + 5, 2, 2, 0xD8B634);
                    rect(g, X + 6, Y + 6, 1, 1, 0x6B4A1E);          // brown stem tip
                    rect(g, X + 3, Y + 3, 1, 1, 0x8C6A2A);          // ripe spots
                    rect(g, X + 5, Y + 4, 1, 1, 0x8C6A2A);
                } else {                                   // apple core, stem and leaf on top
                    rect(g, X + 2, Y + 1, 4, 2, 0xC63B32);          // top of the apple
                    rect(g, X + 3, Y + 3, 2, 2, 0xF0E8C0);          // eaten core
                    rect(g, X + 2, Y + 3, 1, 2, 0xE2D8A6);
                    rect(g, X + 5, Y + 3, 1, 2, 0xE2D8A6);
                    rect(g, X + 2, Y + 5, 4, 2, 0xC63B32);          // bottom of the apple
                    rect(g, X + 2, Y + 1, 1, 1, 0xE26A5A);          // shine
                    rect(g, X + 3, Y + 6, 2, 1, 0x93281F);
                    rect(g, X + 4, Y + 4, 1, 1, 0x4A2E18);          // seed
                    rect(g, X + 4, Y, 1, 1, 0x5B3A1E);              // stem
                    rect(g, X + 5, Y, 2, 1, 0x5FAE3A);              // leaf
                }
                break;
            case RECYCLABLE:
                if (variant == 0) {                       // dented soda can
                    rect(g, X + 2, Y + 1, 4, 6, 0xD8392E);
                    rect(g, X + 2, Y + 1, 4, 1, 0xE4E4E4);          // silver top
                    rect(g, X + 3, Y + 1, 1, 1, 0x9A9A9A);          // ring pull
                    rect(g, X + 2, Y + 6, 4, 1, 0xBDBDBD);          // silver base
                    rect(g, X + 2, Y + 3, 4, 1, 0xF4F4F4);          // logo band
                    rect(g, X + 3, Y + 4, 2, 1, 0xF4F4F4);
                    rect(g, X + 2, Y + 2, 1, 4, 0xF06A5A);          // lit side
                    rect(g, X + 5, Y + 4, 1, 2, 0x9E2620);          // dent
                } else {                                   // plastic bottle lying on its side
                    rect(g, X, Y + 3, 5, 3, 0x8FD0F2);              // clear body
                    rect(g, X + 5, Y + 3, 1, 3, 0x6DB6E2);          // shoulder
                    rect(g, X + 6, Y + 4, 1, 1, 0xBFE3FA);          // neck
                    rect(g, X + 7, Y + 4, 1, 1, 0x2F6FA8);          // cap
                    rect(g, X + 1, Y + 3, 3, 3, 0x2F8FD8);          // label
                    rect(g, X + 2, Y + 4, 1, 1, 0xFFFFFF);
                    rect(g, X, Y + 3, 1, 1, 0xD8F0FC);              // shine
                    rect(g, X + 4, Y + 3, 1, 1, 0xD8F0FC);
                }
                break;
            case NON_RECYCLABLE:
                if (variant == 0) {                       // crumpled foil wrapper with crimped ends
                    rect(g, X + 1, Y + 2, 6, 4, 0xEC953A);
                    rect(g, X, Y + 3, 1, 2, 0xC4721E);              // crimps
                    rect(g, X + 7, Y + 2, 1, 1, 0xC4721E);
                    rect(g, X + 7, Y + 4, 1, 2, 0xC4721E);
                    rect(g, X + 2, Y + 3, 2, 1, 0xFFD48A);          // foil shine
                    rect(g, X + 4, Y + 2, 1, 1, 0xFFFFFF);
                    rect(g, X + 3, Y + 4, 3, 1, 0x3A6FC4);          // brand stripe
                    rect(g, X + 5, Y + 5, 2, 1, 0xB56A1E);          // fold
                } else {                                   // chip bag, chips spilling out
                    rect(g, X + 2, Y, 4, 7, 0xE3B444);
                    rect(g, X + 2, Y, 4, 1, 0xA67C2A);              // crimped top
                    rect(g, X + 2, Y + 6, 4, 1, 0xA67C2A);          // crimped bottom
                    rect(g, X + 3, Y + 2, 2, 2, 0xC93A30);          // logo
                    rect(g, X + 3, Y + 2, 1, 1, 0xF2725F);
                    rect(g, X + 2, Y + 1, 1, 5, 0xF6D676);          // lit side
                    rect(g, X + 6, Y + 6, 1, 1, 0xF0C860);          // spilled chips
                    rect(g, X + 7, Y + 5, 1, 1, 0xF0C860);
                }
                break;
            case HAZARDOUS:
                if (variant == 0) {                       // leaking battery
                    rect(g, X, Y + 2, 6, 4, 0x34343A);
                    rect(g, X, Y + 2, 2, 4, 0xC98A3A);              // copper top
                    rect(g, X + 6, Y + 3, 1, 2, 0xB8B8B8);          // + terminal
                    rect(g, X + 3, Y + 3, 2, 1, 0xF2F2F2);          // "+" mark
                    rect(g, X + 2, Y + 2, 4, 1, 0x5A5A62);          // shine
                    rect(g, X + 4, Y + 6, 3, 1, 0x9CE04A);          // acid leak
                    rect(g, X + 7, Y + 6, 1, 1, 0x6FB82E);
                } else {                                   // toxic drum with a hazard mark and spill
                    rect(g, X + 2, Y, 4, 7, 0x5FB33A);
                    rect(g, X + 2, Y, 4, 1, 0x8CD65E);              // lid
                    rect(g, X + 2, Y + 2, 4, 1, 0x2E6A1E);          // ribs
                    rect(g, X + 2, Y + 5, 4, 1, 0x2E6A1E);
                    rect(g, X + 3, Y + 3, 2, 2, 0xF2D23A);          // hazard label
                    rect(g, X + 4, Y + 3, 1, 1, 0x222222);
                    rect(g, X + 5, Y + 1, 1, 6, 0x3E8A28);          // shaded side
                    rect(g, X, Y + 7, 3, 1, 0xA6F04A);              // ooze
                    rect(g, X + 6, Y + 7, 2, 1, 0xA6F04A);
                }
                break;
        }
    }

    /** 8x8 sprites for the Level 5 city litter (variants 2-5). */
    private void drawCityItem(Graphics2D g, int X, int Y) {
        switch (type) {
            case BIODEGRADABLE:
                if (variant == 2) {                       // pizza slice
                    rect(g, X + 1, Y + 1, 6, 1, 0xB9772F);          // crust
                    rect(g, X + 1, Y + 2, 6, 2, 0xF0C35A);
                    rect(g, X + 2, Y + 4, 4, 1, 0xF0C35A);
                    rect(g, X + 3, Y + 5, 2, 1, 0xF0C35A);
                    rect(g, X + 2, Y + 2, 1, 1, 0xC23B2C);          // pepperoni
                    rect(g, X + 5, Y + 3, 1, 1, 0xC23B2C);
                } else if (variant == 3) {                // chicken bone
                    rect(g, X + 2, Y + 3, 4, 2, 0xEDE6CF);
                    rect(g, X + 1, Y + 2, 2, 2, 0xEDE6CF);
                    rect(g, X + 1, Y + 4, 2, 2, 0xEDE6CF);
                    rect(g, X + 6, Y + 2, 1, 4, 0xEDE6CF);
                    rect(g, X + 3, Y + 4, 2, 1, 0xBDB59A);
                } else if (variant == 5) {                // half-eaten burger
                    rect(g, X + 1, Y + 2, 4, 2, 0xD99A48);          // top bun, bite missing on the right
                    rect(g, X + 2, Y + 1, 2, 1, 0xD99A48);
                    rect(g, X + 2, Y + 2, 1, 1, 0xF6E7B0);          // sesame seed
                    rect(g, X + 1, Y + 4, 5, 1, 0x6BB33E);          // lettuce
                    rect(g, X + 1, Y + 5, 5, 1, 0x6A3A22);          // patty
                    rect(g, X + 1, Y + 6, 6, 1, 0xC98838);          // bottom bun
                } else {                                   // spilled coffee grounds
                    rect(g, X + 1, Y + 3, 6, 3, 0x4A2F1B);
                    rect(g, X + 2, Y + 2, 3, 1, 0x4A2F1B);
                    rect(g, X + 2, Y + 4, 1, 1, 0x7A5233);
                    rect(g, X + 5, Y + 3, 1, 1, 0x7A5233);
                }
                break;
            case RECYCLABLE:
                if (variant == 2) {                       // folded newspaper
                    rect(g, X + 1, Y + 2, 6, 5, 0xE4E2DA);
                    rect(g, X + 2, Y + 3, 4, 1, 0x55585E);
                    rect(g, X + 2, Y + 5, 2, 1, 0x8C9096);
                    rect(g, X + 5, Y + 5, 1, 1, 0x8C9096);
                    rect(g, X + 1, Y + 6, 6, 1, 0xB9B6AC);
                } else if (variant == 3) {                // flattened cardboard box
                    rect(g, X + 1, Y + 1, 6, 6, 0xB98A52);
                    rect(g, X + 1, Y + 1, 6, 1, 0x8F6538);
                    rect(g, X + 4, Y + 2, 1, 5, 0x8F6538);
                    rect(g, X + 2, Y + 3, 1, 1, 0x4A3A28);
                } else if (variant == 5) {                // milk carton
                    rect(g, X + 2, Y + 3, 4, 4, 0xF2F2EE);
                    rect(g, X + 2, Y + 2, 4, 1, 0xC9D9E8);          // gabled top
                    rect(g, X + 3, Y + 1, 2, 1, 0xC9D9E8);
                    rect(g, X + 2, Y + 4, 4, 1, 0x3C7BC8);          // blue stripe
                    rect(g, X + 5, Y + 3, 1, 4, 0xC8C8C2);          // shaded side
                } else {                                   // green glass bottle
                    rect(g, X + 1, Y + 3, 5, 3, 0x2E8B4E);
                    rect(g, X + 6, Y + 4, 2, 1, 0x1F5E34);
                    rect(g, X + 2, Y + 3, 2, 1, 0x9BD6A8);
                    rect(g, X + 3, Y + 4, 1, 1, 0xE9E3C2);          // label
                }
                break;
            case NON_RECYCLABLE:
                if (variant == 2) {                       // cigarette butt
                    rect(g, X + 1, Y + 4, 4, 1, 0xF2F0E8);
                    rect(g, X + 5, Y + 4, 2, 1, 0xD98A3A);          // filter
                    rect(g, X, Y + 4, 1, 1, 0x555555);              // ash
                    rect(g, X + 2, Y + 3, 1, 1, 0x9A9A9A);
                } else if (variant == 3) {                // styrofoam takeout box
                    rect(g, X + 1, Y + 2, 6, 4, 0xF4F4EE);
                    rect(g, X + 1, Y + 2, 6, 1, 0xC9C9C0);
                    rect(g, X + 1, Y + 4, 6, 1, 0xC9C9C0);          // hinge
                    rect(g, X + 3, Y + 5, 2, 1, 0xD8B04A);          // leftover sauce
                } else if (variant == 5) {                // paper coffee cup (plastic-lined, not recyclable)
                    rect(g, X + 2, Y + 1, 4, 1, 0x3A3A3A);          // lid
                    rect(g, X + 2, Y + 2, 4, 5, 0xF4EFE4);
                    rect(g, X + 3, Y + 3, 2, 2, 0x2E7D4F);          // cafe logo
                    rect(g, X + 2, Y + 5, 4, 1, 0xA0703F);          // cardboard sleeve
                    rect(g, X + 5, Y + 2, 1, 5, 0xCFC8B8);
                } else {                                   // disposable face mask
                    rect(g, X + 2, Y + 2, 4, 4, 0x8EC8E8);
                    rect(g, X + 2, Y + 3, 4, 1, 0x6FA9CC);
                    rect(g, X + 1, Y + 2, 1, 1, 0xF2F2F2);          // ear loops
                    rect(g, X + 6, Y + 2, 1, 1, 0xF2F2F2);
                    rect(g, X + 1, Y + 5, 1, 1, 0xF2F2F2);
                    rect(g, X + 6, Y + 5, 1, 1, 0xF2F2F2);
                }
                break;
            case HAZARDOUS:
                if (variant == 2) {                       // spray paint can
                    rect(g, X + 2, Y + 2, 4, 5, 0xC8458F);
                    rect(g, X + 3, Y + 1, 2, 1, 0xDADADA);          // nozzle cap
                    rect(g, X + 2, Y + 4, 4, 1, 0x2B2B2B);
                    rect(g, X + 3, Y + 3, 1, 1, 0xF0A0CC);
                } else if (variant == 3) {                // broken phone (e-waste)
                    rect(g, X + 2, Y + 1, 4, 6, 0x222428);
                    rect(g, X + 3, Y + 2, 2, 4, 0x3C6E9A);          // screen
                    rect(g, X + 3, Y + 3, 1, 1, 0xE8F4FF);          // crack
                    rect(g, X + 4, Y + 4, 1, 1, 0xE8F4FF);
                } else if (variant == 5) {                // disposable vape pen (lithium battery)
                    rect(g, X + 1, Y + 3, 5, 2, 0x5B4FA8);
                    rect(g, X + 6, Y + 3, 1, 2, 0x222222);          // mouthpiece
                    rect(g, X + 1, Y + 3, 1, 2, 0x8FE3F0);          // LED tip
                    rect(g, X + 3, Y + 3, 2, 1, 0x9C92E0);          // shine
                } else {                                   // used motor oil jug
                    rect(g, X + 1, Y + 2, 5, 5, 0x2A2A2A);
                    rect(g, X + 6, Y + 2, 1, 2, 0x2A2A2A);          // handle
                    rect(g, X + 2, Y + 1, 2, 1, 0xE6C229);          // cap
                    rect(g, X + 2, Y + 4, 3, 1, 0xE6C229);          // label stripe
                    rect(g, X + 1, Y + 7, 3, 1, 0x1A1410);          // oil drip
                }
                break;
        }
    }

    /** 8x8 sprites for the Level 1 household litter (variants 6-8). */
    private void drawHomeItem(Graphics2D g, int X, int Y) {
        switch (type) {
            case BIODEGRADABLE:
                if (variant == 6) {                       // orange peel, curled spiral
                    rect(g, X + 1, Y + 2, 5, 2, 0xF08A24);
                    rect(g, X + 5, Y + 4, 2, 2, 0xF08A24);
                    rect(g, X + 1, Y + 5, 4, 2, 0xF08A24);
                    rect(g, X + 2, Y + 3, 3, 1, 0xFFE2B0);          // white pith inside
                    rect(g, X + 2, Y + 5, 2, 1, 0xFFE2B0);
                    rect(g, X + 1, Y + 2, 1, 1, 0xFFB45A);          // shine
                    rect(g, X + 6, Y + 5, 1, 1, 0xC0661A);
                } else if (variant == 7) {                // pile of grass clippings
                    rect(g, X + 1, Y + 5, 6, 2, 0x4F9A32);
                    rect(g, X + 2, Y + 4, 4, 1, 0x5FB33A);
                    rect(g, X + 3, Y + 3, 2, 1, 0x7CCB4E);
                    rect(g, X + 1, Y + 4, 1, 1, 0x7CCB4E);          // loose blades
                    rect(g, X + 6, Y + 3, 1, 2, 0x7CCB4E);
                    rect(g, X + 3, Y + 6, 1, 1, 0x356E22);
                    rect(g, X + 5, Y + 5, 1, 1, 0x9ADF68);
                } else {                                   // used tea bag on its string
                    rect(g, X + 1, Y + 3, 4, 4, 0xC9A06A);
                    rect(g, X + 2, Y + 4, 2, 2, 0x8A5A2E);          // soaked leaves
                    rect(g, X + 1, Y + 3, 4, 1, 0xE0C292);          // fold
                    rect(g, X + 5, Y + 2, 1, 1, 0xEDEDE6);          // string
                    rect(g, X + 6, Y + 1, 1, 1, 0xEDEDE6);
                    rect(g, X + 6, Y, 2, 2, 0xD9443A);              // paper tag
                }
                break;
            case RECYCLABLE:
                if (variant == 6) {                       // cereal box
                    rect(g, X + 2, Y, 4, 7, 0xE9C23A);
                    rect(g, X + 2, Y, 4, 1, 0xC79A24);              // top flap
                    rect(g, X + 3, Y + 2, 2, 2, 0xD9443A);          // logo
                    rect(g, X + 3, Y + 5, 2, 1, 0xF4F0DE);          // bowl
                    rect(g, X + 5, Y + 1, 1, 6, 0xC79A24);          // shaded side
                } else if (variant == 7) {                // detergent bottle with a handle
                    rect(g, X + 1, Y + 2, 5, 5, 0x2F7FD8);
                    rect(g, X + 4, Y + 1, 2, 1, 0xF2F2F2);          // cap
                    rect(g, X + 6, Y + 3, 1, 2, 0x2F7FD8);          // handle
                    rect(g, X + 2, Y + 4, 3, 2, 0xF2D23A);          // label
                    rect(g, X + 1, Y + 2, 1, 4, 0x6FB0F0);          // shine
                } else {                                   // junk mail envelopes
                    rect(g, X, Y + 2, 6, 4, 0xF2EEE2);
                    rect(g, X + 2, Y + 4, 6, 3, 0xF6D9A8);          // second envelope
                    rect(g, X + 1, Y + 3, 3, 1, 0xB0ACA0);          // address lines
                    rect(g, X + 3, Y + 5, 3, 1, 0xC09A62);
                    rect(g, X + 4, Y + 2, 1, 1, 0xD9443A);          // stamp
                }
                break;
            case NON_RECYCLABLE:
                if (variant == 6) {                       // rolled-up used diaper
                    rect(g, X + 1, Y + 2, 6, 4, 0xF4F4F4);
                    rect(g, X + 1, Y + 2, 6, 1, 0xD8E6F2);
                    rect(g, X + 2, Y + 4, 4, 1, 0x8EC8E8);          // tape tab
                    rect(g, X + 3, Y + 3, 1, 1, 0xF2B0C8);          // print
                    rect(g, X + 1, Y + 5, 6, 1, 0xC9C9C0);
                } else if (variant == 7) {                // broken toy robot
                    rect(g, X + 2, Y + 1, 3, 3, 0xD9443A);          // head
                    rect(g, X + 3, Y + 2, 1, 1, 0xF2D23A);          // eye
                    rect(g, X + 1, Y + 4, 4, 3, 0x3C7BC8);          // body
                    rect(g, X + 6, Y + 5, 2, 1, 0x3C7BC8);          // snapped-off arm
                    rect(g, X + 2, Y + 5, 2, 1, 0xF2F2F2);
                } else {                                   // old toothbrush, splayed bristles
                    rect(g, X, Y + 5, 6, 1, 0x3FB0A8);
                    rect(g, X + 4, Y + 4, 2, 1, 0x3FB0A8);
                    rect(g, X + 6, Y + 3, 2, 2, 0xF4F4F4);          // bristles
                    rect(g, X + 7, Y + 2, 1, 1, 0xD8E6F2);
                    rect(g, X + 1, Y + 5, 2, 1, 0x7FD8D0);          // shine
                }
                break;
            case HAZARDOUS:
                if (variant == 6) {                       // leftover paint can with a drip
                    rect(g, X + 1, Y + 2, 5, 5, 0xB8BEC6);
                    rect(g, X + 1, Y + 2, 5, 1, 0x7F8790);          // rim
                    rect(g, X + 2, Y + 4, 3, 2, 0x2F7FD8);          // label
                    rect(g, X + 4, Y + 1, 3, 1, 0x5A5F66);          // wire handle
                    rect(g, X + 1, Y + 3, 1, 3, 0x2F7FD8);          // paint drip
                    rect(g, X, Y + 7, 3, 1, 0x2F7FD8);
                } else if (variant == 7) {                // expired medicine bottle, pills spilled
                    rect(g, X + 1, Y + 2, 4, 5, 0xE0892E);
                    rect(g, X + 1, Y + 1, 4, 1, 0xF4F4F4);          // child-proof cap
                    rect(g, X + 2, Y + 3, 2, 2, 0xF4F0DE);          // label
                    rect(g, X + 2, Y + 4, 2, 1, 0xD9443A);          // red cross
                    rect(g, X + 6, Y + 6, 1, 1, 0xF4F4F4);          // pills
                    rect(g, X + 7, Y + 5, 1, 1, 0x8EC8E8);
                } else {                                   // fluorescent tube (mercury)
                    rect(g, X, Y + 6, 2, 1, 0x8A8F96);              // end cap
                    rect(g, X + 1, Y + 5, 2, 1, 0xEAF6FF);
                    rect(g, X + 2, Y + 4, 2, 1, 0xEAF6FF);
                    rect(g, X + 4, Y + 3, 2, 1, 0xEAF6FF);
                    rect(g, X + 5, Y + 2, 2, 1, 0xEAF6FF);
                    rect(g, X + 6, Y + 1, 2, 1, 0x8A8F96);          // end cap
                    rect(g, X + 3, Y + 4, 1, 1, 0xB8E0FF);          // glow
                }
                break;
        }
    }

    /** 8x8 sprites for the Level 2 park litter (variants 9-11). */
    private void drawParkItem(Graphics2D g, int X, int Y) {
        switch (type) {
            case BIODEGRADABLE:
                if (variant == 9) {                       // dry fallen leaves
                    rect(g, X + 1, Y + 2, 3, 3, 0xC9782E);
                    rect(g, X + 2, Y + 1, 1, 1, 0xC9782E);
                    rect(g, X + 4, Y + 4, 3, 3, 0xE0A23A);
                    rect(g, X + 5, Y + 3, 1, 1, 0xE0A23A);
                    rect(g, X + 2, Y + 3, 1, 2, 0x7A4418);          // veins
                    rect(g, X + 5, Y + 5, 1, 2, 0x9A6420);
                    rect(g, X + 1, Y + 6, 2, 1, 0xA65A22);
                } else if (variant == 10) {               // melted ice cream cone
                    rect(g, X + 1, Y + 5, 6, 2, 0xF2B8D0);          // melted puddle
                    rect(g, X + 2, Y + 3, 3, 2, 0xF7D0E0);          // scoop
                    rect(g, X + 4, Y + 1, 2, 2, 0xD99A48);          // cone, tipped over
                    rect(g, X + 5, Y, 2, 1, 0xD99A48);
                    rect(g, X + 4, Y + 2, 1, 1, 0xA8722E);          // waffle mark
                    rect(g, X + 2, Y + 3, 1, 1, 0xFFFFFF);
                } else {                                   // peanut shells
                    rect(g, X + 1, Y + 2, 2, 3, 0xD8B07A);
                    rect(g, X + 2, Y + 4, 2, 2, 0xD8B07A);
                    rect(g, X + 5, Y + 3, 2, 2, 0xC99E66);
                    rect(g, X + 4, Y + 5, 2, 2, 0xC99E66);
                    rect(g, X + 2, Y + 3, 1, 1, 0xA67C48);          // shell ridges
                    rect(g, X + 5, Y + 5, 1, 1, 0xA67C48);
                }
                break;
            case RECYCLABLE:
                if (variant == 9) {                       // crumpled paper lunch bag
                    rect(g, X + 1, Y + 2, 6, 5, 0xC9A06A);
                    rect(g, X + 2, Y + 1, 4, 1, 0xB08650);          // crumpled top
                    rect(g, X + 3, Y, 2, 1, 0xB08650);
                    rect(g, X + 1, Y + 2, 1, 4, 0xDDB880);          // lit side
                    rect(g, X + 3, Y + 4, 2, 1, 0x8C6A3E);          // fold
                } else if (variant == 10) {               // scrunched aluminum foil
                    rect(g, X + 1, Y + 2, 6, 4, 0xC8CED6);
                    rect(g, X + 2, Y + 1, 3, 1, 0xC8CED6);
                    rect(g, X + 2, Y + 3, 2, 1, 0xF4F8FC);          // shiny creases
                    rect(g, X + 5, Y + 2, 1, 1, 0xF4F8FC);
                    rect(g, X + 4, Y + 4, 2, 1, 0x8A929C);
                    rect(g, X + 1, Y + 5, 2, 1, 0x8A929C);
                } else {                                   // empty egg carton
                    rect(g, X, Y + 3, 8, 3, 0xB8B0A0);
                    rect(g, X + 1, Y + 2, 2, 1, 0xB8B0A0);          // cups
                    rect(g, X + 5, Y + 2, 2, 1, 0xB8B0A0);
                    rect(g, X + 1, Y + 4, 2, 1, 0x8C8676);
                    rect(g, X + 5, Y + 4, 2, 1, 0x8C8676);
                    rect(g, X, Y + 3, 8, 1, 0xD4CCBC);
                }
                break;
            case NON_RECYCLABLE:
                if (variant == 9) {                       // popped balloon with its ribbon
                    rect(g, X + 1, Y + 1, 4, 3, 0xD9443A);
                    rect(g, X + 2, Y + 4, 2, 1, 0xD9443A);
                    rect(g, X + 1, Y + 1, 1, 1, 0xF28A80);          // shine
                    rect(g, X + 4, Y + 2, 1, 1, 0x9E2620);          // torn edge
                    rect(g, X + 3, Y + 5, 1, 1, 0xF2D23A);          // ribbon
                    rect(g, X + 4, Y + 6, 2, 1, 0xF2D23A);
                    rect(g, X + 6, Y + 7, 2, 1, 0xF2D23A);
                } else if (variant == 10) {               // plastic fork
                    rect(g, X + 1, Y + 6, 4, 1, 0xF4F4F4);          // handle
                    rect(g, X + 4, Y + 5, 2, 1, 0xF4F4F4);
                    rect(g, X + 5, Y + 2, 1, 3, 0xF4F4F4);          // tines
                    rect(g, X + 7, Y + 2, 1, 3, 0xF4F4F4);
                    rect(g, X + 5, Y + 4, 3, 1, 0xF4F4F4);
                    rect(g, X + 2, Y + 6, 2, 1, 0xC9C9C0);
                } else {                                   // stuck chewing gum
                    rect(g, X + 1, Y + 3, 6, 3, 0xF08AB8);
                    rect(g, X + 2, Y + 2, 3, 1, 0xF08AB8);
                    rect(g, X + 2, Y + 3, 2, 1, 0xFFC0DC);          // shine
                    rect(g, X + 4, Y + 5, 2, 1, 0xC85A8C);
                    rect(g, X + 6, Y + 6, 1, 1, 0xC85A8C);          // string of gum
                }
                break;
            case HAZARDOUS:
                if (variant == 9) {                       // used syringe
                    rect(g, X + 1, Y + 5, 4, 2, 0xE0F0F8);          // barrel
                    rect(g, X + 2, Y + 5, 2, 1, 0xD9443A);          // leftover liquid
                    rect(g, X, Y + 6, 1, 2, 0x8A8F96);              // plunger
                    rect(g, X + 5, Y + 4, 1, 1, 0xF2B03A);          // orange hub
                    rect(g, X + 6, Y + 3, 1, 1, 0xB8BEC6);          // needle
                    rect(g, X + 7, Y + 2, 1, 1, 0xB8BEC6);
                } else if (variant == 10) {               // still-hot BBQ coals
                    rect(g, X + 1, Y + 4, 6, 3, 0x2A2420);
                    rect(g, X + 2, Y + 3, 4, 1, 0x3A322C);
                    rect(g, X + 2, Y + 4, 1, 1, 0xF2602A);          // glowing embers
                    rect(g, X + 5, Y + 5, 1, 1, 0xF2602A);
                    rect(g, X + 3, Y + 6, 1, 1, 0xF2B03A);
                    rect(g, X + 4, Y + 1, 1, 1, 0x8A8F96);          // smoke
                    rect(g, X + 3, Y, 1, 1, 0xB8BEC6);
                } else {                                   // broken mercury thermometer
                    rect(g, X, Y + 5, 3, 1, 0xEAF6FF);
                    rect(g, X + 4, Y + 3, 3, 1, 0xEAF6FF);          // snapped half
                    rect(g, X, Y + 5, 1, 1, 0xD9443A);              // bulb
                    rect(g, X + 1, Y + 5, 1, 1, 0xB8BEC6);          // mercury line
                    rect(g, X + 3, Y + 7, 1, 1, 0xD8DEE6);          // mercury beads
                    rect(g, X + 5, Y + 6, 1, 1, 0xD8DEE6);
                    rect(g, X + 7, Y + 3, 1, 1, 0xB8BEC6);
                }
                break;
        }
    }
}
