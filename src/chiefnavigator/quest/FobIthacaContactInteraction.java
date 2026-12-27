package chiefnavigator.quest;

import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemKeys;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import java.util.Map;

/** Rules-backed conversation opened from Ithaca's native directory. */
final class FobIthacaContactInteraction extends ChoicePreservingDialogPlugin {
    private static final String BACK =
            "chief_navigator_ithaca_directory_back";
    private static final String MENELAUS_LEAVE =
            "chief_navigator_fob_ithaca_leave";
    private final PersonAPI person;
    private InteractionDialogAPI dialog;
    private Map<String, MemoryAPI> memoryMap;
    private final MenelausDialogueReadState readState = new MenelausDialogueReadState();

    FobIthacaContactInteraction(PersonAPI person) {
        this.person = person;
    }

    @Override
    protected void initConversation(InteractionDialogAPI dialog) {
        this.dialog = dialog;
        this.memoryMap = RuleDialogSupport.createMemoryMap(dialog);
        bindContact(memoryMap, person);
        dialog.getVisualPanel().showPersonInfo(person, true);
        if (!RuleDialogSupport.fire(dialog, memoryMap, "PickGreeting")) {
            returnToDirectory();
            return;
        }
        readState.afterPage(dialog, memoryMap.get(MemKeys.GLOBAL), null);
    }

    /** Native directory visits and direct conversations must expose the same dialogue tokens. */
    static void bindContact(Map<String, MemoryAPI> memoryMap, PersonAPI person) {
        // PickGreeting and every subsequent branch must see the selected
        // contact's markers as local memory even though Ithaca remains the
        // interaction target.
        memoryMap.put(MemKeys.LOCAL, person.getMemoryWithoutUpdate());
        if (FobIthacaContacts.isSpartanCommander(person)) {
            MemoryAPI local = person.getMemoryWithoutUpdate();
            local.set("$chiefNavigatorCommanderLast", person.getName().getLast());
            local.set("$chiefNavigatorCommanderName", person.getNameString());
            boolean she = "she".equalsIgnoreCase(person.getHeOrShe());
            local.set("$chiefNavigatorCommanderPossessive", she ? "her" : "his");
            local.set("$chiefNavigatorCommanderSubject", she ? "She" : "He");
            local.set("$chiefNavigatorCommanderPronoun", she ? "she" : "he");
            // The Palatine debrief addresses Kleon as commodore. His former lieutenant
            // holds the commander's rank assigned at succession.
            boolean successor = FobIthacaContacts.hasSuccessor();
            String title = successor ? person.getRank() : "Commodore";
            local.set("$chiefNavigatorCommanderTitle", title);
            local.set("$chiefNavigatorCommanderRank", title.toLowerCase(java.util.Locale.ROOT));
            local.set("$chiefNavigatorCommanderRole", successor ? "officer" : "Spartan");
        }
        RuleDialogSupport.addPersonFactionMemory(memoryMap, person);
    }

    static boolean selectTopic(InteractionDialogAPI dialog, Map<String, MemoryAPI> memoryMap,
                               PersonAPI person, Object optionData) {
        MemoryAPI local = memoryMap.get(MemKeys.LOCAL);
        if (local == null) return false;
        // The ship preview belongs only to the receipt. Restore the speaker before
        // the next rule runs so the new topic can still supply its own visual.
        if (data.campaign.rulecmd.ChiefNavigatorIthacaPrototypeCMD.ACCEPT.equals(local.getString("$option"))) {
            dialog.getVisualPanel().showPersonInfo(person, true);
        }
        local.set("$option", optionData.toString(), 0f);
        return RuleDialogSupport.fire(dialog, memoryMap, "DialogOptionSelected");
    }

    @Override
    protected void handleOptionSelected(String optionText, Object optionData) {
        if (BACK.equals(optionData) || MENELAUS_LEAVE.equals(optionData)) {
            returnToDirectory();
            return;
        }
        if (optionData == null) return;
        if (!selectTopic(dialog, memoryMap, person, optionData)) {
            returnToDirectory();
            return;
        }
        readState.afterPage(dialog, memoryMap.get(MemKeys.GLOBAL), optionData);
    }

    private void returnToDirectory() {
        FobIthacaStationInteraction.returnToDirectory(dialog);
    }

    @Override public void optionMousedOver(
            String optionText, Object optionData) { }
    @Override public void advance(float amount) { }
    @Override public void backFromEngagement(
            EngagementResultAPI battleResult) { }
    @Override public Object getContext() { return person; }
    @Override public Map<String, MemoryAPI> getMemoryMap() {
        return memoryMap;
    }
}
