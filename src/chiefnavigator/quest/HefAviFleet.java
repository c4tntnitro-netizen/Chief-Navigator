package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.DModManager;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.skills.FieldRepairsScript;
import com.fs.starfarer.api.loading.VariantSource;
import com.fs.starfarer.api.util.Misc;
import java.util.Random;

/** Avi leaves the garrison at halfway. A victory recovers her codes even if her escorts escape. */
final class HefAviFleet {
    static final String ID = "chief_navigator_avi_cambra_fleet";
    static final String MARKER = "$chief_navigator_avi_cambra_fleet";
    static final String CODES = "$chief_navigator_avi_shutdown_codes";
    static final float TASK_FORCE_DP = 240f;
    private static final String ESCORTS = "$chief_navigator_avi_full_escorts_v1";
    private static final String DEPLOYED = "$chief_navigator_avi_deployed";

    private HefAviFleet() {}

    private static MemoryAPI state() {
        return Global.getSector().getMemoryWithoutUpdate();
    }

    static SectorEntityToken yard() {
        return HefSiteDefense.findInPagasae(OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID);
    }

    static CampaignFleetAPI find() {
        SectorEntityToken token = HefSiteDefense.findInPagasae(ID);
        return token instanceof CampaignFleetAPI fleet && isTaskForce(fleet) ? fleet : null;
    }

    static boolean isTaskForce(CampaignFleetAPI fleet) {
        return fleet != null && ID.equals(fleet.getId()) && !fleet.isPlayerFleet()
                && fleet.getMemoryWithoutUpdate().getBoolean(MARKER);
    }

    /** Vanilla can roll fresh D-mods each time a fleet is inflated. Keep its actual loadouts. */
    static void removeWear(CampaignFleetAPI fleet) {
        if (!isTaskForce(fleet)) return;
        boolean changed = false;
        for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
            if (member.isFighterWing()) continue;
            ShipVariantAPI original = member.getVariant();
            if (original == null) continue;
            ShipVariantAPI fit = null;
            for (String id : original.getHullMods()) {
                if (original.getHullSpec().getBuiltInMods().contains(id)
                        || !DModManager.getMod(id).hasTag(Tags.HULLMOD_DMOD)) continue;
                if (fit == null) fit = original.clone();
                DModManager.removeDMod(fit, id);
            }
            if (fit == null) continue;
            fit.setSource(VariantSource.REFIT);
            if (fit.getHullSpec().isDefaultDHull()) FieldRepairsScript.restoreToNonDHull(fit);
            member.setVariant(fit, false, true);
            changed = true;
        }
        if (changed) fleet.forceSync();
    }

    static boolean due() {
        return HegemonyExpeditionQuest.isActive() && state().getBoolean(HefWarIntel.LURE_READY)
                && !state().getBoolean(HefWarIntel.FINAL_READY) && !state().getBoolean(CODES)
                && !HefStations.yardOff();
    }

    /** Clone the individual ship's variant. Neither the stock fit nor player-owned ships change. */
    static void recovery(FleetMemberAPI eagle, boolean finale) {
        var original = eagle.getVariant();
        if (original == null) return;
        var fit = original.clone();
        fit.setSource(VariantSource.REFIT);
        fit.addTag(Tags.TAG_NO_AUTOFIT);
        if (finale) {
            fit.removeTag(Tags.VARIANT_UNBOARDABLE);
            fit.removeTag(Tags.UNRECOVERABLE);
            fit.addTag(Tags.VARIANT_ALWAYS_RECOVERABLE);
        } else {
            fit.removeTag(Tags.VARIANT_ALWAYS_RECOVERABLE);
            fit.removeTag(Tags.SHIP_RECOVERABLE);
            fit.addTag(Tags.VARIANT_UNBOARDABLE);
            fit.addTag(Tags.UNRECOVERABLE);
        }
        eagle.setVariant(fit, false, true);
    }

    static void sync() {
        if (!due() && !state().getBoolean(DEPLOYED)) return;
        CampaignFleetAPI fleet = find();
        if (!due()) {
            if (fleet != null) {
                if (TroyArrivalScript.isFleetBusyForMutation(fleet)) return;
                fleet.despawn(FleetDespawnReason.OTHER, null);
            }
            state().unset(DEPLOYED);
            return;
        }
        if (fleet != null) {
            guard(fleet, HefSiteDefense.findCambra());
            upgradeEscorts(fleet, false);
            return;
        }
        SectorEntityToken cambra = HefSiteDefense.findCambra();
        SectorEntityToken yard = yard();
        if (cambra == null || yard == null || cambra.getStarSystem() == null
                || !yard.getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionSites.MANNED_KEY)) return;
        if (Global.getSector().getCampaignUI().getCurrentInteractionDialog() != null) return;
        StarSystemAPI system = cambra.getStarSystem();
        if (system.getEntityById(ID) != null) return;
        Random random = new Random();
        FleetMemberAPI ship = Global.getFactory().createFleetMember(FleetMemberType.SHIP, HefSiteDefense.SILENT_RAPTOR_VARIANT);
        fleet = createEscorts(system, ship, random);
        if (fleet == null) return;
        HefSiteDefense.withdrawAvi();
        fleet.setId(ID);
        fleet.setName("Commodore Avi's Task Force");
        fleet.getMemoryWithoutUpdate().set(MARKER, true);
        fleet.getMemoryWithoutUpdate().set(ESCORTS, true);
        fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_NO_JUMP, true);
        fleet.setNoAutoDespawn(true);
        ship.setShipName(HefSiteDefense.SILENT_RAPTOR_NAME);
        recovery(ship, false);
        var avi = FobIthacaContacts.createAviCommander(fleet, random);
        if (fleet.getFlagship() != null) fleet.getFlagship().setFlagship(false);
        fleet.getFleetData().addFleetMember(ship);
        fleet.setCommander(avi);
        fleet.getFleetData().setFlagship(ship);
        ship.setCaptain(avi);
        ship.getRepairTracker().setCR(ship.getRepairTracker().getMaxCR());
        // The factory may have already inflated the escorts before we gave the fleet its ID.
        removeWear(fleet);
        fleet.forceSync();
        system.addEntity(fleet);
        var point = Misc.getPointAtRadius(cambra.getLocation(), cambra.getRadius() + 250f, random);
        fleet.setLocation(point.x, point.y);
        guard(fleet, cambra);
        state().set(DEPLOYED, true);
    }

    /** The same budget travels with Avi in Pagasae and at the Wall. */
    static CampaignFleetAPI createEscorts(StarSystemAPI system, FleetMemberAPI raptor, Random random) {
        return PeregriniFleets.createAmbushFleet(system.getLocation(),
                TASK_FORCE_DP - raptor.getDeploymentPointsCost(), random);
    }

    static void joinEscorts(CampaignFleetAPI fleet, CampaignFleetAPI escorts) {
        // Transfer ships with their officers. Voss retains command and his Legion.
        escorts.inflateIfNeeded();
        for (FleetMemberAPI member : escorts.getFleetData().getMembersListCopy()) {
            escorts.getFleetData().removeFleetMember(member);
            member.setFlagship(false);
            fleet.getFleetData().addFleetMember(member);
            if (member.getCaptain() != null && member.getCaptain().getFleet() == escorts) {
                member.getCaptain().setFleet(fleet);
            }
        }
        fleet.getMemoryWithoutUpdate().set(ESCORTS, true);
        fleet.getFleetData().sort();
        fleet.forceSync();
    }

    /** Upgrade an older fleet once, preserving losses and never recreating a lost Nightraptor. */
    static void upgradeEscorts(CampaignFleetAPI fleet, boolean finale) {
        var local = fleet.getMemoryWithoutUpdate();
        if (local.getBoolean(ESCORTS) || TroyArrivalScript.isFleetBusyForMutation(fleet)
                || fleet.getStarSystem() == null || CountryHome.isPlayerNear(fleet, 5000f)) return;
        FleetMemberAPI raptor = AviEagle.find(fleet.getFleetData());
        if (raptor == null) {
            local.set(ESCORTS, true);
            return;
        }
        // Previous mobile task force had a 120 DP budget. The final armada got only Avi.
        var escorts = finale ? createEscorts(fleet.getStarSystem(), raptor, new Random())
                : PeregriniFleets.createAmbushFleet(fleet.getStarSystem().getLocation(),
                        TASK_FORCE_DP - 120f, new Random());
        if (escorts == null) return;
        joinEscorts(fleet, escorts);
        if (finale) HefArmadaYard.refreshWear(fleet);
        else removeWear(fleet);
    }

    private static void guard(CampaignFleetAPI fleet, SectorEntityToken cambra) {
        OdysseyStrandedFleetsScript.guardStation(fleet, cambra, "guarding Cambra Peregrini");
    }

    static boolean drawToFarSide(SectorEntityToken cambra) {
        CampaignFleetAPI fleet = find();
        if (fleet == null || TroyArrivalScript.isFleetBusyForMutation(fleet)) return false;
        guard(fleet, cambra);
        if (fleet.getOrbitFocus() != cambra) return false;
        fleet.setCircularOrbitAngle(Misc.normalizeAngle(fleet.getCircularOrbitAngle() + 180f));
        return true;
    }

    static void battle(CampaignFleetAPI winner, BattleAPI battle) {
        if (winner == null || !due() || battle == null || !battle.isPlayerInvolved()
                || !battle.isOnPlayerSide(winner) || battle.getNonPlayerSideSnapshot() == null) return;
        for (CampaignFleetAPI enemy : battle.getNonPlayerSideSnapshot()) {
            if (enemy.getMemoryWithoutUpdate().getBoolean(MARKER) && battle.wasFleetDefeated(enemy, winner)) {
                recoverCodes();
                return;
            }
        }
    }

    static void recoverCodes() {
        if (!due()) return;
        state().set(CODES, true);
        HefWarIntel.credit(HefWarIntel.Action.AVI);
        Global.getSector().getCampaignUI().addMessage(
                "Recovered Avi's shutdown codes for the Pagasae megashipyard.", Misc.getPositiveHighlightColor());
    }
}
