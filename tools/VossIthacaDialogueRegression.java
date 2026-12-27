package chiefnavigator.quest;

import com.fs.starfarer.api.characters.ImportantPeopleAPI;
import static chiefnavigator.quest.MenelausFlowRegression.mock;

public final class VossIthacaDialogueRegression {
    private static final String BACK = "chief_navigator_ithaca_directory_back";

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    static void visit(String path, String ending) throws Exception {
        var f = new IthacaPrototypeRewardRegression.Fixture();
        f.install();
        var voss = f.base.voss;
        f.base.registeredPeople.add(mock(ImportantPeopleAPI.PersonDataAPI.class,
                (name, args) -> name.equals("getPerson") ? voss : null));
        FobIthacaContacts.ensureForStation(f.base.station);
        check(!FobIthacaContacts.getDirectoryPeople().contains(voss), "Before surrender");
        f.base.global.set(HegemonyExpeditionQuest.STOOD_DOWN, true);
        f.base.global.set(HegemonyExpeditionQuest.DONE, true);
        FobIthacaContacts.ensureForStation(f.base.station);
        check(!FobIthacaContacts.getDirectoryPeople().contains(voss), "Stand-down without an arrest");
        f.base.global.set(HegemonyExpeditionQuest.VOSS_ARRESTED, true);
        FobIthacaContacts.ensureForStation(f.base.station);
        check(FobIthacaContacts.getDirectoryPeople().contains(voss)
                && FobIthacaContacts.isOwnedIthacaContact(voss), "Arrested admiral in the directory");
        f.base.global.set(AviColonyQuest.EXPEDITION_SENT, true);
        FobIthacaContacts.ensureForStation(f.base.station);
        check(FobIthacaContacts.getDirectoryPeople().stream().filter(p -> p == voss).count() == 1,
                "Still held after Avi leaves, listed once");
        f.base.global.set(HegemonyExpeditionQuest.VOSS_KILLED, true);
        check(!FobIthacaContacts.getDirectoryPeople().contains(voss), "Dead Voss");
        f.open(voss);
        check(!String.join("\n", f.base.history).contains("private cell"), "A stale marker cannot open the cell");
        f.base.global.unset(HegemonyExpeditionQuest.VOSS_KILLED);
        f.open(voss);
        f.choose("chief_navigator_auto_page_chief_navigator_cell_talk_to_voss_2");
        check(f.base.options.containsKey(BACK), "Entrance exit");
        for (String step : path.split(" ")) {
            f.choose("chief_navigator_cell_voss_" + step);
            if (step.equals("talk")) check(f.base.options.size() == 4, "Both accusations");
        }
        String transcript = String.join("\n", f.base.history);
        check(transcript.contains("private cell") && transcript.contains(ending), path + transcript);
        check(f.base.options.containsKey(BACK), "Missing exit " + path);
        if (path.endsWith("recruit_4")) check(f.base.options.size() == 2, "Medal follow-up");
        else if (path.endsWith("men") || path.endsWith("monster"))
            check(f.base.options.containsKey("chief_navigator_fob_ithaca_leave"), "Insult exit");
        else check(f.base.options.size() == 1, "Final refusal");
        int previous = f.base.directoryOpens;
        f.choose(path.endsWith("monster") ? "chief_navigator_fob_ithaca_leave" : BACK);
        check(f.base.directoryOpens == previous + 1 && f.officers.isEmpty(),
                "Back to the directory without hiring Voss");
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("log4j.defaultInitOverride", "true");
        IthacaPrototypeRewardRegression.initializeNativeRules();
        visit("talk men", "One day you'll understand.");
        visit("talk monster", "One day you'll understand.");
        visit("talk recruit recruit_avi", "Unlike Avi, I'm done.");
        visit("talk recruit recruit_2", "my last command.");
        visit("talk recruit recruit_3 recruit_4", "Raesvelg.");
        visit("talk recruit recruit_3 recruit_4 recruit_2", "my last command.");
        System.out.println("PASS: Voss prisoner gate and six Ithaca dialogue paths");
    }
}
