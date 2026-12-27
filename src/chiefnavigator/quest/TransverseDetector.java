package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.util.Misc;

/** The HEF war screen unlocks both readings. Old sensor cores remain valid cargo on existing saves. */
public final class TransverseDetector {
    public static final String ITEM_ID = "chief_navigator_transverse_detector";

    static int level() {
        HefWarIntel war = HefWarIntel.get();
        if (war == null || war.isEnding() || war.isEnded() || !HegemonyExpeditionQuest.isActive()
                || HegemonyExpeditionQuest.isStoodDown()) return 0;
        if (war.isStageActive(HefWarIntel.Stage.SENSOR_DETAIL)) return 2;
        return war.isStageActive(HefWarIntel.Stage.SENSOR) ? 1 : 0;
    }

    static void report(InteractionDialogAPI dialog, BattleAPI battle) {
        if (dialog == null || battle == null) return;
        int level = level();
        if (level == 0) return;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        PeregriniTransverseJump.Odds odds = PeregriniTransverseJump.upcoming(battle, player);
        if (odds == null) return;
        TextPanelAPI text = dialog.getTextPanel();
        if (text == null) return;
        boolean ambush = PeregriniAsteroidAmbush.possible(battle, player);
        text.setFontSmallInsignia();
        try {
            if (level == 2) {
                text.addPara("The chance of a transverse jump is %s.",
                        Misc.getGrayColor(), Misc.getHighlightColor(), formatPercent(odds.chance));
            } else {
                risk(text, "A transverse jump is %s.", odds.isPossible());
            }
            if (ambush && level == 2) {
                text.addPara("An asteroid ambush is %s. Up to %s launchers can fire at %s units.",
                        Misc.getGrayColor(), Misc.getNegativeHighlightColor(), "possible",
                        Integer.toString(PeregriniAsteroidAmbush.MAX_ROCKS),
                        PeregriniAsteroidAmbush.MIN_RANGE + "-" + PeregriniAsteroidAmbush.MAX_RANGE);
            } else {
                risk(text, "An asteroid ambush is %s.", ambush);
            }
        } finally {
            text.setFontInsignia();
        }
    }

    private static void risk(TextPanelAPI text, String line, boolean possible) {
        text.addPara(line, Misc.getGrayColor(),
                possible ? Misc.getNegativeHighlightColor() : Misc.getPositiveHighlightColor(),
                possible ? "possible" : "not possible");
    }

    /** "33.3%", "100%", "0%". */
    static String formatPercent(float chance) {
        float percent = Math.round(Math.max(0f, Math.min(1f, chance)) * 1000f) / 10f;
        return (percent == Math.round(percent) ? String.valueOf(Math.round(percent)) : String.valueOf(percent)) + "%";
    }
}
