package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignEventListener;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.MusicPlayerPluginImpl;
import com.fs.starfarer.api.impl.campaign.fleets.FleetFactoryV3;
import com.fs.starfarer.api.impl.campaign.fleets.FleetParamsV3;
import com.fs.starfarer.api.impl.campaign.fleets.SDFBase;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.FleetTypes;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.missions.FleetCreatorMission;
import com.fs.starfarer.api.impl.campaign.missions.hub.HubMissionWithTriggers.FleetQuality;
import com.fs.starfarer.api.impl.campaign.missions.hub.HubMissionWithTriggers.FleetSize;
import com.fs.starfarer.api.impl.campaign.missions.hub.HubMissionWithTriggers.OfficerNum;
import com.fs.starfarer.api.impl.campaign.missions.hub.HubMissionWithTriggers.OfficerQuality;
import com.fs.starfarer.api.impl.campaign.missions.hub.MissionFleetAutoDespawn;
import com.fs.starfarer.api.util.IntervalUtil;
import com.fs.starfarer.api.util.Misc;
import chiefnavigator.config.ChiefNavigatorSettings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.lwjgl.util.vector.Vector2f;

/**
 * Task Force Peregrinus fleets, Admiral Voss's scouts and special forces.
 *
 * Fleets fly under the hidden faction chief_navigator_task_force_peregrini (Peregrini, XIV
 * and ordinary Hegemony hulls, no Dominators or Onslaughts). Its relationships are kept in
 * lockstep with the Hegemony Expeditionary Fleet and it is allied with the HEF; see
 * syncFactionRelations.
 *
 * Two scripted fleets:
 *  - AztlanGuard: a vanilla SDFBase personal fleet (like SDFHegemony's Core Worlds Armada)
 *    that orbits Aztlan until Voss commits his reserves.
 *  - Ambush: once the player has been hostile to the HEF (vanilla Hostile) for 30 days, one fleet of twice
 *    the Troy Terminus DP limit hunts the player down, once per campaign.
 */
public final class PeregriniFleets {
    public static final String TEMPLATE_FACTION = "chief_navigator_task_force_peregrini";
    public static final String FLEET_NAME = "Task Force Peregrinus";
    static final String LEGION = "chief_navigator_legion_peregrini_Elite";
    static final String EAGLE = "chief_navigator_eagle_peregrini_Elite";
    static final String FALCON = "chief_navigator_falcon_peregrini_Elite";
    static final String FLAG_REASON = "chief_navigator_peregrini";
    static final String MARKER = "$chief_navigator_peregrini_fleet";
    /** Combat music for every Task Force Peregrinus fight. */
    static final String BATTLE_MUSIC = "chief_navigator_peregrini_battle";

    private static final String AZTLAN_STAR = "aztlan";
    private static final String AZTLAN_SOURCE_MARKET = "chicomoztoc";

    private static final String HOSTILE_SINCE = "$chief_navigator_peregrini_hef_hostile_since";
    private static final String AMBUSH_SENT = "$chief_navigator_peregrini_ambush_sent_v1";
    private static final String HOLD_OUTSIDE = "chief_navigator_avoid_lacedaemon";
    private static final float AMBUSH_HOSTILE_DAYS = 30f;
    private static final float AMBUSH_HUNT_DAYS = 30f;

    private PeregriniFleets() { }

    /** Adds the Aztlan guard and the ambush watcher once; both are saved with the sector. */
    public static void install() {
        if (Global.getSector() == null) return;
        boolean guard = false;
        boolean watcher = false;
        for (EveryFrameScript script : Global.getSector().getScripts()) {
            if (script instanceof AztlanGuard) guard = true;
            if (script instanceof AmbushWatcher) watcher = true;
        }
        MemoryAPI state = Global.getSector().getMemoryWithoutUpdate();
        if (state.getBoolean(HefWarIntel.FINAL_READY) || state.getBoolean(HegemonyExpeditionQuest.DONE)) return;
        if (HefAztlanAmbush.enabled() && !guard) new AztlanGuard(); // PersonalFleetScript adds itself to the sector
        if (!watcher && !state.getBoolean(AMBUSH_SENT)) Global.getSector().addScript(new AmbushWatcher());
    }

    /**
     * Marks a built fleet as Peregrini under its own hidden faction. Ambush and garrison fleets
     * are hostile on sight; the Aztlan guard follows the HEF's hostility (see syncGuardHostility).
     */
    static void configure(CampaignFleetAPI fleet) {
        configure(fleet, true); // Compatibility for earlier callers.
    }

    static void configure(CampaignFleetAPI fleet, boolean hostileOnSight) {
        fleet.setFaction(TEMPLATE_FACTION, true);
        fleet.setName(FLEET_NAME);
        fleet.setNoFactionInName(true);
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        memory.set(MARKER, true);
        memory.set(MusicPlayerPluginImpl.COMBAT_MUSIC_SET_MEM_KEY, BATTLE_MUSIC);
        if (hostileOnSight) {
            Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_HOSTILE, FLAG_REASON, true, -1f);
            Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, FLAG_REASON, true, -1f);
        }
        HegemonyExpeditionQuest.applyStandDown(fleet);
    }

    /** The Aztlan guard attacks only while the Hegemony Expeditionary Fleet is hostile to the player. */
    static void syncGuardHostility(CampaignFleetAPI fleet) {
        boolean hostile = HegemonyExpeditionQuest.isHefHostile()
                && !HegemonyExpeditionQuest.isStoodDown();
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_HOSTILE, FLAG_REASON, hostile, -1f);
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, FLAG_REASON, hostile, -1f);
    }

    private static boolean syncingRelations;

    /**
     * Task Force Peregrinus is a hidden faction in lockstep with the HEF: it copies every HEF
     * relationship (the player's included) and is allied with the HEF itself.
     */
    static void syncFactionRelations() {
        if (Global.getSector() == null || syncingRelations) return;
        FactionAPI hef = Global.getSector().getFaction(HegemonyExpeditionFaction.ID);
        FactionAPI tfp = Global.getSector().getFaction(TEMPLATE_FACTION);
        if (hef == null) return;
        syncingRelations = true;
        try {
            HefReputation.enforce(hef, tfp);
            if (tfp == null) return;
            for (FactionAPI other : Global.getSector().getAllFactions()) {
                String id = other.getId();
                if (TEMPLATE_FACTION.equals(id)) continue;
                float rel = HegemonyExpeditionFaction.ID.equals(id) ? 1f : hef.getRelationship(id);
                if (tfp.getRelationship(id) != rel) tfp.setRelationship(id, rel);
                if (other.getRelationship(TEMPLATE_FACTION) != rel) other.setRelationship(TEMPLATE_FACTION, rel);
            }
        } finally {
            syncingRelations = false;
        }
    }

    /**
     * Pass losses to the HEF. Discard gains by copying the HEF's standing back.
     */
    static void onPeregriniReputationChange(float delta) {
        if (Global.getSector() == null || syncingRelations || delta == 0f) return;
        if (delta > 0f) {
            syncFactionRelations();
            return;
        }
        FactionAPI hef = Global.getSector().getFaction(HegemonyExpeditionFaction.ID);
        if (hef == null) return;
        syncingRelations = true;
        try {
            hef.adjustRelationship(Factions.PLAYER, delta);
        } finally {
            syncingRelations = false;
        }
        HegemonyExpeditionQuest.sync(null);
    }

    /** Use the task force skins even when vanilla fills the rest of the fleet with regular hulls. */
    static String flagshipVariant(boolean cambra, Random random) {
        if (cambra || random.nextInt(100) < 33) return LEGION;
        return random.nextBoolean() ? EAGLE : FALCON;
    }

    /** Total deployment points of a fleet's combat-ready ships. */
    static float getDeploymentPoints(CampaignFleetAPI fleet) {
        float total = 0f;
        for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
            if (member.isFighterWing()) continue;
            total += member.getDeploymentPointsCost();
        }
        return total;
    }

    /**
     * A Peregrini fleet as close as possible to targetDP without going over: vanilla
     * FleetFactoryV3 builds a slightly larger fleet, then ships are kept largest first
     * (flagship always) while they still fit.
     */
    static CampaignFleetAPI createAmbushFleet(Vector2f locInHyper, float targetDP, Random random) {
        return createAmbushFleet(locInHyper, targetDP, random, null);
    }

    /** Vanilla installs the requested flagship after pruning. Keep it first in the DP budget. */
    static CampaignFleetAPI createAmbushFleet(Vector2f locInHyper, float targetDP, Random random,
            String flagshipVariant) {
        FleetParamsV3 params = new FleetParamsV3(locInHyper, TEMPLATE_FACTION, null,
                FleetTypes.PATROL_LARGE, targetDP * 1.4f, 0f, 0f, 0f, 0f, 0f, 0f);
        params.random = random;
        params.flagshipVariantId = flagshipVariant;
        CampaignFleetAPI fleet = FleetFactoryV3.createFleet(params);
        if (fleet == null || fleet.isEmpty()) return null;

        trimToDP(fleet, targetDP);
        if (fleet.isEmpty()) return null;
        fleet.getFleetData().sort();
        fleet.forceSync();
        configure(fleet, true);
        return fleet;
    }

    static void trimToDP(CampaignFleetAPI fleet, float targetDP) {
        FleetMemberAPI flagship = fleet.getFlagship();
        List<FleetMemberAPI> members = new ArrayList<FleetMemberAPI>(
                fleet.getFleetData().getMembersListCopy());
        Collections.sort(members, new Comparator<FleetMemberAPI>() {
            @Override
            public int compare(FleetMemberAPI a, FleetMemberAPI b) {
                return Float.compare(b.getDeploymentPointsCost(), a.getDeploymentPointsCost());
            }
        });
        float total = flagship != null ? flagship.getDeploymentPointsCost() : 0f;
        for (FleetMemberAPI member : members) {
            if (member == flagship) continue;
            float cost = member.getDeploymentPointsCost();
            if (total + cost <= targetDP) {
                total += cost;
            } else {
                fleet.getFleetData().removeFleetMember(member);
            }
        }
    }

    static boolean guardDeployed() {
        return HefAztlanAmbush.enabled() && huntsActive();
    }

    static boolean huntsActive() {
        MemoryAPI state = Global.getSector().getMemoryWithoutUpdate();
        return OdysseyStrandedFleetsScript.hasHegemonyArrived()
                && !state.getBoolean(HefWarIntel.FINAL_READY)
                && !state.getBoolean(HegemonyExpeditionQuest.DONE);
    }

    /** This pursuit reason distinguishes the roaming hunter from patrols and garrisons in old saves. */
    static boolean isHunter(CampaignFleetAPI fleet) {
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        return memory.getBoolean(MARKER)
                && Misc.flagHasReason(memory, MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE, FLAG_REASON);
    }

    /** A hunter already in pursuit can follow the player through jump points. Hold it outside
     * Lacedaemon only while the player is there, leaving the original intercept timer running. */
    static void playerChangedLocation(LocationAPI previous, LocationAPI current) {
        boolean hold = HegemonyExpeditionFaction.avoids(current);
        if (!hold && !HegemonyExpeditionFaction.avoids(previous)) return;
        if (Global.getSector() == null || !Global.getSector().getMemoryWithoutUpdate().getBoolean(AMBUSH_SENT)) return;
        for (CampaignFleetAPI fleet : Global.getSector().getHyperspace().getFleets()) {
            holdHunter(fleet, hold);
        }
    }

    static void holdHunter(CampaignFleetAPI fleet, boolean hold) {
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        if (hold) {
            if (!isHunter(fleet) || memory.getBoolean(MemFlags.MEMORY_KEY_NO_JUMP)) return;
        } else if (!Misc.flagHasReason(memory, MemFlags.MEMORY_KEY_NO_JUMP, HOLD_OUTSIDE)) return;
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_NO_JUMP, HOLD_OUTSIDE, hold, -1f);
    }

    /**
     * A system-defense-sized Peregrini fleet that orbits Aztlan and does nothing else.
     * Built like vanilla SDFHegemony (FleetSize.MAXIMUM at 1.25x, officers on every ship);
     * when destroyed it returns after vanilla SDFBase's 10-20 days.
     */
    public static final class AztlanGuard extends SDFBase {
        @Override
        public void advance(float amount) {
            // The standing guard gives way to the single, scaled Aztlan interception.
            if (fleet != null && !guardDeployed() && fleet.isAlive()
                    && fleet.getMemoryWithoutUpdate().getBoolean(MARKER)
                    && !TroyArrivalScript.isFleetBusyForMutation(fleet)) {
                retireGuard(fleet);
                fleet = null;
            }
            if (!HefAztlanAmbush.enabled()) return;
            super.advance(amount);
            // A guard spawned before the battle music existed picks it up here.
            if (fleet != null) {
                syncGuardHostility(fleet);
                if (fleet.getBattle() == null && fleet.getFaction() != null
                        && !TEMPLATE_FACTION.equals(fleet.getFaction().getId())) {
                    fleet.setFaction(TEMPLATE_FACTION, true);
                }
                MemoryAPI memory = fleet.getMemoryWithoutUpdate();
                if (!memory.contains(MusicPlayerPluginImpl.COMBAT_MUSIC_SET_MEM_KEY)) {
                    memory.set(MusicPlayerPluginImpl.COMBAT_MUSIC_SET_MEM_KEY, BATTLE_MUSIC);
                }
            }
        }

        @Override
        protected String getFactionId() {
            return TEMPLATE_FACTION;
        }

        @Override
        protected MarketAPI getSourceMarket() {
            return Global.getSector().getEconomy().getMarket(AZTLAN_SOURCE_MARKET);
        }

        private static SectorEntityToken findAztlan() {
            SectorEntityToken star = Global.getSector().getEntityById(AZTLAN_STAR);
            return star != null && star.getStarSystem() != null ? star : null;
        }

        private static void retireGuard(CampaignFleetAPI guard) {
            if (guard.isDespawning()) return;
            guard.clearAssignments();
            guard.setAbortDespawn(false);
            guard.setNoAutoDespawn(false);
            guard.despawn(CampaignEventListener.FleetDespawnReason.OTHER, null);
        }

        @Override
        public boolean shouldScriptBeRemoved() {
            MemoryAPI state = Global.getSector().getMemoryWithoutUpdate();
            return state.getBoolean(HefWarIntel.FINAL_READY) || state.getBoolean(HegemonyExpeditionQuest.DONE);
        }

        @Override
        public boolean canSpawnFleetNow() {
            return guardDeployed() && findAztlan() != null;
        }

        @Override
        public CampaignFleetAPI spawnFleet() {
            SectorEntityToken aztlan = findAztlan();
            if (aztlan == null) return null;
            StarSystemAPI system = aztlan.getStarSystem();

            FleetCreatorMission m = new FleetCreatorMission(random);
            m.beginFleet();
            m.triggerCreateFleet(FleetSize.MAXIMUM, FleetQuality.SMOD_1, TEMPLATE_FACTION,
                    FleetTypes.PATROL_LARGE, system.getLocation());
            m.triggerSetFleetSizeFraction(1.25f);
            m.triggerSetFleetOfficers(OfficerNum.ALL_SHIPS, OfficerQuality.HIGHER);
            m.triggerSetFleetCommander(getPerson());
            CampaignFleetAPI fleet = m.createFleet();
            if (fleet == null || fleet.isEmpty()) return null;
            fleet.removeScriptsOfClass(MissionFleetAutoDespawn.class);
            configure(fleet, false);
            syncGuardHostility(fleet);

            system.addEntity(fleet);
            Vector2f loc = Misc.getPointAtRadius(aztlan.getLocation(),
                    aztlan.getRadius() + 2500f, random);
            fleet.setLocation(loc.x, loc.y);
            fleet.setFacing(random.nextFloat() * 360f);
            fleet.addAssignment(FleetAssignment.ORBIT_AGGRESSIVE, aztlan, 1000000f,
                    "orbiting Aztlan");
            return fleet;
        }
    }

    /**
     * Counts continuous hostility with the HEF once a day; after 30 days sends one ambush
     * fleet after the player.
     */
    public static final class AmbushWatcher implements EveryFrameScript {
        private final IntervalUtil interval = new IntervalUtil(0.8f, 1.2f);

        @Override
        public boolean isDone() {
            if (Global.getSector() == null) return false;
            MemoryAPI state = Global.getSector().getMemoryWithoutUpdate();
            return state.getBoolean(AMBUSH_SENT) || state.getBoolean(HefWarIntel.FINAL_READY)
                    || state.getBoolean(HegemonyExpeditionQuest.DONE);
        }

        @Override
        public boolean runWhilePaused() {
            return false;
        }

        @Override
        public void advance(float amount) {
            interval.advance(Global.getSector().getClock().convertToDays(amount));
            if (!interval.intervalElapsed()) return;
            MemoryAPI memory = Global.getSector().getMemoryWithoutUpdate();
            if (memory.getBoolean(AMBUSH_SENT)) return;

            if (!huntsActive()
                    || HegemonyExpeditionQuest.isStoodDown() || !HegemonyExpeditionQuest.isHefHostile()) {
                memory.unset(HOSTILE_SINCE);
                return;
            }
            if (!memory.contains(HOSTILE_SINCE)) {
                memory.set(HOSTILE_SINCE, Global.getSector().getClock().getTimestamp());
                return;
            }
            float days = Global.getSector().getClock().getElapsedDaysSince(
                    memory.getLong(HOSTILE_SINCE));
            if (days < AMBUSH_HOSTILE_DAYS) return;
            if (spawnAmbush()) memory.set(AMBUSH_SENT, true);
        }

        /** Places the ambush just outside the player's sensor range, in the player's location. */
        private static boolean spawnAmbush() {
            CampaignFleetAPI player = Global.getSector().getPlayerFleet();
            if (player == null || player.getContainingLocation() == null
                    || HegemonyExpeditionFaction.avoids(player.getContainingLocation())
                    || player.getContainingLocation() == HefAztlanAmbush.aztlan()
                    || TroyAnchorageSiege.isPlayerInTroy()) return false;
            // CN-059: defer the hunt until the player returns to the Knot.
            if (!TroyAnchorageSiege.enabled() && !OdysseyExpanseSystem.isInside(player.getContainingLocation())
                    && !(player.getContainingLocation().isHyperspace()
                    && OdysseyExpanseSystem.isInOdysseyHyperspace(player.getLocation()))) return false;
            if (player.isInHyperspaceTransition() || player.getBattle() != null
                    || Global.getSector().getCampaignUI().getCurrentInteractionDialog() != null) {
                return false;
            }
            float targetDP = 2f * ChiefNavigatorSettings.getTroyFleetDPLimit();
            Random random = new Random();
            CampaignFleetAPI fleet = createAmbushFleet(player.getLocationInHyperspace(),
                    targetDP, random);
            if (fleet == null) return false;

            LocationAPI location = player.getContainingLocation();
            location.addEntity(fleet);
            float distance = player.getSensorStrength() + 600f;
            Vector2f loc = Misc.getPointAtRadius(player.getLocation(), distance, random);
            fleet.setLocation(loc.x, loc.y);
            fleet.setFacing(Misc.getAngleInDegrees(loc, player.getLocation()));
            Misc.setFlagWithReason(fleet.getMemoryWithoutUpdate(),
                    MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE, FLAG_REASON, true, -1f);

            fleet.addAssignment(FleetAssignment.INTERCEPT, player, AMBUSH_HUNT_DAYS,
                    "hunting you");
            Vector2f away = Misc.getPointAtRadius(player.getLocation(), 15000f, random);
            SectorEntityToken exit = location.createToken(away.x, away.y);
            fleet.addAssignment(FleetAssignment.GO_TO_LOCATION_AND_DESPAWN, exit, 1000f,
                    "withdrawing");
            Global.getLogger(PeregriniFleets.class).info("Task Force Peregrinus ambush: "
                    + getDeploymentPoints(fleet) + " of " + targetDP + " DP, "
                    + fleet.getFleetData().getNumMembers() + " ships");
            return true;
        }
    }
}
