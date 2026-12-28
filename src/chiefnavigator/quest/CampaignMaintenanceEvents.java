package chiefnavigator.quest;

import chiefnavigator.campaign.SanzuCloudDecks;
import chiefnavigator.campaign.SinniStormRiderScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.listeners.CurrentLocationChangedListener;
import com.fs.starfarer.api.campaign.listeners.FleetInflationListener;
import com.fs.starfarer.api.campaign.listeners.GateTransitListener;
import com.fs.starfarer.api.campaign.listeners.ShowLootListener;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.AbilityPlugin;
import com.fs.starfarer.api.impl.campaign.RuleBasedInteractionDialogPluginImpl;
import com.fs.starfarer.api.impl.campaign.abilities.FractureJumpAbility;
import com.fs.starfarer.api.impl.campaign.ids.Abilities;
import com.fs.starfarer.api.impl.campaign.rulecmd.missions.GateCMD;
import com.fs.starfarer.api.util.Misc;
import java.util.ArrayList;
import java.util.List;

/** Transient event bridge. Native campaign events and typed listeners use separate registries. */
public final class CampaignMaintenanceEvents extends BaseCampaignEventListener
        implements CurrentLocationChangedListener, FleetInflationListener, GateTransitListener, ShowLootListener {
    /** Absent for Troy arrivals. A busy UI leaves the scene pending for another Knot jump. */
    private static final String INDEPENDENT_ARRIVAL =
            "$chief_navigator_orion_knot_independent_arrival_v1";
    private boolean checkOrionArrival;
    private static boolean interactionPending;
    /** Unique ID of the owned Orion Knot system the player is in, or null. Set on location change. */
    private static String playerOrionSystemId;
    private CampaignMaintenanceEvents() { super(false); }

    @Override public void reportEconomyMonthEnd() {
        CalvaryChildren.monthStarted(Misc.random);
    }

    @Override public void reportPlayerMarketTransaction(PlayerMarketTransaction transaction) {
        if (transaction != null) CalvaryChildren.purchase(transaction.getCreditValue(), Misc.random);
    }

    @Override public void reportPlayerDeactivatedAbility(AbilityPlugin ability, Object param) {
        // Transverse Jump finishes charging before the transition moves the fleet.
        // An interrupted charge and the free inbound jump must both skip the roll.
        if (!(ability instanceof FractureJumpAbility) || !Abilities.TRANSVERSE_JUMP.equals(ability.getId())
                || !CalvaryChildren.effectsActive()) return;
        var fleet = Global.getSector().getPlayerFleet();
        if (fleet == null || !fleet.isInHyperspaceTransition()
                || !(fleet.getContainingLocation() instanceof StarSystemAPI)) return;
        float cost = fleet.getLogistics().getFuelCostPerLightYear() * FractureJumpAbility.FUEL_USE_MULT;
        CalvaryChildren.fuel(fleet, CalvaryChildren.JUMP, cost, Misc.random);
    }

    @Override public void reportFleetTransitingGate(CampaignFleetAPI fleet,
            SectorEntityToken from, SectorEntityToken to) {
        // Both vanilla and the Ithaca shortcut report after payment, still at the source gate.
        if (from == null || to == null || fleet == null || fleet != Global.getSector().getPlayerFleet()
                || !CalvaryChildren.effectsActive()) return;
        CalvaryChildren.fuel(fleet, CalvaryChildren.GATE, GateCMD.computeFuelCost(to), Misc.random);
    }

    /** True while the player is inside the given owned Orion Knot system. No lookups. */
    public static boolean isPlayerInOrionSystem(String systemId) {
        return systemId != null && systemId.equals(playerOrionSystemId);
    }

    /** True while the player is inside any owned Orion Knot system. No lookups. */
    public static boolean isPlayerInOrionKnot() {
        return playerOrionSystemId != null;
    }

    /**
     * Records the player's Orion Knot system whenever their location changes (jump
     * points, the Troy wormhole, teleports). Entering the Knot starts the human
     * arrival timeline; entering Alpha Odyssey with Sinni aboard arms her arrival scene.
     * Entering Pagasae places the assembly yard's sprite, and Cambra Peregrini once
     * manned. Entering Sanzu gives it its cloud background.
     */
    private static void trackPlayerLocation(LocationAPI location, LocationAPI previous) {
        playerOrionSystemId = OdysseyExpanseSystem.isInside(location)
                ? ((StarSystemAPI) location).getOptionalUniqueId() : null;
        PeregriniFleets.playerChangedLocation(previous, location);
        SinniStormRiderScript.requestRefresh();
        SinniNavigationGuidance.refreshTroyReturn(location, previous);
        CalvaryDiscovery.locationChanged(location, previous == null);
        if (playerOrionSystemId == null || Global.getSector() == null) return;
        // The first world generation can run after the load listener was installed.
        LaborEventIntel.entered((StarSystemAPI) location);
        NavigatorMusic.syncSystem((StarSystemAPI) location);
        OdysseyStrandedFleetsScript.markFirstEntry();
        if (OdysseyExpanseSystem.PAGASAE_ID.equals(playerOrionSystemId)) {
            PagasaeCloudDecks.ensureBackground((StarSystemAPI) location);
            PagasaeAssemblyYard.ensure();
            HegemonyExpeditionSites.ensureCambra();
            // Existing saves can already have a fully outfitted task force in orbit.
            CampaignFleetAPI avi = HefAviFleet.find();
            if (!TroyArrivalScript.isFleetBusyForMutation(avi)) HefAviFleet.removeWear(avi);
        }
        if (OdysseyExpanseSystem.SILENT_WAKE_ID.equals(playerOrionSystemId)) {
            SanzuCloudDecks.ensureBackground((StarSystemAPI) location);
        }
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (OdysseyExpanseSystem.SYSTEM_ID.equals(playerOrionSystemId)
                && player != null
                && !Global.getSector().getMemoryWithoutUpdate().contains(INDEPENDENT_ARRIVAL)
                && SinniSystemVignetteScript.isSinniInFleet(player)) {
            SinniSystemVignetteScript.armAlphaOdysseyArrival();
        }
    }

    public static void install() {
        SectorAPI sector = Global.getSector();
        if (sector == null) return;
        List<CampaignEventListener> old = sector.getAllListeners();
        if (old != null) for (CampaignEventListener listener : new ArrayList<>(old)) {
            if (listener instanceof CampaignMaintenanceEvents) sector.removeListener(listener);
        }
        sector.getListenerManager().removeListenerOfClass(CampaignMaintenanceEvents.class);
        CampaignMaintenanceEvents events = new CampaignMaintenanceEvents();
        interactionPending = false;
        sector.addTransientListener(events);
        sector.getListenerManager().addListener(events, true);
        FleetIdentityMaintenance.reset();
        PopulationSlotSchedule.reset();
        OdysseyPredatorScript.requestPopulationReconciliation();
        OdysseyExpanseSystem.invalidateSystemLookupCache();
        NavigatorMusic.install();
        MenelausTrialScript.requestReconciliation();
        OdysseyStrandedFleetsScript.resetFirstEntryCache();
        OdysseyExpanseSystem.ensureOrionArm();
        OrionAbyssEncounterFilter.install();
        SuperiorDescriptions.install();
        SanzuCloudDecks.ensureBackground(
                OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.SILENT_WAKE_ID));
        PagasaeCloudDecks.onLoad();
        CalvaryChildren.ensureRainbowUpkeep();
        CampaignFleetAPI player = sector.getPlayerFleet();
        trackPlayerLocation(player == null ? null : player.getContainingLocation(), null);
        // The engine changes location (and records first entry above) before reporting
        // a completed jump. Read the save's history once, before any jumps this session.
        String arrival = sector.getMemoryWithoutUpdate().getString(INDEPENDENT_ARRIVAL);
        events.checkOrionArrival = arrival == null
                ? !OdysseyStrandedFleetsScript.hasEnteredOrionKnot() : "pending".equals(arrival);
    }

    private static boolean relevant(CampaignFleetAPI fleet) {
        return fleet != null && (fleet.getId() != null
                && fleet.getId().startsWith("chief_navigator_")
                || fleet.getMemoryWithoutUpdate() != null
                    && OdysseyPredatorScript.isAuthoredStarvingThreatFleet(fleet));
    }

    private static void fleetChanged(CampaignFleetAPI fleet) {
        if (!relevant(fleet)) return;
        FleetIdentityMaintenance.invalidate(fleet);
        PopulationSlotSchedule.invalidate(fleet.getId());
        OdysseyPredatorScript.requestPopulationReconciliation();
        MenelausTrialScript.requestReconciliation();
    }

    @Override public void reportFleetSpawned(CampaignFleetAPI fleet) { fleetChanged(fleet); }
    @Override public void reportEncounterLootGenerated(FleetEncounterContextPlugin context, CargoAPI loot) {
        CalvaryOmega.addLoot(context, loot);
        if (context != null && context.getBattle() != null && context.getBattle().isPlayerInvolved()) {
            SuperiorSalvage.upgradeDrops(Global.getSector().getPlayerFleet(), loot);
        }
    }
    @Override public void reportAboutToShowLootToPlayer(CargoAPI loot, InteractionDialogAPI dialog) {
        SuperiorSalvage.upgradeLoot(dialog == null ? null : dialog.getInteractionTarget(), loot);
    }
    @Override public void reportFleetJumped(CampaignFleetAPI fleet, SectorEntityToken from,
            JumpPointAPI.JumpDestination to) {
        fleetChanged(fleet);
        if (!checkOrionArrival || fleet == null || !fleet.isPlayerFleet()
                || !OdysseyExpanseSystem.isInside(fleet.getContainingLocation())) return;

        SectorAPI sector = Global.getSector();
        MemoryAPI memory = sector.getMemoryWithoutUpdate();
        // Only a committed crossing sets ENTERED. Merely opening Troy is insufficient.
        if (memory.getBoolean(OdysseyExpanseSystem.ENTERED)
                || TroyArrivalScript.isOdysseyWormhole(from)) {
            checkOrionArrival = false;
            memory.unset(INDEPENDENT_ARRIVAL);
            return;
        }

        // Entering Alpha with Sinni may already have armed the Troy crossing.
        // A later actual transit can still arm it explicitly.
        memory.unset(SinniSystemVignetteScript.ALPHA_ODYSSEY_ARRIVAL_PENDING);
        CampaignUIAPI ui = sector.getCampaignUI();
        boolean shown = ui != null && ui.showInteractionDialog(
                new RuleBasedInteractionDialogPluginImpl("ChiefNavigatorOrionKnotArrival"), fleet);
        memory.set(INDEPENDENT_ARRIVAL, shown ? "shown" : "pending");
        checkOrionArrival = !shown;
    }
    @Override public void reportFleetInflated(CampaignFleetAPI fleet, FleetInflater inflater) {
        HefAviFleet.removeWear(fleet);
        fleetChanged(fleet);
    }
    @Override public void reportFleetDespawned(CampaignFleetAPI fleet,
            CampaignEventListener.FleetDespawnReason reason, Object param) {
        LaborEventIntel.destroyed(fleet, reason, param);
        fleetChanged(fleet);
    }
    @Override public void reportBattleFinished(CampaignFleetAPI winner, BattleAPI battle) {
        if (battle == null) return;
        List<CampaignFleetAPI> fleets = battle.getSnapshotBothSides();
        if (fleets == null) fleets = battle.getBothSides();
        if (fleets != null) for (CampaignFleetAPI fleet : fleets) fleetChanged(fleet);
    }
    @Override public void reportShownInteractionDialog(InteractionDialogAPI dialog) {
        SectorEntityToken target = dialog == null ? null : dialog.getInteractionTarget();
        SuperiorSalvage.prepareWreck(target);
        if (target != null && (target.getId() != null && target.getId().startsWith("chief_navigator_")
                || target instanceof CampaignFleetAPI && relevant((CampaignFleetAPI) target))) {
            interactionPending = true;
            MenelausTrialScript.requestReconciliation();
        }
    }

    /** The population script pauses during dialogs, so the native open event arms this handoff. */
    static boolean consumeClosedInteraction() {
        if (!interactionPending || Global.getSector() == null) return false;
        CampaignUIAPI ui = Global.getSector().getCampaignUI();
        if (ui != null && ui.isShowingDialog()) return false;
        interactionPending = false;
        return true;
    }
    @Override public void reportCurrentLocationChanged(LocationAPI prev, LocationAPI curr) {
        OdysseyExpanseSystem.invalidateSystemLookupCache();
        PopulationSlotSchedule.reset();
        OdysseyPredatorScript.requestPopulationReconciliation();
        SinniNavigationGuidance.invalidateMapTarget();
        MenelausTrialScript.requestReconciliation();
        trackPlayerLocation(curr, prev);
    }
}
