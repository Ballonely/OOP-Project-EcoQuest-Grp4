package com.ecoquest.world;

import com.ecoquest.levels.residential.Level1Residential;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Cleanliness comes from the trash itself: sorted pieces over all trash seen this run. */
class LevelCleanlinessTest {

    /** A bare level: no map, just the litter list the tests fill in. */
    private static final class BareLevel extends Level {
        @Override public String getName() { return "Test Level"; }
        @Override protected void buildTerrain() { }
        @Override protected void buildProps() { }
        @Override protected void buildBins() { }
        @Override protected void buildGarbage() { }

        void litter(int count) {
            for (int i = 0; i < count; i++) garbage.add(new Garbage(GarbageType.RECYCLABLE, 0, i * 20, 0));
        }

        /** The player picks one up and sorts it right. */
        void sortOne() {
            garbage.remove(garbage.size() - 1);
            registerTrashCleared();
        }
    }

    private BareLevel level;

    @BeforeEach
    void setUp() {
        level = new BareLevel();
    }

    @Test
    void noTrashMeansSpotless() {
        assertEquals(100, level.cleanliness());
    }

    @Test
    void untouchedLevelIsZeroPercent() {
        level.litter(10);
        assertEquals(0, level.cleanliness());
    }

    @Test
    void sortingRaisesCleanlinessByShare() {
        level.litter(10);
        for (int i = 0; i < 4; i++) level.sortOne();
        assertEquals(40, level.cleanliness());
    }

    @Test
    void itOnlyReads100WhenNoTrashIsLeft() {
        level.litter(200);
        for (int i = 0; i < 199; i++) level.sortOne();
        assertEquals(99, level.cleanliness());
        level.sortOne();
        assertEquals(100, level.cleanliness());
    }

    @Test
    void trashInTheBagStillCountsAsLeft() {
        level.litter(4);
        level.sortOne();
        level.sortOne();
        level.garbage.remove(0);              // picked up, not yet sorted
        level.setCarriedTrash(() -> 1);
        assertEquals(2, level.trashLeft());   // one on the ground, one in the bag
        assertEquals(50, level.cleanliness());
    }

    @Test
    void trashThrownByABossLowersCleanliness() {
        level.litter(10);
        for (int i = 0; i < 8; i++) level.sortOne();
        int before = level.cleanliness();
        level.litter(6);                       // the boss throws more litter
        assertTrue(level.cleanliness() < before);
        assertEquals(50, level.cleanliness());
    }

    @Test
    void aRealLevelStartsDirty() {
        Level street = new Level1Residential().load();
        assertTrue(street.trashLeft() > 0);
        assertEquals(Level.BASE_CLEANLINESS, street.cleanliness());
    }
}
