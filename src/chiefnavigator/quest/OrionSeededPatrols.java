package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.fleets.SeededFleetManager;
import com.fs.starfarer.api.impl.campaign.ids.FleetTypes;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.util.IntervalUtil;
import com.fs.starfarer.api.util.Misc;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import org.lwjgl.util.vector.Vector2f;

/**
 * Simple system patrols that exist only while the player is near, built on vanilla's
 * SeededFleetManager exactly as Knights of Ludd's ZeaFleetManager does: real fleets
 * inflate from saved seeds within 1 LY of the system, undamaged fleets despawn again
 * beyond 2 LY and come back identical from the same seed, damaged fleets stay until
 * killed, a killed fleet's seed is dropped, and seeds are topped back up to the
 * maximum on a timer. Added to the system itself with addScript, so it only runs
 * when that system advances.
 *
 * Changes from Zea: a fleet spawns at a planet or open point at least 5000 units
 * from the player when one exists, so arriving or a top-up while the player is in
 * the system never puts a patrol on top of them; and every spawned fleet has
 * abort-despawn cleared, because vanilla's far-away despawn is cancelled by it and
 * the manager would then lose track of a fleet that stays in the system.
 */
public final class OrionSeededPatrols extends SeededFleetManager {
    public enum Kind { STARVING, DRONES, LEAGUE, DWELLERS, GUARDS, FEEDING, HEGEMONY, FOXTROT, HEF_HAULER,
        PEREGRINI, HEF_COMMS }

    public static final String SEEDED_PATROL_MARKER = "$chief_navigator_seeded_patrol";
    static final String ALPHA_STARVING_KEY = "alpha_starving";
    static final String FEEDING_KEY = "anatolia_feeding";
    static final float INFLATE_RANGE_LY = 1f;
    static final float MIN_SPAWN_DISTANCE_FROM_PLAYER = 5000f;

    private final String key;
    private final Kind kind;
    private final int maxFleets;
    private final String assignmentText;
    private final IntervalUtil topUp;
    private final IntervalUtil refresh = new IntervalUtil(0.5f, 1f);

    public OrionSeededPatrols(StarSystemAPI system, String key, Kind kind,
            int maxFleets, String assignmentText, float minTopUpDays, float maxTopUpDays) {
        super(system, INFLATE_RANGE_LY);
        this.key = key;
        this.kind = kind;
        this.maxFleets = maxFleets;
        this.assignmentText = assignmentText;
        this.topUp = new IntervalUtil(minTopUpDays, maxTopUpDays);
        Random random = new Random();
        for (int i = 0; i < maxFleets; i++) addSeed(random.nextLong());
    }

    public String getKey() { return key; }

    /** Adds this manager to the system once; it then lives in the save with the system. */
    static void ensureInstalled(StarSystemAPI system, String key, Kind kind, int maxFleets,
            String assignmentText, float minTopUpDays, float maxTopUpDays) {
        if (system == null) return;
        for (EveryFrameScript script : system.getScripts()) {
            if (script instanceof OrionSeededPatrols
                    && key.equals(((OrionSeededPatrols) script).key)) return;
        }
        system.addScript(new OrionSeededPatrols(system, key, kind, maxFleets,
                assignmentText, minTopUpDays, maxTopUpDays));
    }

    /** True for any fleet made by one of these managers. */
    public static boolean isSeededPatrol(CampaignFleetAPI fleet) {
        return fleet != null && fleet.getMemoryWithoutUpdate().contains(SEEDED_PATROL_MARKER);
    }

    /** Vanilla's far-away despawn is cancelled by abort-despawn; seeded fleets must allow it. */
    static void allowSeededDespawn(CampaignFleetAPI fleet) {
        fleet.setAbortDespawn(false);
        fleet.setNoAutoDespawn(false);
    }

    @Override
    protected CampaignFleetAPI spawnFleet(long seed) {
        if (system == null) return null;
        Random random = new Random(seed);
        String id = "chief_navigator_" + key + "_" + Long.toHexString(seed);
        CampaignFleetAPI fleet;
        switch (kind) {
            case DRONES: fleet = MenelausTrial.createSeededDronePack(random, id); break;
            case GUARDS: fleet = MenelausTrial.createSeededGuardPatrol(random, id); break;
            case LEAGUE: fleet = OdysseyStrandedFleetsScript.createSeededLeagueExplorer(random, id); break;
            case DWELLERS: fleet = AviciDwellerPopulation.createSeededPatrol(random, id); break;
            case FEEDING: fleet = OdysseyPredatorScript.createSeededFeedingMass(random, id); break;
            case HEGEMONY: fleet = OdysseyStrandedFleetsScript.createSeededHegemonyPatrol(random, id); break;
            case FOXTROT: fleet = OdysseyStrandedFleetsScript.createSeededFoxtrotPatrol(random, id); break;
            case PEREGRINI: fleet = PeregriniPatrols.create(system, random, id); break;
            case HEF_COMMS: fleet = HefCommsRelays.create(system, random, id); break;
            // Retired: haulers now run on vanilla routes (HefHaulerRouteManager).
            case HEF_HAULER: return null;
            default: fleet = OdysseyPredatorScript.createSeededStarvingPatrol(random, id); break;
        }
        if (fleet == null || fleet.isEmpty()) return null;
        fleet.getMemoryWithoutUpdate().set(SEEDED_PATROL_MARKER, key);
        system.addEntity(fleet);
        Vector2f location = kind == Kind.DWELLERS
                ? AviciDwellerPopulation.seededSpawnLocation(system, random)
                : null;
        if (location == null) location = pickSpawnPoint(system, random);
        fleet.setLocation(location.x, location.y);
        switch (kind) {
            case STARVING: OdysseyPredatorScript.configureSeededStarvingPatrol(fleet); break;
            case GUARDS: MenelausTrial.configureSeededGuardPatrol(fleet); break;
            case LEAGUE: OdysseyStrandedFleetsScript.configureSeededLeagueExplorer(fleet); break;
            case DWELLERS: AviciDwellerPopulation.configureSeededPatrol(fleet, system); break;
            // Also places it beside its Ring or hollow-world target.
            case FEEDING: OdysseyPredatorScript.configureSeededFeedingMass(fleet, system, random); break;
            case HEGEMONY: OdysseyStrandedFleetsScript.configureSeededHegemonyPatrol(fleet); break;
            // Also gives it the GO_TO/ORBIT_AGGRESSIVE hold on Foxtrot Terminus.
            case FOXTROT: OdysseyStrandedFleetsScript.configureSeededFoxtrotPatrol(fleet); break;
            // Around Cambra Peregrini it also places the patrol and gives it its post.
            case PEREGRINI: PeregriniPatrols.configure(fleet, system, random); break;
            // Beside the comm relay it guards.
            case HEF_COMMS: HefCommsRelays.configure(fleet, system, random); break;
            default: break;
        }
        allowSeededDespawn(fleet);
        if (!fleet.getMemoryWithoutUpdate().contains(MemFlags.MEMORY_KEY_FLEET_TYPE)) {
            fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_FLEET_TYPE, FleetTypes.PATROL_SMALL);
        }
        if (fleet.getCurrentAssignment() == null) {
            fleet.addAssignment(FleetAssignment.PATROL_SYSTEM, system.getCenter(),
                    1000000f, assignmentText);
        }
        return fleet;
    }

    /**
     * A planet at least 5000 units from the player, or open space on the far side of the
     * system from the player when none is clear.
     */
    static Vector2f pickSpawnPoint(StarSystemAPI system, Random random) {
        List<SectorEntityToken> anchors = new ArrayList<SectorEntityToken>();
        for (PlanetAPI planet : system.getPlanets()) {
            if (!planet.isStar()) anchors.add(planet);
        }
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        boolean playerHere = player != null && player.getContainingLocation() == system;
        List<SectorEntityToken> clear = new ArrayList<SectorEntityToken>();
        for (SectorEntityToken anchor : anchors) {
            // Clear even after the spawn offset (radius + up to 800) points at the player.
            if (!playerHere || Misc.getDistance(anchor, player)
                    >= MIN_SPAWN_DISTANCE_FROM_PLAYER + anchor.getRadius() + 800f) clear.add(anchor);
        }
        if (!clear.isEmpty()) {
            SectorEntityToken anchor = clear.get(random.nextInt(clear.size()));
            return offset(anchor.getLocation(), random.nextFloat() * 360f,
                    anchor.getRadius() + 300f + random.nextFloat() * 500f);
        }
        Vector2f center = system.getCenter().getLocation();
        if (!playerHere) return offset(center, random.nextFloat() * 360f, 4000f + random.nextFloat() * 4000f);
        // Open space on the far side of the system from the player; the first candidate at
        // least 5000 away, else the farthest one tried.
        float away = Misc.getAngleInDegrees(player.getLocation(), center);
        Vector2f best = null;
        float bestDistance = -1f;
        for (int attempt = 0; attempt < 8; attempt++) {
            Vector2f point = offset(center, away + random.nextFloat() * 60f - 30f,
                    4000f + random.nextFloat() * 4000f);
            float distance = Misc.getDistance(point, player.getLocation());
            if (distance >= MIN_SPAWN_DISTANCE_FROM_PLAYER) return point;
            if (distance > bestDistance) {
                best = point;
                bestDistance = distance;
            }
        }
        return best;
    }

    static Vector2f offset(Vector2f from, float angleDegrees, float distance) {
        Vector2f direction = Misc.getUnitVectorAtDegreeAngle(angleDegrees);
        return new Vector2f(from.x + direction.x * distance, from.y + direction.y * distance);
    }

    @Override
    public void advance(float amount) {
        int limit = patrolLimit();
        if (fleets.size() > limit) trimPatrols(limit);
        super.advance(amount);
        if (Global.getSector() == null || Global.getSector().getClock() == null || limit == 0) return;
        float days = Global.getSector().getClock().convertToDays(amount);

        // The Foxtrot entrance is not an automatic Starving Threat encounter.
        if (ALPHA_STARVING_KEY.equals(key)) {
            for (SeededFleet seeded : fleets) {
                if (seeded.fleet == null || !seeded.fleet.isAlive()) continue;
                if (!OdysseyPredatorScript.protectAlphaStarvingArrival(seeded.fleet, system)) {
                    OdysseyPredatorScript.releaseTroyArrivalProtection(seeded.fleet);
                }
            }
        }
        // Dweller nav avoidance of the jump points and Kshaya lasts three days.
        if (kind == Kind.DWELLERS) {
            refresh.advance(days);
            if (refresh.intervalElapsed()) {
                for (SeededFleet seeded : fleets) {
                    if (seeded.fleet == null || !seeded.fleet.isAlive()
                            || TroyArrivalScript.isFleetBusyForMutation(seeded.fleet)) continue;
                    AviciDwellerPopulation.configureSeededPatrol(seeded.fleet, system);
                    allowSeededDespawn(seeded.fleet);
                }
            }
        }

        topUp.advance(days);
        if (topUp.intervalElapsed() && fleets.size() < limit) {
            Random random = new Random();
            for (int i = fleets.size(); i < limit; i++) addSeed(random.nextLong());
        }
    }

    // Read only sector flags here. These managers advance even far from the player.
    private int patrolLimit() {
        if (kind != Kind.HEGEMONY && kind != Kind.FOXTROT && kind != Kind.PEREGRINI
                && kind != Kind.HEF_COMMS || Global.getSector() == null) return maxFleets;
        var state = Global.getSector().getMemoryWithoutUpdate();
        if (state.getBoolean(HegemonyExpeditionQuest.DEFEATED)) return 0;
        if (kind == Kind.PEREGRINI && PeregriniPatrols.isOver()) return 0;
        boolean pagasae = HegemonyExpeditionSites.PAGASAE_PATROL_KEY.equals(key)
                || HefCommsRelays.PAGASAE_PATROL_KEY.equals(key) || PeregriniPatrols.PAGASAE_KEY.equals(key);
        if (!state.getBoolean(pagasae ? HegemonyExpeditionQuest.TFP_DEFEATED : HefStations.PALATINE_LOST)) {
            return maxFleets;
        }
        return kind == Kind.HEGEMONY ? 1 : 0;
    }

    private void trimPatrols(int limit) {
        // Remove dormant seeds first. A fleet in combat or an interaction waits for a safe pass.
        for (Iterator<SeededFleet> it = fleets.iterator(); fleets.size() > limit && it.hasNext();) {
            if (it.next().fleet == null) it.remove();
        }
        for (Iterator<SeededFleet> it = fleets.iterator(); fleets.size() > limit && it.hasNext();) {
            CampaignFleetAPI fleet = it.next().fleet;
            if (TroyArrivalScript.isFleetBusyForMutation(fleet)) continue;
            it.remove();
            fleet.removeEventListener(this);
            fleet.clearAssignments();
            fleet.addAssignment(FleetAssignment.GO_TO_LOCATION_AND_DESPAWN, system.getCenter(), 5f, "withdrawing");
        }
    }

    /** Never retire: like Zea, the seed list refills after every fleet is killed. */
    @Override
    public boolean isDone() {
        return false;
    }
}
