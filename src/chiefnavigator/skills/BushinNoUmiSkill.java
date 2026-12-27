package chiefnavigator.skills;

import com.fs.starfarer.api.characters.MutableCharacterStatsAPI;
import com.fs.starfarer.api.characters.SkillSpecAPI;
import com.fs.starfarer.api.characters.ShipSkillEffect;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.impl.campaign.skills.BaseSkillEffectDescription;
import com.fs.starfarer.api.ui.TooltipMakerAPI;

/** Muratani Avi's stronger version of Adept of the Waves: same effects, larger numbers. */
public final class BushinNoUmiSkill {
    public static final String ID = "chief_navigator_bushin_no_umi";
    public static final float MANEUVERABILITY_PERCENT = 75f;
    public static final float FRIGATE_SPEED_FLAT = 105f;
    public static final float DESTROYER_SPEED_FLAT = 60f;
    public static final float CRUISER_SPEED_FLAT = 45f;
    public static final float CAPITAL_SPEED_FLAT = 35f;
    public static final float ELITE_SPEED_FLAT = 25f;

    private BushinNoUmiSkill() { }

    private static float speedBonus(HullSize hullSize) {
        if (hullSize == HullSize.FRIGATE) return FRIGATE_SPEED_FLAT;
        if (hullSize == HullSize.DESTROYER) return DESTROYER_SPEED_FLAT;
        if (hullSize == HullSize.CRUISER) return CRUISER_SPEED_FLAT;
        if (hullSize == HullSize.CAPITAL_SHIP) return CAPITAL_SPEED_FLAT;
        return 0f;
    }

    public static final class Level1 extends BaseSkillEffectDescription implements ShipSkillEffect {
        @Override
        public void apply(MutableShipStatsAPI stats, HullSize hullSize,
                          String id, float level) {
            stats.getAcceleration().modifyPercent(id, MANEUVERABILITY_PERCENT);
            stats.getDeceleration().modifyPercent(id, MANEUVERABILITY_PERCENT);
            // Match Helmsmanship's maneuverability convention for turn acceleration.
            stats.getTurnAcceleration().modifyPercent(id, MANEUVERABILITY_PERCENT * 2f);
            stats.getMaxTurnRate().modifyPercent(id, MANEUVERABILITY_PERCENT);
            // Elite already uses id for its own flat modifier; both must stack.
            stats.getMaxSpeed().modifyFlat(id + "_base_speed", speedBonus(hullSize));
        }

        @Override
        public void unapply(MutableShipStatsAPI stats, HullSize hullSize, String id) {
            stats.getAcceleration().unmodifyPercent(id);
            stats.getDeceleration().unmodifyPercent(id);
            stats.getTurnAcceleration().unmodifyPercent(id);
            stats.getMaxTurnRate().unmodifyPercent(id);
            stats.getMaxSpeed().unmodifyFlat(id + "_base_speed");
        }

        @Override
        public String getEffectDescription(float level) { return null; }

        @Override
        public void createCustomDescription(MutableCharacterStatsAPI stats,
                SkillSpecAPI skill, TooltipMakerAPI info, float width) {
            init(stats, skill);
            info.addPara("%s maneuverability", 0f, hc, "+75%");
            info.addPara("%s su/second to top speed for frigates/destroyers/cruisers/capital ships",
                    0f, hc, "+105/+60/+45/+35");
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
            stats.getMaxSpeed().modifyFlat(id, ELITE_SPEED_FLAT);
            stats.getAllowZeroFluxAtAnyLevel().modifyFlat(id, 1f);
        }

        @Override
        public void unapply(MutableShipStatsAPI stats, HullSize hullSize, String id) {
            stats.getMaxSpeed().unmodifyFlat(id);
            stats.getAllowZeroFluxAtAnyLevel().unmodifyFlat(id);
        }

        @Override
        public String getEffectDescription(float level) { return null; }

        @Override
        public void createCustomDescription(MutableCharacterStatsAPI stats,
                SkillSpecAPI skill, TooltipMakerAPI info, float width) {
            init(stats, skill);
            info.addPara("%s su/second to top speed", 0f, hc, "+25");
            info.addPara("The 0-flux speed boost is activated at any flux level, "
                    + "if the ship is not generating flux or is venting / overloaded",
                    0f, tc);
        }

        @Override
        public ScopeDescription getScopeDescription() {
            return ScopeDescription.PILOTED_SHIP;
        }
    }
}
