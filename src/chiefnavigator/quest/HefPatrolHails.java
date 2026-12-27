package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.RepLevel;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl.OptionId;
import com.fs.starfarer.api.impl.campaign.HasslePlayerScript;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.rulecmd.AddRemoveCommodity;

/**
 * Meetings with HEF fleets whose words depend on who the player is to them and which of the
 * two fleets is stronger. Prose and choices live in rules.csv (chiefNavigatorHefHail*),
 * actions in ChiefNavigatorHefHailCMD.
 *
 * Patrols and ordinary salvage crews use the same strength-based conversations.
 * Crews intercepted in Avici and Anatolia have their own desperate hails.
 *
 * A patrol or crew that has spoken either fights or leaves the player alone; it never just
 * catches the player again with nothing to say. sync() sees to that about once a second,
 * from OdysseyStrandedFleetsScript; everything else comes from an open fleet dialog.
 */
public final class HefPatrolHails {
    /** Fleet memory, for the length of the dialog: which meeting this is. */
    public static final String KIND = "$chief_navigator_hef_hail";
    /** Fleet memory: already had its say. */
    static final String ASKED = "$chief_navigator_hef_hail_asked";
    /** Fleet memory, set by rules.csv: made Voss's demand, or a crew's. */
    static final String DEMAND_ASKED = "$chief_navigator_hegemony_demand_asked";
    static final String CREW_ASKED = "$chief_navigator_hef_requisition_asked";

    static final String FRIENDLY = "friendly";
    static final String NEUTRAL_STRONGER = "neutral_stronger";
    static final String NEUTRAL_WEAKER = "neutral_weaker";
    static final String IDENTIFIED_WEAKER = "identified_weaker";
    static final String HOSTILE_STRONGER = "hostile_stronger";
    static final String HOSTILE_WEAKER = "hostile_weaker";
    static final String DESPERATE_STRONGER = "desperate_stronger";
    static final String DESPERATE_WEAKER = "desperate_weaker";

    static final float ASK_AGAIN_DAYS = 7f;
    static final float WARNING_STRENGTH_RATIO = 2f;
    static final int GIFT = 100;

    private HefPatrolHails() { }

    private static MemoryAPI sector() {
        return Global.getSector().getMemoryWithoutUpdate();
    }

    /** The player's fleet is the stronger of the two. */
    static boolean isPlayerStronger(CampaignFleetAPI fleet) {
        return Global.getSector().getPlayerFleet().getEffectiveStrength() >= fleet.getEffectiveStrength();
    }

    private static boolean isPatrol(CampaignFleetAPI fleet) {
        String key = fleet.getMemoryWithoutUpdate().getString(OrionSeededPatrols.SEEDED_PATROL_MARKER);
        return OdysseyStrandedFleetsScript.HEGEMONY_PATROL_KEY.equals(key)
                || HegemonyExpeditionSites.PAGASAE_PATROL_KEY.equals(key);
    }

    static boolean isFriendly() {
        if (!HefVossTrust.enabled()) return false;
        return HefVossTrust.hasAccess() || Global.getSector().getFaction(HegemonyExpeditionFaction.ID)
                .getRelationshipLevel(Factions.PLAYER).isAtWorst(RepLevel.FAVORABLE);
    }

    /** Which meeting this would be, or null for none. */
    static String kindFor(CampaignFleetAPI fleet) {
        if (sector().getBoolean(HegemonyExpeditionQuest.DONE)) return null;
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        if (memory.getBoolean(ASKED)) return null;
        if (memory.getBoolean(HefRequisitionCrews.BEG)) {
            if (!HefRequisitionCrews.canAsk(fleet)) return null;
            return isPlayerStronger(fleet) ? DESPERATE_STRONGER : DESPERATE_WEAKER;
        }
        if (memory.getBoolean(HefRequisitionCrews.MARKER)) {
            if (memory.getBoolean(CREW_ASKED) || !HefRequisitionCrews.canAsk(fleet)) return null;
            return neutralKind(fleet);
        }
        if (!isPatrol(fleet)) return null;
        if (HegemonyExpeditionQuest.isHefHostile()) {
            if (HegemonyExpeditionQuest.isStoodDown()) return null;
            return isPlayerStronger(fleet) ? HOSTILE_STRONGER : HOSTILE_WEAKER;
        }
        if (isFriendly()) return Global.getSector().getPlayerFleet().isTransponderOn() ? null : FRIENDLY;
        if (memory.getBoolean(DEMAND_ASKED)) return null;
        // Paid up, or ordered to stand down: the patrols no longer stop the player.
        if (HegemonyExpeditionQuest.isStoodDown()
                || sector().getBoolean(OdysseyStrandedFleetsScript.HEGEMONY_TRIBUTE_GRACE)) return null;
        return neutralKind(fleet);
    }

    private static String neutralKind(CampaignFleetAPI fleet) {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        // A broadcasting fleet always gets the identified demand for stores.
        if (player.isTransponderOn()) return IDENTIFIED_WEAKER;
        float strength = player.getEffectiveStrength();
        return strength > 0f && strength >= WARNING_STRENGTH_RATIO * fleet.getEffectiveStrength()
                ? NEUTRAL_STRONGER : NEUTRAL_WEAKER;
    }

    public static boolean canHail(CampaignFleetAPI fleet) {
        return fleet != null && Global.getSector() != null && Global.getSector().getPlayerFleet() != null
                && kindFor(fleet) != null;
    }

    /** A patrol that has not yet made Voss's demand of a player who owes him one. */
    public static boolean canDemand(CampaignFleetAPI fleet) {
        return fleet != null && isPatrol(fleet) && !fleet.getMemoryWithoutUpdate().getBoolean(DEMAND_ASKED)
                && !sector().getBoolean(OdysseyStrandedFleetsScript.HEGEMONY_TRIBUTE_GRACE)
                && !HegemonyExpeditionQuest.isStoodDown() && !HegemonyExpeditionQuest.isHefHostile()
                && !isFriendly();
    }

    /** Map time only: looks at the HEF's patrols and crews where the player is. */
    static void sync() {
        if (sector().getBoolean(HegemonyExpeditionQuest.DONE)) return;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player == null || player.getContainingLocation() == null || player.getBattle() != null
                || Global.getSector().getCampaignUI().isShowingDialog()) return;
        boolean hostile = HegemonyExpeditionQuest.isHefHostile() && !HegemonyExpeditionQuest.isStoodDown();
        for (CampaignFleetAPI fleet : player.getContainingLocation().getFleets()) {
            if (PeregriniInspections.isPatrol(fleet)) {
                PeregriniInspections.sync(fleet);
                continue;
            }
            MemoryAPI memory = fleet.getMemoryWithoutUpdate();
            boolean patrol = isPatrol(fleet);
            // Begging crews have their own arrangements; a paid one is already at peace.
            boolean crew = memory.getBoolean(HefRequisitionCrews.MARKER)
                    && !memory.getBoolean(HefRequisitionCrews.BEG) && !memory.getBoolean(HefRequisitionCrews.PAID);
            if (!patrol && !crew || fleet.getBattle() != null) continue;
            boolean asked = memory.getBoolean(ASKED) || memory.getBoolean(DEMAND_ASKED)
                    || memory.getBoolean(CREW_ASKED);
            if (hostile) {
                // At war the patrols mean it every time.
                if (patrol && asked) forceFight(fleet);
                continue;
            }
            if (memory.contains(HefVossTrust.OURS)) continue;
            if (asked) {
                letGo(fleet, ASK_AGAIN_DAYS);
            } else if (patrol && player.isTransponderOn() && isFriendly()) {
                // Friends who show themselves have nothing to answer for.
                letGo(fleet, HefVossTrust.MOMENT_DAYS);
            }
        }
    }

    public static boolean begin(CampaignFleetAPI fleet) {
        String kind = kindFor(fleet);
        if (kind == null) return false;
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        memory.set(KIND, kind, 0f);
        memory.set(ASKED, true, ASK_AGAIN_DAYS);
        // No second demand from the same patrol once this one is over.
        memory.set(DEMAND_ASKED, true, ASK_AGAIN_DAYS);
        // A crew that came over through vanilla's hassle has had its say.
        if (memory.getBoolean(MemFlags.MEMORY_KEY_PURSUE_PLAYER)) {
            memory.set(HasslePlayerScript.HASSLE_COMPLETE_KEY, true);
        }
        if (DESPERATE_WEAKER.equals(kind)) HefRequisitionCrews.turnOnPlayer(fleet);
        if (HOSTILE_WEAKER.equals(kind)) forceFight(fleet);
        return true;
    }

    /** Settled: this fleet leaves the player alone for a while. */
    public static void letGo(CampaignFleetAPI fleet, float days) {
        HefVossTrust.befriend(fleet, days);
    }

    /** Vanilla lets the player simply leave a fleet that has this flag. */
    public static void forceFight(CampaignFleetAPI fleet) {
        fleet.getMemoryWithoutUpdate().unset(MemFlags.MEMORY_KEY_MAKE_ALLOW_DISENGAGE);
    }

    /** Once the conversation is over: straight into vanilla's own engage, when it offers one. */
    public static boolean engage(InteractionDialogAPI dialog, CampaignFleetAPI fleet) {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        // Against a fleet at peace vanilla's button asks the player to confirm first.
        if (!fleet.isHostileTo(player) || !hasReadyShip(player)) return false;
        forceFight(fleet);
        return choose(dialog, OptionId.ENGAGE);
    }

    /** Whichever way out vanilla allows; its own menu stays up when it allows none. */
    public static boolean disengage(InteractionDialogAPI dialog) {
        return choose(dialog, OptionId.LEAVE, OptionId.DISENGAGE, OptionId.ATTEMPT_TO_DISENGAGE);
    }

    private static boolean hasReadyShip(CampaignFleetAPI player) {
        for (FleetMemberAPI member : player.getFleetData().getCombatReadyMembersListCopy()) {
            if (!member.isFighterWing()) return true;
        }
        return false;
    }

    private static boolean choose(InteractionDialogAPI dialog, OptionId... wanted) {
        OptionPanelAPI options = dialog.getOptionPanel();
        if (options == null || !(dialog.getPlugin() instanceof FleetInteractionDialogPluginImpl)) return false;
        for (OptionId option : wanted) {
            if (!options.hasOption(option)) continue;
            dialog.getPlugin().optionSelected(null, option);
            return true;
        }
        return false;
    }

    // ----- Stores --------------------------------------------------------------------------

    /** Hands over these shares of the player's supplies and fuel. Returns the units given. */
    public static int handOver(TextPanelAPI text, float supplyShare, float fuelShare) {
        CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
        return give(cargo, text, (int) (cargo.getSupplies() * supplyShare), (int) (cargo.getFuel() * fuelShare));
    }

    private static int give(CargoAPI cargo, TextPanelAPI text, int supplies, int fuel) {
        if (supplies > 0) {
            cargo.removeSupplies(supplies);
            AddRemoveCommodity.addCommodityLossText(Commodities.SUPPLIES, supplies, text);
        }
        if (fuel > 0) {
            cargo.removeFuel(fuel);
            AddRemoveCommodity.addCommodityLossText(Commodities.FUEL, fuel, text);
        }
        return supplies + fuel;
    }

    /** 100 supplies and 100 fuel to a crew in Avici or Anatolia. */
    public static boolean giveToCrew(CampaignFleetAPI crew, TextPanelAPI text) {
        CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
        if (cargo.getSupplies() < GIFT || cargo.getFuel() < GIFT) return false;
        give(cargo, text, GIFT, GIFT);
        HefRequisitionCrews.markPaid(crew);
        return true;
    }
}
