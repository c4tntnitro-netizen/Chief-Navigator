import chiefnavigator.hullmods.LonginiusCore;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import java.awt.Color;
import java.util.HashMap;
import java.util.Map;

/** Check that Ish's combat visuals are limited to the four gold color overrides. */
public final class IshEffectsRegression extends WallResearchRegression {
    private static Map<String, Color> effects(String hullId) {
        Map<String, Color> colors = new HashMap<>();
        ShipHullSpecAPI spec = mock(ShipHullSpecAPI.class, (n, a) -> n.equals("getHullId") ? hullId : null);
        ShipAPI ship = mock(ShipAPI.class, (n, a) -> switch (n) {
            case "getHullSpec" -> spec;
            case "setVentCoreColor", "setVentFringeColor", "setOverloadColor", "setExplosionFlashColorOverride" ->
                colors.put(n, (Color) a[0]);
            default -> throw new AssertionError("Unexpected ship operation " + n);
        });
        new LonginiusCore().advanceInCombat(ship, 0.1f);
        return colors;
    }

    public static void main(String[] args) {
        Global.setCombatEngine(mock(CombatEngineAPI.class, (n, a) -> {
            throw new AssertionError("Unexpected combat operation " + n);
        }));
        check(effects("facet").isEmpty(), "Ordinary Facets stay unchanged");
        check(effects("chief_navigator_time_freeze_facet").equals(Map.of(
                "setVentCoreColor", new Color(238, 229, 195),
                "setVentFringeColor", new Color(191, 181, 147),
                "setOverloadColor", new Color(221, 211, 175),
                "setExplosionFlashColorOverride", new Color(235, 220, 166))), "Ish's gold effects");
        System.out.println("PASS Ish gold effects and hull isolation");
    }
}
