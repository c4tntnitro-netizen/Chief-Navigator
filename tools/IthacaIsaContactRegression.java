package chiefnavigator.quest;

import chiefnavigator.weapons.IthacaResearchUpgrades;
import com.fs.starfarer.api.*;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.rules.*;
import com.fs.starfarer.api.characters.*;
import com.fs.starfarer.api.impl.campaign.rulecmd.FireBest;
import com.fs.starfarer.campaign.rules.Memory;
import data.campaign.rulecmd.ChiefNavigatorIthacaIsaCMD;
import java.util.*;
import static chiefnavigator.quest.MenelausFlowRegression.mock;

/** Isa explains an existing recruitment benefit in both Ithaca contact shells. */
public final class IthacaIsaContactRegression {
    private static final String OPTION = "chief_navigator_ithaca_isa_upgrade";
    private static final String BACK = "chief_navigator_ithaca_directory_back";
    private static final String STAGE = "$shipTrophyGanEdenQuestStage";
    private static final String CHOICE = "chief_navigator_isa_";
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static Map<String, Object> snapshot(MemoryAPI memory) {
        Map<String, Object> result = new HashMap<>();
        for (String key : memory.getKeys()) result.put(key, memory.get(key));
        return result;
    }

    private static void scene(IthacaPrototypeRewardRegression.Fixture f, String wake, String reading,
                              String question, String reaction, boolean completed) {
        check(f.base.options.keySet().equals(Set.of(OPTION, BACK)), "Isa has her own menu");
        Map<String, Object> before = snapshot(f.base.global);
        f.base.history.clear();
        var path = new ArrayList<>(List.of(OPTION, "console"));
        switch (wake) {
            case "call", "nudge" -> path.addAll(List.of(wake, wake + "_again"));
            default -> path.addAll(List.of("marker", "astern", wake));
        }
        path.addAll(List.of(reading, "drawing", question, "focus", "watch", "fork", reaction, "title"));
        path.addAll(completed ? List.of("sign") : List.of("father", "knows", "learn"));
        for (String step : path) {
            String id = step.equals(OPTION) ? step : CHOICE + step;
            check(f.base.options.containsKey(id), "Missing " + id + " in " + f.base.options);
            f.base.plugin.optionSelected(f.base.options.get(id), id);
        }
        String text = String.join("\n", f.base.history);
        check(text.contains("She's in heaven.") && text.contains("It forks.") && !text.contains("TODO"), text);
        check(text.contains("Five more minutes, Dad.") == wake.equals("call")
                && text.contains("opposite direction") == wake.equals("nudge")
                && text.contains("Hostile inbound.") == (path.contains("marker")), "Wake-up route " + wake);
        check(text.contains("Very funny.") == reading.equals("bedtime")
                && text.contains("Four, actually.") == reaction.equals("when"), "Choice responses");
        check(text.contains("LEICESTER, ISAAC THOMAS") == completed
                && text.contains("Hee. There.") == completed && text.contains("He was our chief engineer.") != completed,
                "Only the appropriate family reveal plays");
        for (String line : List.of("[Weapon upgraded: Naval Laser]",
                "[Beams now arc from their initial target to nearby enemy vessels.]")) {
            check(text.contains(line) && text.indexOf(line) == text.lastIndexOf(line), "Single notice " + line);
        }
        check(f.base.options.equals(Map.of(BACK, "Continue.")), "Continue returns to the comm directory");
        check(before.equals(snapshot(f.base.global)) && f.factories == 0 && f.members.isEmpty(),
                "The explanation leaves the recruitment upgrade and both quests unchanged");
    }

    public static void main(String[] args) throws Exception {
        SectorAPI oldSector = Global.getSector(); FactoryAPI oldFactory = Global.getFactory();
        SettingsAPI oldSettings = Global.getSettings();
        try {
            IthacaPrototypeRewardRegression.initializeNativeRules();
            IthacaPrototypeRewardRegression.Fixture f = new IthacaPrototypeRewardRegression.Fixture();
            Memory isaMemory = new Memory();
            PersonAPI isa = mock(PersonAPI.class, (name, values) -> {
                if (name.equals("getId")) return "ship_trophy_isa";
                if (name.equals("getMemoryWithoutUpdate") || name.equals("getMemory")) return isaMemory;
                if (name.equals("getNameString")) return "Isa Leicester";
                if (name.equals("getPortraitSprite")) return "graphics/portraits/ship_trophy_isa.png";
                if (name.startsWith("set")) throw new AssertionError("Ithaca must not rewrite Isa's officer record: " + name);
                return null;
            });
            f.install();
            f.base.global.set("$ship_trophy_room_isa_officer_granted", true);
            check(FobIthacaContacts.getRosterIsa() == null
                            && !FobIthacaContacts.getDirectoryPeople().contains(isa),
                    "Past recruitment alone does not put Isa in the current directory");
            f.officers.add(mock(OfficerDataAPI.class, (n, a) -> n.equals("getPerson") ? f.base.aias : null));
            check(FobIthacaContacts.getRosterIsa() == null, "Other officers cannot stand in for Isa");
            f.officers.add(mock(OfficerDataAPI.class, (n, a) -> n.equals("getPerson") ? isa : null));
            check(FobIthacaContacts.getRosterIsa() == isa
                            && Collections.frequency(FobIthacaContacts.getDirectoryPeople(), isa) == 1,
                    "Directory borrows the exact roster officer once without a replacement person");
            check(IthacaResearchUpgrades.captureIsaRefractionUnlock(), "Recruitment already enabled the laser arc");
            int paths = 0;
            for (String stage : List.of("", "SPACE_ELEVATOR", "COMPLETED")) {
                if (stage.isEmpty()) f.base.global.unset(STAGE);
                else f.base.global.set(STAGE, stage);
                for (String wake : List.of("call", "nudge", "traitor", "tsk", "recap"))
                    for (String reading : List.of("reading", "bedtime"))
                        for (String question : List.of("how", "suspect"))
                            for (String reaction : List.of("when", "want_one")) {
                                f.open(isa);
                                scene(f, wake, reading, question, reaction, stage.equals("COMPLETED"));
                                paths++;
                            }
            }

            // Exercise the actual marketless station plugin used by the native comm directory.
            f.install();
            FobIthacaStationInteraction station = new FobIthacaStationInteraction();
            f.base.plugin = station; station.init(f.base.dialog);
            f.base.active = isa; station.notifyActivePersonChanged();
            f.base.options.clear();
            check(station.getContext() == isa && FireBest.fire(null, f.base.dialog, station.getMemoryMap(), "PickGreeting")
                            && f.base.options.keySet().equals(Set.of(OPTION, BACK)),
                    "Native directory selection opens the same isolated Isa menu");
            scene(f, "traitor", "bedtime", "how", "when", true);
            station.optionSelected(f.base.options.get(BACK), BACK);
            check(f.base.directoryOpens == 1, "The standard return option keeps the directory usable");

            f.officers.clear();
            check(FobIthacaContacts.getRosterIsa() == null && !FobIthacaContacts.getDirectoryPeople().contains(isa)
                            && !FobIthacaContacts.isOwnedIthacaContact(isa), "Removing Isa from the roster removes this contact");
            InteractionDialogPlugin stale = mock(InteractionDialogPlugin.class, (n, a) -> n.equals("getContext") ? isa : null);
            InteractionDialogAPI dialog = mock(InteractionDialogAPI.class, (n, a) -> n.equals("getPlugin") ? stale
                    : n.equals("getInteractionTarget") ? f.base.station : null);
            check(!new ChiefNavigatorIthacaIsaCMD().execute("stale", dialog, List.of(),
                            Map.of(MemKeys.LOCAL, isaMemory)), "Stale Isa menus cannot bypass current-roster availability");
            System.out.println("PASS: " + paths + " laser dialogue paths, both native shells, roster and reward gates");
        } finally { Global.setSector(oldSector); Global.setFactory(oldFactory); Global.setSettings(oldSettings); }
    }
}
