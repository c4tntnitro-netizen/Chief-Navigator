package chiefnavigator.quest;

import chiefnavigator.campaign.AlphaOdysseyMusicScript;
import chiefnavigator.campaign.AviciMusicScript;
import chiefnavigator.campaign.SanzuMusicScript;
import chiefnavigator.config.ChiefNavigatorSettings;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCampaignEventListener;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import static com.fs.starfarer.api.impl.MusicPlayerPluginImpl.COMBAT_MUSIC_SET_MEM_KEY;
import static com.fs.starfarer.api.impl.MusicPlayerPluginImpl.MUSIC_SET_MEM_KEY;

/** Music selected by the game's location and combat players, including cues in old saves. */
final class NavigatorMusic {
    private NavigatorMusic() { }

    static void install() {
        ChiefNavigatorSettings.listenForMusicChanges(() -> {
            if (Global.getSector() == null) return;
            refreshSystems();
            if (!ChiefNavigatorSettings.isCustomMusicEnabled()) {
                BudaiMusic.releaseBattleMusic();
                UngaikyoMusic.releaseBattleMusic();
                PeregriniMusic.release();
                FinalLaborMusic.releaseMissionMusic();
            }
        });
        refreshSystems();
    }

    private static void refreshSystems() {
        syncSystem(OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.SYSTEM_ID));
        syncSystem(OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.SILENT_WAKE_ID));
        syncSystem(OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.MESSINA_ID));
        syncSystem(OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.ASHEN_VERGE_ID));
    }

    /** Called only for owned systems. Changing the native key updates the location music token. */
    static void syncSystem(StarSystemAPI system) {
        if (system == null) return;
        String id = system.getOptionalUniqueId();
        MemoryAPI memory = system.getMemoryWithoutUpdate();
        String current = memory.getString(MUSIC_SET_MEM_KEY);
        if (current != null && !current.startsWith("chief_navigator_")
                && !(OdysseyExpanseSystem.MESSINA_ID.equals(id) && AviciMusicScript.MUSIC_ID.equals(current))) {
            return;
        }
        if (!ChiefNavigatorSettings.isCustomMusicEnabled()) {
            if (current != null) memory.unset(MUSIC_SET_MEM_KEY);
            return;
        }
        String cue;
        if (OdysseyExpanseSystem.SYSTEM_ID.equals(id)) {
            cue = AlphaOdysseyMusicScript.MUSIC_ID;
        } else if (OdysseyExpanseSystem.SILENT_WAKE_ID.equals(id)) {
            cue = SanzuMusicScript.MUSIC_ID;
        } else if (OdysseyExpanseSystem.MESSINA_ID.equals(id)) {
            cue = AviciMusicScript.MUSIC_ID;
        } else if (OdysseyExpanseSystem.ASHEN_VERGE_ID.equals(id)) {
            cue = MenelausTrial.isFinalLaborBriefed() && MenelausTrial.isFinalLaborActive()
                    ? FinalLaborMusic.MISSION_START_ID : FinalLaborMusic.getExplorationMusicId();
        } else {
            return;
        }
        if (!cue.equals(current)) memory.set(MUSIC_SET_MEM_KEY, cue);
    }

    /** The opponent is the same fleet the native music player will read from the battle context.
     * Its memory can be shared with a surviving fleet, so restore its cue after this engagement. */
    static void prepareBattle(SectorEntityToken opponent) {
        if (opponent == null) return;
        MemoryAPI memory = opponent.getMemoryWithoutUpdate();
        if (memory == null) return;
        String cue = memory.getString(COMBAT_MUSIC_SET_MEM_KEY);
        // Native combat music begins in the deployment dialog. Let the center
        // battle start its vocal cue after deployment, including on saved fleets.
        if (ChiefNavigatorSettings.isCustomMusicEnabled() && !FinalLaborMusic.FINAL_FIGHT_ID.equals(cue)) return;
        if (cue == null || !cue.startsWith("chief_navigator_")) return;
        Global.getSector().addTransientListener(new BaseCampaignEventListener(false) {
            @Override public void reportPlayerEngagement(EngagementResultAPI result) {
                Global.getSector().removeListener(this);
                if (!memory.contains(COMBAT_MUSIC_SET_MEM_KEY)) {
                    memory.set(COMBAT_MUSIC_SET_MEM_KEY, cue);
                }
            }
        });
        memory.unset(COMBAT_MUSIC_SET_MEM_KEY);
    }
}
