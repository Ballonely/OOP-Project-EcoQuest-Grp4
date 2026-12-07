package com.ecoquest.data;

import com.ecoquest.data.UserDatabase.Account;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShopInventoryTest {

    @TempDir
    Path folder;

    private Path inventoryFile() {
        return folder.resolve("inventory.db");
    }

    @Test
    void countsAndLevelsAreClampedToTheirLimits() {
        ShopInventory inventory = ShopInventory.inMemory();
        inventory.setPotions(99);
        inventory.setScanners(-3);
        inventory.setShoesLevel(ShopInventory.MAX_UPGRADE_LEVEL + 4);
        assertEquals(ShopInventory.MAX_POTIONS, inventory.getPotions());
        assertEquals(0, inventory.getScanners());
        assertEquals(ShopInventory.MAX_UPGRADE_LEVEL, inventory.getShoesLevel());
    }

    @Test
    void ownedItemsCannotBeChangedFromOutside() {
        ShopInventory inventory = ShopInventory.inMemory();
        inventory.addOwned("BAG_LARGE");
        assertThrows(UnsupportedOperationException.class, () -> inventory.getOwned().add("FREE_ITEM"));
    }

    @Test
    void guestsGetAnInventoryThatIsNeverWritten() {
        ShopInventory inventory = ShopInventory.load(Account.guest(), inventoryFile());
        inventory.addOwned("BAG_LARGE");
        assertFalse(Files.exists(inventoryFile()));
    }

    @Test
    void everythingSurvivesASaveAndLoad() throws Exception {
        Account tala = TestAccounts.register(folder, "tala");
        ShopInventory inventory = ShopInventory.load(tala, inventoryFile());
        inventory.addOwned("BAG_LARGE");
        inventory.setEquippedBag("BAG_LARGE");
        inventory.setShoesLevel(3);
        inventory.setGlovesLevel(1);
        inventory.setStaminaLevel(2);
        inventory.setPotions(4);
        inventory.setScanners(2);

        ShopInventory again = ShopInventory.load(tala, inventoryFile());
        assertTrue(again.owns("BAG_LARGE"));
        assertEquals("BAG_LARGE", again.getEquippedBag());
        assertEquals(3, again.getShoesLevel());
        assertEquals(1, again.getGlovesLevel());
        assertEquals(2, again.getStaminaLevel());
        assertEquals(4, again.getPotions());
        assertEquals(2, again.getScanners());
    }

    @Test
    void oldSaveFilesAreUpgraded() throws Exception {
        Account tala = TestAccounts.register(folder, "tala");
        String key = Base64.getEncoder().encodeToString("tala".getBytes(StandardCharsets.UTF_8));
        // 6-field line from before upgrades: shoes and gloves were plain owned items
        Files.writeString(inventoryFile(), key + "\tSHOES,GLOVES,BAG_LARGE\tNOT_OWNED_BAG\t0\t0\t3\n");

        ShopInventory inventory = ShopInventory.load(tala, inventoryFile());
        assertEquals(2, inventory.getShoesLevel());
        assertEquals(2, inventory.getGlovesLevel());
        assertFalse(inventory.owns("SHOES"));
        assertTrue(inventory.owns("BAG_LARGE"));
        assertEquals("", inventory.getEquippedBag(), "a bag that is not owned is not equipped");
        assertEquals(3, inventory.getPotions());
    }
}
