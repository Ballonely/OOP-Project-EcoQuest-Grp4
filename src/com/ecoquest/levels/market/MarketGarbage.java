package com.ecoquest.levels.market;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import com.ecoquest.world.Garbage;

/** Town Market litter: a regular {@link Garbage} with its own name, icon and wrong-bin tip. */
final class MarketGarbage extends Garbage {
    /** Market icons are 16px art; drawn at this size so they read clearly on the shared world. */
    private static final int ICON_SIZE = 11;
    private final MarketTrash.Def def;

    MarketGarbage(MarketTrash.Def def, double x, double y) {
        super(def.type(), 0, x, y);
        this.def = def;
    }

    @Override public String getItemName() { return def.name(); }

    @Override public String getTip() { return def.tip(); }

    @Override
    public Garbage copyAt(double newX, double newY) {
        return copyFlagsTo(new MarketGarbage(def, newX, newY));
    }

    @Override
    public void draw(Graphics2D g) {
        int cx = (int) Math.round(x + SIZE / 2.0), bottom = (int) Math.round(y + SIZE);
        int lift = liftPixels();
        double scale = popScale();
        if (isIconMode()) {
            g.setColor(new Color(0, 0, 0, 60));
            g.fillOval(cx - 5, bottom - 2, 10, 3);
        } else {
            drawShadow(g, cx, bottom, 10, lift);
        }
        Object hint = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        int s = (int) Math.round(ICON_SIZE * scale);
        if (s > 0) g.drawImage(MarketSprites.trashIcon(def), cx - s / 2, bottom - s - lift, s, s, null);
        if (hint != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, hint);
        drawGlint(g, cx - ICON_SIZE / 2, bottom - ICON_SIZE - lift, ICON_SIZE);
        drawPickupMarker(g, cx - ICON_SIZE / 2, bottom - ICON_SIZE, ICON_SIZE);
    }
}
