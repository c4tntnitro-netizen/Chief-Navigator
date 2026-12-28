package chiefnavigator.quest;

import chiefnavigator.campaign.AlphaOdysseyMusicScript;
import chiefnavigator.campaign.AviciMusicScript;
import chiefnavigator.campaign.SanzuMusicScript;
import chiefnavigator.config.ChiefNavigatorSettings;
import com.fs.starfarer.api.*;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.combat.BattleCreationContext;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.campaign.rules.Memory;
import java.util.*;
import lunalib.backend.ui.settings.LunaSettingsLoader;
import lunalib.lunaSettings.LunaSettings;
import org.lazywizard.lazylib.JSONUtils.CommonDataJSONObject;
import static chiefnavigator.quest.AshenVergeMusicRegression.*;
import static com.fs.starfarer.api.impl.MusicPlayerPluginImpl.*;

/** Runs in its own JVM. Use LunaLib's real reader and save notification with in-memory data. */
public final class CustomMusicRegression {
    private static final String MOD = ChiefNavigatorSettings.MOD_ID;
    private static final String MUSIC = ChiefNavigatorSettings.CUSTOM_MUSIC;

    private static StarSystemAPI system(String id, String track) {
        Memory memory = new Memory();
        memory.set("$chief_navigator_odyssey_authored_system_v1", true);
        memory.set(MUSIC_SET_MEM_KEY, track);
        return mock(StarSystemAPI.class, (name, args) -> switch (name) {
            case "getOptionalUniqueId" -> id;
            case "getMemoryWithoutUpdate" -> memory;
            default -> null;
        });
    }

    private static void checkCenterCue(List<String> audio, String[] playing) {
        boolean[] deploying = {true}, paused = {false}, done = {false};
        var ui = mock(com.fs.starfarer.api.combat.CombatUIAPI.class,
                (name, a) -> name.equals("isShowingDeploymentDialog") && deploying[0]);
        boolean[] inPlay = {false};
        var flagship = mock(com.fs.starfarer.api.combat.ShipAPI.class, (name, a) -> null);
        var engine = mock(CombatEngineAPI.class, (name, a) -> switch (name) {
            case "getCombatUI" -> ui;
            case "getPlayerShip" -> flagship;
            case "isEntityInPlay" -> inPlay[0];
            case "isPaused" -> paused[0];
            case "isCombatOver" -> done[0];
            case "getTotalElapsedTime" -> 5f;
            default -> null;
        });
        var cue = new FinalLaborMusic.CenterCue();
        String song = FinalLaborMusic.FINAL_FIGHT_ID;
        audio.clear();
        cue.advance(engine, 30f);
        deploying[0] = false;
        paused[0] = true;
        cue.advance(engine, 1f);
        paused[0] = false;
        cue.advance(engine, 0f);
        cue.advance(engine, 1f);
        check(audio.isEmpty(), "Wait through deployment, pause and pre-spawn frames");
        inPlay[0] = true;
        var sound = Global.getSoundPlayer();
        Global.setSoundPlayer(null);
        cue.advance(engine, 0.1f);
        Global.setSoundPlayer(sound);
        cue.advance(engine, 0.1f);
        playing[0] = "sounds/music/" + song + ".ogg";
        cue.advance(engine, 3.1f);
        deploying[0] = true;
        cue.advance(engine, 10f);
        deploying[0] = false;
        cue.advance(engine, 1f);
        check(Collections.frequency(audio, song) == 1, "Live stream survives redeployment");
        playing[0] = "nothing";
        cue.advance(engine, 1f);
        cue.advance(engine, 6f);
        check(Collections.frequency(audio, song) == 2, "Recover once from startup silence");
        done[0] = true;
        new FinalLaborMusic.CenterCue().advance(engine, 2f);
        check(Collections.frequency(audio, song) == 2, "No cue after combat");
        FinalLaborMusic.releaseMissionMusic();
    }

    private static void setting(boolean enabled) throws Exception {
        LunaSettingsLoader.getSettings().get(MOD).put(MUSIC, enabled);
        LunaSettings.reportSettingsChanged(MOD);
        check(ChiefNavigatorSettings.isCustomMusicEnabled() == enabled, "Live music setting");
    }

    public static void main(String[] args) throws Exception {
        ModManagerAPI mods = mock(ModManagerAPI.class,
                (n, a) -> n.equals("isModEnabled") && "lunalib".equals(a[0]));
        Global.setSettings(mock(SettingsAPI.class, (n, a) -> switch (n) {
            case "getModManager" -> mods;
            case "getCurrentState" -> GameState.CAMPAIGN;
            default -> null;
        }));
        LunaSettingsLoader.INSTANCE.setHasLoaded(true);
        CommonDataJSONObject values = new CommonDataJSONObject("unused-music-test.json");
        LunaSettingsLoader.getSettings().put(MOD, values);
        values.put(MUSIC, false);
        values.put(ChiefNavigatorSettings.SANZU_CLOUDS, true);
        check(ChiefNavigatorSettings.isSanzuCloudsEnabled(), "Separate cloud setting");

        Memory campaign = new Memory();
        StarSystemAPI alpha = system(OdysseyExpanseSystem.SYSTEM_ID, AlphaOdysseyMusicScript.MUSIC_ID);
        StarSystemAPI sanzu = system(OdysseyExpanseSystem.SILENT_WAKE_ID, SanzuMusicScript.MUSIC_ID);
        StarSystemAPI avici = system(OdysseyExpanseSystem.MESSINA_ID, AviciMusicScript.MUSIC_ID);
        StarSystemAPI ashen = system(OdysseyExpanseSystem.ASHEN_VERGE_ID,
                FinalLaborMusic.ASHEN_COMPLETED_EXPLORATION_ID);
        List<StarSystemAPI> systems = List.of(alpha, sanzu, avici, ashen);
        List<CampaignEventListener> listeners = new ArrayList<>();
        CampaignFleetAPI player = mock(CampaignFleetAPI.class,
                (n, a) -> n.equals("getContainingLocation") ? alpha : null);
        Global.setSector(mock(SectorAPI.class, (n, a) -> {
            if (n.equals("getStarSystems")) return systems;
            if (n.equals("getPlayerFleet")) return player;
            if (n.equals("getMemoryWithoutUpdate")) return campaign;
            if (n.equals("addTransientListener")) listeners.add((CampaignEventListener) a[0]);
            if (n.equals("removeListener")) listeners.remove(a[0]);
            return null;
        }));
        List<String> audio = new ArrayList<>();
        String[] playing = {"nothing"};
        Global.setSoundPlayer(mock(SoundPlayerAPI.class, (n, a) -> {
            if (n.equals("getCurrentMusicId")) return playing[0];
            audio.add(n.equals("playCustomMusic") ? String.valueOf(a[2]) : n);
            return null;
        }));
        NavigatorMusic.install();
        NavigatorMusic.install();
        NativeMusic nativeMusic = new NativeMusic();
        check(nativeMusic.getStateTokenForCampaignLocation() == CAMPAIGN_SYSTEM, "Native campaign music");
        for (StarSystemAPI system : systems) {
            check(!system.getMemoryWithoutUpdate().contains(MUSIC_SET_MEM_KEY), "Clear saved override");
        }
        BudaiMusic.playBattle();
        BudaiMusic.playGautamaReincarnation();
        BudaiMusic.maintainBattleMusic();
        BudaiMusic.releaseBattleMusic();
        UngaikyoMusic.playBattle();
        UngaikyoMusic.maintainBattleMusic(null, true);
        UngaikyoMusic.releaseBattleMusic();
        PeregriniMusic.playJumpIn();
        PeregriniMusic.release();
        FinalLaborMusic.playMissionStart();
        FinalLaborMusic.maintainMissionMusic();
        FinalLaborMusic.playPerimeterFight();
        FinalLaborMusic.playFinalFight();
        FinalLaborMusic.maintainFinalFightMusic();
        FinalLaborMusic.releaseMissionMusic();
        MenelausEndingMusic ending = new MenelausEndingMusic(Global.getSector(), null, () -> 0L);
        check(ending.isDone() && audio.isEmpty(), "Disabled cues must leave the sound player alone");
        check(!ashen.getMemoryWithoutUpdate().contains(MUSIC_SET_MEM_KEY), "Labor upkeep stays off");

        Memory opponent = new Memory();
        FactionAPI faction = mock(FactionAPI.class, (n, a) -> n.equals("getMusicMap") ? Map.of() : null);
        FleetDataAPI ships = mock(FleetDataAPI.class, (n, a) -> n.equals("getMembersListCopy") ? List.of() : null);
        CampaignFleetAPI enemy = mock(CampaignFleetAPI.class, (n, a) -> switch (n) {
            case "getMemoryWithoutUpdate" -> opponent;
            case "getFaction" -> faction;
            case "getFleetData" -> ships;
            default -> null;
        });
        BattleCreationContext context = new BattleCreationContext(player, null, enemy, null);
        CombatEngineAPI engine = mock(CombatEngineAPI.class, (n, a) -> n.equals("getContext") ? context : null);
        TreadmillCampaignPlugin router = new TreadmillCampaignPlugin();
        for (String track : List.of(BudaiMusic.BATTLE_ID, FinalLaborMusic.PERIMETER_FIGHT_ID,
                FinalLaborMusic.FINAL_FIGHT_ID, PeregriniMusic.MUSIC_ID)) {
            opponent.set(COMBAT_MUSIC_SET_MEM_KEY, track);
            router.pickBattleCreationPlugin(enemy);
            check("music_combat".equals(nativeMusic.getMusicSetIdForCombat(engine)), "Fallback for " + track);
            check(listeners.size() == 1, "One cleanup listener");
            listeners.get(0).reportPlayerEngagement(null);
            check(listeners.isEmpty() && track.equals(opponent.getString(COMBAT_MUSIC_SET_MEM_KEY)),
                    "Survivor keeps its cue for later battles");
        }
        opponent.set(COMBAT_MUSIC_SET_MEM_KEY, "third_party");
        router.pickBattleCreationPlugin(enemy);
        check(listeners.isEmpty() && "third_party".equals(nativeMusic.getMusicSetIdForCombat(engine)),
                "Foreign combat cue preserved");
        sanzu.getMemoryWithoutUpdate().set(MUSIC_SET_MEM_KEY, "third_party");
        setting(true);
        check(AlphaOdysseyMusicScript.MUSIC_ID.equals(nativeMusic.selected()), "Re-enable in place");
        check("third_party".equals(sanzu.getMemoryWithoutUpdate().getString(MUSIC_SET_MEM_KEY)),
                "Foreign location cue preserved");
        opponent.set(COMBAT_MUSIC_SET_MEM_KEY, FinalLaborMusic.FINAL_FIGHT_ID);
        router.pickBattleCreationPlugin(enemy);
        check("music_combat".equals(nativeMusic.getMusicSetIdForCombat(engine)),
                "The native deployment screen cannot start Heavenly Strike");
        listeners.get(0).reportPlayerEngagement(null);
        check(FinalLaborMusic.FINAL_FIGHT_ID.equals(opponent.getString(COMBAT_MUSIC_SET_MEM_KEY)), "Saved fleet restored");
        checkCenterCue(audio, playing);
        opponent.set(COMBAT_MUSIC_SET_MEM_KEY, FinalLaborMusic.PERIMETER_FIGHT_ID);
        router.pickBattleCreationPlugin(enemy);
        check(FinalLaborMusic.PERIMETER_FIGHT_ID.equals(nativeMusic.getMusicSetIdForCombat(engine)),
                "Perimeter music stays native");
        check(AviciMusicScript.MUSIC_ID.equals(avici.getMemoryWithoutUpdate().getString(MUSIC_SET_MEM_KEY)),
                "Restore Avici's encounter track");
        check(FinalLaborMusic.ASHEN_EXPLORATION_ID.equals(ashen.getMemoryWithoutUpdate().getString(MUSIC_SET_MEM_KEY)),
                "Restore the correct pre-debrief playlist");
        // Re-engage a saved Cambra garrison and stop at the handoff to the fleet dialog.
        opponent.set(COMBAT_MUSIC_SET_MEM_KEY, "chief_navigator_lappy_world_eclipse");
        campaign.set(HefWarIntel.LURE_READY, true);
        Memory station = new Memory();
        station.set(HegemonyExpeditionSites.MANNED_KEY, true);
        station.set(HefSiteDefense.DEFENDERS, enemy);
        SectorEntityToken cambra = mock(SectorEntityToken.class, (n, a) -> switch (n) {
            case "getId" -> HefSiteDefense.CAMBRA_ID;
            case "getMemoryWithoutUpdate" -> station;
            default -> null;
        });
        class FleetSelected extends RuntimeException {}
        InteractionDialogAPI dialog = mock(InteractionDialogAPI.class, (n, a) -> {
            if (n.equals("getInteractionTarget")) return cambra;
            if (n.equals("setInteractionTarget") && a[0] == enemy) throw new FleetSelected();
            return null;
        });
        try {
            HefSiteDefense.engage(dialog, Map.of());
            throw new AssertionError("Expected Cambra to select the saved garrison");
        } catch (FleetSelected expected) {
            check(PeregriniFleets.BATTLE_MUSIC.equals(opponent.getString(COMBAT_MUSIC_SET_MEM_KEY)),
                    "Cambra replaces its old station cue with the fleet theme");
        }
        router.pickBattleCreationPlugin(enemy);
        check(PeregriniMusic.MUSIC_ID.equals(nativeMusic.getMusicSetIdForCombat(engine)), "Cambra uses the TFP theme");
        PeregriniMusic.playJumpIn();
        check(audio.contains(PeregriniMusic.MUSIC_ID), "Direct cues re-enabled");
        PeregriniMusic.release();
        campaign.set(MenelausTrial.ACCEPTED, true);
        campaign.set(MenelausTrial.FINAL_LABOR_BRIEFED, true);
        campaign.set(key("FINAL_LABOR_FORCED_FOR_TESTING"), true);
        campaign.set(key("LABOR_REPORT_MIGRATION"), true);
        FinalLaborMusic.playMissionStart();
        setting(false);
        check(!FinalLaborMusic.isGospelPlaying(), "Saving immediately releases Labor V playback");
        FinalLaborMusic.maintainMissionMusic();
        check(!FinalLaborMusic.isGospelPlaying() && !ashen.getMemoryWithoutUpdate().contains(MUSIC_SET_MEM_KEY),
                "Disabling during Labor V releases control");
        setting(true);
        check(FinalLaborMusic.MISSION_START_ID.equals(ashen.getMemoryWithoutUpdate().getString(MUSIC_SET_MEM_KEY)),
                "Re-enabling during Labor V restores the mission track");
        setting(false);
        campaign.set(MenelausTrial.GAUTAMA_DEFEATED, true);
        campaign.set(MenelausTrial.FINAL_DEBRIEF_COMPLETE, true);
        setting(true);
        check(FinalLaborMusic.ASHEN_COMPLETED_EXPLORATION_ID.equals(
                ashen.getMemoryWithoutUpdate().getString(MUSIC_SET_MEM_KEY)), "Post-debrief playlist");
        System.out.println("PASS: LunaLib music toggle, native locations, battle fallback, story and direct cues.");
    }
}
