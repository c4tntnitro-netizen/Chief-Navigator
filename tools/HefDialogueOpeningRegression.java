package chiefnavigator.quest;

import com.fs.starfarer.campaign.fleet.CampaignFleet;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Two mistakes that kept the HEF's hails and station fights from ever starting in game:
 *
 * 1. Vanilla's rules dialogs have "$entity." memory only while a person is on the comm.
 *    A rule that runs earlier (a fleet encounter opening, or a station dialog) must read
 *    and write the target's memory with a plain "$name", as vanilla's own rules do.
 * 2. Vanilla's clearAbilities() throws on a new empty fleet, which has no ability map.
 */
public final class HefDialogueOpeningRegression {
    /** Triggers fired by vanilla dialogs before anyone is on the comm. */
    private static final Set<String> NO_PERSON = Set.of("BeginFleetEncounter", "BeginFleetEncounter2",
            "ChiefNavigatorHegemonyBase", "ChiefNavigatorHefSite", "ChiefNavigatorDevouredRing");

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        Map<String, List<String>> rules = DialoguePortraitCoverageRegression.readRules(
                Files.readString(Path.of("data/campaign/rules.csv")));
        int openings = 0;
        for (Map.Entry<String, List<String>> rule : rules.entrySet()) {
            List<String> row = rule.getValue();
            if (!NO_PERSON.contains(row.get(1).trim())) continue;
            openings++;
            for (int column = 2; column <= 5; column++) {
                check(!row.get(column).contains("$entity."),
                        rule.getKey() + " reads $entity. before a person is on the comm; use a plain $name");
            }
        }
        check(openings > 10, "Opening rules were found");

        // The patrols and the crews of Avici and Anatolia open the comm themselves, and every
        // kind of meeting the code can choose has its words.
        for (String hail : new String[] {"chiefNavigatorHefHailPatrol", "chiefNavigatorHefHailCrew"}) {
            String script = rules.get(hail).get(3);
            check(script.startsWith("ChiefNavigatorHefHailCMD begin\n") && script.endsWith("\nOpenComms"),
                    hail + " chooses the meeting, then opens the comm");
        }
        for (String kind : new String[] {HefPatrolHails.FRIENDLY, HefPatrolHails.NEUTRAL_STRONGER,
                HefPatrolHails.NEUTRAL_WEAKER, HefPatrolHails.HOSTILE_STRONGER, HefPatrolHails.HOSTILE_WEAKER,
                HefPatrolHails.IDENTIFIED_WEAKER,
                HefPatrolHails.DESPERATE_STRONGER, HefPatrolHails.DESPERATE_WEAKER}) {
            boolean found = false;
            for (List<String> row : rules.values()) {
                found |= row.get(1).equals("OpenCommLink") && row.get(2).equals(
                        "$entity." + HefPatrolHails.KIND.substring(1) + " == " + kind + " score:200");
            }
            check(found, "Words for meeting: " + kind);
        }

        for (String id : rules.keySet()) {
            check(!id.startsWith("chiefNavigatorHegemonyPatrol") && !id.startsWith("chiefNavigatorHefRequisition"),
                    "Old demand removed: " + id);
            if (id.startsWith("chiefNavigatorHefHail")) check(!rules.get(id).toString().contains("TODO"), id);
        }
        String warning = rules.get("chiefNavigatorHefHailNeutralStronger").get(5);
        check(warning.contains(":chief_navigator_hef_hail_acknowledge:")
                && warning.contains(":chief_navigator_hef_hail_refuse:")
                && rules.get("chiefNavigatorHefHailAcknowledge").get(3).contains("ActivateAbility $player.fleetId transponder")
                && !rules.get("chiefNavigatorHefHailRefuse").get(3).contains("ActivateAbility"),
                "Only compliance with the warning turns on the transponder");
        String demand = rules.get("chiefNavigatorHefHailIdentifiedWeaker").get(5);
        check(demand.contains(":chief_navigator_hef_hail_give_all:")
                && demand.equals(rules.get("chiefNavigatorHefHailNeutralWeaker").get(5))
                && !rules.containsKey("chiefNavigatorHefHailIdentifiedStronger"),
                "Both demands offer the same stores choices and broadcasting has no warning");
        // Task Force Peregrinus's inspection: every choice leads somewhere.
        check(rules.get("chiefNavigatorPeregriniInspectHail").get(3).contains(
                "$chief_navigator_peregrini_inspection_conv = true 0"), "The inspection starts the conversation");
        String patrol = "chiefNavigatorPeregriniInspect";
        String scene = Files.readString(Path.of("dialogue/peregrini_inspection.ink")).replace("\r\n", "\n");
        check(rules.get(patrol + "Greeting").get(1).equals("OpenCommLink")
                && rules.get(patrol + "Greeting").get(2).contains("$entity.chief_navigator_peregrini_inspection_conv"),
                "The patrol opens its comm link after the hail");
        for (String page : List.of("Greeting", "Demand", "Comply", "Avoid", "Result")) {
            List<String> rule = rules.get(patrol + page);
            check(!rule.toString().contains("TODO") && scene.contains(rule.get(4)), "Authored inspection " + page);
            if (!page.equals("Result")) {
                check(!rule.get(3).contains("handOver") && !rule.get(3).contains("HefHailCMD inspect"),
                        "Browsing " + page + " costs nothing");
            }
            for (String option : rule.get(5).split("\n")) {
                String[] parts = option.split(":", 3);
                String id = parts[1];
                check(scene.contains("[" + parts[2] + "]"), "Authored choice " + id);
                if (id.equals("cutCommLinkNoText")) continue; // Vanilla Continue.
                int handlers = 0;
                for (List<String> row : rules.values()) {
                    if (row.get(1).equals("DialogOptionSelected") && row.get(2).equals("$option == " + id)) handlers++;
                }
                check(handlers == 1, "One answer to " + id);
            }
        }
        String menu = rules.get(patrol + "Comply").get(3);
        check(menu.contains("SetStoryOption chief_navigator_peregrini_inspect_save 1 avoidCargoScan ")
                && rules.get(patrol + "Avoid").get(5).contains("chief_navigator_peregrini_inspect_refuse:")
                && rules.get(patrol + "Refuse").get(3).contains("ChiefNavigatorHefHailCMD refuseInspection"),
                "Saving stores costs one story point and refusal still starts combat");

        boolean threw = false;
        try {
            // No constructor runs, so the ability map is null as it is on a new empty fleet.
            java.lang.reflect.Field field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
            field.setAccessible(true);
            Object unsafe = field.get(null);
            ((CampaignFleet) unsafe.getClass().getMethod("allocateInstance", Class.class)
                    .invoke(unsafe, CampaignFleet.class)).clearAbilities();
        } catch (NullPointerException expected) {
            threw = true;
        }
        check(threw, "Native clearAbilities still throws on a fleet with no abilities");
        try (Stream<Path> sources = Files.walk(Path.of("src"))) {
            for (Path source : (Iterable<Path>) sources.filter(p -> p.toString().endsWith(".java"))::iterator) {
                check(!Files.readString(source).contains(".clearAbilities()"),
                        source + " calls clearAbilities(), which throws on a new empty fleet");
            }
        }
        System.out.println("PASS: " + openings + " opening rules use plain memory names, both hails reach their "
                + "comm-link demands, and no fleet setup calls clearAbilities().");
    }
}
