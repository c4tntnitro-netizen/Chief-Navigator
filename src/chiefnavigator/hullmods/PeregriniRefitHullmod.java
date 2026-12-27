package chiefnavigator.hullmods;

import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.util.Misc;

/**
 * Task Force Peregrinus refit, built into Peregrini hulls in place of vanilla's
 * Fourteenth Battlegroup hullmod. Mirrors data.hullmods.Fourteenth with the
 * trade reversed: faster and more agile, lighter armor, slightly better flux.
 */
public class PeregriniRefitHullmod extends BaseHullMod {
    public static final String ID = "chief_navigator_peregrini_refit";

    private static final float HANDLING_MULT = 1.07f;
    private static final float ARMOR_PENALTY = 100f;
    private static final float FLUX_MULT = 1.05f;

    @Override
    public void applyEffectsBeforeShipCreation(HullSize hullSize, MutableShipStatsAPI stats, String id) {
        stats.getMaxSpeed().modifyMult(id, HANDLING_MULT);
        stats.getAcceleration().modifyMult(id, HANDLING_MULT);
        stats.getDeceleration().modifyMult(id, HANDLING_MULT);
        stats.getMaxTurnRate().modifyMult(id, HANDLING_MULT);
        stats.getTurnAcceleration().modifyMult(id, HANDLING_MULT);

        stats.getArmorBonus().modifyFlat(id, -ARMOR_PENALTY);

        stats.getFluxCapacity().modifyMult(id, FLUX_MULT);
        stats.getFluxDissipation().modifyMult(id, FLUX_MULT);
    }

    @Override
    public String getDescriptionParam(int index, HullSize hullSize) {
        if (index == 0) return Misc.getRoundedValue(ARMOR_PENALTY);
        if (index == 1) return Math.round((FLUX_MULT - 1f) * 100f) + "%";
        return null;
    }
}
