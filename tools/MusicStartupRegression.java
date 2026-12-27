import chiefnavigator.quest.BudaiMusic;
import chiefnavigator.quest.FinalLaborMusic;
import chiefnavigator.quest.UngaikyoMusic;
import com.fs.starfarer.api.GameState;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.SoundPlayerAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import java.util.ArrayList;
import java.util.List;

/** Exercise the old 2.5-second restart window against the selected JAR. */
public final class MusicStartupRegression {
    public static void main(String[] args) throws Exception {
        Global.setSector(null);
        Global.setSettings(WallResearchRegression.mock(SettingsAPI.class,
                (name, a) -> name.equals("getCurrentState") ? GameState.COMBAT : null));
        List<String> starts = new ArrayList<>();
        SoundPlayerAPI audio = WallResearchRegression.mock(SoundPlayerAPI.class, (name, a) -> {
            if (name.equals("playCustomMusic")) {
                WallResearchRegression.check(Boolean.TRUE.equals(a[3]), "Combat music must loop");
                starts.add((String) a[2]);
            }
            return null;
        });
        ShipHullSpecAPI hull = WallResearchRegression.mock(ShipHullSpecAPI.class,
                (name, a) -> name.equals("getHullId") ? "chief_navigator_charybdis" : null);
        ShipAPI damaged = WallResearchRegression.mock(ShipAPI.class, (name, a) -> switch (name) {
            case "getHullSpec" -> hull;
            case "getHullLevel" -> 0.49f;
            case "isAlive" -> true;
            default -> null;
        });

        // Batch independent controllers on a recording player to share the wait.
        // The first calls during loading must not consume a start without a player.
        Global.setSoundPlayer(null);
        BudaiMusic.playBattle();
        UngaikyoMusic.playBattle();
        FinalLaborMusic.playPerimeterFight();
        Global.setSoundPlayer(audio);
        Runnable openings = () -> {
            BudaiMusic.maintainBattleMusic();
            UngaikyoMusic.maintainBattleMusic(null, false);
            FinalLaborMusic.maintainMissionMusic();
        };
        openings.run();
        Thread.sleep(2700);
        openings.run();
        List<String> expected = List.of(BudaiMusic.BATTLE_ID, UngaikyoMusic.OPENING_ID,
                FinalLaborMusic.PERIMETER_FIGHT_ID);
        System.out.println("Opening requests: " + starts);
        WallResearchRegression.check(starts.equals(expected), "Each opening must start once");

        starts.clear();
        FinalLaborMusic.playFinalFight();
        Runnable transitions = () -> {
            BudaiMusic.maintainBattleMusic(damaged, true);
            UngaikyoMusic.maintainBattleMusic(damaged, true);
            FinalLaborMusic.maintainFinalFightMusic();
        };
        transitions.run();
        Thread.sleep(2700);
        transitions.run();
        System.out.println("Transition requests: " + starts);
        WallResearchRegression.check(starts.equals(List.of(FinalLaborMusic.FINAL_FIGHT_ID,
                BudaiMusic.ENRAGED_ID, UngaikyoMusic.ENRAGED_ID)), "Each transition must start once");
        System.out.println("PASS: one stream per cue across both startup windows.");
    }
}
