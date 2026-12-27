package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemKeys;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.BattleCreationContext;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.rulecmd.AddRemoveCommodity;
import java.util.Map;
import java.util.Random;

/**
 * Admiral Voss's requisition (dialogue/voss_requisition.ink). Prose and choices live in
 * rules.csv (chiefNavigatorVoss*); this class supplies the facts the rules branch on and
 * carries out the transfers, the forced inspection and the battle.
 */
public final class HegemonyExpeditionInteraction
        extends ChoicePreservingDialogPlugin {
    /** Sector memory: the player has paid Voss or donated at the forward base. */
    public static final String CONTRIBUTED = "$chief_navigator_voss_contributed_v1";
    /** Sector memory: a patrol or crew took stores after that; cleared once Voss hears of it. */
    public static final String EXTORTED = "$chief_navigator_voss_extorted_v1";

    private static final String PAID_TRIGGER = "ChiefNavigatorVossRequisitionPaid";
    private static final String FORCED_TRIGGER = "ChiefNavigatorVossForcedRequisition";
    private static final String CONCEAL_FUEL = "chief_navigator_voss_requisition_conceal_fuel";
    private static final String CONCEAL_SUPPLIES = "chief_navigator_voss_requisition_conceal_supplies";
    private static final String SUBMIT = "chief_navigator_voss_requisition_submit";
    private static final String FORCED_2 = "chief_navigator_voss_forced_2";
    private static final String ENGAGE = "chief_navigator_voss_requisition_engage";
    private static final String CONTINUE = "chief_navigator_voss_requisition_continue";

    /** Shares taken when the player tries to hide one of the two. */
    static final float OPEN_SHARE = 0.75f;
    static final float HIDDEN_SHARE = 0.15f;
    /** A forced inspection takes 50-100% of each, and this much CR from every ship. */
    static final float FORCED_MIN = 0.5f;
    static final float CR_LOSS_MIN = 0.05f;
    static final float CR_LOSS_MAX = 0.15f;
    /** The inspecting fleet leaves the player alone this long afterwards. */
    static final float FORCED_QUIET_DAYS = 7f;
    static final String CR_ID = "chief_navigator_voss_boarding";
    static final String CR_DESC = "Hegemony boarding inspection";

    private InteractionDialogAPI dialog;
    private CampaignFleetAPI expedition;
    private Map<String, MemoryAPI> memoryMap;
    private int takenSupplies;
    private int takenFuel;

    @Override
    protected void initConversation(InteractionDialogAPI dialog) {
        this.dialog = dialog;
        this.expedition = (CampaignFleetAPI) dialog.getInteractionTarget();
        this.memoryMap = RuleDialogSupport.createMemoryMap(dialog);
        MemoryAPI local = memoryMap.get(MemKeys.LOCAL);
        // Local memory is the fleet's own; questions asked last time may be asked again.
        local.unset("$chiefNavigatorVossAskedVoluntary");
        local.unset("$chiefNavigatorVossAskedRobbing");
        local.set("$chiefNavigatorVossHostile", HegemonyExpeditionFaction.isHostile(), 0f);
        local.set("$chiefNavigatorVossHegemonyHostile", isHegemonyHostile(), 0f);
        local.set("$chiefNavigatorVossPlayerTitle", "Captain", 0f);
        local.set("$chiefNavigatorVossPlayerName",
                Global.getSector().getPlayerPerson().getNameString(), 0f);
        local.set("$chiefNavigatorVossOutmatched",
                expedition.getFleetPoints() > Global.getSector().getPlayerFleet().getFleetPoints() * 1.5f, 0f);

        PersonAPI voss = OdysseyStrandedFleetsScript.getOrCreateVoss();
        if (voss != null) {
            dialog.getVisualPanel().showPersonInfo(voss, true);
        } else {
            dialog.getVisualPanel().showFleetInfo(
                    "Hegemony expedition", expedition, null, null);
        }

        // Seeded patrols hold passage as vanilla flags; the certificate itself is sector-wide.
        local.set("$chiefNavigatorVossGrace", expedition.getMemoryWithoutUpdate().getBoolean(
                OdysseyStrandedFleetsScript.HEGEMONY_TRIBUTE_GRACE)
                || Global.getSector().getMemoryWithoutUpdate().getBoolean(
                        OdysseyStrandedFleetsScript.HEGEMONY_TRIBUTE_GRACE), 0f);
        RuleDialogSupport.fire(dialog, memoryMap, "ChiefNavigatorVossEntry");
    }

    /** The Hegemony proper, not the expedition: the player is on its wanted lists. */
    static boolean isHegemonyHostile() {
        return Global.getSector().getFaction(Factions.HEGEMONY) != null
                && Global.getSector().getFaction(Factions.HEGEMONY).isHostileTo(Factions.PLAYER);
    }

    @Override
    protected void handleOptionSelected(String optionText, Object optionData) {
        if (CONCEAL_FUEL.equals(optionData)) {
            pay(OPEN_SHARE, HIDDEN_SHARE);
        } else if (CONCEAL_SUPPLIES.equals(optionData)) {
            pay(HIDDEN_SHARE, OPEN_SHARE);
        } else if (SUBMIT.equals(optionData)) {
            forcedRequisition();
        } else if (FORCED_2.equals(optionData)) {
            fireOption(optionData);
            showLosses(dialog.getTextPanel(), takenSupplies, takenFuel);
        } else if (ENGAGE.equals(optionData)) {
            engage();
        } else if (CONTINUE.equals(optionData)) {
            dialog.dismiss();
        } else if (optionData != null) {
            fireOption(optionData);
        }
    }

    private void fireOption(Object optionData) {
        MemoryAPI local = memoryMap.get(MemKeys.LOCAL);
        if (local == null) return;
        local.set("$option", optionData.toString(), 0f);
        RuleDialogSupport.fire(dialog, memoryMap, "DialogOptionSelected");
    }

    /** These shares of what the player carries go to the expedition, with fourteen days' passage. */
    private void pay(float supplyShare, float fuelShare) {
        CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
        int supplies = (int) (cargo.getSupplies() * supplyShare);
        int fuel = (int) (cargo.getFuel() * fuelShare);
        transfer(cargo, supplies, fuel);
        OdysseyStrandedFleetsScript.grantHegemonyPassage();
        Global.getSector().getMemoryWithoutUpdate().set(CONTRIBUTED, true);
        RuleDialogSupport.fire(dialog, memoryMap, PAID_TRIGGER);
        showLosses(dialog.getTextPanel(), supplies, fuel);
    }

    /** Half to all of each, CR from every ship, no passage; this fleet then lets the player be. */
    private void forcedRequisition() {
        Random random = new Random();
        CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
        takenSupplies = (int) (cargo.getSupplies() * share(random));
        takenFuel = (int) (cargo.getFuel() * share(random));
        transfer(cargo, takenSupplies, takenFuel);
        damageShips(random);
        HefPatrolHails.letGo(expedition, FORCED_QUIET_DAYS);
        RuleDialogSupport.fire(dialog, memoryMap, FORCED_TRIGGER);
    }

    static float share(Random random) {
        return FORCED_MIN + random.nextFloat() * (1f - FORCED_MIN);
    }

    private void damageShips(Random random) {
        for (FleetMemberAPI member : Global.getSector().getPlayerFleet().getFleetData().getMembersListCopy()) {
            if (member.isFighterWing()) continue;
            float loss = CR_LOSS_MIN + random.nextFloat() * (CR_LOSS_MAX - CR_LOSS_MIN);
            loss = Math.min(loss, member.getRepairTracker().getCR());
            if (loss > 0f) member.getRepairTracker().applyCREvent(-loss, CR_ID, CR_DESC);
        }
    }

    private void transfer(CargoAPI cargo, int supplies, int fuel) {
        if (supplies > 0) {
            cargo.removeSupplies(supplies);
            expedition.getCargo().addSupplies(supplies);
        }
        if (fuel > 0) {
            cargo.removeFuel(fuel);
            expedition.getCargo().addFuel(fuel);
        }
    }

    private static void showLosses(TextPanelAPI text, int supplies, int fuel) {
        if (supplies > 0) AddRemoveCommodity.addCommodityLossText(Commodities.SUPPLIES, supplies, text);
        if (fuel > 0) AddRemoveCommodity.addCommodityLossText(Commodities.FUEL, fuel, text);
    }

    /** A patrol or salvage crew took stores. Voss hears about it if the player had contributed. */
    public static void noteExtortion(CampaignFleetAPI fleet) {
        if (Global.getSector() == null) return;
        if (fleet != null && fleet.getMemoryWithoutUpdate().getBoolean(HefRequisitionCrews.BEG)) return;
        MemoryAPI sector = Global.getSector().getMemoryWithoutUpdate();
        if (sector.getBoolean(CONTRIBUTED)) sector.set(EXTORTED, true);
    }

    /** Forced deployment lets civilian capitals compete with the final armada's warships. */
    static boolean deployAll(CampaignFleetAPI fleet) {
        return !OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID.equals(fleet.getId())
                || !Global.getSector().getMemoryWithoutUpdate().getBoolean(HefArmadaYard.FINAL_ASSEMBLED);
    }

    private void engage() {
        FleetInteractionDialogPluginImpl.FIDConfig config =
                new FleetInteractionDialogPluginImpl.FIDConfig();
        config.leaveAlwaysAvailable = false;
        config.showCommLinkOption = false;
        config.showWarningDialogWhenNotHostile = false;
        boolean hostile = HegemonyExpeditionFaction.isHostile();
        if (!hostile) config.firstTimeEngageOptionText = "Defy the requisition";
        config.alwaysAttackVsAttack = !hostile;
        config.impactsAllyReputation = false;
        config.impactsEnemyReputation = true;
        config.pullInAllies = true;
        config.pullInEnemies = true;
        config.pullInStations = true;
        config.showPullInText = true;
        config.lootCredits = false;
        config.straightToEngage = !hostile;
        config.delegate = new FleetInteractionDialogPluginImpl.BaseFIDDelegate() {
            @Override
            public void battleContextCreated(
                    InteractionDialogAPI dialog,
                    BattleCreationContext context) {
                if (context.getPlayerGoal() == com.fs.starfarer.api.fleet.FleetGoal.ATTACK) {
                    HegemonyExpeditionQuest.commitAttack(dialog.getTextPanel());
                }
                context.aiRetreatAllowed = true;
                context.enemyDeployAll = deployAll(expedition);
            }
        };

        FleetInteractionDialogPluginImpl plugin =
                new FleetInteractionDialogPluginImpl(config);
        dialog.setPlugin(plugin);
        plugin.init(dialog);
    }

    @Override public void optionMousedOver(String optionText, Object optionData) { }
    @Override public void advance(float amount) { }
    @Override public void backFromEngagement(EngagementResultAPI result) { }
    @Override public Object getContext() { return expedition; }
    @Override public Map<String, MemoryAPI> getMemoryMap() { return memoryMap; }
}
