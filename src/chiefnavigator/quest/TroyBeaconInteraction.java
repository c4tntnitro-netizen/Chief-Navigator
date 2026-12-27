package chiefnavigator.quest;

import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.rules.MemKeys;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.rulecmd.AddRemoveCommodity;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.lwjgl.input.Keyboard;

/** One shared five-ship list. The beacon disarms the trap while the storage lock remains. */
public final class TroyBeaconInteraction extends ChoicePreservingDialogPlugin {
    private static final String TRIGGER_MAIN = "ChiefNavigatorTroyBeacon_main";
    private static final String TRIGGER_ISA = "ChiefNavigatorTroyBeacon_isa";
    private static final String TRIGGER_ISA_DONE = "ChiefNavigatorTroyBeacon_isaDone";
    private static final String ISA = "chief_navigator_troy_beacon_isa";
    private static final String PAID = "chief_navigator_troy_beacon_paid";
    private static final String TRIGGER_PAID = "ChiefNavigatorTroyBeacon_paid";
    private static final String SHIP_PREFIX = "chief_navigator_troy_isa_ship_";
    private static final String BACK = "chief_navigator_troy_isa_back";
    private static final String LEAVE = "chief_navigator_troy_beacon_leave";
    private static final String CAN_RETRIEVE = "$chiefNavigatorTroyIsaCanRetrieve";
    private static final String SHIP_TOKEN = "$chiefNavigatorTroyIsaShip";

    private long quote;
    private InteractionDialogAPI dialog;
    private Map<String, MemoryAPI> memoryMap;
    private final List<FleetMemberAPI> candidates = new ArrayList<FleetMemberAPI>();

    @Override
    protected void initConversation(InteractionDialogAPI dialog) {
        this.dialog = dialog;
        this.memoryMap = RuleDialogSupport.createMemoryMap(dialog);
        TroyAnchorageSiege.readBeacon();
        showMain(TRIGGER_MAIN);
    }

    private LocationAPI troy() {
        return dialog.getInteractionTarget().getContainingLocation();
    }

    private void showMain(String trigger) {
        candidates.clear();
        MemoryAPI local = memoryMap.get(MemKeys.LOCAL);
        boolean available = TroyAnchorageSiege.isStorageLocked() && !TroyAnchorageSiege.isaCandidates(troy()).isEmpty();
        quote = available ? TroyAnchorageSiege.price(troy()) : -1;
        local.set(CAN_RETRIEVE, quote == 0, 0f);
        local.set("$chiefNavigatorTroyCanPay", quote > 0, 0f);
        local.set("$chiefNavigatorTroyPrice", Long.toString(quote), 0f);
        RuleDialogSupport.fire(dialog, memoryMap, trigger);
        if (quote > 0) {
            dialog.getOptionPanel().setEnabled(PAID, TroyAnchorageSiege.affordable(quote));
            dialog.getOptionPanel().setTooltip(PAID, "Choose one of the five highest-DP ships in storage. Each paid retrieval doubles the next price.");
        }
        setLeaveShortcut();
    }

    private void showShips() {
        candidates.clear();
        candidates.addAll(TroyAnchorageSiege.isaCandidates(troy()));
        MemoryAPI local = memoryMap.get(MemKeys.LOCAL);
        for (int i = 0; i < TroyAnchorageSiege.ISA_SAMPLE; i++) {
            boolean present = i < candidates.size();
            local.set(SHIP_TOKEN + i + "Present", present, 0f);
            local.set(SHIP_TOKEN + i, present ? label(candidates.get(i)) : "", 0f);
        }
        RuleDialogSupport.fire(dialog, memoryMap, quote == 0 ? TRIGGER_ISA : TRIGGER_PAID);
        if (quote > 0) {
            for (int i = 0; i < candidates.size(); i++) {
                String prompt = "Spend " + quote + " SP to retrieve " + label(candidates.get(i)) + "?";
                dialog.getOptionPanel().addOptionConfirmation(SHIP_PREFIX + i, prompt, "Retrieve", "Cancel");
            }
        }
        dialog.getOptionPanel().setShortcut(BACK, Keyboard.KEY_ESCAPE, false, false, false, false);
    }

    /** "ISS Name, Onslaught-class (40 DP)". */
    private static String label(FleetMemberAPI member) {
        String hull = member.getHullSpec() == null ? "" : member.getHullSpec().getHullNameWithDashClass();
        return member.getShipName() + ", " + hull + " ("
                + TroyDepartureInteraction.formatDP(member.getDeploymentPointsCost()) + " DP)";
    }

    @Override
    protected void handleOptionSelected(String optionText, Object optionData) {
        if (ISA.equals(optionData) || PAID.equals(optionData)) {
            if (TroyAnchorageSiege.isStorageLocked() && (quote == 0) == ISA.equals(optionData)
                    && quote == TroyAnchorageSiege.price(troy()) && TroyAnchorageSiege.affordable(quote)
                    && !TroyAnchorageSiege.isaCandidates(troy()).isEmpty()) showShips();
            else showMain(TRIGGER_MAIN);
        } else if (optionData instanceof String && ((String) optionData).startsWith(SHIP_PREFIX)) {
            int index = parseIndex((String) optionData);
            FleetMemberAPI member = index >= 0 && index < candidates.size() ? candidates.get(index) : null;
            candidates.clear();
            if (TroyAnchorageSiege.retrieve(troy(), member, quote, dialog.getTextPanel())) {
                AddRemoveCommodity.addFleetMemberGainText(member, dialog.getTextPanel());
                showMain(TRIGGER_ISA_DONE);
            } else {
                showMain(TRIGGER_MAIN);
            }
        } else if (BACK.equals(optionData)) {
            showMain(TRIGGER_MAIN);
        } else if (LEAVE.equals(optionData)) {
            dialog.dismiss();
        }
    }

    private static int parseIndex(String option) {
        try {
            return Integer.parseInt(option.substring(SHIP_PREFIX.length()));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void setLeaveShortcut() {
        dialog.getOptionPanel().setShortcut(LEAVE, Keyboard.KEY_ESCAPE, false, false, false, false);
    }

    @Override public void optionMousedOver(String optionText, Object optionData) { }
    @Override public void advance(float amount) { }
    @Override public void backFromEngagement(EngagementResultAPI battleResult) { }
    @Override public Object getContext() { return null; }
    @Override public Map<String, MemoryAPI> getMemoryMap() { return memoryMap; }
}
