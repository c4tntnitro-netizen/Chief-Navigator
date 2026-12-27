package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignUIAPI;
import com.fs.starfarer.api.util.Misc;

/** The quest awards the victory once. Its final Continue clears the pending scene. */
final class HefVictoryScene implements EveryFrameScript {
    static final String PENDING = "$chief_navigator_hef_victory_pending_v1";
    static final String TRIGGER = "ChiefNavigatorHefDefeatedCombat";
    private boolean done;

    static void queue() {
        Global.getSector().getMemoryWithoutUpdate().set(PENDING, true);
        install();
    }

    /** Restore the pending scene if the player saved before the dialog could open. */
    static void install() {
        if (Global.getSector().getMemoryWithoutUpdate().getBoolean(PENDING)
                && !Global.getSector().hasTransientScript(HefVictoryScene.class)) {
            Global.getSector().addTransientScript(new HefVictoryScene());
        }
    }

    @Override public boolean isDone() { return done; }
    @Override public boolean runWhilePaused() { return true; }

    @Override
    public void advance(float amount) {
        if (done || Global.getSector() == null) return;
        if (!Global.getSector().getMemoryWithoutUpdate().getBoolean(PENDING)) {
            done = true;
            return;
        }
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        CampaignUIAPI ui = Global.getSector().getCampaignUI();
        if (player == null || ui == null || player.getBattle() != null
                || ui.isShowingDialog() || ui.isShowingMenu() || ui.getCurrentCoreTab() != null) return;
        done = Misc.showRuleDialog(player, TRIGGER);
    }
}
