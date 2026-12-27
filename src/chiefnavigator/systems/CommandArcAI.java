package chiefnavigator.systems;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShieldAPI;
import com.fs.starfarer.api.impl.combat.threat.EnergyLashSystemAI;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.WeightedRandomPicker;

/**
 * Energy Lash's own AI with its enemy scoring: near, phased or currently targeted
 * enemies whose shields are not in the way. Allies in a fight score by size, so a
 * good enemy shot comes first and an ally is energized when there is none.
 */
public final class CommandArcAI extends EnergyLashSystemAI {
    /** An ally with an enemy this close is in the fight. */
    public static final float FIGHT_RANGE = 1200f;

    /** Enemies score for being closer than this: two thirds of the range, as Energy Lash's AI does. */
    private static final float CLOSE = CommandArcSystem.RANGE * 2f / 3f;

    @Override
    public WeightedRandomPicker<ShipAPI> getWeightedTargets(ShipAPI shipTarget) {
        WeightedRandomPicker<ShipAPI> picker = new WeightedRandomPicker<>();
        for (ShipAPI other : getPossibleTargets()) {
            float w = other.getOwner() == ship.getOwner() ? allyWeight(other) : enemyWeight(other, shipTarget);
            if (w > 0f) picker.add(other, w);
        }
        return picker;
    }

    private float enemyWeight(ShipAPI enemy, ShipAPI shipTarget) {
        ShieldAPI shield = enemy.getShield();
        if (shield != null && shield.isOn() && Misc.isInArc(shield.getFacing(), Math.max(30f, shield.getActiveArc()),
                enemy.getLocation(), ship.getLocation())) return 0f;
        float w = 0.01f;
        float dist = gap(ship, enemy);
        if (enemy == shipTarget) w += 0.25f;
        if (dist < CLOSE) w += (1f - dist / CLOSE) * 0.5f;
        if (enemy.isPhased()) w += 0.5f;
        return w;
    }

    private float allyWeight(ShipAPI ally) {
        if (ally.isNonCombat(false) || ally.isRetreating()) return 0f;
        for (ShipAPI s : Global.getCombatEngine().getShips()) {
            if (s.isFighter() || !s.isAlive() || s.getOwner() == ally.getOwner() || s.getOwner() == 100) continue;
            if (gap(ally, s) > FIGHT_RANGE) continue;
            switch (ally.getHullSize()) {
                case CAPITAL_SHIP: return 0.35f;
                case CRUISER: return 0.3f;
                case DESTROYER: return 0.2f;
                default: return 0.1f;
            }
        }
        return 0f;
    }

    private static float gap(ShipAPI a, ShipAPI b) {
        return Math.max(0f, Misc.getDistance(a.getLocation(), b.getLocation()) - a.getCollisionRadius() - b.getCollisionRadius());
    }
}
