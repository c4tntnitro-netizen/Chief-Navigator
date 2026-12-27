import chiefnavigator.campaign.AlphaOdysseyMusicScript;
import chiefnavigator.campaign.AviciMusicScript;
import chiefnavigator.campaign.SanzuMusicScript;
import chiefnavigator.quest.OdysseyExpanseSystem;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.MusicPlayerPluginImpl;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Exercises Avici's native cue routing, stable playback state, exit and re-entry. */
public final class AviciMusicRegression {
    public static void main(String[] args) throws Exception {
        SectorAPI oldSector = Global.getSector();
        try {
            Map<String, Object> aviciMemory = new HashMap<>();
            aviciMemory.put("$chief_navigator_odyssey_authored_system_v1", true);
            aviciMemory.put(MusicPlayerPluginImpl.MUSIC_SET_MEM_KEY, "chief_navigator_avici_loop_b");
            StarSystemAPI avici = system(OdysseyExpanseSystem.MESSINA_ID, aviciMemory);
            Map<String, Object> alphaMemory = new HashMap<>(), sanzuMemory = new HashMap<>();
            StarSystemAPI alpha = system(OdysseyExpanseSystem.SYSTEM_ID, alphaMemory);
            StarSystemAPI sanzu = system(OdysseyExpanseSystem.SILENT_WAKE_ID, sanzuMemory);
            Method setup = OdysseyExpanseSystem.class.getDeclaredMethod(
                    "ensureSystemMusic", StarSystemAPI.class, List.class);
            setup.setAccessible(true);
            setup.invoke(null, alpha, List.of(avici, sanzu));
            check(AviciMusicScript.MUSIC_ID.equals(aviciMemory.get(MusicPlayerPluginImpl.MUSIC_SET_MEM_KEY))
                            && AlphaOdysseyMusicScript.MUSIC_ID.equals(alphaMemory.get(MusicPlayerPluginImpl.MUSIC_SET_MEM_KEY))
                            && SanzuMusicScript.MUSIC_ID.equals(sanzuMemory.get(MusicPlayerPluginImpl.MUSIC_SET_MEM_KEY)),
                    "Native system setup must change only Avici's soundtrack");

            LocationAPI[] location = {avici};
            CampaignFleetAPI player = WallResearchRegression.mock(CampaignFleetAPI.class,
                    (name, values) -> name.equals("getContainingLocation") ? location[0] : null);
            Global.setSector(WallResearchRegression.mock(SectorAPI.class, (name, values) -> {
                if (name.equals("getStarSystems")) return List.of(avici);
                if (name.equals("getPlayerFleet")) return player;
                return null;
            }));
            MusicPlayerPluginImpl music = new MusicPlayerPluginImpl();
            Object aviciToken = music.getStateTokenForCampaignLocation();
            check("music_dweller_encounter_hostile".equals(
                            music.getMusicSetIdForCampaignStateToken(aviciToken, null)),
                    "The native player must select the Dweller cue on entry");
            check(!com.fs.starfarer.api.EveryFrameScript.class.isAssignableFrom(AviciMusicScript.class),
                    "A second playback script would restart the location track");
            for (int i = 0; i < 100; i++) {
                check(music.getStateTokenForCampaignLocation() == aviciToken,
                        "Exploration must keep one native music state");
            }
            location[0] = alpha;
            Object alphaToken = music.getStateTokenForCampaignLocation();
            check(alphaToken != aviciToken && AlphaOdysseyMusicScript.MUSIC_ID.equals(
                            music.getMusicSetIdForCampaignStateToken(alphaToken, null)),
                    "Leaving Avici must select the destination's track");
            location[0] = avici;
            check(music.getStateTokenForCampaignLocation() == aviciToken,
                    "Returning to Avici must select the same native music state");

            String nativeSounds = Files.readString(Path.of("../../starsector-core/data/config/sounds.json"));
            String nativeFaction = Files.readString(Path.of("../../starsector-core/data/world/factions/dweller.faction"));
            String modSounds = Files.readString(Path.of("data/config/sounds.json"));
            check(nativeSounds.contains("\"" + AviciMusicScript.MUSIC_ID + "\"")
                            && nativeSounds.contains("faction_dweller_encounter.ogg")
                            && nativeFaction.contains(AviciMusicScript.MUSIC_ID)
                            && !modSounds.contains("\"" + AviciMusicScript.MUSIC_ID + "\""),
                    "Use the existing vanilla encounter recording without overriding its definition");
            System.out.println("PASS: Avici selects the vanilla Dweller cue through native "
                    + "location music alone, including on re-entry.");
        } finally {
            Global.setSector(oldSector);
        }
    }

    private static StarSystemAPI system(String id, Map<String, Object> values) {
        MemoryAPI memory = WallResearchRegression.mock(MemoryAPI.class, (name, args) -> {
            if (name.equals("set")) values.put((String) args[0], args[1]);
            if (name.equals("getBoolean")) return Boolean.TRUE.equals(values.get(args[0]));
            if (name.equals("getString")) return values.get(args[0]);
            return null;
        });
        return WallResearchRegression.mock(StarSystemAPI.class, (name, args) -> {
            if (name.equals("getOptionalUniqueId")) return id;
            if (name.equals("getMemoryWithoutUpdate")) return memory;
            return null;
        });
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
