package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.Script;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import java.util.ArrayList;
import java.util.List;

/**
 * What the Hegemony Expeditionary Fleet builds once it arrives: supply depots
 * beside three Alpha Odyssey worlds with haulers on vanilla's route system
 * running between each depot and the forward base, and the Pagasae shipyard and cryosleeper, which
 * it mans. Cambra Peregrini, Task Force Peregrinus's base, is a battlestation beside the
 * manned shipyard. The depots and Cambra Peregrini have station defenders (HefSiteDefense)
 * for Kleon's quest.
 *
 * Called from OdysseyStrandedFleetsScript.maintainHegemonyInfrastructure about
 * once a campaign day after the HEF arrive.
 */
public final class HegemonyExpeditionSites {
    /** Entity memory: "depot", "shipyard", "cambra" or "cryosleeper" (rules.csv reads it). */
    public static final String SITE_KEY = "$chiefNavigatorHefSite";
    /** Entity memory: true once the HEF run the site. */
    public static final String MANNED_KEY = "$chiefNavigatorHefManned";

    /** Key of the retired seeded hauler manager. */
    static final String LEGACY_HAULER_KEY = "alpha_hef_haulers";
    private static final String SEEDED_HAULERS_RETIRED = "$chief_navigator_hef_seeded_haulers_retired_v1";
    static final String PAGASAE_PATROL_KEY = "pagasae_hegemony";
    private static final int PAGASAE_PATROL_COUNT = 2;

    private static final String DEPOT_PREFIX = "chief_navigator_hef_depot_";
    private static final String DEPOT_NAME = "Expeditionary Supply Depot";
    private static final String[] DEPOT_WORLDS = {"ossa", "pelion", "aulis"};
    private static final String DEPOTS_BUILT = "$chief_navigator_hef_depots_built_v1";
    static final int DEPOT_COUNT = DEPOT_WORLDS.length;
    private static final String PAGASAE_MANNED = "$chief_navigator_hef_pagasae_manned_v1";
    static final String SHIPYARD_NAME = "Pagasae Shipyard";
    /** Vanilla's low-tech battlestation, dimmed like the shipyard (custom_entities.json). */
    static final String CAMBRA_TYPE = "chief_navigator_cambra_battlestation";
    /** Up and to the right of the shipyard, whose art reaches about 390 units. */
    static final float CAMBRA_ANGLE = 35f;
    static final float CAMBRA_DISTANCE = 510f;
    /** So slow that it holds that spot beside the upright shipyard. */
    static final float CAMBRA_ORBIT_DAYS = 1000000f;

    private HegemonyExpeditionSites() { }

    static void maintain(StarSystemAPI alpha) {
        if (alpha == null) return;
        MemoryAPI sector = Global.getSector().getMemoryWithoutUpdate();
        if (!sector.getBoolean(DEPOTS_BUILT)) {
            buildDepots(alpha);
            sector.set(DEPOTS_BUILT, true);
        }
        // A beaten depot whose dialog was interrupted before its removal.
        for (SectorEntityToken depot : findDepots(alpha)) {
            if (depot.getMemoryWithoutUpdate().getBoolean(HefSiteDefense.DEFEATED)
                    && Global.getSector().getCampaignUI().getCurrentInteractionDialog() == null) {
                HefSiteDefense.removeBeatenDepot(depot);
            }
        }
        if (!sector.getBoolean(SEEDED_HAULERS_RETIRED) && retireSeededHaulers(alpha)) {
            sector.set(SEEDED_HAULERS_RETIRED, true);
        }
        // Vanilla route system: haulers are simulated far away and spawn within range.
        HefHaulerRouteManager.ensureInstalled(alpha);
        // Task Force Peregrinus Q-ship convoys run the same routes, disguised as haulers.
        HefQShipRouteManager.ensureInstalled(alpha);
        PeregriniPatrols.installInAlpha(alpha);
        // Comm relays with their guard fleets, where the HEF's encrypted traffic is sampled.
        HefCommsRelays.maintain(alpha);

        StarSystemAPI pagasae = OdysseyExpanseSystem.findSystemById(
                OdysseyExpanseSystem.PAGASAE_ID);
        if (pagasae == null) return;
        if (!sector.getBoolean(PAGASAE_MANNED)) {
            manShipyard(pagasae);
            sector.set(PAGASAE_MANNED, true);
        }
        ensureCambra();
        HefCommsRelays.maintainPagasae(pagasae);
        OrionSeededPatrols.ensureInstalled(pagasae, PAGASAE_PATROL_KEY,
                OrionSeededPatrols.Kind.HEGEMONY, PAGASAE_PATROL_COUNT,
                "guarding the expedition's shipyard", 10f, 20f);
        PeregriniPatrols.installInPagasae(pagasae);
    }

    static boolean areDepotsBuilt() {
        return Global.getSector() != null
                && Global.getSector().getMemoryWithoutUpdate().getBoolean(DEPOTS_BUILT);
    }

    /**
     * Puts Cambra Peregrini beside the shipyard once the HEF have manned Pagasae. It is
     * placed relative to the shipyard, so it stays off to the same side as the two orbit Pelias.
     *
     * In saves where the shipyard itself was Cambra Peregrini, the battlestation takes over
     * its damaged defenders or its defeat, and the shipyard gets its own name back.
     */
    static void ensureCambra() {
        if (!Global.getSector().getMemoryWithoutUpdate().getBoolean(PAGASAE_MANNED)) return;
        StarSystemAPI pagasae = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.PAGASAE_ID);
        if (pagasae == null) return;
        // Also reconcile saves where Cambra fell before the cryosleeper returned to dormancy.
        setCryosleeperActive(!HefSiteDefense.isCambraDestroyed());
        if (pagasae.getEntityById(HefSiteDefense.CAMBRA_ID) != null) return;
        SectorEntityToken shipyard = pagasae.getEntityById(OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID);
        if (shipyard == null || shipyard.getOrbitFocus() == null) return;
        PagasaeAssemblyYard.ensure(); // sets the shipyard's final orbit

        MemoryAPI yard = shipyard.getMemoryWithoutUpdate();
        boolean beaten = yard.getBoolean(HefSiteDefense.DEFEATED);
        SectorEntityToken cambra = pagasae.addCustomEntity(HefSiteDefense.CAMBRA_ID,
                HefSiteDefense.CAMBRA_NAME, CAMBRA_TYPE, PeregriniFleets.TEMPLATE_FACTION);
        // Upright like the shipyard: a plain orbit leaves its facing alone.
        cambra.setCircularOrbit(shipyard, CAMBRA_ANGLE, CAMBRA_DISTANCE, CAMBRA_ORBIT_DAYS);
        MemoryAPI memory = cambra.getMemoryWithoutUpdate();
        memory.set(SITE_KEY, "cambra");
        memory.set(MANNED_KEY, true);
        if (beaten) {
            HefSiteDefense.abandonCambra(cambra);
        } else if (yard.contains(HefSiteDefense.DEFENDERS) && yard.getExpire(HefSiteDefense.DEFENDERS) > 0f) {
            memory.set(HefSiteDefense.DEFENDERS, yard.get(HefSiteDefense.DEFENDERS),
                    yard.getExpire(HefSiteDefense.DEFENDERS));
        }
        yard.unset(HefSiteDefense.DEFENDERS);
        shipyard.setName(SHIPYARD_NAME);
    }

    /** True for the depots, shipyard, Cambra Peregrini and cryosleeper (routed to rules.csv). */
    public static boolean isSite(SectorEntityToken entity) {
        return entity != null && entity.getMemoryWithoutUpdate().contains(SITE_KEY);
    }

    private static void buildDepots(StarSystemAPI alpha) {
        for (String world : DEPOT_WORLDS) {
            SectorEntityToken planet = alpha.getEntityById(
                    OdysseyExpanseSystem.SYSTEM_ID + "_world_" + world);
            if (planet == null || alpha.getEntityById(DEPOT_PREFIX + world) != null) continue;
            SectorEntityToken depot = alpha.addCustomEntity(DEPOT_PREFIX + world,
                    DEPOT_NAME, "makeshift_station", HegemonyExpeditionFaction.ID);
            depot.setCircularOrbitPointingDown(planet, 45f,
                    planet.getRadius() + 260f, 30f);
            depot.getMemoryWithoutUpdate().set(SITE_KEY, "depot");
            depot.getMemoryWithoutUpdate().set(MANNED_KEY, true);
        }
    }

    static List<SectorEntityToken> findDepots(StarSystemAPI alpha) {
        List<SectorEntityToken> depots = new ArrayList<SectorEntityToken>();
        for (String world : DEPOT_WORLDS) {
            SectorEntityToken depot = alpha.getEntityById(DEPOT_PREFIX + world);
            if (depot != null) depots.add(depot);
        }
        return depots;
    }

    private static void manShipyard(StarSystemAPI pagasae) {
        SectorEntityToken shipyard = pagasae.getEntityById(
                OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID);
        if (shipyard != null) {
            shipyard.setFaction(HegemonyExpeditionFaction.ID);
            shipyard.getMemoryWithoutUpdate().set(MANNED_KEY, true);
        }
    }

    /** The ship and its passengers survive the loss of their HEF station. */
    static void setCryosleeperActive(boolean active) {
        SectorEntityToken sleeper = HefSiteDefense.findInPagasae(OdysseyExpanseSystem.PAGASAE_CRYOSLEEPER_ID);
        if (sleeper == null || sleeper.getMemoryWithoutUpdate().getBoolean(MANNED_KEY) == active) return;
        sleeper.setFaction(active ? HegemonyExpeditionFaction.ID : Factions.DERELICT);
        sleeper.getMemoryWithoutUpdate().set(MANNED_KEY, active);
    }

    /** Marks the derelict Pagasae installations at world generation. */
    static void markPagasaeSite(SectorEntityToken entity, String site) {
        if (entity == null) return;
        entity.getMemoryWithoutUpdate().set(SITE_KEY, site);
        if (!entity.getMemoryWithoutUpdate().contains(MANNED_KEY)) {
            entity.getMemoryWithoutUpdate().set(MANNED_KEY, false);
        }
    }

    /**
     * Retired: haulers now run on vanilla's route system (HefHaulerRouteManager). Kept so
     * a save made with the earlier seeded haulers still loads; it does nothing.
     */
    public static final class NextHaul implements Script {
        private final CampaignFleetAPI fleet;

        public NextHaul(CampaignFleetAPI fleet) {
            this.fleet = fleet;
        }

        @Override
        public void run() {
        }
    }

    /**
     * Removes the earlier seeded hauler manager and its fleets once; a fleet in a battle
     * or dialog waits for a later pass.
     */
    private static boolean retireSeededHaulers(StarSystemAPI alpha) {
        for (EveryFrameScript script : new ArrayList<EveryFrameScript>(alpha.getScripts())) {
            if (script instanceof OrionSeededPatrols
                    && LEGACY_HAULER_KEY.equals(((OrionSeededPatrols) script).getKey())) {
                alpha.removeScript(script);
            }
        }
        boolean done = true;
        for (CampaignFleetAPI fleet : new ArrayList<CampaignFleetAPI>(alpha.getFleets())) {
            Object key = fleet.getMemoryWithoutUpdate().get(OrionSeededPatrols.SEEDED_PATROL_MARKER);
            if (!LEGACY_HAULER_KEY.equals(key)) continue;
            if (TroyArrivalScript.isFleetBusyForMutation(fleet)) {
                done = false;
                continue;
            }
            OdysseyPredatorScript.retireFleet(fleet);
        }
        return done;
    }
}
