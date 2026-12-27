package chiefnavigator.quest;

import chiefnavigator.config.ChiefNavigatorSettings;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.FleetDataAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.characters.MutableCharacterStatsAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.SubmarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.ids.Submarkets;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.util.Misc;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.lwjgl.util.vector.Vector2f;

/**
 * The HEF's hold on Waypoint Troy while hostilities last (December 6, 2026).
 *
 * Once the HEF is hostile (vanilla Hostile, not stood down, not destroyed), the next time
 * the player is outside Waypoint Troy the HEF plants:
 *  - a Task Force Peregrinus ambush fleet lying in wait at the Troy Terminus, twice the
 *    Troy DP limit (the same size as the Peregrinus hunting ambush), and
 *  - a vanilla warning beacon beside the Troy Expedition Anchorage, with the anchorage
 *    booby-trapped and its storage locked.
 * Interacting with the anchorage before the beacon springs the trap once: every ship loses
 * TRAP_CR_LOSS combat readiness. Reading the beacon first disarms it. With Isa in the
 * officer roster the first retrieval is free. Every paid retrieval doubles the next
 * price, starting at 1 SP. The beacon always offers the five highest-DP stored ships.
 *
 * When hostilities cease the ambush withdraws through the Terminus, the beacon fades and
 * the storage unlocks. A later return to hostility plants a new siege.
 *
 * Driven by HegemonyExpeditionQuest.sync (the existing HEF upkeep and reputation events);
 * no script of its own.
 */
public final class TroyAnchorageSiege {
    // CN-059 is parked. Keep sync running to retire sieges in existing saves.
    static boolean enabled() { return false; }

    static boolean armed() {
        return enabled() && memory().getBoolean(TRAP_ARMED);
    }

    static final String PLANTED = "$chief_navigator_troy_siege_planted_v1";
    static final String TRAP_ARMED = "$chief_navigator_troy_trap_armed_v1";
    static final String ISA_RETRIEVED = "$chief_navigator_troy_isa_retrieved_v1";
    static final String PAID_RETRIEVALS = "$chief_navigator_troy_paid_retrievals_v1";
    static final String BEACON_ID = "chief_navigator_troy_warning_beacon";
    static final String BEACON_MARKER = "$chief_navigator_troy_warning_beacon";
    static final String AMBUSH_MARKER = "$chief_navigator_troy_ambush";
    /** OdysseyStrandedFleetsScript's arrival flag (read directly; see hasHegemonyArrived). */
    private static final String HEGEMONY_ARRIVED = "$chief_navigator_hegemony_odyssey_arrived";
    static final float TRAP_CR_LOSS = 0.2f;
    static final int ISA_SAMPLE = 5;
    private static final String TRAP_CR_ID = "chief_navigator_troy_anchorage_trap";
    private static final String TRAP_CR_LABEL = "Anchorage trap";
    private static final float BEACON_OFFSET_Y = 450f;
    private static final float AMBUSH_RADIUS = 600f;

    private TroyAnchorageSiege() { }

    private static MemoryAPI memory() {
        return Global.getSector().getMemoryWithoutUpdate();
    }

    /** Hostilities with the HEF are ongoing: vanilla Hostile, not stood down, not destroyed. */
    static boolean hostilities() {
        return enabled() && HegemonyExpeditionQuest.isHefHostile()
                && !HegemonyExpeditionQuest.isStoodDown()
                && !memory().getBoolean(HegemonyExpeditionQuest.DEFEATED)
                && !memory().getBoolean(HegemonyExpeditionQuest.DONE);
    }

    /** Called from HegemonyExpeditionQuest.sync. */
    static void sync() {
        if (Global.getSector() == null) return;
        boolean planted = memory().getBoolean(PLANTED);
        if (hostilities()) {
            if (!planted && memory().getBoolean(HEGEMONY_ARRIVED) && !isPlayerInTroy()) {
                plant();
            }
        } else if (planted || memory().getBoolean(TRAP_ARMED)) {
            cease();
        }
    }

    public static boolean isStorageLocked() {
        return Global.getSector() != null && memory().getBoolean(PLANTED) && hostilities();
    }

    static boolean isPlayerInTroy() {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        LocationAPI location = player == null ? null : player.getContainingLocation();
        return location instanceof StarSystemAPI
                && TroyArrivalScript.SYSTEM_ID.equals(((StarSystemAPI) location).getOptionalUniqueId());
    }

    public static boolean isBeacon(SectorEntityToken entity) {
        return enabled() && isSiegeBeacon(entity);
    }

    private static boolean isSiegeBeacon(SectorEntityToken entity) {
        return entity != null && BEACON_ID.equals(entity.getId())
                && entity.getMemoryWithoutUpdate().getBoolean(BEACON_MARKER);
    }

    // ----- Planting and withdrawal ---------------------------------------------------------

    private static void plant() {
        MemoryAPI memory = memory();
        // Latch first: a missing Troy or a factory failure is logged and never retried.
        memory.set(PLANTED, true);
        memory.set(TRAP_ARMED, true);
        memory.unset(ISA_RETRIEVED);
        memory.unset(PAID_RETRIEVALS);
        StarSystemAPI troy = TroyArrivalScript.findWaypointTroy();
        SectorEntityToken anchorage = TroyArrivalScript.findDepartureStation(troy);
        if (troy == null || anchorage == null) {
            Global.getLogger(TroyAnchorageSiege.class).warn(
                    "Waypoint Troy or its anchorage is missing; no HEF siege planted");
            return;
        }
        if (troy.getEntityById(BEACON_ID) == null) {
            SectorEntityToken beacon = troy.addCustomEntity(BEACON_ID, null,
                    Entities.WARNING_BEACON, Factions.NEUTRAL);
            beacon.getMemoryWithoutUpdate().set(BEACON_MARKER, true);
            beacon.addTag(Tags.BEACON_HIGH);
            beacon.setFixedLocation(anchorage.getLocation().x,
                    anchorage.getLocation().y + BEACON_OFFSET_Y);
            beacon.setDiscoverable(false);
            beacon.getDetectedRangeMod().modifyFlat(BEACON_ID, 20000f);
        }

        SectorEntityToken terminus = TroyArrivalScript.findOdysseyWormhole(troy);
        SectorEntityToken post = terminus != null ? terminus : anchorage;
        Random random = new Random();
        float targetDP = 2f * ChiefNavigatorSettings.getTroyFleetDPLimit();
        CampaignFleetAPI fleet;
        try {
            fleet = PeregriniFleets.createAmbushFleet(troy.getLocation(), targetDP, random);
        } catch (RuntimeException failure) {
            Global.getLogger(TroyAnchorageSiege.class).warn("Troy ambush fleet failed", failure);
            return;
        }
        if (fleet == null) return;
        troy.addEntity(fleet);
        Vector2f loc = Misc.getPointAtRadius(post.getLocation(), AMBUSH_RADIUS, random);
        fleet.setLocation(loc.x, loc.y);
        MemoryAPI fleetMemory = fleet.getMemoryWithoutUpdate();
        fleetMemory.set(AMBUSH_MARKER, true);
        fleetMemory.set(MemFlags.MEMORY_KEY_NO_JUMP, true);
        fleet.addAssignment(FleetAssignment.ORBIT_AGGRESSIVE, post, 1000000f,
                terminus != null ? "lying in wait at the Troy Terminus" : "lying in wait at the anchorage");
        Global.getLogger(TroyAnchorageSiege.class).info("HEF siege of Waypoint Troy planted: "
                + PeregriniFleets.getDeploymentPoints(fleet) + " of " + targetDP + " DP");
    }

    /** Hostilities ceased: the ambush withdraws, the beacon fades and the storage unlocks. */
    private static void cease() {
        StarSystemAPI troy = TroyArrivalScript.findWaypointTroy();
        if (troy != null) {
            SectorEntityToken terminus = TroyArrivalScript.findOdysseyWormhole(troy);
            SectorEntityToken exit = terminus != null ? terminus : TroyArrivalScript.findDepartureStation(troy);
            for (CampaignFleetAPI fleet : new ArrayList<CampaignFleetAPI>(troy.getFleets())) {
                if (fleet.isPlayerFleet() || fleet == Global.getSector().getPlayerFleet()
                        || !fleet.getMemoryWithoutUpdate().getBoolean(AMBUSH_MARKER) || fleet.isDespawning()) continue;
                // A fleet in a fight withdraws on a later pass.
                if (fleet.getBattle() != null) return;
                withdraw(fleet, exit);
            }
            SectorEntityToken beacon = troy.getEntityById(BEACON_ID);
            if (isSiegeBeacon(beacon)) Misc.fadeAndExpire(beacon);
        }
        MemoryAPI memory = memory();
        memory.unset(PLANTED);
        memory.unset(TRAP_ARMED);
        memory.unset(ISA_RETRIEVED);
        memory.unset(PAID_RETRIEVALS);
    }

    private static void withdraw(CampaignFleetAPI fleet, SectorEntityToken exit) {
        MemoryAPI fleetMemory = fleet.getMemoryWithoutUpdate();
        fleetMemory.unset(AMBUSH_MARKER);
        Misc.setFlagWithReason(fleetMemory, MemFlags.MEMORY_KEY_MAKE_HOSTILE,
                PeregriniFleets.FLAG_REASON, false, 0f);
        Misc.setFlagWithReason(fleetMemory, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE,
                PeregriniFleets.FLAG_REASON, false, 0f);
        HegemonyExpeditionQuest.applyStandDown(fleet);
        fleet.clearAssignments();
        if (exit != null) {
            fleet.addAssignment(FleetAssignment.GO_TO_LOCATION_AND_DESPAWN, exit, 30f, "withdrawing");
        } else {
            fleet.despawn(com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason.OTHER, null);
        }
    }

    // ----- Anchorage trap -----------------------------------------------------------------

    /**
     * The player opened the anchorage. While the trap is armed it goes off once: every ship
     * loses TRAP_CR_LOSS combat readiness. Returns true if it went off.
     */
    static boolean springTrap() {
        if (!isStorageLocked() || !memory().getBoolean(TRAP_ARMED)) return false;
        memory().unset(TRAP_ARMED);
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player == null) return true;
        for (FleetMemberAPI member : player.getFleetData().getMembersListCopy()) {
            if (member.isFighterWing()) continue;
            float loss = Math.min(member.getRepairTracker().getBaseCR(), TRAP_CR_LOSS);
            if (loss > 0f) member.getRepairTracker().applyCREvent(-loss, TRAP_CR_ID, TRAP_CR_LABEL);
        }
        return true;
    }

    /** Reading the beacon warns the fleet off the trap. */
    static void readBeacon() {
        if (Global.getSector() == null || !armed()) return;
        memory().unset(TRAP_ARMED);
        HefWarIntel.credit(HefWarIntel.Action.BEACON);
    }

    // ----- Isa's retrieval ----------------------------------------------------------------

    /** The anchorage's stored ships, or null. */
    static FleetDataAPI storedShips(LocationAPI troy) {
        if (!(troy instanceof StarSystemAPI)) return null;
        SectorEntityToken anchorage = TroyArrivalScript.findDepartureStation((StarSystemAPI) troy);
        MarketAPI market = anchorage == null ? null : anchorage.getMarket();
        SubmarketAPI storage = market == null ? null : market.getSubmarket(Submarkets.SUBMARKET_STORAGE);
        if (storage == null || storage.getCargo() == null) return null;
        return storage.getCargo().getMothballedShips();
    }

    /** The five highest-DP ships in the anchorage's storage, highest first. */
    static List<FleetMemberAPI> isaCandidates(LocationAPI troy) {
        List<FleetMemberAPI> result = new ArrayList<FleetMemberAPI>();
        FleetDataAPI stored = storedShips(troy);
        if (stored == null) return result;
        for (FleetMemberAPI member : stored.getMembersListCopy()) {
            if (!member.isFighterWing()) result.add(member);
        }
        Collections.sort(result, new Comparator<FleetMemberAPI>() {
            @Override
            public int compare(FleetMemberAPI a, FleetMemberAPI b) {
                return Float.compare(b.getDeploymentPointsCost(), a.getDeploymentPointsCost());
            }
        });
        return result.size() > ISA_SAMPLE ? new ArrayList<FleetMemberAPI>(result.subList(0, ISA_SAMPLE)) : result;
    }

    static boolean canIsaRetrieve(LocationAPI troy) {
        return isStorageLocked() && !memory().getBoolean(ISA_RETRIEVED)
                && FobIthacaContacts.getRosterIsa() != null && !isaCandidates(troy).isEmpty();
    }

    /** The first unaffordable power of two exceeds the maximum int SP balance. */
    static long paidCost() {
        return 1L << Math.min(31, Math.max(0, memory().getInt(PAID_RETRIEVALS)));
    }

    static long price(LocationAPI troy) {
        return canIsaRetrieve(troy) ? 0L : paidCost();
    }

    static boolean affordable(long price) {
        return price == 0 || (price > 0 && Global.getSector().getPlayerStats() != null
                && Global.getSector().getPlayerStats().getStoryPoints() >= price);
    }

    /** Revalidate the exact quote and member. A stale free choice must never spend SP. */
    static boolean retrieve(LocationAPI troy, FleetMemberAPI member, long quote, TextPanelAPI text) {
        if (member == null || !isStorageLocked() || !isPlayerInTroy()) return false;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player.getContainingLocation() != troy || !isaCandidates(troy).contains(member)
                || price(troy) != quote || !affordable(quote)) return false;
        FleetDataAPI stored = storedShips(troy);
        FleetDataAPI active = player.getFleetData();
        if (stored == null || active == null || active.getMembersListCopy().contains(member)) return false;
        stored.removeFleetMember(member);
        active.addFleetMember(member);
        active.syncIfNeeded();
        if (quote == 0) {
            memory().set(ISA_RETRIEVED, true);
        } else {
            MutableCharacterStatsAPI stats = Global.getSector().getPlayerStats();
            stats.spendStoryPoints((int) quote, true, text, false, 0f, "Retrieved a ship from the Troy Expedition Anchorage");
            memory().set(PAID_RETRIEVALS, memory().getInt(PAID_RETRIEVALS) + 1);
        }
        return true;
    }
}
