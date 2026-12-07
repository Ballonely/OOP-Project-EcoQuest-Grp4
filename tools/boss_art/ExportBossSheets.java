import com.ecoquest.levels.city.GridlockGolemSheet;
import com.ecoquest.levels.market.WasteKingSheet;
import com.ecoquest.levels.park.LitterBeastSheet;
import com.ecoquest.levels.residential.TrashMonsterSheet;

import java.io.File;

/**
 * Developer tool: bakes the boss spritesheets in assets/bosses/ from the boss painters in this
 * folder. The game only loads the PNGs; run this again after changing a painter or a clip list.
 *
 * Usage (from the project root, after run.bat has compiled the game into bin/):
 *   javac -encoding UTF-8 -cp bin -d tools/out -sourcepath tools/boss_art tools/boss_art/ExportBossSheets.java
 *   java -cp "bin;tools/out" ExportBossSheets
 */
public final class ExportBossSheets {
    public static void main(String[] args) throws Exception {
        File root = new File(".");
        TrashMonsterSheet.export(root);
        LitterBeastSheet.export(root);
        WasteKingSheet.export(root);
        GridlockGolemSheet.export(root);
    }
}
