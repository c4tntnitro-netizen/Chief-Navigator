package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignUIAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.util.Misc;

/**
 * Opens the cutscene that follows Task Force Peregrinus's debut transverse jump-in once
 * the player's fleet is out of combat (rules trigger ChiefNavigatorPeregriniDebutScene;
 * its Continue sets DONE).
 *
 * One-shot, like vanilla SDRShowEndingScript: it exists only between the debut landing
 * and the scene opening, waits for the post-battle dialog to close, opens the scene and
 * reports itself done so the engine removes it. Transient; a save made while the scene
 * is still pending re-adds it on load (install()).
 */
public final class PeregriniDebutScene implements EveryFrameScript {
    static final String PENDING = "$chief_navigator_peregrini_debut_scene_pending_v1";
    static final String DONE = "$chief_navigator_peregrini_debut_scene_done_v1";
    private static final String TRIGGER = "ChiefNavigatorPeregriniDebutScene";

    private boolean done = false;

    /** Called when the debut jump-in lands. */
    static void queue() {
        MemoryAPI memory = Global.getSector().getMemoryWithoutUpdate();
        if (memory.getBoolean(DONE)) return;
        memory.set(PENDING, true);
        add();
    }

    /** On load: only a save with the scene still pending gets the script. */
    public static void install() {
        if (Global.getSector() == null) return;
        MemoryAPI memory = Global.getSector().getMemoryWithoutUpdate();
        if (memory.getBoolean(PENDING) && !memory.getBoolean(DONE)) add();
    }

    private static void add() {
        if (!Global.getSector().hasTransientScript(PeregriniDebutScene.class)) {
            Global.getSector().addTransientScript(new PeregriniDebutScene());
        }
    }

    @Override public boolean isDone() { return done; }
    @Override public boolean runWhilePaused() { return true; }

    @Override
    public void advance(float amount) {
        if (done || Global.getSector() == null) return;
        MemoryAPI memory = Global.getSector().getMemoryWithoutUpdate();
        if (memory.getBoolean(DONE) || !memory.getBoolean(PENDING)) {
            memory.unset(PENDING);
            done = true;
            return;
        }
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        CampaignUIAPI ui = Global.getSector().getCampaignUI();
        if (player == null || ui == null || player.getBattle() != null
                || ui.isShowingDialog() || ui.isShowingMenu() || ui.getCurrentCoreTab() != null) {
            return;
        }
        // Vanilla returns false while another dialog is up; try again next frame.
        if (Misc.showRuleDialog(player, TRIGGER)) done = true;
    }
}
