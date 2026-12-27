package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignClockAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.ai.FleetAssignmentDataAPI;
import com.fs.starfarer.api.impl.campaign.fleets.SeededFleetManager;
import com.fs.starfarer.api.util.IntervalUtil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Starving Threat detachments that take up a guard post outside one of Ithaca's north,
 * east or south bastions. Built on vanilla SeededFleetManager like the other Orion Knot
 * patrols: each guarded bastion is a saved seed, and its fleet only exists while the
 * player is within 1 LY of Lacedaemon. A seed stays until its guard is killed, so a
 * guarded bastion is still guarded on the next visit.
 *
 * New guards are scheduled 1-40 days apart, starting from the player's first arrival in
 * Lacedaemon, at most one per bastion, and not while Labor V is active. A guard holds
 * 1200 units outside its bastion using the same hold as Labor V's siege lanes, so it
 * never attacks the bastion; IthacaBastionAutoresolver keeps any bastion battle safe.
 */
public final class LacedaemonBastionGuards extends SeededFleetManager {
    public static final String GUARD_MARKER = "$chief_navigator_lacedaemon_guard";
    static final String POST_PREFIX = "chief_navigator_lacedaemon_guard_post_";
    static final String POST_MARKER = "$chief_navigator_lacedaemon_guard_post";
    static final float MIN_DAYS = 1f;
    static final float MAX_DAYS = 40f;
    static final float POST_STANDOFF = 1200f;
    private static final float APPROACH_DISTANCE = 6000f;

    private final Map<Long, String> seedSections = new HashMap<Long, String>();
    // The siege contact block lasts two days; re-apply it a few times a day.
    private final IntervalUtil rehold = new IntervalUtil(0.2f, 0.3f);
    private boolean scheduled;
    private long scheduledAt;
    private float delayDays;

    public LacedaemonBastionGuards(StarSystemAPI system) {
        super(system, OrionSeededPatrols.INFLATE_RANGE_LY);
    }

    static void ensureInstalled(StarSystemAPI system) {
        if (system == null) return;
        for (EveryFrameScript script : system.getScripts()) {
            if (script instanceof LacedaemonBastionGuards) return;
        }
        system.addScript(new LacedaemonBastionGuards(system));
    }

    /** Bastion section ids that currently have a guard seed. */
    Set<String> guardedSections() {
        Set<String> result = new HashSet<String>();
        for (SeededFleet seeded : fleets) {
            String section = seedSections.get(seeded.seed);
            if (section != null) result.add(section);
        }
        return result;
    }

    private SectorEntityToken center() {
        if (system == null) return null;
        SectorEntityToken center = system.getEntityById(IthacaSectionEncounter.FOB_ENTITY_ID);
        return OdysseyExpanseSystem.isFobIthaca(center) ? center : null;
    }

    private static IthacaSectionEncounter.Section section(String id) {
        for (IthacaSectionEncounter.Section section : IthacaSectionEncounter.Section.values()) {
            if (section.id.equals(id)) return section;
        }
        return null;
    }

    private static boolean bastionAlive(SectorEntityToken center, IthacaSectionEncounter.Section section) {
        CampaignFleetAPI station = IthacaSectionEncounter.getStation(center, section);
        return station != null && !station.isEmpty()
                && !IthacaSectionEncounter.isDisabled(center, section);
    }

    @Override
    protected CampaignFleetAPI spawnFleet(long seed) {
        SectorEntityToken center = center();
        IthacaSectionEncounter.Section section = section(seedSections.get(seed));
        if (center == null || section == null || !bastionAlive(center, section)) return null;
        CampaignFleetAPI station = IthacaSectionEncounter.getStation(center, section);
        SectorEntityToken post = ensurePost(center, station, section);
        if (post == null) return null;

        Random random = new Random(seed);
        String id = "chief_navigator_lacedaemon_guard_" + section.id + "_" + Long.toHexString(seed);
        CampaignFleetAPI fleet = OdysseyPredatorScript.createBastionGuardFleet(random, id);
        if (fleet == null || fleet.isEmpty()) return null;
        fleet.getMemoryWithoutUpdate().set(GUARD_MARKER, section.id);
        system.addEntity(fleet);
        // Already at its post on approach; if the player is here, arrive from outside.
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        boolean playerHere = player != null && player.getContainingLocation() == system;
        float dx = station.getLocation().x - center.getLocation().x;
        float dy = station.getLocation().y - center.getLocation().y;
        float length = Math.max(1f, (float) Math.sqrt(dx * dx + dy * dy));
        float out = playerHere ? APPROACH_DISTANCE : 0f;
        fleet.setLocation(post.getLocation().x + dx / length * out,
                post.getLocation().y + dy / length * out);
        OdysseyPredatorScript.configureSeededStarvingPatrol(fleet);
        OrionSeededPatrols.allowSeededDespawn(fleet);
        hold(fleet, station, post, section);
        return fleet;
    }

    private SectorEntityToken ensurePost(SectorEntityToken center, CampaignFleetAPI station,
            IthacaSectionEncounter.Section section) {
        String id = POST_PREFIX + section.id;
        SectorEntityToken post = system.getEntityById(id);
        if (post == null) {
            post = system.createToken(station.getLocation().x, station.getLocation().y);
            post.setId(id);
            post.setName(section.displayName + " guard post");
            post.getMemoryWithoutUpdate().set(POST_MARKER, true);
            system.addEntity(post);
        } else if (!post.getMemoryWithoutUpdate().getBoolean(POST_MARKER)) {
            return null;
        }
        float dx = station.getLocation().x - center.getLocation().x;
        float dy = station.getLocation().y - center.getLocation().y;
        float length = Math.max(1f, (float) Math.sqrt(dx * dx + dy * dy));
        post.setFixedLocation(station.getLocation().x + dx / length * POST_STANDOFF,
                station.getLocation().y + dy / length * POST_STANDOFF);
        return post;
    }

    private void hold(CampaignFleetAPI fleet, CampaignFleetAPI station, SectorEntityToken post,
            IthacaSectionEncounter.Section section) {
        if (TroyArrivalScript.isFleetBusyForMutation(fleet)) return;
        FleetAssignmentDataAPI current = fleet.getCurrentAssignment();
        boolean onPost = current != null && current.getTarget() == post
                && (current.getAssignment() == FleetAssignment.GO_TO_LOCATION
                    || current.getAssignment() == FleetAssignment.DEFEND_LOCATION);
        if (!onPost) {
            fleet.clearAssignments();
            fleet.addAssignment(FleetAssignment.GO_TO_LOCATION, post, 1000f,
                    "closing on " + section.displayName);
            fleet.addAssignment(FleetAssignment.DEFEND_LOCATION, post, 1000000f,
                    "guarding " + section.displayName);
        }
        OdysseyPredatorScript.blockFinalLaborSiegeContacts(fleet, system, station, post);
    }

    @Override
    public void advance(float amount) {
        // Drop sections whose guard died (vanilla removes the seed) or whose bastion fell.
        SectorEntityToken center = center();
        Set<Long> live = new HashSet<Long>();
        for (SeededFleet seeded : new ArrayList<SeededFleet>(fleets)) {
            IthacaSectionEncounter.Section section = section(seedSections.get(seeded.seed));
            if (center != null && (section == null || !bastionAlive(center, section))
                    && seeded.fleet == null) {
                fleets.remove(seeded);
                continue;
            }
            live.add(seeded.seed);
        }
        seedSections.keySet().retainAll(live);

        super.advance(amount);

        float days = Global.getSector().getClock() == null ? 0f
                : Global.getSector().getClock().convertToDays(amount);
        rehold.advance(days);
        if (center != null && rehold.intervalElapsed()) {
            for (SeededFleet seeded : fleets) {
                IthacaSectionEncounter.Section section = section(seedSections.get(seeded.seed));
                if (seeded.fleet == null || section == null || !seeded.fleet.isAlive()) continue;
                CampaignFleetAPI station = IthacaSectionEncounter.getStation(center, section);
                SectorEntityToken post = system.getEntityById(POST_PREFIX + section.id);
                if (station != null && post != null) hold(seeded.fleet, station, post, section);
            }
        }
        advanceSchedule(center);
    }

    private void advanceSchedule(SectorEntityToken center) {
        if (center == null || Global.getSector() == null) return;
        CampaignClockAPI clock = Global.getSector().getClock();
        if (clock == null || !system.isEnteredByPlayer()) return;
        if (!scheduled) {
            schedule(clock);
            return;
        }
        if (MenelausTrial.isFinalLaborActive()) return;
        if (clock.getElapsedDaysSince(scheduledAt) < delayDays) return;

        Set<String> guarded = guardedSections();
        List<IthacaSectionEncounter.Section> open = new ArrayList<IthacaSectionEncounter.Section>();
        for (IthacaSectionEncounter.Section section : IthacaSectionEncounter.Section.values()) {
            if (!guarded.contains(section.id) && bastionAlive(center, section)) open.add(section);
        }
        if (!open.isEmpty()) {
            Random random = new Random();
            long seed = random.nextLong();
            seedSections.put(seed, open.get(random.nextInt(open.size())).id);
            addSeed(seed);
        }
        schedule(clock);
    }

    private void schedule(CampaignClockAPI clock) {
        scheduled = true;
        scheduledAt = clock.getTimestamp();
        delayDays = MIN_DAYS + (float) Math.random() * (MAX_DAYS - MIN_DAYS);
    }

    @Override
    public boolean isDone() {
        return false;
    }
}
