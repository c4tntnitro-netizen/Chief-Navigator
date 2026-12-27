package chiefnavigator.quest;

import chiefnavigator.config.ChiefNavigatorSettings;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SoundPlayerAPI;

/**
 * Task Force Peregrinus battle music started mid-combat when Peregrini ships transverse jump
 * in. Same custom-stream pattern as BudaiMusic: one request, released when combat ends or on
 * the first campaign frame afterwards. No retry: getCurrentMusicId reports a file path, not
 * the cue name, so a retry check restarted the track. The louder opening seconds are baked
 * into the Ogg (playback volume 0.65 in sounds.json, stepping down to 0.575 after 4-6 s).
 */
public final class PeregriniMusic {
    public static final String MUSIC_ID = PeregriniFleets.BATTLE_MUSIC;
    private static boolean playing;

    private PeregriniMusic() { }

    /** Starts the Peregrini track; repeated calls in the same battle do nothing. */
    public static void playJumpIn() {
        if (playing || !ChiefNavigatorSettings.isCustomMusicEnabled()) return;
        playing = true;
        request("transverse jump-in");
    }

    /** Returns music to the game. Safe to call when nothing is playing. */
    public static void release() {
        if (!playing) return;
        playing = false;
        SoundPlayerAPI soundPlayer = Global.getSoundPlayer();
        try {
            if (soundPlayer != null) {
                soundPlayer.pauseCustomMusic();
                soundPlayer.setSuspendDefaultMusicPlayback(false);
                soundPlayer.restartCurrentMusic();
            }
        } catch (RuntimeException ex) {
            Global.getLogger(PeregriniMusic.class).error("Could not release Peregrini music", ex);
        }
    }

    private static void request(String cue) {
        SoundPlayerAPI soundPlayer = Global.getSoundPlayer();
        if (soundPlayer == null) return;
        try {
            soundPlayer.setSuspendDefaultMusicPlayback(true);
            soundPlayer.playCustomMusic(1, 1, MUSIC_ID, true);
            Global.getLogger(PeregriniMusic.class).info("Peregrini music requested: " + cue);
        } catch (RuntimeException ex) {
            Global.getLogger(PeregriniMusic.class).error("Could not start Peregrini music", ex);
        }
    }
}
