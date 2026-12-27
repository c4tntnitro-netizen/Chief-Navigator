package chiefnavigator.skills;

import com.fs.starfarer.api.characters.MutableCharacterStatsAPI;
import com.fs.starfarer.api.characters.SkillSpecAPI;
import com.fs.starfarer.api.characters.ShipSkillEffect;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.impl.campaign.skills.BaseSkillEffectDescription;
import com.fs.starfarer.api.ui.TooltipMakerAPI;

/** Muratani Avi's stronger version of Adept of the Stars: same effects, larger numbers. */
public final class BushinNoHoshiSkill {
    public static final String ID = "chief_navigator_bushin_no_hoshi";
    public static final float BONUS_CHARGES = 2f;
    public static final float REGEN_PERCENT = 50f;
    public static final float RANGE_PERCENT = 50f;
    public static final float COOLDOWN_MULT = 0.5f;
    public static final float DAMAGE_TAKEN_MULT = 0.75f;

    private BushinNoHoshiSkill() { }

    public static final class Level1 extends BaseSkillEffectDescription implements ShipSkillEffect {
        @Override
        public void apply(MutableShipStatsAPI stats, HullSize hullSize,
                          String id, float level) {
            stats.getArmorDamageTakenMult().modifyMult(id, DAMAGE_TAKEN_MULT);
            stats.getHullDamageTakenMult().modifyMult(id, DAMAGE_TAKEN_MULT);
            stats.getShieldDamageTakenMult().modifyMult(id, DAMAGE_TAKEN_MULT);
        }

        @Override
        public void unapply(MutableShipStatsAPI stats, HullSize hullSize, String id) {
            stats.getArmorDamageTakenMult().unmodifyMult(id);
            stats.getHullDamageTakenMult().unmodifyMult(id);
            stats.getShieldDamageTakenMult().unmodifyMult(id);
        }

        @Override
        public String getEffectDescription(float level) { return null; }

        @Override
        public void createCustomDescription(MutableCharacterStatsAPI stats,
                SkillSpecAPI skill, TooltipMakerAPI info, float width) {
            init(stats, skill);
            info.addPara("%s damage taken", 0f, hc, "-25%");
        }

        @Override
        public ScopeDescription getScopeDescription() {
            return ScopeDescription.PILOTED_SHIP;
        }
    }

    public static final class Elite extends BaseSkillEffectDescription implements ShipSkillEffect {
        @Override
        public void apply(MutableShipStatsAPI stats, HullSize hullSize,
                          String id, float level) {
            stats.getSystemUsesBonus().modifyFlat(id, BONUS_CHARGES);
            stats.getSystemRegenBonus().modifyPercent(id, REGEN_PERCENT);
            stats.getSystemRangeBonus().modifyPercent(id, RANGE_PERCENT);
            stats.getSystemCooldownBonus().modifyMult(id, COOLDOWN_MULT);
        }

        @Override
        public void unapply(MutableShipStatsAPI stats, HullSize hullSize, String id) {
            stats.getSystemUsesBonus().unmodifyFlat(id);
            stats.getSystemRegenBonus().unmodifyPercent(id);
            stats.getSystemRangeBonus().unmodifyPercent(id);
            stats.getSystemCooldownBonus().unmodifyMult(id);
        }

        @Override
        public String getEffectDescription(float level) { return null; }

        @Override
        public void createCustomDescription(MutableCharacterStatsAPI stats,
                SkillSpecAPI skill, TooltipMakerAPI info, float width) {
            init(stats, skill);
            info.addPara("If the ship's system has charges: %s charges", 0f, hc, "+2");
            info.addPara("If the ship's system regenerates charges: %s regeneration rate",
                    0f, hc, "+50%");
            info.addPara("If the ship's system has range: %s range", 0f, hc, "+50%");
            info.addPara("If the ship's system has a cooldown: %s cooldown",
                    0f, hc, "-50%");
        }

        @Override
        public ScopeDescription getScopeDescription() {
            return ScopeDescription.PILOTED_SHIP;
        }
    }
}
