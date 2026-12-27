package chiefnavigator.quest;

import chiefnavigator.config.ChiefNavigatorSettings;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.GameState;
import com.fs.starfarer.api.SoundPlayerAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.impl.MusicPlayerPluginImpl;

/** Owns Labor V's campaign, perimeter-combat, and center-breach cues. */
public final class FinalLaborMusic {
    public static final String ASHEN_EXPLORATION_ID =
            "chief_navigator_ashen_verge_exploration";
    public static final String ASHEN_COMPLETED_EXPLORATION_ID =
            "chief_navigator_ashen_verge_exploration_complete";
    public static final String MISSION_START_ID =
            "chief_navigator_final_labor_mission";
    public static final String PERIMETER_FIGHT_ID =
            "chief_navigator_final_labor_perimeter";
    public static final String FINAL_FIGHT_ID =
            "chief_navigator_final_labor_fight";
    private static String lastRequestedId;
    private static boolean ownsMusic;
    private static boolean combatOverrideActive;

    private FinalLaborMusic() { }

    /** Starts the looping instrumental between Labor V battles. */
    public static void playMissionStart() {
        if (!ChiefNavigatorSettings.isCustomMusicEnabled()) return;
        ensureMissionLocationMusic();
        SoundPlayerAPI soundPlayer = Global.getSoundPlayer();
        if (soundPlayer != null) {
            soundPlayer.setSuspendDefaultMusicPlayback(false);
            soundPlayer.restartCurrentMusic();
        }
        ownsMusic = true;
        lastRequestedId = MISSION_START_ID;
        combatOverrideActive = false;
    }

    /** Starts Abyssal Rhapsody for Scylla, Siren, and Cyclops combat. */
    public static void playPerimeterFight() {
        play(PERIMETER_FIGHT_ID, "perimeter fight");
    }

    /** Replaces battle music with the vocal version for the center breach. */
    public static void playFinalFight() {
        play(FINAL_FIGHT_ID, "center fight");
    }

    /** Switches between the native location track and perimeter combat. */
    public static void maintainMissionMusic() {
        if (!ChiefNavigatorSettings.isCustomMusicEnabled()) {
            if (ownsMusic) releaseMissionMusic();
            return;
        }
        ensureMissionLocationMusic();
        if (Global.getCurrentState() == GameState.CAMPAIGN) {
            if (combatOverrideActive) {
                SoundPlayerAPI soundPlayer = Global.getSoundPlayer();
                if (soundPlayer != null) {
                    soundPlayer.setSuspendDefaultMusicPlayback(false);
                    soundPlayer.restartCurrentMusic();
                }
                combatOverrideActive = false;
            }
            ownsMusic = true;
            lastRequestedId = MISSION_START_ID;
            return;
        }
        playPerimeterFight();
    }

    /** Starts the cue if the sound player was unavailable during battle setup. */
    public static void maintainFinalFightMusic() {
        playFinalFight();
    }

    /** Each Heavenly Strike engagement gets its own start and one recovery from a lost stream. */
    static final class CenterCue {
        private boolean requested, playing, retried;
        private float checkIn;

        void advance(CombatEngineAPI engine, float amount) {
            if (retried || amount <= 0f || engine.isPaused() || engine.isCombatOver()) return;
            if (requested && (checkIn -= amount) > 0f) return;
            var ui = engine.getCombatUI();
            if (ui == null || ui.isShowingDeploymentDialog() || ui.isShowingCommandUI()
                    || engine.getTotalElapsedTime(false) <= 0f) return;
            if (!requested && (engine.getPlayerShip() == null || !engine.isEntityInPlay(engine.getPlayerShip()))) return;
            if (!ChiefNavigatorSettings.isCustomMusicEnabled()) return;
            SoundPlayerAPI audio = Global.getSoundPlayer();
            if (audio == null) return;
            if (requested) {
                checkIn = 1f;
                // A delayed transition can stop the stream after the request succeeded.
                // Never restart a playing song or overwrite a different cue.
                if (playing && (!FINAL_FIGHT_ID.equals(lastRequestedId)
                        || !"nothing".equals(audio.getCurrentMusicId()))) return;
                retried = true;
            }
            // The per-engagement guard supersedes any id cached by a previous fight.
            requested = true;
            playing = request(audio, FINAL_FIGHT_ID, "center fight");
            checkIn = 3f;
        }
    }

    /** Returns campaign music ownership when Labor V is no longer active. */
    public static void releaseMissionMusic() {
        if (ChiefNavigatorSettings.isCustomMusicEnabled()) clearMissionLocationMusic();
        if (!ownsMusic) return;
        SoundPlayerAPI soundPlayer = Global.getSoundPlayer();
        try {
            if (soundPlayer == null) return;
            if (combatOverrideActive) soundPlayer.pauseCustomMusic();
            soundPlayer.setSuspendDefaultMusicPlayback(false);
            soundPlayer.restartCurrentMusic();
        } catch (RuntimeException ex) {
            Global.getLogger(FinalLaborMusic.class).error(
                    "Could not release Labor V music ownership", ex);
        } finally {
            ownsMusic = false;
            lastRequestedId = null;
            combatOverrideActive = false;
        }
    }

    /** Historical name: protects every authored Labor V cue, including Abyssal. */
    public static boolean isGospelPlaying() {
        return ownsMusic && (MISSION_START_ID.equals(lastRequestedId)
                || PERIMETER_FIGHT_ID.equals(lastRequestedId)
                || FINAL_FIGHT_ID.equals(lastRequestedId));
    }

    /** Clears process-static cue state when another campaign is loaded. */
    public static void resetForGameLoad() {
        ownsMusic = false;
        combatOverrideActive = false;
        lastRequestedId = null;
    }

    private static void play(String musicId, String cue) {
        if (musicId.equals(lastRequestedId) || !ChiefNavigatorSettings.isCustomMusicEnabled()) return;
        SoundPlayerAPI soundPlayer = Global.getSoundPlayer();
        if (soundPlayer != null) request(soundPlayer, musicId, cue);
    }

    private static boolean request(SoundPlayerAPI soundPlayer, String musicId, String cue) {
        try {
            soundPlayer.setSuspendDefaultMusicPlayback(true);
            soundPlayer.playCustomMusic(1, 1, musicId, true);
            ownsMusic = true;
            combatOverrideActive = true;
            lastRequestedId = musicId;
            Global.getLogger(FinalLaborMusic.class).info(
                    "Labor V music cue requested: " + cue + ", id=" + musicId + ", loop=true");
            return true;
        } catch (RuntimeException ex) {
            Global.getLogger(FinalLaborMusic.class).error(
                    "Could not start Labor V music cue " + cue
                            + " (" + musicId + ")", ex);
            return false;
        }
    }

    private static void ensureMissionLocationMusic() {
        if (Global.getSector() == null) return;
        StarSystemAPI ashen = OdysseyExpanseSystem.findSystemById(
                OdysseyExpanseSystem.ASHEN_VERGE_ID);
        if (ashen != null) {
            ashen.getMemoryWithoutUpdate().set(
                    MusicPlayerPluginImpl.MUSIC_SET_MEM_KEY,
                    MISSION_START_ID);
        }
    }

    /** The ending recording becomes ambient music only after the final debrief. */
    static String getExplorationMusicId() {
        return Global.getSector() != null
                && Global.getSector().getMemoryWithoutUpdate().getBoolean(
                        MenelausTrial.FINAL_DEBRIEF_COMPLETE)
                ? ASHEN_COMPLETED_EXPLORATION_ID : ASHEN_EXPLORATION_ID;
    }

    private static void clearMissionLocationMusic() {
        if (Global.getSector() == null) return;
        StarSystemAPI ashen = OdysseyExpanseSystem.findSystemById(
                OdysseyExpanseSystem.ASHEN_VERGE_ID);
        if (ashen == null) return;
        String current = ashen.getMemoryWithoutUpdate().getString(
                MusicPlayerPluginImpl.MUSIC_SET_MEM_KEY);
        if (current == null || MISSION_START_ID.equals(current)
                || FINAL_FIGHT_ID.equals(current)
                || ASHEN_EXPLORATION_ID.equals(current)
                || ASHEN_COMPLETED_EXPLORATION_ID.equals(current)) {
            String exploration = getExplorationMusicId();
            if (!exploration.equals(current)) {
                ashen.getMemoryWithoutUpdate().set(
                        MusicPlayerPluginImpl.MUSIC_SET_MEM_KEY,
                        exploration);
            }
        }
    }
}
