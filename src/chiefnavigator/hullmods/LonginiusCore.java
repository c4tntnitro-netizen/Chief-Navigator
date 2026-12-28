package chiefnavigator.hullmods;

import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.ShipAPI;
import java.awt.Color;

/** Left Hand Sword reads this built-in from the live hull spec, including on previously spawned Facets. */
public final class LonginiusCore extends BaseHullMod {
    public static final String ID = "chief_navigator_longinius_core";
    public static final float COOLDOWN = 25.5f;

    // Hall of Triumph's GoldenFractalCascade palette. Ish has its own painted hull.
    private static final Color VENT_CORE = new Color(238, 229, 195);
    private static final Color VENT_FRINGE = new Color(191, 181, 147);
    private static final Color OVERLOAD = new Color(221, 211, 175);
    private static final Color EXPLOSION = new Color(235, 220, 166);

    @Override
    public void advanceInCombat(ShipAPI ship, float amount) {
        if (ship == null || !"chief_navigator_time_freeze_facet".equals(ship.getHullSpec().getHullId())) return;
        ship.setVentCoreColor(VENT_CORE);
        ship.setVentFringeColor(VENT_FRINGE);
        ship.setOverloadColor(OVERLOAD);
        ship.setExplosionFlashColorOverride(EXPLOSION);
    }

    public static boolean installed(ShipAPI ship) {
        var hull = ship.getHullSpec();
        return hull != null && hull.getBuiltInMods().contains(ID);
    }
}
