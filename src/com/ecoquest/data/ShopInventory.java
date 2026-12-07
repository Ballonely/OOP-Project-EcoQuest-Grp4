package com.ecoquest.data;

import com.ecoquest.data.UserDatabase.Account;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Per-account shop inventory: which bags were bought, which bag is equipped, the upgrade level of
 * the shoes, gloves and water bottle, and how many healing potions and scanner charges are carried.
 * Stored next to the account file in ~/.ecoquest/inventory.db so purchases survive a restart;
 * guest inventories stay in memory.
 *
 * <p>Line format (tab separated): key, owned item ids (comma separated), equipped bag id
 * (empty for none), shoes level (0-5), gloves level (0-5), potion count, scanner count, water
 * bottle (stamina) level (0-5). Seven-field lines from before the water bottle read as level 0.
 * Older six-field lines (shoes equipped, gloves equipped, potions) are still read: shoes or gloves
 * bought before upgrades existed become level 2, which costs about what they were bought for.
 */
public final class ShopInventory {
    public static final int MAX_POTIONS = 5;
    public static final int MAX_SCANNERS = 5;
    public static final int MAX_UPGRADE_LEVEL = 5;
    /** Upgrade level given to shoes or gloves bought before upgrades existed. */
    private static final int LEGACY_UPGRADE_LEVEL = 2;

    private final Path file;   // null = never saved (guest)
    private final String key;  // Base64 of the lower-case username
    private final Set<String> owned = new LinkedHashSet<>();
    private String equippedBag = "";
    private int shoesLevel;
    private int glovesLevel;
    private int staminaLevel;
    private int potions;
    private int scanners;

    /** Saves the inventory somewhere other than the local file, e.g. the EcoQuest server. */
    interface Sink {
        void save(ShopInventory inventory) throws IOException;
    }

    private final Sink sink;   // null = save to file (or nowhere for guests)

    private ShopInventory(Path file, String key) {
        this(file, key, null);
    }

    private ShopInventory(Path file, String key, Sink sink) {
        this.file = file;
        this.key = key;
        this.sink = sink;
    }

    /** An inventory loaded from the server: values are clamped, and every change goes to {@code sink}. */
    static ShopInventory restore(Iterable<String> owned, String equippedBag, int shoesLevel,
            int glovesLevel, int staminaLevel, int potions, int scanners, Sink sink) {
        ShopInventory inventory = new ShopInventory(null, null, sink);
        for (String id : owned) {
            if (id != null && !id.isBlank()) inventory.owned.add(id.trim());
        }
        inventory.equippedBag = equippedBag != null && inventory.owned.contains(equippedBag) ? equippedBag : "";
        inventory.shoesLevel = clamp(shoesLevel, MAX_UPGRADE_LEVEL);
        inventory.glovesLevel = clamp(glovesLevel, MAX_UPGRADE_LEVEL);
        inventory.staminaLevel = clamp(staminaLevel, MAX_UPGRADE_LEVEL);
        inventory.potions = clamp(potions, MAX_POTIONS);
        inventory.scanners = clamp(scanners, MAX_SCANNERS);
        return inventory;
    }

    /** An inventory that is never written to disk. */
    public static ShopInventory inMemory() {
        return new ShopInventory(null, null);
    }

    /** Loads the account's inventory; guests (and unreadable files) start empty. */
    public static ShopInventory load(Account account) {
        return load(account, Paths.get(System.getProperty("user.home"), ".ecoquest", "inventory.db"));
    }

    public static ShopInventory load(Account account, Path file) {
        if (account == null || account.isGuest()) return inMemory();
        String key = Base64.getEncoder().encodeToString(
                account.getUsername().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
        ShopInventory inventory = new ShopInventory(file.toAbsolutePath(), key);
        try {
            if (Files.exists(inventory.file)) {
                for (String line : Files.readAllLines(inventory.file, StandardCharsets.UTF_8)) {
                    String[] f = line.split("\t", -1);
                    if (f.length < 6 || f.length > 8 || !f[0].equals(key)) continue;
                    for (String id : f[1].split(",")) {
                        if (!id.isBlank()) inventory.owned.add(id.trim());
                    }
                    inventory.equippedBag = inventory.owned.contains(f[2]) ? f[2] : "";
                    if (f.length == 6) {                       // before upgrades: owned flags
                        inventory.shoesLevel = inventory.owned.remove("SHOES") ? LEGACY_UPGRADE_LEVEL : 0;
                        inventory.glovesLevel = inventory.owned.remove("GLOVES") ? LEGACY_UPGRADE_LEVEL : 0;
                        inventory.scanners = 0;
                    } else {
                        inventory.shoesLevel = clamp(Integer.parseInt(f[3]), MAX_UPGRADE_LEVEL);
                        inventory.glovesLevel = clamp(Integer.parseInt(f[4]), MAX_UPGRADE_LEVEL);
                        inventory.scanners = clamp(Integer.parseInt(f[6]), MAX_SCANNERS);
                        inventory.staminaLevel = f.length == 8 ? clamp(Integer.parseInt(f[7]), MAX_UPGRADE_LEVEL) : 0;
                    }
                    inventory.potions = clamp(Integer.parseInt(f[5]), MAX_POTIONS);
                }
            }
        } catch (IOException | NumberFormatException e) {
            System.err.println("Could not read shop inventory: " + e.getMessage());
        }
        return inventory;
    }

    public boolean owns(String itemId) { return owned.contains(itemId); }
    public Set<String> getOwned() { return Collections.unmodifiableSet(owned); }
    public String getEquippedBag() { return equippedBag; }
    public int getShoesLevel() { return shoesLevel; }
    public int getGlovesLevel() { return glovesLevel; }
    public int getStaminaLevel() { return staminaLevel; }
    public int getPotions() { return potions; }
    public int getScanners() { return scanners; }

    public void addOwned(String itemId) { owned.add(itemId); save(); }
    public void setEquippedBag(String itemId) { equippedBag = itemId == null ? "" : itemId; save(); }
    public void setShoesLevel(int level) { shoesLevel = clamp(level, MAX_UPGRADE_LEVEL); save(); }
    public void setGlovesLevel(int level) { glovesLevel = clamp(level, MAX_UPGRADE_LEVEL); save(); }
    public void setStaminaLevel(int level) { staminaLevel = clamp(level, MAX_UPGRADE_LEVEL); save(); }
    public void setPotions(int count) { potions = clamp(count, MAX_POTIONS); save(); }
    public void setScanners(int count) { scanners = clamp(count, MAX_SCANNERS); save(); }

    private static int clamp(int value, int max) { return Math.max(0, Math.min(max, value)); }

    private void save() {
        if (sink == null && file == null) return;
        try {
            if (sink != null) sink.save(this);
            else write();
        } catch (IOException e) {
            System.err.println("Could not save shop inventory: " + e.getMessage());
        }
    }

    private void write() throws IOException {
        List<String> lines = new ArrayList<>();
        if (Files.exists(file)) {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (!line.startsWith(key + "\t")) lines.add(line);   // keep other accounts
            }
        }
        lines.add(key + "\t" + String.join(",", owned) + "\t" + equippedBag + "\t"
                + shoesLevel + "\t" + glovesLevel + "\t" + potions + "\t" + scanners + "\t" + staminaLevel);
        Path parent = file.getParent();
        if (parent != null) Files.createDirectories(parent);
        Path temporary = Files.createTempFile(parent, "inventory-", ".tmp");
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                for (String line : lines) {
                    writer.write(line);
                    writer.newLine();
                }
            }
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
