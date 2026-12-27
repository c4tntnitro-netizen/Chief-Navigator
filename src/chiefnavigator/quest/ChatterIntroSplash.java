package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import org.histidine.chatter.combat.ChatterCombatPlugin;

/**
 * Shows Combat Chatter's fleet-intro splash (a faction sigil and a name, flashed in the
 * middle of the screen) at any time during combat. Mission scripts call this; Chatter's
 * setup record is protected, so the call goes through a subclass, as GautamaReincarnation
 * does for its warning.
 */
public final class ChatterIntroSplash {
    private ChatterIntroSplash() { }

    /**
     * @param name     text under the sigil (Chatter shows it in capitals)
     * @param image    sprite path of the sigil
     * @param factionId faction whose Chatter intro sound plays, if it has one
     * @param key      any object identifying the fleet, for Chatter's repeat check
     * @return true if Chatter was present and the splash was queued
     */
    public static boolean show(String name, String image, String factionId, Object key) {
        try {
            ChatterCombatPlugin chatter = ChatterCombatPlugin.getInstance();
            if (chatter == null) return false;
            Bridge.show(chatter, name, image, factionId, System.identityHashCode(key));
            return true;
        } catch (RuntimeException | LinkageError failure) {
            Global.getLogger(ChatterIntroSplash.class).error(
                    "Could not show Combat Chatter's intro splash", failure);
            return false;
        }
    }

    private static final class Bridge extends ChatterCombatPlugin {
        private static void show(ChatterCombatPlugin chatter, String name, String image,
                String factionId, int hash) {
            // No flagship id: Chatter's hull-based static lookup stays off.
            chatter.generateFleetIntro(new FleetIntroSetupData(
                    null, name, image, null, false, factionId, null, false, hash));
        }
    }
}
