package chiefnavigator.skills;

import com.fs.starfarer.api.characters.MutableCharacterStatsAPI;
import com.fs.starfarer.api.characters.SkillSpecAPI;
import com.fs.starfarer.api.characters.ShipSkillEffect;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.impl.campaign.skills.BaseSkillEffectDescription;
import com.fs.starfarer.api.ui.TooltipMakerAPI;

/** Sinni's permanent maneuvering skill; independent of Helmsmanship. */
public final class AdeptOfTheWavesSkill {
    public static final String ID = "chief_navigator_adept_of_the_waves";
    public static final String UPGRADED_ID = "chief_navigator_odysseus_of_the_waves";
    public static final float MANEUVERABILITY_PERCENT = 50f;
    public static final float FRIGATE_SPEED_FLAT = 70f;
    public static final float DESTROYER_SPEED_FLAT = 40f;
    public static final float CRUISER_SPEED_FLAT = 30f;
    public static final float CAPITAL_SPEED_FLAT = 25f;
    public static final float ELITE_SPEED_FLAT = 15f;

    private AdeptOfTheWavesSkill() { }

    private static float speedBonus(HullSize hullSize) {
        if (hullSize == HullSize.FRIGATE) return FRIGATE_SPEED_FLAT;
        if (hullSize == HullSize.DESTROYER) return DESTROYER_SPEED_FLAT;
        if (hullSize == HullSize.CRUISER) return CRUISER_SPEED_FLAT;
        if (hullSize == HullSize.CAPITAL_SHIP) return CAPITAL_SPEED_FLAT;
        return 0f;
    }

    public static class Level1 extends BaseSkillEffectDescription implements ShipSkillEffect {
        protected int strength() { return 1; }

        @Override
        public void apply(MutableShipStatsAPI stats, HullSize hullSize,
                          String id, float level) {
            stats.getAcceleration().modifyPercent(id, MANEUVERABILITY_PERCENT * strength());
            stats.getDeceleration().modifyPercent(id, MANEUVERABILITY_PERCENT * strength());
            // Match Helmsmanship's maneuverability convention for turn acceleration.
            stats.getTurnAcceleration().modifyPercent(id, MANEUVERABILITY_PERCENT * 2f * strength());
            stats.getMaxTurnRate().modifyPercent(id, MANEUVERABILITY_PERCENT * strength());
            stats.getMaxSpeed().unmodifyPercent(id);
            // Elite already uses id for its own flat modifier; both must stack.
            stats.getMaxSpeed().modifyFlat(id + "_base_speed", speedBonus(hullSize) * strength());
        }

        @Override
        public void unapply(MutableShipStatsAPI stats, HullSize hullSize, String id) {
            stats.getAcceleration().unmodifyPercent(id);
            stats.getDeceleration().unmodifyPercent(id);
            stats.getTurnAcceleration().unmodifyPercent(id);
            stats.getMaxTurnRate().unmodifyPercent(id);
            stats.getMaxSpeed().unmodifyPercent(id);
            stats.getMaxSpeed().unmodifyFlat(id + "_base_speed");
        }

        @Override
        public String getEffectDescription(float level) { return null; }

        @Override
        public void createCustomDescription(MutableCharacterStatsAPI stats,
                SkillSpecAPI skill, TooltipMakerAPI info, float width) {
            init(stats, skill);
            info.addPara("%s maneuverability", 0f, hc, "+" + (50 * strength()) + "%");
            info.addPara("%s su/second to top speed for frigates/destroyers/cruisers/capital ships",
                    0f, hc, strength() == 2 ? "+140/+80/+60/+50" : "+70/+40/+30/+25");
        }

        @Override
        public ScopeDescription getScopeDescription() {
            return ScopeDescription.PILOTED_SHIP;
        }
    }

    public static final class Odysseus extends Level1 {
        @Override
        protected int strength() { return 2; }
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
            info.addPara("%s su/second to top speed", 0f, hc, "+15");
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
