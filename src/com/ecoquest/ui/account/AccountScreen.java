package com.ecoquest.ui.account;

import com.ecoquest.data.AccountException;
import com.ecoquest.data.AccountStore;
import com.ecoquest.data.CleanerRole;
import com.ecoquest.data.CorruptDataException;
import com.ecoquest.data.UserDatabase;
import com.ecoquest.data.UserDatabase.Account;
import com.ecoquest.ui.AnimatedBackground;
import com.ecoquest.ui.PixelFont;
import com.ecoquest.ui.SoundFx;
import com.ecoquest.ui.SoundFx.Sound;
import com.ecoquest.util.Constants;
import com.ecoquest.util.SettingsStore;

import javax.imageio.ImageIO;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Graphics;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import static com.ecoquest.ui.account.AccountTheme.*;

/** 16-bit pixel-art login and registration screen drawn over the animated menu background. */
public final class AccountScreen extends JPanel {
    // Palette (matches the Eco Quest pixel login mock-up).
    private static final String REMEMBER_KEY = "rememberedCleanerId";
    /** Node of the package this screen lived in before, so a remembered cleaner ID is kept. */
    private static final String REMEMBER_NODE = "/com/ecoquest/ui";
    private static final int TOAST_MS = 3000;

    private final AccountStore database;
    private final Consumer<Account> onAuthenticated;

    private final JTextField loginIdField = new JTextField();
    private final JPasswordField loginPasswordField = new JPasswordField();
    private final JTextField regNameField = new JTextField();
    private final JTextField regEmailField = new JTextField();
    private final JPasswordField regPasswordField = new JPasswordField();
    private final JPasswordField regConfirmField = new JPasswordField();
    private final JTextField forgotIdField = new JTextField();
    private final JTextField forgotEmailField = new JTextField();
    private final JPasswordField forgotPasswordField = new JPasswordField();
    private final JPasswordField forgotConfirmField = new JPasswordField();

    private final PixelButton loginTab = new PixelButton("PLAYER LOGIN", null);
    private final PixelButton registerTab = new PixelButton("NEW CLEANER", null);
    private final PixelButton loginSubmit = new PixelButton("START SHIFT ▶", ICON_PAD);
    private final PixelButton registerSubmit = new PixelButton("JOIN ECO SQUAD ▶", ICON_PLUS);
    private final PixelButton guestButton = new PixelButton("GUEST PATROL", ICON_BOLT);
    private final PixelButton forgotSubmit = new PixelButton("RESET PASSCODE", null);
    private final RememberToggle rememberToggle = new RememberToggle("REMEMBER CLEANER ID");
    private final StrengthMeter strengthMeter = new StrengthMeter();
    private final RoleCard[] roleCards = new RoleCard[CleanerRole.values().length];
    private final Branding branding = new Branding();
    private final JPanel loginView = transparentPanel(new GridBagLayout());
    private final JPanel registerView = transparentPanel(new GridBagLayout());
    private final JPanel mainLayer = transparentPanel(new BorderLayout());
    private final ModalLayer modalLayer = new ModalLayer();
    private final List<Toast> toasts = new ArrayList<>();
    private CleanerRole selectedRole = CleanerRole.WASTE_COLLECTOR;
    private boolean registering;
    private boolean launching;
    /** A login, registration or reset is waiting for an answer. */
    private boolean busy;

    private final AnimatedBackground background = new AnimatedBackground();
    private final Timer animationTimer = new Timer(33, e -> repaint());

    public AccountScreen(AccountStore database, Consumer<Account> onAuthenticated) {
        this.database = database;
        this.onAuthenticated = onAuthenticated;
        setLayout(null);
        setPreferredSize(new Dimension(Constants.WINDOW_WIDTH, Constants.WINDOW_HEIGHT));

        JPanel column = transparentPanel(null);
        column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
        JPanel card = buildCard();
        WasteBadges badges = new WasteBadges();
        branding.setAlignmentX(CENTER_ALIGNMENT);
        card.setAlignmentX(CENTER_ALIGNMENT);
        badges.setAlignmentX(CENTER_ALIGNMENT);
        column.add(branding);
        column.add(Box.createVerticalStrut(12));
        column.add(card);
        column.add(Box.createVerticalStrut(10));
        column.add(badges);

        JPanel center = transparentPanel(new GridBagLayout());
        center.add(column);
        mainLayer.add(buildTopBar(), BorderLayout.NORTH);
        mainLayer.add(center, BorderLayout.CENTER);

        buildForgotModal();
        modalLayer.setVisible(false);
        add(modalLayer);   // index 0 = painted on top
        add(mainLayer);

        loadRememberedId();
        setMode(false);
    }

    // ------------------------------------------------------------------ layout

    @Override
    public void doLayout() {
        for (Component child : getComponents()) child.setBounds(0, 0, getWidth(), getHeight());
    }

    @Override
    public boolean isOptimizedDrawingEnabled() {
        return false; // layers overlap
    }

    private JPanel buildTopBar() {
        // No fill: the animated background shows through behind the buttons.
        JPanel bar = transparentPanel(new BorderLayout());
        bar.setBorder(BorderFactory.createEmptyBorder(8, 12, 12, 12));

        SfxButton sfx = new SfxButton();
        sfx.addActionListener(e -> toggleSfx(sfx));
        guestButton.setTheme(YELLOW, YELLOW_INK, YELLOW_PALE, YELLOW_INK, null);
        guestButton.setTextPadding(9);
        guestButton.setToolTipText("Play without an account. Progress is not saved.");
        guestButton.addActionListener(e -> startGuestPatrol());
        JPanel right = transparentPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.add(sfx);
        right.add(guestButton);

        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    private JPanel buildCard() {
        JPanel card = new CardPanel(new GridBagLayout(), CARD_WIDTH);
        card.setBorder(BorderFactory.createEmptyBorder(CARD_RING + CARD_PAD - 4, CARD_RING + CARD_PAD,
                CARD_RING + 6 + CARD_PAD - 4, CARD_RING + CARD_PAD));

        loginTab.addActionListener(e -> {
            if (registering) SoundFx.play(Sound.TAB);
            setMode(false);
        });
        registerTab.addActionListener(e -> {
            if (!registering) SoundFx.play(Sound.TAB);
            setMode(true);
        });
        JPanel tabs = transparentPanel(new GridLayout(1, 2, 4, 0));
        tabs.add(loginTab);
        tabs.add(registerTab);

        buildLoginView();
        buildRegisterView();

        int row = 0;
        addRow(card, tabs, row++, 12);
        addRow(card, loginView, row++, 0);
        addRow(card, registerView, row, 0);
        return card;
    }

    private void buildLoginView() {
        LinkButton forgot = new LinkButton("FORGOT CODE?", YELLOW_400);
        forgot.addActionListener(e -> openForgotModal());
        JPanel passcodeRow = transparentPanel(new BorderLayout());
        passcodeRow.add(new PixelLabel("PASSCODE", EMERALD_400, ICON_KEY), BorderLayout.WEST);
        passcodeRow.add(forgot, BorderLayout.EAST);

        int row = 0;
        addRow(loginView, new PixelLabel("CLEANER ID / EMAIL", EMERALD_400, ICON_ID), row++, 6);
        addRow(loginView, new InputBox(loginIdField, "e.g. EcoHero99", null, false), row++, 14);
        addRow(loginView, passcodeRow, row++, 6);
        addRow(loginView, new InputBox(loginPasswordField, "••••••••",
                new EyeToggle(loginPasswordField), false), row++, 12);
        addRow(loginView, rememberToggle, row++, 14);
        loginSubmit.setTheme(GREEN, GREEN_INK, GREEN_PALE, GREEN_INK, null);
        loginSubmit.setTextPadding(14);
        loginSubmit.addActionListener(this::submit);
        addRow(loginView, loginSubmit, row, 0);
    }

    private void buildRegisterView() {
        DocumentListener strengthListener = documentListener(this::updatePasswordStrength);
        regPasswordField.getDocument().addDocumentListener(strengthListener);
        regConfirmField.getDocument().addDocumentListener(strengthListener);

        JPanel passwordGrid = transparentPanel(new GridLayout(1, 2, 12, 0));
        passwordGrid.add(labelledBox("PASSCODE", ICON_LOCK,
                new InputBox(regPasswordField, "Min 8 chars", new EyeToggle(regPasswordField), true)));
        passwordGrid.add(labelledBox("CONFIRM", ICON_CHECK,
                new InputBox(regConfirmField, "Re-enter code", null, true)));

        JPanel roleHeader = transparentPanel(new BorderLayout());
        roleHeader.add(new PixelLabel("SELECT STARTER ROLE & GEAR", YELLOW_300, null), BorderLayout.WEST);
        roleHeader.add(new PixelLabel("+₱" + UserDatabase.STARTER_BONUS + " BONUS", EMERALD_400, null),
                BorderLayout.EAST);
        JPanel roles = transparentPanel(new GridLayout(1, roleCards.length, 8, 0));
        CleanerRole[] values = CleanerRole.values();
        for (int i = 0; i < values.length; i++) {
            roleCards[i] = new RoleCard(values[i]);
            roles.add(roleCards[i]);
        }

        int row = 0;
        addRow(registerView, labelledBox("CLEANER CODENAME", ICON_USER,
                new InputBox(regNameField, "Choose hero name", null, true)), row++, 10);
        addRow(registerView, labelledBox("HQ EMAIL", ICON_MAIL,
                new InputBox(regEmailField, "cleaner@city.org", null, true)), row++, 10);
        addRow(registerView, passwordGrid, row++, 10);
        addRow(registerView, strengthMeter, row++, 12);
        addRow(registerView, roleHeader, row++, 6);
        addRow(registerView, roles, row++, 12);
        registerSubmit.setTheme(YELLOW, YELLOW_INK, YELLOW_PALE, YELLOW_INK, null);
        registerSubmit.setTextPadding(12);
        registerSubmit.addActionListener(this::submit);
        addRow(registerView, registerSubmit, row, 0);
    }

    private void buildForgotModal() {
        JPanel box = new CardPanel(new GridBagLayout(), MODAL_WIDTH);
        box.setBorder(BorderFactory.createEmptyBorder(CARD_RING + 18, CARD_RING + 22,
                CARD_RING + 6 + 20, CARD_RING + 22));

        LinkButton close = new LinkButton("X", SLATE_400);
        close.addActionListener(e -> closeForgotModal());
        JPanel header = transparentPanel(new BorderLayout());
        header.add(new PixelLabel("HQ PASSCODE RECOVERY", YELLOW_300, null), BorderLayout.WEST);
        header.add(close, BorderLayout.EAST);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 2, 0, SLATE_700),
                BorderFactory.createEmptyBorder(0, 0, 8, 0)));

        JPanel passwords = transparentPanel(new GridLayout(1, 2, 12, 0));
        passwords.add(labelledBox("NEW CODE", ICON_LOCK,
                new InputBox(forgotPasswordField, "Min 8 chars", null, true)));
        passwords.add(labelledBox("CONFIRM", ICON_CHECK,
                new InputBox(forgotConfirmField, "Re-enter code", null, true)));

        forgotSubmit.setTheme(YELLOW, YELLOW_INK, YELLOW_PALE, YELLOW_INK, null);
        forgotSubmit.setTextPadding(10);
        forgotSubmit.addActionListener(e -> submitPasswordReset());

        int row = 0;
        addRow(box, header, row++, 12);
        addRow(box, new PixelParagraph("Enter your cleaner ID and the email you registered with, "
                + "then choose a new passcode.", SLATE_300, MODAL_WIDTH - 2 * (CARD_RING + 22)), row++, 12);
        addRow(box, labelledBox("CLEANER ID", ICON_ID,
                new InputBox(forgotIdField, "e.g. EcoHero99", null, true)), row++, 10);
        addRow(box, labelledBox("HQ EMAIL", ICON_MAIL,
                new InputBox(forgotEmailField, "cleaner@city.org", null, true)), row++, 10);
        addRow(box, passwords, row++, 14);
        addRow(box, forgotSubmit, row, 0);

        modalLayer.add(box);
        modalLayer.getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ESCAPE"), "close");
        modalLayer.getActionMap().put("close", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) {
                if (modalLayer.isVisible()) closeForgotModal();
            }
        });
    }

    private JPanel labelledBox(String label, String[] icon, InputBox box) {
        JPanel group = transparentPanel(new BorderLayout(0, 6));
        group.add(new PixelLabel(label, EMERALD_400, icon), BorderLayout.NORTH);
        group.add(box, BorderLayout.CENTER);
        return group;
    }

    private static void addRow(JPanel panel, JComponent content, int row, int bottom) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, bottom, 0);
        panel.add(content, c);
    }

    private static JPanel transparentPanel(LayoutManager layout) {
        JPanel panel = layout == null ? new JPanel() : new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }

    private static DocumentListener documentListener(Runnable onChange) {
        return new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { onChange.run(); }
            @Override public void removeUpdate(DocumentEvent e) { onChange.run(); }
            @Override public void changedUpdate(DocumentEvent e) { onChange.run(); }
        };
    }

    // ------------------------------------------------------------------ behaviour

    private void setMode(boolean register) {
        registering = register;
        loginView.setVisible(!register);
        registerView.setVisible(register);
        branding.setCompact(register);
        if (register) {
            registerTab.setTheme(YELLOW, YELLOW_INK, YELLOW_PALE, YELLOW_INK, YELLOW_INK);
            loginTab.setFlat();
        } else {
            loginTab.setTheme(GREEN, GREEN_INK, GREEN_PALE, GREEN_INK, YELLOW_300);
            registerTab.setFlat();
        }
        revalidate();
        repaint();
        updateDefaultButton();
        focusFirstField();
    }

    private void updateDefaultButton() {
        if (getRootPane() == null) return;
        getRootPane().setDefaultButton(modalLayer.isVisible() ? forgotSubmit
                : registering ? registerSubmit : loginSubmit);
    }

    private void focusFirstField() {
        SwingUtilities.invokeLater(() -> {
            if (modalLayer.isVisible()) {
                (forgotIdField.getText().isEmpty() ? forgotIdField : forgotEmailField).requestFocusInWindow();
            } else if (registering) {
                regNameField.requestFocusInWindow();
            } else if (loginIdField.getText().isEmpty()) {
                loginIdField.requestFocusInWindow();
            } else {
                loginPasswordField.requestFocusInWindow();
            }
        });
    }

    private void selectRole(CleanerRole role) {
        if (selectedRole != role) SoundFx.play(Sound.BLIP);
        selectedRole = role;
        for (RoleCard card : roleCards) card.repaint();
    }

    private void toggleSfx(SfxButton button) {
        SoundFx.setEnabled(!SoundFx.isEnabled());
        button.repaint();
        if (SoundFx.isEnabled()) {
            SoundFx.play(Sound.BLIP);
            showToast("SOUND & MUSIC ENABLED", ToastType.SUCCESS);
        } else {
            showToast("SOUND & MUSIC MUTED", ToastType.INFO);
        }
    }

    private void openForgotModal() {
        SoundFx.play(Sound.BLIP);
        String id = loginIdField.getText().trim();
        if (id.indexOf('@') >= 0) {
            forgotEmailField.setText(id);
        } else {
            forgotIdField.setText(id);
        }
        modalLayer.setVisible(true);
        updateDefaultButton();
        focusFirstField();
    }

    private void closeForgotModal() {
        SoundFx.play(Sound.BLIP);
        modalLayer.setVisible(false);
        forgotPasswordField.setText("");
        forgotConfirmField.setText("");
        updateDefaultButton();
        focusFirstField();
    }

    private void submitPasswordReset() {
        if (busy) return;
        char[] password = forgotPasswordField.getPassword();
        char[] confirmation = forgotConfirmField.getPassword();
        boolean match = Arrays.equals(password, confirmation);
        Arrays.fill(confirmation, '\0');
        forgotPasswordField.setText("");
        forgotConfirmField.setText("");
        if (!match) {
            Arrays.fill(password, '\0');
            fail("PASSCODES DO NOT MATCH!");
            forgotConfirmField.requestFocusInWindow();
            return;
        }
        String id = forgotIdField.getText().trim();
        String email = forgotEmailField.getText().trim();
        runAccountTask(() -> database.resetPassword(id, email, password), password, account -> {
            SoundFx.play(Sound.COIN);
            modalLayer.setVisible(false);
            loginIdField.setText(account.getUsername());
            if (registering) setMode(false);
            updateDefaultButton();
            focusFirstField();
            showToast("PASSCODE RESET! LOG IN WITH YOUR NEW CODE", ToastType.SUCCESS);
        }, forgotPasswordField::requestFocusInWindow);
    }

    private void startGuestPatrol() {
        if (launching || busy) return;
        launching = true;
        SoundFx.play(Sound.FANFARE);
        showToast("GUEST PATROL! PROGRESS WILL NOT BE SAVED", ToastType.INFO);
        launchAfter(900, Account.guest());
    }

    private void updatePasswordStrength() {
        char[] password = regPasswordField.getPassword();
        char[] confirmation = regConfirmField.getPassword();
        try {
            if (password.length == 0) {
                strengthMeter.set("NO CODE", SLATE_500, 0, SLATE_800);
                return;
            }
            if (confirmation.length > 0 && !Arrays.equals(password, confirmation)) {
                strengthMeter.set("MISMATCH!", RED_400, 1, RED_500);
                return;
            }
            boolean upperOrDigit = false;
            boolean symbol = false;
            for (char ch : password) {
                if (Character.isUpperCase(ch) || Character.isDigit(ch)) upperOrDigit = true;
                if (!Character.isLetterOrDigit(ch)) symbol = true;
            }
            int score = 0;
            if (password.length >= 8) score++;
            if (upperOrDigit) score++;
            if (symbol) score++;
            if (password.length >= 12) score++;

            switch (score) {
                case 0: strengthMeter.set("TOO SHORT", RED_400, 0, SLATE_800); break;
                case 1: strengthMeter.set("WEAK CODE", RED_400, 1, RED_500); break;
                case 2: strengthMeter.set("FAIR SECURITY", YELLOW_400, 2, YELLOW_400); break;
                case 3: strengthMeter.set("STRONG CLEANER", EMERALD_400, 3, EMERALD_400); break;
                default: strengthMeter.set("MAX ECO CODE!", CYAN_400, 4, CYAN_400); break;
            }
        } finally {
            Arrays.fill(password, '\0');
            Arrays.fill(confirmation, '\0');
        }
    }

    private void submit(ActionEvent event) {
        if (launching || busy) return;
        boolean register = registering;
        JPasswordField passwordField = register ? regPasswordField : loginPasswordField;
        char[] password = passwordField.getPassword();
        char[] confirmation = regConfirmField.getPassword();
        boolean match = Arrays.equals(password, confirmation);
        Arrays.fill(confirmation, '\0');
        loginPasswordField.setText("");
        regPasswordField.setText("");
        regConfirmField.setText("");
        if (register && !match) {
            Arrays.fill(password, '\0');
            fail("PASSCODES DO NOT MATCH!");
            regConfirmField.requestFocusInWindow();
            return;
        }
        String name = regNameField.getText().trim();
        String email = regEmailField.getText().trim();
        CleanerRole role = selectedRole;
        String id = loginIdField.getText().trim();
        boolean remember = rememberToggle.isChecked();
        runAccountTask(() -> register ? database.register(name, email, password, role) : database.login(id, password),
                password, account -> {
                    launching = true;
                    SoundFx.play(Sound.FANFARE);
                    if (register) {
                        showToast("WELCOME BONUS +₱" + UserDatabase.STARTER_BONUS + " ADDED!", ToastType.SUCCESS);
                        launchAfter(700, account);
                    } else {
                        saveRememberedId(remember ? id : null);
                        onAuthenticated.accept(account);
                    }
                }, passwordField::requestFocusInWindow);
    }

    /** A login, registration or passcode reset; run off the Swing thread by {@link #runAccountTask}. */
    @FunctionalInterface
    private interface AccountTask {
        Account run() throws Exception;
    }

    /**
     * Runs an account task in the background so the window keeps responding: an online server on a
     * free plan can take about a minute to wake up. {@code password} is wiped when the task ends.
     * {@code onSuccess} and the error toasts run back on the Swing thread.
     */
    private void runAccountTask(AccountTask task, char[] password, Consumer<Account> onSuccess,
            Runnable onAccountError) {
        busy = true;
        if (database.isOnline()) showToast("CONNECTING TO THE ECOQUEST SERVER...", ToastType.INFO);
        new SwingWorker<Account, Void>() {
            @Override
            protected Account doInBackground() throws Exception {
                try {
                    return task.run();
                } finally {
                    Arrays.fill(password, '\0');
                }
            }

            @Override
            protected void done() {
                busy = false;
                Account account;
                try {
                    account = get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause();
                    if (cause instanceof AccountException) {
                        fail(cause.getMessage());
                        onAccountError.run();
                    } else if (cause instanceof CorruptDataException) {
                        failStorage("THE ACCOUNT FILE IS DAMAGED. " + cause.getMessage(), (Exception) cause);
                    } else if (cause instanceof IOException) {
                        failStorage(database.isOnline() ? cause.getMessage()
                                : "COULD NOT OPEN THE ACCOUNT FILE. " + cause.getMessage(), (Exception) cause);
                    } else if (cause instanceof GeneralSecurityException) {
                        failStorage("PASSCODE CHECK IS NOT AVAILABLE ON THIS PC.", (Exception) cause);
                    } else {
                        failStorage("SOMETHING WENT WRONG. TRY AGAIN.", new Exception(cause));
                    }
                    return;
                }
                onSuccess.accept(account);
            }
        }.execute();
    }

    private void launchAfter(int delayMs, Account account) {
        Timer timer = new Timer(delayMs, e -> onAuthenticated.accept(account));
        timer.setRepeats(false);
        timer.start();
    }

    private void fail(String message) {
        SoundFx.play(Sound.ERROR);
        showToast(message, ToastType.ERROR);
    }

    /** The account file could not be read or written, or passcode hashing is unavailable. */
    private void failStorage(String message, Exception cause) {
        System.err.println("Account storage error: " + cause);
        fail(message);
    }


    private void loadRememberedId() {
        loginIdField.setText(SettingsStore.atPath(REMEMBER_NODE).get(REMEMBER_KEY, ""));
        rememberToggle.setChecked(true);
    }

    private static void saveRememberedId(String id) {
        SettingsStore prefs = SettingsStore.atPath(REMEMBER_NODE);
        if (id == null) prefs.remove(REMEMBER_KEY);
        else prefs.put(REMEMBER_KEY, id);
    }

    @Override
    public void addNotify() {
        super.addNotify();
        animationTimer.start();
        SwingUtilities.invokeLater(this::updateDefaultButton);
        focusFirstField();
    }

    @Override
    public void removeNotify() {
        animationTimer.stop();
        super.removeNotify();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        if (background.isLoaded()) {
            background.render(g2, getWidth(), getHeight());
        } else {
            g2.setPaint(new GradientPaint(0, 0, new Color(35, 67, 68), 0, getHeight(),
                    new Color(9, 20, 27)));
            g2.fillRect(0, 0, getWidth(), getHeight());
        }
        g2.setColor(new Color(3, 10, 18, 175));
        g2.fillRect(0, 0, getWidth(), getHeight());
        g2.setColor(new Color(0, 0, 0, 28));
        for (int y = 0; y < getHeight(); y += 4) g2.drawLine(0, y, getWidth(), y);
        g2.dispose();
    }

    // ------------------------------------------------------------------ toasts

    private enum ToastType { SUCCESS, ERROR, INFO }

    private static final class Toast {
        final List<String> lines;
        final ToastType type;
        final long expiresAt;

        Toast(String message, ToastType type) {
            this.lines = wrap(message == null ? "" : message.toUpperCase(), 2, 400);
            this.type = type;
            this.expiresAt = System.currentTimeMillis() + TOAST_MS;
        }
    }

    private void showToast(String message, ToastType type) {
        toasts.add(new Toast(message, type));
        while (toasts.size() > 5) toasts.remove(0);
        repaint();
    }

    @Override
    protected void paintChildren(Graphics g) {
        super.paintChildren(g);
        long now = System.currentTimeMillis();
        for (Iterator<Toast> it = toasts.iterator(); it.hasNext(); ) {
            if (it.next().expiresAt <= now) it.remove();
        }
        if (toasts.isEmpty()) return;
        Graphics2D g2 = (Graphics2D) g.create();
        int y = getHeight() - 16;
        for (int i = toasts.size() - 1; i >= 0; i--) {
            Toast toast = toasts.get(i);
            int textW = 0;
            for (String line : toast.lines) textW = Math.max(textW, PixelFont.width(line, 2));
            int w = textW + 32;
            int h = 22 + toast.lines.size() * 20 - 6;
            int x = getWidth() - 16 - w;
            y -= h;
            Color accent = toast.type == ToastType.SUCCESS ? EMERALD_400
                    : toast.type == ToastType.ERROR ? RED_500 : SKY_400;
            Color ink = toast.type == ToastType.SUCCESS ? EMERALD_300
                    : toast.type == ToastType.ERROR ? RED_400 : SKY_300;
            ring(g2, x, y, w, h, 3, Color.BLACK);
            g2.setColor(SLATE_900);
            g2.fillRect(x, y, w, h);
            g2.setColor(new Color(255, 255, 255, 64));
            g2.fillRect(x, y, w, 3);
            g2.fillRect(x, y, 3, h);
            g2.setColor(new Color(0, 0, 0, 102));
            g2.fillRect(x, y + h - 3, w, 3);
            g2.fillRect(x + w - 3, y, 3, h);
            g2.setColor(accent);
            g2.fillRect(x + 6, y + 6, 4, h - 12);
            for (int l = 0; l < toast.lines.size(); l++) {
                text(g2, toast.lines.get(l), x + 18, y + 11 + l * 20, 2, ink);
            }
            y -= 12;
        }
        g2.dispose();
    }

    // ------------------------------------------------------------------ components

    /** Selectable starter-role card with a 16x16 pixel character sprite. */
    private final class RoleCard extends JComponent {
        private final CleanerRole role;
        private boolean hover;

        RoleCard(CleanerRole role) {
            this.role = role;
            setFocusable(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText(role.getDisplayName() + ": " + role.getGear() + ", " + role.getPerk());
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) {
                    requestFocusInWindow();
                    selectRole(role);
                }
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
            });
            getInputMap().put(KeyStroke.getKeyStroke("SPACE"), "select");
            getActionMap().put("select", new AbstractAction() {
                @Override public void actionPerformed(ActionEvent e) { selectRole(role); }
            });
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) { repaint(); }
                @Override public void focusLost(FocusEvent e) { repaint(); }
            });
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(100, 8 + 32 + 6 + 7 + 6 + 7 + 6 + 7 + 8);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            boolean selected = selectedRole == role;
            int w = getWidth(), h = getHeight();
            g2.setColor(selected ? EMERALD_400 : hover || isFocusOwner() ? SLATE_500 : SLATE_700);
            g2.fillRect(0, 0, w, h);
            g2.setColor(selected ? new Color(2, 44, 34, 235) : new Color(15, 23, 42, 235));
            g2.fillRect(2, 2, w - 4, h - 4);

            int y = 8;
            BufferedImage portrait = rolePortrait(role);
            if (portrait != null) {
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g2.drawImage(portrait, (w - 32) / 2, y, 32, 32, null);
            } else {
                sprite(g2, spriteFor(role), (w - 32) / 2, y, 2);
            }
            y += 32 + 6;
            centered(g2, role.getDisplayName().toUpperCase(), y, selected ? WHITE : SLATE_300);
            y += 7 + 6;
            centered(g2, role.getGear().toUpperCase(), y, selected ? EMERALD_300 : SLATE_400);
            y += 7 + 6;
            Color perk = role == CleanerRole.WASTE_COLLECTOR ? YELLOW_400
                    : role == CleanerRole.LITTER_PICKER ? EMERALD_400 : CYAN_400;
            centered(g2, role.getPerk().toUpperCase(), y, perk);
            g2.dispose();
        }

        private void centered(Graphics2D g2, String s, int y, Color color) {
            text(g2, s, (getWidth() - PixelFont.width(s, 1)) / 2, y, 1, color);
        }
    }

    private static final Map<CleanerRole, BufferedImage> PORTRAITS = new EnumMap<>(CleanerRole.class);

    /** Idle front frame (top-left 16x16) of the role's in-game spritesheet, or null if missing. */
    private static BufferedImage rolePortrait(CleanerRole role) {
        if (PORTRAITS.containsKey(role)) return PORTRAITS.get(role);
        BufferedImage frame = null;
        String dir = System.getProperty("user.dir");
        for (File file : new File[] {new File(dir, "assets/" + role.getSpriteSheet()),
                new File(dir, "bin/assets/" + role.getSpriteSheet())}) {
            if (!file.isFile()) continue;
            try {
                BufferedImage sheet = ImageIO.read(file);
                if (sheet != null && sheet.getWidth() >= 16 && sheet.getHeight() >= 16) {
                    frame = sheet.getSubimage(0, 0, 16, 16);
                    break;
                }
            } catch (IOException e) {
                System.err.println("Could not read " + file + ": " + e.getMessage());
            }
        }
        PORTRAITS.put(role, frame);
        return frame;
    }

    /** Fallback card art used only if a role spritesheet is missing. */
    private static int[][] spriteFor(CleanerRole role) {
        switch (role) {
            case WASTE_COLLECTOR:
                return new int[][] {
                        {3, 1, 10, 2, 0x854d0e}, {2, 3, 12, 1, 0xa16207}, {5, 4, 6, 4, 0xfed7aa},
                        {6, 5, 1, 1, 0x000000}, {9, 5, 1, 1, 0x000000}, {4, 8, 8, 5, 0x166534},
                        {7, 8, 2, 5, 0xca8a04}, {5, 13, 2, 3, 0x3f6212}, {9, 13, 2, 3, 0x3f6212}};
            case VOLUNTEER:
                return new int[][] {
                        {4, 1, 8, 3, 0xef4444}, {5, 4, 6, 4, 0xfde047}, {6, 5, 1, 1, 0x000000},
                        {9, 5, 1, 1, 0x000000}, {4, 8, 8, 5, 0x0284c7}, {2, 9, 2, 3, 0x38bdf8},
                        {5, 13, 2, 3, 0x0f172a}, {9, 13, 2, 3, 0x0f172a}};
            case LITTER_PICKER:
            default:
                return new int[][] {
                        {4, 1, 8, 2, 0x22c55e}, {3, 3, 10, 1, 0x15803d}, {5, 4, 6, 4, 0xfde047},
                        {6, 5, 1, 1, 0x000000}, {9, 5, 1, 1, 0x000000}, {4, 8, 8, 5, 0x38bdf8},
                        {6, 8, 4, 5, 0xeab308}, {5, 13, 2, 3, 0x1e293b}, {9, 13, 2, 3, 0x1e293b},
                        {12, 6, 1, 9, 0x92400e}, {11, 14, 3, 2, 0xfde047}};
        }
    }

}
