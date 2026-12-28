package chiefnavigator.skills;

import com.fs.starfarer.api.characters.MutableCharacterStatsAPI;
import com.fs.starfarer.api.characters.ShipSkillEffect;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;

/** Voss commands the screen as admiral and directs the Legion's batteries and flight deck as captain. */
public final class VossSkills {
    public static final String SALVO = "chief_navigator_voss_rolling_barrage";
    public static final String LINE = "chief_navigator_voss_hold_the_line";
    public static final String POSEIDON = "chief_navigator_voss_star_of_poseidon";
    public static final String SCREEN = "chief_navigator_voss_screening_orders";

    private VossSkills() {}

    public static void train(MutableCharacterStatsAPI stats) {
        if (stats == null) return;
        if (stats.getSkillLevel(SALVO) < 1) stats.setSkillLevel(SALVO, 1);
        if (stats.getSkillLevel(LINE) < 1) stats.setSkillLevel(LINE, 1);
        if (stats.getSkillLevel(POSEIDON) < 1) stats.setSkillLevel(POSEIDON, 1);
        if (stats.getSkillLevel(SCREEN) < 1) stats.setSkillLevel(SCREEN, 1);
    }

    public static final class RollingBarrage implements ShipSkillEffect {
        public void apply(MutableShipStatsAPI s, HullSize size, String id, float level) {
            s.getFighterRefitTimeMult().modifyMult(id, 0.65f);
            s.getMissileAmmoBonus().modifyPercent(id, 50f);
            s.getMissileRoFMult().modifyPercent(id, 25f);
        }
        public void unapply(MutableShipStatsAPI s, HullSize size, String id) {
            s.getFighterRefitTimeMult().unmodify(id);
            s.getMissileAmmoBonus().unmodify(id);
            s.getMissileRoFMult().unmodify(id);
        }
        public String getEffectDescription(float level) {
            return "35% shorter fighter refit time, 50% more missile ammunition and 25% faster missile fire";
        }
        public String getEffectPerLevelDescription() { return null; }
        public ScopeDescription getScopeDescription() { return ScopeDescription.PILOTED_SHIP; }
    }

    public static final class HoldTheLine implements ShipSkillEffect {
        public void apply(MutableShipStatsAPI s, HullSize size, String id, float level) {
            s.getArmorDamageTakenMult().modifyMult(id, 0.75f);
            s.getHullDamageTakenMult().modifyMult(id, 0.8f);
            s.getBallisticWeaponDamageMult().modifyPercent(id, 15f);
            s.getCombatEngineRepairTimeMult().modifyMult(id, 0.6f);
            s.getCombatWeaponRepairTimeMult().modifyMult(id, 0.6f);
        }
        public void unapply(MutableShipStatsAPI s, HullSize size, String id) {
            s.getArmorDamageTakenMult().unmodify(id);
            s.getHullDamageTakenMult().unmodify(id);
            s.getBallisticWeaponDamageMult().unmodify(id);
            s.getCombatEngineRepairTimeMult().unmodify(id);
            s.getCombatWeaponRepairTimeMult().unmodify(id);
        }
        public String getEffectDescription(float level) {
            return "25% less armor damage and 20% less hull damage taken, 15% more ballistic damage dealt. "
                    + "Disabled engines and weapons take 40% less time to repair";
        }
        public String getEffectPerLevelDescription() { return null; }
        public ScopeDescription getScopeDescription() { return ScopeDescription.PILOTED_SHIP; }
    }

    public static final class StarOfPoseidon implements ShipSkillEffect {
        public void apply(MutableShipStatsAPI s, HullSize size, String id, float level) {
            s.getShieldDamageTakenMult().modifyMult(id, 0.5f);
            s.getArmorDamageTakenMult().modifyMult(id, 0.5f);
            s.getHullDamageTakenMult().modifyMult(id, 0.5f);
        }
        public void unapply(MutableShipStatsAPI s, HullSize size, String id) {
            s.getShieldDamageTakenMult().unmodifyMult(id);
            s.getArmorDamageTakenMult().unmodifyMult(id);
            s.getHullDamageTakenMult().unmodifyMult(id);
        }
        public String getEffectDescription(float level) {
            return "50% less damage to shields, armor and hull";
        }
        public String getEffectPerLevelDescription() { return null; }
        public ScopeDescription getScopeDescription() { return ScopeDescription.PILOTED_SHIP; }
    }

    public static final class ScreeningOrders implements ShipSkillEffect {
        public void apply(MutableShipStatsAPI s, HullSize size, String id, float level) {
            if (size != HullSize.FRIGATE && size != HullSize.DESTROYER) return;
            s.getMaxSpeed().modifyPercent(id, 15f);
            s.getDamageToFighters().modifyPercent(id, 30f);
            s.getDamageToMissiles().modifyPercent(id, 30f);
        }
        public void unapply(MutableShipStatsAPI s, HullSize size, String id) {
            s.getMaxSpeed().unmodify(id);
            s.getDamageToFighters().unmodify(id);
            s.getDamageToMissiles().unmodify(id);
        }
        public String getEffectDescription(float level) {
            return "Frigates and destroyers gain 15% top speed and deal 30% more damage to fighters and missiles";
        }
        public String getEffectPerLevelDescription() { return null; }
        public ScopeDescription getScopeDescription() { return ScopeDescription.ALL_SHIPS; }
    }
}
