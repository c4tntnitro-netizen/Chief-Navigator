package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.fleets.BaseRouteFleetManager;
import com.fs.starfarer.api.impl.campaign.fleets.FleetFactoryV3;
import com.fs.starfarer.api.impl.campaign.fleets.FleetParamsV3;
import com.fs.starfarer.api.impl.campaign.fleets.RouteLocationCalculator;
import com.fs.starfarer.api.impl.campaign.fleets.RouteManager;
import com.fs.starfarer.api.impl.campaign.fleets.RouteManager.RouteData;
import com.fs.starfarer.api.impl.campaign.fleets.RouteManager.RouteSegment;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.FleetTypes;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.procgen.themes.RouteFleetAssignmentAI;
import com.fs.starfarer.api.util.Misc;
import java.util.List;
import java.util.Random;

/**
 * Hegemony Expeditionary Fleet haulers on vanilla's route system, built like vanilla's
 * RuinsFleetRouteManager: each route is one run from a supply depot to the forward base
 * and back, simulated by RouteManager while the player is far away and spawned as a
 * real fleet within vanilla's spawn range. A real fleet follows its route through
 * vanilla's RouteFleetAssignmentAI and despawns at its depot when the run ends; the
 * manager then adds a new route. A hauler killed in battle drops its route the same way.
 *
 * Added to Alpha Odyssey once with system.addScript, as vanilla adds its ruins managers.
 */
public final class HefHaulerRouteManager extends BaseRouteFleetManager {
    static final String ROUTE_SOURCE = "chief_navigator_hef_haulers";
    private static final int MAX_HAULERS = 4;

    private final StarSystemAPI system;

    public HefHaulerRouteManager(StarSystemAPI system) {
        super(2f, 6f);
        this.system = system;
    }

    /** Adds this manager to Alpha Odyssey once; it then lives in the save with the system. */
    static void ensureInstalled(StarSystemAPI alpha) {
        if (alpha == null) return;
        for (EveryFrameScript script : alpha.getScripts()) {
            if (script instanceof HefHaulerRouteManager) return;
        }
        alpha.addScript(new HefHaulerRouteManager(alpha));
    }

    @Override
    protected String getRouteSourceId() {
        return ROUTE_SOURCE;
    }

    @Override
    protected int getMaxFleets() {
        if (Global.getSector().getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionQuest.DEFEATED)) return 0;
        if (Global.getSector().getMemoryWithoutUpdate().getBoolean(HefStations.PALATINE_LOST)) return 0;
        return HegemonyExpeditionSites.findDepots(system).isEmpty() ? 0 : MAX_HAULERS;
    }

    @Override
    protected void addRouteFleetIfPossible() {
        addRun(ROUTE_SOURCE, system, this);
    }

    /**
     * Adds one run from a random supply depot to the forward base and back. Shared with the
     * Task Force Peregrinus Q-ship convoys (HefQShipRouteManager), which run the same routes.
     */
    static RouteData addRun(String source, StarSystemAPI system, RouteManager.RouteFleetSpawner spawner) {
        List<SectorEntityToken> depots = HegemonyExpeditionSites.findDepots(system);
        SectorEntityToken base = OdysseyExpanseSystem.findHegemonyFobBattlestation(system);
        if (depots.isEmpty() || base == null) return null;

        Random random = new Random();
        SectorEntityToken depot = depots.get(random.nextInt(depots.size()));
        RouteData route = RouteManager.getInstance().addRoute(
                source, null, random.nextLong(), null, spawner);

        float haulDays = 2f + Misc.getDistance(depot, base) / 1500f;
        route.addSegment(new RouteSegment(1f + random.nextFloat() * 2f, depot));
        route.addSegment(new RouteSegment(haulDays, depot, base));
        route.addSegment(new RouteSegment(1f + random.nextFloat(), base));
        route.addSegment(new RouteSegment(haulDays, base, depot));
        route.addSegment(new RouteSegment(1f, depot));
        return route;
    }

    @Override
    public CampaignFleetAPI spawnFleet(RouteData route) {
        CampaignFleetAPI fleet = createHaulerFleet(route, system);
        if (fleet == null) return null;
        // As in vanilla RuinsFleetRouteManager, the assignment AI adds the fleet to
        // its system and places it along the route.
        fleet.addScript(new HaulerAssignmentAI(fleet, route));
        return fleet;
    }

    static float escortPoints(Random random) {
        return 60f + 5f * random.nextInt(5);
    }

    /**
     * A salvage tug, freighters and a heavy escort from vanilla's fleet factory, before its
     * assignment AI. The Q-ship convoys start from this same fleet so they look alike.
     */
    static CampaignFleetAPI createHaulerFleet(RouteData route, StarSystemAPI system) {
        MemoryAPI state = Global.getSector().getMemoryWithoutUpdate();
        if (state.getBoolean(HegemonyExpeditionQuest.DEFEATED)) return null;
        Random random = route.getRandom();
        FleetParamsV3 params = new FleetParamsV3(system.getLocation(), Factions.HEGEMONY,
                null, FleetTypes.TRADE_SMALL,
                escortPoints(random),          // combat
                6f + 3f * random.nextInt(2),   // freighter
                0f, 0f, 0f,
                2f + 2f * random.nextInt(2),   // utility
                -0.5f);
        params.random = random;
        params.ignoreMarketFleetSizeMult = true;
        params.timestamp = route.getTimestamp();
        CampaignFleetAPI fleet = FleetFactoryV3.createFleet(params);
        if (fleet == null || fleet.isEmpty()) return null;

        fleet.setFaction(HegemonyExpeditionFaction.ID, true);
        fleet.setName("Expeditionary Hauler");
        fleet.setNoFactionInName(true);
        fleet.setTransponderOn(true);
        fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_TRADE_FLEET, true);
        fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_NO_JUMP, true);
        Misc.setFlagWithReason(fleet.getMemoryWithoutUpdate(),
                MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE, ROUTE_SOURCE, true, -1f);
        HegemonyExpeditionQuest.applyStandDown(fleet);
        // Both route managers must apply the same rule, including vanilla Atlas rolls.
        return HefQShipRouteManager.prepareHauler(fleet, route) ? fleet : null;
    }

    @Override
    public boolean shouldCancelRouteAfterDelayCheck(RouteData route) {
        return false;
    }

    @Override
    public boolean shouldRepeat(RouteData route) {
        return false;
    }

    @Override
    public void reportAboutToBeDespawnedByRouteManager(RouteData route) {
    }

    /**
     * Vanilla RouteFleetAssignmentAI with hauler wording, and passive orbits at the
     * depot and base (vanilla's local orbit is ORBIT_AGGRESSIVE).
     */
    public static final class HaulerAssignmentAI extends RouteFleetAssignmentAI {
        public HaulerAssignmentAI(CampaignFleetAPI fleet, RouteData route) {
            super(fleet, route);
        }

        private static boolean isBase(SectorEntityToken entity) {
            return entity != null
                    && OdysseyExpanseSystem.HEGEMONY_FOB_ID.equals(entity.getId());
        }

        @Override
        protected String getTravelActionText(RouteSegment segment) {
            return isBase(segment.to)
                    ? "hauling ore and salvage to the forward base"
                    : "returning to the supply depot";
        }

        @Override
        protected String getInSystemActionText(RouteSegment segment) {
            if (isBase(segment.from)) return "unloading at the forward base";
            List<RouteSegment> segments = route.getSegments();
            if (!segments.isEmpty() && segments.get(segments.size() - 1) == segment) {
                return "standing down at the supply depot";
            }
            return "loading ore and salvage";
        }

        @Override
        protected void addLocalAssignment(RouteSegment current, boolean justSpawned) {
            if (current.from == null || current.to != null) {
                super.addLocalAssignment(current, justSpawned);
                return;
            }
            if (justSpawned) {
                RouteLocationCalculator.setLocation(fleet, current.getProgress(),
                        current.from, current.getDestination());
            }
            fleet.addAssignment(FleetAssignment.ORBIT_PASSIVE, current.from,
                    current.daysMax - current.elapsed, getInSystemActionText(current),
                    goNextScript(current));
        }
    }
}
