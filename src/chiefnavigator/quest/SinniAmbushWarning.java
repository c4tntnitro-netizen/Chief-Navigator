package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.util.Misc;

/** Local sensor calls. Neither intercepted traffic nor the war intel upgrades are required. */
final class SinniAmbushWarning {
    static final String TRIGGER = "ChiefNavigatorAmbushChatter";
    static final String ASTEROIDS = "sinni_manpads";
    static final String JUMP = "sinni_transverse";

    private SinniAmbushWarning() {}

    static boolean say(CombatEngineAPI engine, String event) {
        if (!engine.isInCampaign() || engine.isInCampaignSim() || engine.getCombatUI() == null
                || Global.getSector() == null) return false;
        var player = Global.getSector().getPlayerFleet();
        if (player == null || !SinniSystemVignetteScript.isSinniInFleet(player)) return false;
        var lines = HefChatter.load(TRIGGER).get(event);
        if (lines == null || lines.isEmpty()) return false;
        engine.getCombatUI().addMessage(0, Misc.getPositiveHighlightColor(), "Sinni",
                Misc.getTextColor(), ": " + lines.get(0));
        return true;
    }
}
