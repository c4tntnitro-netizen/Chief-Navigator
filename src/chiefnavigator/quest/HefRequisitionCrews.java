package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.fleets.FleetFactoryV3;
import com.fs.starfarer.api.impl.campaign.fleets.FleetParamsV3;
import com.fs.starfarer.api.impl.campaign.fleets.SeededFleetManager;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.FleetTypes;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.util.IntervalUtil;
import com.fs.starfarer.api.util.Misc;
import java.lang.ref.WeakReference;
import java.util.Iterator;
import java.util.Random;
import org.lwjgl.util.vector.Vector2f;

/**
 * Salvage crews in Avici and Anatolia flee until intercepted. Elsewhere they use
 * the patrol hails while at peace and flee when the expedition is hostile.
 *
 * One vanilla SeededFleetManager per system, like OrionSeededPatrols: real fleets only
 * within 1 LY, undamaged fleets despawn beyond 2 LY, killed crews are replaced on a timer.
 * Installed once after the HEF arrives (from HegemonyExpeditionQuest.sync); after the HEF
 * stands down or is destroyed no new crews appear and each manager winds down.
 */
public final class HefRequisitionCrews extends SeededFleetManager {
    public static final String MARKER = "$chief_navigator_hef_requisition";
    public static final String BEG = "$chief_navigator_hef_requisition_beg";
    public static final String PAID = "$chief_navigator_hef_requisition_paid";
    /** A begging crew that has attacked the player. */
    static final String TURNED = "$chief_navigator_hef_requisition_turned";
    public static final String AMOUNT = "$chief_navigator_hef_requisition_amount";
    static final String INSTALLED = "$chief_navigator_hef_requisition_installed_v1";
    static final String HEGEMONY_ARRIVED = "$chief_navigator_hegemony_odyssey_arrived";
    static final String REASON = "chief_navigator_hef_requisition";
    static final String KEY_PREFIX = "hef_requisition_";
    static final String FLEET_NAME = "Salvage Crew";
    static final String ACTION_TEXT = "scavenging for Admiral Voss's quota";

    static final int CREWS_PER_SYSTEM = 2;
    static final float DEMAND_SHARE = 0.10f;
    static final int DEMAND_MIN = 20;

    /** The HEF stays clear of Lacedaemon. Systems missing from a save are skipped. */
    static final String[] SYSTEMS = {
        OdysseyExpanseSystem.SYSTEM_ID,
        OdysseyExpanseSystem.SILENT_WAKE_ID,
        OdysseyExpanseSystem.MESSINA_ID,
        OdysseyExpanseSystem.LAST_LIGHT_ID,
        OdysseyExpanseSystem.DEVOURED_REACH_ID,
        OdysseyExpanseSystem.PAGASAE_ID
    };

    private final String key;
    private final boolean beg;
    private final IntervalUtil topUp = new IntervalUtil(10f, 20f);

    HefRequisitionCrews(StarSystemAPI system, String key, boolean beg) {
        super(system, OrionSeededPatrols.INFLATE_RANGE_LY);
        this.key = key;
        this.beg = beg;
        Random random = new Random();
        for (int i = 0; i < CREWS_PER_SYSTEM; i++) addSeed(random.nextLong());
    }

    public String getKey() { return key; }

    /** Avici and Anatolia: crews beg, or turn on a weaker fleet. */
    static boolean isBegSystem(String systemId) {
        return OdysseyExpanseSystem.MESSINA_ID.equals(systemId)
                || OdysseyExpanseSystem.DEVOURED_REACH_ID.equals(systemId);
    }

    private static MemoryAPI sector() {
        return Global.getSector().getMemoryWithoutUpdate();
    }

    /** The HEF has stood down or been destroyed: no more crews, no more demands. */
    static boolean isOver() {
        return HegemonyExpeditionQuest.isStoodDown() || sector().getBoolean(HegemonyExpeditionQuest.DEFEATED)
                || sector().getBoolean(HegemonyExpeditionQuest.DONE);
    }

    /** Crews outside Avici and Anatolia run from the player once the HEF is Hostile. */
    static boolean crewsRun() {
        return HegemonyExpeditionQuest.isHefHostile() && !HegemonyExpeditionQuest.isStoodDown();
    }

    // Live crews are updated once per loaded save and when crewsRun() changes.
    private static WeakReference<SectorAPI> postureSector = new WeakReference<SectorAPI>(null);
    private static boolean postureRun;

    private static void syncPosture() {
        boolean run = crewsRun();
        SectorAPI sector = Global.getSector();
        if (postureSector.get() == sector && postureRun == run) return;
        postureSector = new WeakReference<SectorAPI>(sector);
        postureRun = run;
        for (String id : SYSTEMS) {
            StarSystemAPI system = OdysseyExpanseSystem.findSystemById(id);
            if (system == null) continue;
            for (CampaignFleetAPI fleet : system.getFleets()) {
                MemoryAPI memory = fleet.getMemoryWithoutUpdate();
                if (memory.getBoolean(MARKER)) {
                    applyPosture(memory);
                    if (run && !TroyArrivalScript.isFleetBusyForMutation(fleet)) prepareQShip(fleet);
                }
            }
        }
    }

    /** The fleet id includes its spawn seed, so reloading or respawning cannot reroll the disguise. */
    static void prepareQShip(CampaignFleetAPI fleet) {
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        if (memory.getBoolean(BEG) || memory.getBoolean(HefQShipRouteManager.MARKER)
                || fleet.getId() == null || (fleet.getId().hashCode() & 3) != 0) return;
        HefQShipRouteManager.prepareConvoy(fleet);
    }

    /** Also repair crews already chasing the player in older saves. */
    static void applyPosture(MemoryAPI memory) {
        boolean beg = memory.getBoolean(BEG);
        if (beg) {
            memory.unset(MemFlags.WILL_HASSLE_PLAYER);
            memory.unset(MemFlags.HASSLE_TYPE);
            if (memory.getBoolean(MemFlags.MEMORY_KEY_PURSUE_PLAYER)) {
                memory.set(com.fs.starfarer.api.impl.campaign.HasslePlayerScript.HASSLE_COMPLETE_KEY, true);
                Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_PURSUE_PLAYER, "hassle", false, 0f);
            }
        }
        boolean run = beg || crewsRun();
        boolean demand = !run && !memory.getBoolean(PAID) && !HegemonyExpeditionQuest.isStoodDown();
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_FLEE_PLAYER, REASON, run, -1f);
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, REASON, demand, -1f);
    }

    /**
     * Called from HegemonyExpeditionQuest.sync. Installs the managers once the HEF has
     * arrived; afterwards it only checks whether crews should run.
     */
    static void sync() {
        MemoryAPI memory = sector();
        if (memory.getBoolean(INSTALLED)) syncPosture();
        if (memory.getBoolean(INSTALLED) || !memory.getBoolean(HEGEMONY_ARRIVED) || isOver()) return;
        memory.set(INSTALLED, true);
        for (String id : SYSTEMS) {
            installIn(OdysseyExpanseSystem.findSystemById(id), id);
        }
    }

    /** Adds this system's manager unless it already has one. */
    static void installIn(StarSystemAPI system, String systemId) {
        if (system == null || OdysseyExpanseSystem.ASHEN_VERGE_ID.equals(systemId)) return;
        String key = KEY_PREFIX + systemId;
        for (EveryFrameScript script : system.getScripts()) {
            if (script instanceof HefRequisitionCrews && key.equals(((HefRequisitionCrews) script).key)) return;
        }
        system.addScript(new HefRequisitionCrews(system, key, isBegSystem(systemId)));
        Global.getLogger(HefRequisitionCrews.class).info("HEF salvage crews installed in " + system.getName());
    }

    @Override
    protected CampaignFleetAPI spawnFleet(long seed) {
        if (system == null || HegemonyExpeditionFaction.avoids(system) || isOver()) return null;
        Random random = new Random(seed);
        CampaignFleetAPI fleet = create(random, "chief_navigator_" + key + "_" + Long.toHexString(seed));
        if (fleet == null) return null;
        system.addEntity(fleet);
        Vector2f location = OrionSeededPatrols.pickSpawnPoint(system, random);
        fleet.setLocation(location.x, location.y);
        configure(fleet, beg);
        if (!beg && crewsRun()) prepareQShip(fleet);
        OrionSeededPatrols.allowSeededDespawn(fleet);
        fleet.addAssignment(FleetAssignment.PATROL_SYSTEM, system.getCenter(), 1000000f, ACTION_TEXT);
        return fleet;
    }

    static float escortPoints(Random random) {
        return 40f + 5f * random.nextInt(4);
    }

    /** Salvage support and a Hegemony combat escort. */
    private CampaignFleetAPI create(Random random, String id) {
        float combat = escortPoints(random);
        FleetParamsV3 params = new FleetParamsV3(system.getLocation(), Factions.HEGEMONY,
                null, FleetTypes.SCAVENGER_SMALL, combat,
                2f + random.nextInt(3), 0f, 0f, 0f, 2f + random.nextInt(3), -0.5f);
        params.random = random;
        params.ignoreMarketFleetSizeMult = true;
        CampaignFleetAPI fleet = FleetFactoryV3.createFleet(params);
        if (fleet == null || fleet.isEmpty()) return null;
        fleet.setFaction(HegemonyExpeditionFaction.ID, true);
        fleet.setId(id);
        fleet.setName(FLEET_NAME);
        fleet.setNoFactionInName(true);
        fleet.setTransponderOn(true);
        return fleet;
    }

    /** Demand crews close in hostile, or run; crews in Avici and Anatolia always flee. */
    static void configure(CampaignFleetAPI fleet, boolean beg) {
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        memory.set(MARKER, true);
        memory.set(MemFlags.MEMORY_KEY_NO_JUMP, true);
        memory.set(MemFlags.MEMORY_KEY_MAKE_ALLOW_DISENGAGE, true);
        if (beg) {
            memory.set(BEG, true);
            Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE, REASON, true, -1f);
            memory.set(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE, true);
            Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE, REASON, true, -1f);
        } else {
            Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_HOSTILE, REASON, true, -1f);
        }
        applyPosture(memory);
        HegemonyExpeditionQuest.applyStandDown(fleet);
    }

    /** True for a crew that may hail the player now (the rules check the 7-day cooldown). */
    public static boolean canAsk(CampaignFleetAPI fleet) {
        if (fleet == null || Global.getSector() == null
                || HegemonyExpeditionFaction.avoids(fleet.getContainingLocation())) return false;
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        if (!memory.getBoolean(MARKER) || memory.getBoolean(PAID) || isOver()
                || memory.getBoolean(TURNED)) return false;
        // Beggars ask anyone who has not just helped them.
        if (memory.getBoolean(BEG)) return !memory.contains(HefVossTrust.OURS);
        // A demanding crew of a Hostile HEF runs instead.
        return !HefVossTrust.isFriendly(fleet) && !HegemonyExpeditionQuest.isHefHostile();
    }

    /** Supplies asked for: a share of what the player carries, with a floor. */
    public static int amountFor(float playerSupplies) {
        return Math.max(DEMAND_MIN, Math.round(Math.max(0f, playerSupplies) * DEMAND_SHARE));
    }

    /**
     * A begging crew that likes its chances attacks. It broke the peace, so fighting it costs
     * no reputation and does not count as the player turning on the HEF.
     */
    static void turnOnPlayer(CampaignFleetAPI fleet) {
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        memory.set(TURNED, true);
        memory.unset(MemFlags.WILL_HASSLE_PLAYER);
        memory.unset(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE);
        memory.unset(MemFlags.MEMORY_KEY_MAKE_ALLOW_DISENGAGE);
        memory.unset(HegemonyExpeditionQuest.MET_NON_HOSTILE);
        Misc.clearFlag(memory, MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE);
        Misc.clearFlag(memory, MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE);
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_HOSTILE, REASON, true, -1f);
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, REASON, true, -1f);
        memory.set(MemFlags.MEMORY_KEY_NO_REP_IMPACT, true);
    }

    /** The crew's quota is met: it never asks again, and a demanding crew stands off. */
    public static void markPaid(CampaignFleetAPI fleet) {
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        memory.set(PAID, true);
        memory.unset(MemFlags.WILL_HASSLE_PLAYER);
        if (!memory.getBoolean(BEG)) {
            Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_HOSTILE, REASON, false, 0f);
            Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, REASON, false, 0f);
        }
    }

    @Override
    public void advance(float amount) {
        if (Global.getSector() == null || Global.getSector().getClock() == null) return;
        if (isOver()) {
            // Wind down: drop seeds with no live crew so vanilla stops retrying the spawn;
            // live crews despawn normally once the player is far away.
            for (Iterator<SeededFleet> it = fleets.iterator(); it.hasNext();) {
                if (it.next().fleet == null) it.remove();
            }
        }
        super.advance(amount);
        if (isOver()) return;
        topUp.advance(Global.getSector().getClock().convertToDays(amount));
        if (topUp.intervalElapsed() && fleets.size() < CREWS_PER_SYSTEM) {
            Random random = new Random();
            for (int i = fleets.size(); i < CREWS_PER_SYSTEM; i++) addSeed(random.nextLong());
        }
    }

    /** Like OrionSeededPatrols the seeds refill after every crew is killed; done only once wound down. */
    @Override
    public boolean isDone() {
        return Global.getSector() != null && isOver() && fleets.isEmpty();
    }
}
