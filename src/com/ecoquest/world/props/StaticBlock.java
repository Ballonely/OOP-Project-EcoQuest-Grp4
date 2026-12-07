package com.ecoquest.world.props;

import java.awt.Graphics2D;

public final class StaticBlock extends Prop {
    public StaticBlock(int x, int y, int w, int h) { super(x, y, w, h, true); }
    @Override public void draw(Graphics2D g) {}
}
