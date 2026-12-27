package chiefnavigator.quest;

import chiefnavigator.quest.IthacaPrototypeRewardRegression.Fixture;
import java.util.List;

/** Exercise the real Ithaca dialog, rule conditions, aliases, token substitution and handoff. */
public final class PalatineDebriefRegression {
    private static final String REPORT = "chief_navigator_hef_quest_kleon";
    private static final String REPLY = "chief_navigator_hef_palatine_";
    private static final String OPINION = "chief_navigator_hef_menelaus_opinion";
    private static final String COUNTRY = "chief_navigator_hef_menelaus_country_home";
    private static final String SHIP = "chief_navigator_hef_country_home_";

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static void report(boolean successor, String... replies) throws Exception {
        Fixture f = new Fixture();
        var speaker = successor ? IthacaPrototypeRewardRegression.installSuccessor(f) : f.base.aias;
        f.install();
        var state = f.base.global;
        state.set(HegemonyExpeditionQuest.STARTED, true);
        HefWarIntel.ensure(null).setProgress(100);
        state.set(HefStations.PALATINE_LOST, true);
        state.set(HefWarIntel.FINAL_READY, true);
        f.open(speaker);
        check("Report the destruction of Palatine.".equals(f.base.options.get(REPORT)), "Missing debrief");
        f.base.history.clear();
        f.choose(REPORT);
        for (String reply : replies) {
            check(HefStations.reportPending(), "Premature takeover before " + reply);
            check(f.base.options.keySet().stream().allMatch(id -> id.startsWith(REPLY)), "Leaked contact options");
            f.choose(REPLY + reply);
        }
        String story = String.join("\n", f.base.history);
        check(!story.contains("$chief") && !story.contains("TODO") && story.contains("And the admiral?")
                && story.contains("He presented his own Domain credentials.")
                && story.contains("23% casualties") && story.contains("Dreadnought-sized.")
                && story.contains("[Objective updated: Defeat Admiral Oren Voss at the Drifting Wall.]"), story);
        check(story.contains("We should have. They were our comrades.") == replies[1].equals("dirty_work")
                && story.contains("if not for the Strategos.") != replies[1].equals("dirty_work"), story);
        check(successor
                ? !story.contains("Kleon") && story.contains("Commander Lina Reyes") && story.contains("Reyes releases")
                    && story.contains("The commander folds her arms across her chest.")
                    && story.contains("her fingers she calls") && story.contains("She enlarges")
                : story.contains("Commodore Aias Kleon") && story.contains("The Spartan reaches")
                    && story.contains("The commodore folds his arms across his chest.")
                    && story.contains("his fingers he calls") && story.contains("He enlarges"), story);
        check(state.getBoolean(HefStations.PALATINE_REPORTED) && HefWarIntel.recommends("MUSTER")
                && !HefStations.reportPalatine(), "One completed report");
        check(f.base.options.containsKey(REPORT) && !f.base.options.get(REPORT).startsWith("Report"),
                "Return to the ordinary contact topics");
        f.base.history.clear();
        f.choose(REPORT);
        check(String.join("\n", f.base.history).contains("Put them down."), "No debrief replay");
    }

    private static void menelaus() throws Exception {
        Fixture f = new Fixture();
        f.complete();
        var state = f.base.global;
        var options = f.base.options;
        f.open(f.base.person);
        check(!options.containsKey(OPINION) && !options.containsKey(COUNTRY)
                && !options.containsKey(SHIP + "recovered"), "Before the war");
        state.set(HegemonyExpeditionQuest.STARTED, true);
        f.open(f.base.person);
        check("\"What do you think about fighting the HEF?\"".equals(options.get(OPINION))
                && !options.containsKey(COUNTRY), "During hostilities");
        f.base.history.clear();
        f.choose(OPINION);
        check(f.base.history.equals(List.of("\"What do you think about fighting the HEF?\"",
                "\"Unfortunate.\" Menelaus lowers his helm a bit. \"I only ask that you end things swiftly.\"")),
                "Single reply: " + f.base.history);
        state.set(HefWarIntel.FINAL_READY, true);
        state.set(HefStations.PALATINE_REPORTED, true);
        f.open(f.base.person);
        check(options.containsKey(OPINION) && !options.containsKey(COUNTRY)
                && !options.containsKey(SHIP + "recovered"), "Muster is still during the war");
        state.set(HegemonyExpeditionQuest.DONE, true);
        f.open(f.base.person);
        check(!options.containsKey(OPINION) && !options.containsKey(COUNTRY), "Stand-down is not a battle");
        state.set(HegemonyExpeditionQuest.DEFEATED, true);
        f.open(f.base.person);
        check(!options.containsKey(OPINION) && "\"Voss had this ridiculous ship with him.\"".equals(options.get(COUNTRY))
                && !options.containsKey(SHIP + "recovered"), "Victory alone does not establish ownership");
        var ship = VossCountryHomeRegression.ship(CountryHome.HULL_ID);
        ship.setShipName("Renamed");
        for (String opening : List.of(COUNTRY, SHIP + "recovered")) {
            if (!opening.equals(COUNTRY)) {
                f.members.add(ship);
                f.open(f.base.person);
                check("\"I recovered the Country Home.\"".equals(options.get(opening))
                        && options.containsKey(COUNTRY), "The actual hull unlocks both openings");
            }
            for (String topic : List.of("what", "threat", "domain")) {
                f.base.history.clear();
                f.choose(opening);
                check(options.size() == 3 && String.join("\n", f.base.history).contains("Was that shame?"), "Opening");
                f.choose(SHIP + topic);
                if (topic.equals("what")) f.choose(SHIP + "mistake");
                f.choose(SHIP + "schematic");
                f.choose(SHIP + "purpose");
                f.choose(SHIP + "manifold");
                f.choose(SHIP + "failure");
                String text = String.join("\n", f.base.history);
                check(text.contains("Automated swarm battlecarrier.") == topic.equals("what")
                        && text.contains("Quite a considerable quantity") == topic.equals("threat")
                        && text.contains("I drew up the specifications for her myself.")
                        && text.contains("There is a great deal of red.") && text.contains("Anatolia itself.")
                        && text.endsWith("\"You came.\"") && !text.contains("TODO"), text);
                check(options.containsKey("chief_navigator_ithaca_directory_back")
                        && options.containsKey(COUNTRY) && !options.containsKey(SHIP + "failure"),
                        "Country Home returns to topics");
            }
        }
        f.members.clear();
        var decoy = VossCountryHomeRegression.ship("eagle");
        decoy.setShipName("Country Home");
        f.members.add(decoy);
        f.open(f.base.person);
        check(!options.containsKey(SHIP + "recovered") && options.containsKey(COUNTRY),
                "Losing the actual hull removes the recovery line regardless of ship names");
    }

    public static void main(String[] args) throws Exception {
        IthacaPrototypeRewardRegression.initializeNativeRules();
        menelaus();
        Fixture f = new Fixture();
        f.complete();
        f.install();
        f.base.global.set(HegemonyExpeditionQuest.STARTED, true);
        HefWarIntel.ensure(null).setProgress(100);
        f.base.global.set(HefStations.PALATINE_LOST, true);
        f.base.global.set(HefWarIntel.FINAL_READY, true);
        f.openDirectory(f.base.aias);
        f.choose("chief_navigator_ithaca_prototype");
        f.choose("chief_navigator_ithaca_prototype_accept");
        check(f.base.displayed == f.members.get(0), "Onslaught reward preview");
        f.base.history.clear();
        f.choose(REPORT);
        String intro = String.join("\n", f.base.history);
        check(f.base.displayed == f.base.aias && intro.contains("Commodore Aias Kleon")
                && !intro.contains("$chief"), "native directory restores Kleon and binds his name: " + intro);
        int paths = 0;
        for (boolean successor : new boolean[]{false, true})
            for (String opening : List.of("done", "reluctant"))
                for (String opinion : List.of("out_of_control", "good_riddance", "dirty_work"))
                    for (String admiral : List.of("escaped", "tell_me"))
                        for (String wall : List.of("shock", "take_wall"))
                            for (String last : List.of("traded", "what_else")) {
                                report(successor, opening, opinion, admiral, "chart", "recall", "wall", wall,
                                        "credentials", last);
                                paths++;
                            }
        System.out.println("PASS: " + paths + " Palatine debrief paths and Menelaus's HEF topics");
    }
}
