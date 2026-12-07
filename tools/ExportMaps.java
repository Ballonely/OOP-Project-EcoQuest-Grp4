import com.ecoquest.levels.beach.Level4Beach;
import com.ecoquest.levels.city.Level5City;
import com.ecoquest.levels.market.Level3Market;
import com.ecoquest.levels.park.Level2Park;
import com.ecoquest.levels.residential.Level1Residential;
import com.ecoquest.levels.tutorial.TutorialLevel;
import com.ecoquest.world.Config;
import com.ecoquest.world.Level;
import com.ecoquest.world.Player;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Developer tool: saves the level maps (tutorial, Levels 1-5) as PNG files in
 * assets/maps/, so they can be viewed or shared as images. The game does not load these files;
 * it keeps drawing the maps in code, so re-run this tool after changing a level's layout.
 *
 * Each map shows the ground, props and bins of a fresh level, with no litter, no player,
 * no NPCs (such as the Level 5 cars), no tutorial arrows and no dirty haze, at 2x size (1024 x 576, the game window size).
 *
 * Usage (from the project root, after run.bat has compiled the game into bin/):
 *   javac -cp bin -d tools/out tools/ExportMaps.java
 *   java -cp "bin;tools/out" ExportMaps
 */
public final class ExportMaps {
    private static final int SCALE = Config.SCALE;

    public static void main(String[] args) throws Exception {
        File dir = new File("assets/maps");
        dir.mkdirs();
        export(new TutorialLevel(), new File(dir, "tutorial_map.png"));
        export(new Level1Residential(), new File(dir, "residential_map.png"));
        export(new Level2Park(), new File(dir, "park_map.png"));
        export(new Level3Market(), new File(dir, "market_map.png"));
        export(new Level4Beach(), new File(dir, "beach_map.png"));
        export(new Level5City(), new File(dir, "city_level_map.png"));
    }

    private static void export(Level level, File out) throws Exception {
        level.load();
        int total = level.getGarbage().size();
        level.getGarbage().clear();
        // Mark every piece as sorted so cleanliness is 100% and the dirty haze is not drawn.
        Method sorted = Level.class.getDeclaredMethod("devSetSortedCorrect", int.class);
        sorted.setAccessible(true);
        sorted.invoke(level, total);
        // NPCs (the Level 5 traffic) move around, so they are not part of the map.
        Field npcs = Level.class.getDeclaredField("npcs");
        npcs.setAccessible(true);
        ((java.util.List<?>) npcs.get(level)).clear();
        if (level instanceof TutorialLevel) {
            // A finished tutorial draws no guide arrows.
            Field done = TutorialLevel.class.getDeclaredField("doneTimer");
            done.setAccessible(true);
            done.setDouble(level, 1);
        }

        BufferedImage world = new BufferedImage(Config.WORLD_W, Config.WORLD_H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = world.createGraphics();
        Player offscreen = new Player(-1000, -1000);   // Level.draw needs a player; keep it out of view
        level.draw(g, offscreen);
        g.dispose();

        BufferedImage big = new BufferedImage(Config.WORLD_W * SCALE, Config.WORLD_H * SCALE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D bg = big.createGraphics();
        bg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        bg.drawImage(world, 0, 0, big.getWidth(), big.getHeight(), null);
        bg.dispose();
        ImageIO.write(big, "png", out);
        System.out.println("wrote " + out.getPath() + " (" + big.getWidth() + "x" + big.getHeight() + ")");
    }
}
