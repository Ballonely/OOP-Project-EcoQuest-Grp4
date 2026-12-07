package com.ecoquest.core;

import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionListener;
import java.awt.event.MouseWheelEvent;
import java.awt.Point;
import java.util.HashSet;
import java.util.Set;

/**
 * Centralized input state. Listeners only ever push raw events into this
 * class; every other system polls it, which keeps input handling decoupled
 * from game logic and avoids per-keystroke event-thread lag.
 */
public class InputHandler extends MouseAdapter implements KeyListener, MouseMotionListener {

    private final Set<Integer> pressedKeys = new HashSet<>();
    private final Set<Integer> justPressedKeys = new HashSet<>();

    private volatile int mouseX;
    private volatile int mouseY;
    private int clickX;
    private int clickY;
    private boolean mouseClicked;
    private int clickButton;      // MouseEvent.BUTTON1 / BUTTON3... of the pending click
    private int consumedButton;   // button of the click last returned by consumeMouseClick
    private volatile boolean mousePressed;
    private int wheelNotches;   // wheel clicks not yet consumed: + = scrolled down, - = up

    // Maps physical panel pixels to the fixed logical resolution (see setViewTransform).
    private volatile double viewScale = 1.0;
    private volatile double viewOffsetX;
    private volatile double viewOffsetY;

    /**
     * Sets how the logical canvas is placed inside the panel, so mouse events
     * are reported in logical coordinates regardless of the window size.
     */
    public void setViewTransform(double scale, double offsetX, double offsetY) {
        viewScale = scale > 0 ? scale : 1.0;
        viewOffsetX = offsetX;
        viewOffsetY = offsetY;
    }

    private int toLogicalX(int x) { return (int) Math.floor((x - viewOffsetX) / viewScale); }
    private int toLogicalY(int y) { return (int) Math.floor((y - viewOffsetY) / viewScale); }

    @Override
    public void keyPressed(KeyEvent e) {
        int code = e.getKeyCode();
        if (!pressedKeys.contains(code)) {
            justPressedKeys.add(code);
        }
        pressedKeys.add(code);
    }

    @Override
    public void keyReleased(KeyEvent e) {
        pressedKeys.remove(e.getKeyCode());
    }

    @Override
    public void keyTyped(KeyEvent e) {
        // Not used: movement and menu nav rely on keyPressed/keyReleased polling.
    }

    @Override
    public void mouseMoved(MouseEvent e) {
        mouseX = toLogicalX(e.getX());
        mouseY = toLogicalY(e.getY());
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        mouseX = toLogicalX(e.getX());
        mouseY = toLogicalY(e.getY());
    }

    @Override
    public synchronized void mousePressed(MouseEvent e) {
        mouseX = toLogicalX(e.getX());
        mouseY = toLogicalY(e.getY());
        clickX = mouseX;
        clickY = mouseY;
        clickButton = e.getButton();
        mousePressed = true;
        mouseClicked = true;
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        mousePressed = false;
    }

    @Override
    public synchronized void mouseWheelMoved(MouseWheelEvent e) {
        wheelNotches += e.getWheelRotation();
    }

    public boolean isKeyDown(int keyCode) {
        return pressedKeys.contains(keyCode);
    }

    /** True only on the single update tick after the key went down. */
    public boolean isKeyJustPressed(int keyCode) {
        return justPressedKeys.contains(keyCode);
    }

    /** Must be called once per update tick, after all systems have polled input. */
    public void endFrame() {
        justPressedKeys.clear();
    }

    /** Returns and consumes the next mouse click, retaining its original coordinates. */
    public synchronized Point consumeMouseClick() {
        if (!mouseClicked) return null;
        mouseClicked = false;
        consumedButton = clickButton;
        return new Point(clickX, clickY);
    }

    /**
     * Mouse button (MouseEvent.BUTTON1 = left, BUTTON3 = right) of the click last returned by
     * {@link #consumeMouseClick()}.
     */
    public synchronized int getConsumedClickButton() {
        return consumedButton;
    }

    /** Returns and clears the wheel clicks since the last call (positive = scrolled down). */
    public synchronized int consumeWheel() {
        int n = wheelNotches;
        wheelNotches = 0;
        return n;
    }

    public int getMouseX() { return mouseX; }
    public int getMouseY() { return mouseY; }
    public boolean isMousePressed() { return mousePressed; }
}
