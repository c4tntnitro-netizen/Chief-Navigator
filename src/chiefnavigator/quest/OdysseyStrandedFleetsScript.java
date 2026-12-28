package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.PersonImportance;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.FullName;
import com.fs.starfarer.api.characters.ImportantPeopleAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.DModManager;
import com.fs.starfarer.api.impl.campaign.fleets.FleetFactoryV3;
import com.fs.starfarer.api.impl.campaign.fleets.FleetParamsV3;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.FleetTypes;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.ids.Personalities;
import com.fs.starfarer.api.impl.campaign.ids.Ranks;
import com.fs.starfarer.api.impl.campaign.ids.Skills;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.missions.FleetCreatorMission;
import com.fs.starfarer.api.impl.campaign.missions.hub.HubMissionWithTriggers.FleetQuality;
import com.fs.starfarer.api.impl.campaign.missions.hub.HubMissionWithTriggers.FleetSize;
import com.fs.starfarer.api.impl.campaign.missions.hub.HubMissionWithTriggers.OfficerNum;
import com.fs.starfarer.api.impl.campaign.missions.hub.HubMissionWithTriggers.OfficerQuality;
import com.fs.starfarer.api.loading.VariantSource;
import com.fs.starfarer.api.util.IntervalUtil;
import com.fs.starfarer.api.util.Misc;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Random;
import org.lwjgl.util.vector.Vector2f;

/**
 * Populates Silent Wake with stranded human fleets and stages the delayed
 * Hegemony expedition in Alpha Odyssey.
 */
public final class OdysseyStrandedFleetsScript implements EveryFrameScript {
    public static final String VOSS_PERSON_ID =
            "chief_navigator_admiral_voss";
    private static final String VOSS_OWNER_MARKER =
            "$chief_navigator_admiral_voss_owned_v1";
    private static final String VOSS_CREATION_LATCH =
            "$chief_navigator_admiral_voss_created_v1";
    public static final String FIRST_ENTRY_TIMESTAMP =
            "$chief_navigator_odyssey_first_entry_timestamp";

    public static final String SILENT_WAKE_LEAGUE_MARKER =
            "$chief_navigator_stranded_league_fleet";
    private static final String SILENT_WAKE_LEAGUE_SPAWNED =
            "$chief_navigator_silent_wake_league_survivors_spawned";
    private static final String SILENT_WAKE_LEAGUE_FLEET_ID =
            "chief_navigator_silent_wake_league_survivors";
    private static final String SILENT_WAKE_LEAGUE_COMPOSITION_V1 =
            "$chief_navigator_silent_wake_league_survivors_v1";
    private static final String SILENT_WAKE_LEAGUE_CONFIRMED =
            "$chief_navigator_silent_wake_league_confirmed";
    static final String SILENT_WAKE_LEAGUE_PICKUP_RECORDED =
            "$chief_navigator_silent_wake_league_rescue_spawned";
    private static final String SILENT_WAKE_LEAGUE_DEFEATED_V1 =
            "$chief_navigator_silent_wake_league_defeated_v1";
    private static final String SILENT_WAKE_LEAGUE_LAST_X =
            "$chief_navigator_silent_wake_league_last_x";
    private static final String SILENT_WAKE_LEAGUE_LAST_Y =
            "$chief_navigator_silent_wake_league_last_y";
    private static final String SILENT_WAKE_LEAGUE_INVALID_V1 =
            "$chief_navigator_silent_wake_league_invalid_v1";
    private static final String SANZU_EXPLORER_MARKER =
            "$chief_navigator_sanzu_persean_explorer";
    public static final String SANZU_EXILE_MARKER =
            "$chief_navigator_sanzu_hegemony_exile";
    private static final String SANZU_EXILE_AGGRESSIVE =
            "$chief_navigator_sanzu_hegemony_exile_aggressive";
    private static final String SANZU_EXILE_NEXT_SPAWN_DAY =
            "$chief_navigator_sanzu_hegemony_exile_next_spawn_day";
    private static final String SANZU_EXILE_SERIAL =
            "$chief_navigator_sanzu_hegemony_exile_serial";
    private static final String SANZU_EXILE_ID_PREFIX =
            "chief_navigator_sanzu_hegemony_exile_";
    private static final String HEGEMONY_ARRIVED =
            "$chief_navigator_hegemony_odyssey_arrived";
    private static final String HEGEMONY_ITHACA_SCENE_SHOWN =
            "$chief_navigator_hegemony_ithaca_command_scene_shown";
    static final String HEGEMONY_FLEET_ID =
            "chief_navigator_hegemony_odyssey_expedition";
    private static final String HEGEMONY_TROY_PATROL_MARKER =
            "$chief_navigator_hegemony_troy_patrol";
    public static final String HEGEMONY_MARKER =
            "$chief_navigator_hegemony_odyssey_expedition";
    private static final String HEGEMONY_COMPOSITION_V3 =
            "$chief_navigator_hegemony_odyssey_battered_v3";
    private static final String HEGEMONY_CANONICAL_ID_BLOCKED_V1 =
            "$chief_navigator_hegemony_odyssey_id_blocked_v1";
    public static final String HEGEMONY_TRIBUTE_GRACE =
            "$chief_navigator_hegemony_odyssey_tribute_grace";

    public static final float HEGEMONY_DEMAND_SUPPLIES = 60f;
    public static final float HEGEMONY_DEMAND_FUEL = 120f;
    public static final float HEGEMONY_TRIBUTE_GRACE_DAYS = 14f;

    /** Voss's armada: vanilla's Core Worlds Armada size, see createHegemonyArmada. */
    static final String HEGEMONY_ARMADA_NAME = "Expeditionary Armada";
    private static final String VOSS_FLAGSHIP_VARIANT = "legion_xiv_Elite";
    /** Seeded patrols (OrionSeededPatrols) that hail with the expedition's demand. */
    static final String HEGEMONY_PATROL_KEY = "alpha_hegemony";
    /** Seeded Foxtrot Terminus cordon; replaced the three persistent patrols. */
    static final String FOXTROT_PATROL_KEY = "alpha_foxtrot";
    private static final int FOXTROT_PATROL_COUNT = 3;
    private static final String FOXTROT_PATROLS_SEEDED =
            "$chief_navigator_foxtrot_patrols_seeded_v1";
    private static final int HEGEMONY_PATROL_COUNT = 3;
    private static final String HEGEMONY_PATROL_REASON = "hegemony_patrol";
    /** Same reason the paid-demand rule passes to vanilla MakeOtherFleetNonHostile. */
    static final String HEGEMONY_PASSAGE_REASON = "hegemony_passage";

    private static final int MAX_SANZU_EXILES = 2;
    private static final float SANZU_PATROL_RESPAWN_MIN_DAYS = 18f;
    private static final float SANZU_PATROL_RESPAWN_RANDOM_DAYS = 14f;
    private static final float EXILE_POSTURE_MIN_DAYS = 4f;
    private static final float EXILE_POSTURE_RANDOM_DAYS = 5f;

    private static final String[] SANZU_EXPLORER_ESCORTS = {
        "vigilance_Standard",
        "centurion_Assault",
        "wolf_Assault",
        "shrike_Attack"
    };
    private static final String[] SANZU_EXPLORER_SUPPORT = {
        "shepherd_Frontier",
        "wayfarer_Standard",
        "buffalo_Standard"
    };
    private static final String[] SANZU_EXILE_FRIGATES = {
        "lasher_Standard",
        "wolf_hegemony_Assault",
        "centurion_Assault",
        "vigilance_Standard"
    };

    private final IntervalUtil interval = new IntervalUtil(0.8f, 1.2f);
    private final Random random = new Random();

    @Override
    public void advance(float amount) {
        if (Global.getSector() == null) return;
        interval.advance(amount);
        if (!interval.intervalElapsed()) return;

        MemoryAPI memory = Global.getSector().getMemoryWithoutUpdate();
        // Expedition upkeep handles direct reputation edits once the armada arrives.
        if (!memory.getBoolean(HEGEMONY_ARRIVED)) {
            HefReputation.enforce(Global.getSector().getFaction(HegemonyExpeditionFaction.ID),
                    Global.getSector().getFaction(PeregriniFleets.TEMPLATE_FACTION));
        }
        initializeFirstEntry(memory);
        if (!memory.contains(FIRST_ENTRY_TIMESTAMP)) return;

        long firstEntry = memory.getLong(FIRST_ENTRY_TIMESTAMP);
        float elapsedDays = Global.getSector().getClock()
                .getElapsedDaysSince(firstEntry);
        ensureHegemonyExpedition(memory, elapsedDays);
        maintainHegemonyInfrastructure(memory);
        maintainSanzuPatrols(memory, elapsedDays);
        maybeShowIthacaCommandScene(memory);
    }

    private static boolean firstEntryCached;

    /**
     * True once the player has entered any Orion Knot system. Older saves that
     * accepted the Labors or finished the Ithaca approach also count.
     */
    public static boolean hasEnteredOrionKnot() {
        if (firstEntryCached) return true;
        if (Global.getSector() == null) return false;
        MemoryAPI memory = Global.getSector().getMemoryWithoutUpdate();
        if (memory.contains(FIRST_ENTRY_TIMESTAMP)
                || memory.getBoolean(OdysseyExpanseSystem.ENTERED)
                || memory.getBoolean(FobIthacaApproachScript.COMPLETE)
                || MenelausTrial.isAccepted()) {
            firstEntryCached = true;
        }
        return firstEntryCached;
    }

    /** Clears the per-load cache; the save's memory is the source of truth. */
    public static void resetFirstEntryCache() {
        firstEntryCached = false;
    }

    /** Called by explicit Odyssey entrances to start the human arrival timeline. */
    public static void markFirstEntry() {
        if (Global.getSector() == null) return;
        MemoryAPI memory = Global.getSector().getMemoryWithoutUpdate();
        if (!memory.contains(FIRST_ENTRY_TIMESTAMP)) {
            memory.set(
                    FIRST_ENTRY_TIMESTAMP,
                    Global.getSector().getClock().getTimestamp());
        }
    }

    private static void initializeFirstEntry(MemoryAPI memory) {
        if (memory.contains(FIRST_ENTRY_TIMESTAMP)) return;
        if (memory.getBoolean(OdysseyExpanseSystem.ENTERED)
                || isPlayerInsideOdysseySystem()) {
            markFirstEntry();
        }
    }

    private static boolean isPlayerInsideOdysseySystem() {
        // The location-change listener tracks this (and marks first entry itself).
        return CampaignMaintenanceEvents.isPlayerInOrionKnot();
    }

    /**
     * Plays the expedition's attempted seizure of Ithaca once. The scene waits
     * for an uncluttered campaign frame instead of interrupting another dialog.
     */
    private static void maybeShowIthacaCommandScene(MemoryAPI memory) {
        if (!isHegemonyArrivalUnlocked()
                || !memory.getBoolean(HEGEMONY_ARRIVED)
                || memory.getBoolean(HEGEMONY_ITHACA_SCENE_SHOWN)
                || memory.getBoolean(HegemonyExpeditionQuest.DONE)
                || !isPlayerInsideOdysseySystem()
                || Global.getSector().getPlayerFleet() == null
                || Global.getSector().getCampaignUI()
                        .getCurrentInteractionDialog() != null) {
            return;
        }

        boolean opened = Global.getSector().getCampaignUI()
                .showInteractionDialog(
                        new HegemonyIthacaCommandScene(),
                        Global.getSector().getPlayerFleet());
        if (opened) {
            memory.set(HEGEMONY_ITHACA_SCENE_SHOWN, true);
        }
    }

    private void maintainSanzuPatrols(
            MemoryAPI memory,
            float elapsedDays) {
        StarSystemAPI sanzu = OdysseyExpanseSystem.findSystemById(
                OdysseyExpanseSystem.SILENT_WAKE_ID);
        if (sanzu == null) return;

        ensureSilentWakeLeagueSurvivors(sanzu, memory);
        // Persean exploration patrols are seeded patrols now (OrionSeededPatrols).

        if (!memory.getBoolean(HEGEMONY_ARRIVED)) {
            memory.unset(SANZU_EXILE_NEXT_SPAWN_DAY);
            return;
        }

        int exiles = countAndConfigureExiles(sanzu);
        if (!memory.contains(SANZU_EXILE_NEXT_SPAWN_DAY)) {
            memory.set(SANZU_EXILE_NEXT_SPAWN_DAY, elapsedDays);
        }
        if (exiles < MAX_SANZU_EXILES
                && elapsedDays >= memory.getFloat(
                        SANZU_EXILE_NEXT_SPAWN_DAY)
                && spawnSanzuExile(sanzu, memory)) {
            scheduleNextSpawn(
                    memory, SANZU_EXILE_NEXT_SPAWN_DAY, elapsedDays);
        }
    }

    /**
     * Maintains one authored League survivor fleet. The durable spawned flag
     * deliberately prevents an isolated fleet from reappearing after defeat.
     */
    private void ensureSilentWakeLeagueSurvivors(
            StarSystemAPI silentWake,
            MemoryAPI sectorMemory) {
        boolean arrivalUnlocked = isPerseanArrivalUnlocked();
        CampaignFleetAPI existing = null;
        SectorEntityToken byId = silentWake.getEntityById(
                SILENT_WAKE_LEAGUE_FLEET_ID);
        if (byId != null && (!(byId instanceof CampaignFleetAPI)
                || isPlayerControlledFleet((CampaignFleetAPI) byId)
                || !byId.getMemoryWithoutUpdate().getBoolean(
                        SILENT_WAKE_LEAGUE_MARKER))) {
            if (!sectorMemory.getBoolean(SILENT_WAKE_LEAGUE_INVALID_V1)) {
                Global.getLogger(OdysseyStrandedFleetsScript.class).error(
                        "Silent Wake survivor fleet ID contains "
                                + "incompatible serialized state; refusing "
                                + "replacement");
                sectorMemory.set(SILENT_WAKE_LEAGUE_INVALID_V1, true);
            }
            sectorMemory.set(SILENT_WAKE_LEAGUE_SPAWNED, true);
            return;
        }
        if (byId instanceof CampaignFleetAPI) {
            existing = (CampaignFleetAPI) byId;
        }
        if (existing == null) {
            for (CampaignFleetAPI fleet : new ArrayList<CampaignFleetAPI>(
                    silentWake.getFleets())) {
                if (isPlayerControlledFleet(fleet)) continue;
                if (fleet.getMemoryWithoutUpdate().getBoolean(
                        SILENT_WAKE_LEAGUE_MARKER)) {
                    existing = fleet;
                    break;
                }
            }
        }

        if (existing != null && !existing.isEmpty()) {
            sectorMemory.set(SILENT_WAKE_LEAGUE_SPAWNED, true);
            sectorMemory.set(SILENT_WAKE_LEAGUE_CONFIRMED, true);
            sectorMemory.set(SILENT_WAKE_LEAGUE_LAST_X,
                    existing.getLocation().x);
            sectorMemory.set(SILENT_WAKE_LEAGUE_LAST_Y,
                    existing.getLocation().y);
            configureSilentWakeLeagueSurvivors(existing, silentWake);
            return;
        }
        if (existing != null) {
            if (TroyArrivalScript.isFleetBusyForMutation(existing)) return;
            sectorMemory.set(SILENT_WAKE_LEAGUE_DEFEATED_V1, true);
            silentWake.removeEntity(existing);
        }
        // A player victory queues the rules-authored rescue decision. Merely
        // finding an empty or missing fleet must never embark its personnel.
        // Existing canonical fleets remain in old saves, but a new campaign
        // does not receive this formation until Labor I is complete.
        if (!arrivalUnlocked) return;
        if (sectorMemory.getBoolean(SILENT_WAKE_LEAGUE_SPAWNED)) return;

        CampaignFleetAPI fleet = createSilentWakeLeagueSurvivors();
        if (fleet == null || fleet.isEmpty()) return;
        fleet.setId(SILENT_WAKE_LEAGUE_FLEET_ID);
        fleet.setName("Persean League Survivors");
        fleet.setNoFactionInName(true);
        fleet.setTransponderOn(true);
        fleet.getMemoryWithoutUpdate().set(
                SILENT_WAKE_LEAGUE_MARKER, true);
        fleet.getMemoryWithoutUpdate().set(
                SILENT_WAKE_LEAGUE_COMPOSITION_V1, true);
        silentWake.addEntity(fleet);
        placeSanzuPatrol(fleet);
        configureSilentWakeLeagueSurvivors(fleet, silentWake);
        sectorMemory.set(SILENT_WAKE_LEAGUE_SPAWNED, true);
    }

    static boolean isLeagueSurvivorFleet(CampaignFleetAPI fleet) {
        return fleet != null && !isPlayerControlledFleet(fleet)
                && (SILENT_WAKE_LEAGUE_FLEET_ID.equals(fleet.getId())
                    || fleet.getMemoryWithoutUpdate().getBoolean(
                            SILENT_WAKE_LEAGUE_MARKER));
    }

    private CampaignFleetAPI createSilentWakeLeagueSurvivors() {
        CampaignFleetAPI fleet = Global.getFactory().createEmptyFleet(
                Factions.PERSEAN, "Persean League Survivors", true);

        FleetMemberAPI pegasus = addBatteredLeagueMember(
                fleet, "pegasus_Strike", 1, 0.48f, 0.58f);
        addBatteredLeagueMember(fleet, "champion_Elite", 2, 0.38f, 0.52f);
        addBatteredLeagueMember(fleet, "eagle_Assault", 2, 0.36f, 0.50f);
        addBatteredLeagueMember(fleet, "eagle_Balanced", 2, 0.36f, 0.50f);
        addBatteredLeagueMember(fleet, "gryphon_Standard", 2, 0.35f, 0.49f);
        addBatteredLeagueMember(fleet, "falcon_Attack", 2, 0.34f, 0.48f);
        addBatteredLeagueMember(fleet, "falcon_CS", 2, 0.34f, 0.48f);
        addBatteredLeagueMember(fleet, "eradicator_Assault", 2, 0.34f, 0.48f);
        addBatteredLeagueMember(fleet, "eradicator_Support", 2, 0.34f, 0.48f);
        for (int index = 0; index < 3; index++) {
            addBatteredLeagueMember(
                    fleet, "hammerhead_Balanced", 2, 0.32f, 0.46f);
        }
        for (int index = 0; index < 2; index++) {
            addBatteredLeagueMember(fleet, "sunder_CS", 2, 0.32f, 0.46f);
        }
        for (int index = 0; index < 4; index++) {
            addBatteredLeagueMember(fleet, "wolf_Assault", 1, 0.30f, 0.44f);
        }

        fleet.getFleetData().setFlagship(pegasus);
        fleet.getFleetData().setSyncNeeded();
        fleet.getFleetData().syncIfNeeded();
        fleet.updateCounts();
        return fleet;
    }

    private FleetMemberAPI addBatteredLeagueMember(
            CampaignFleetAPI fleet,
            String variantId,
            int dMods,
            float minimumCR,
            float maximumCR) {
        FleetMemberAPI member = Global.getFactory().createFleetMember(
                FleetMemberType.SHIP, variantId);
        fleet.getFleetData().addFleetMember(member);
        DModManager.addDMods(member, true, dMods, random);
        DModManager.setDHull(member.getVariant());
        float damagedCR = minimumCR
                + random.nextFloat() * (maximumCR - minimumCR);
        member.getRepairTracker().setCR(Math.min(
                member.getRepairTracker().getMaxCR(), damagedCR));
        return member;
    }

    private static void configureSilentWakeLeagueSurvivors(
            CampaignFleetAPI fleet,
            StarSystemAPI silentWake) {
        if (TroyArrivalScript.isFleetBusyForMutation(fleet)) return;
        EncounterCombatChatter.configure(fleet, EncounterCombatChatter.LEAGUE);
        fleet.setFaction(Factions.PERSEAN, true);
        fleet.setNoAutoDespawn(true);
        fleet.setAbortDespawn(true);
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        memory.set(SILENT_WAKE_LEAGUE_MARKER, true);
        memory.set(SILENT_WAKE_LEAGUE_COMPOSITION_V1, true);
        memory.set(MemFlags.MEMORY_KEY_NO_REP_IMPACT, true);
        memory.set(MemFlags.MEMORY_KEY_MAKE_HOSTILE, true);
        memory.set(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, true);
        memory.set(MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE, true);
        memory.set(MemFlags.MEMORY_KEY_NO_JUMP, true);
        memory.unset(MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE);
        memory.unset(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE);
        memory.unset(MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE);
        memory.unset(MemFlags.MEMORY_KEY_AVOID_PLAYER_SLOWLY);

        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player != null
                && player.getContainingLocation() == silentWake) {
            ensureHegemonyAssignment(
                    fleet,
                    FleetAssignment.INTERCEPT,
                    player,
                    "intercepting your fleet");
        } else {
            ensureHegemonyAssignment(
                    fleet,
                    FleetAssignment.PATROL_SYSTEM,
                    silentWake.getCenter(),
                    "regrouping in Sanzu");
        }
    }

    private int countAndConfigureExiles(StarSystemAPI sanzu) {
        int count = 0;
        for (CampaignFleetAPI fleet : new ArrayList<CampaignFleetAPI>(
                sanzu.getFleets())) {
            if (isPlayerControlledFleet(fleet)) continue;
            if (!fleet.getMemoryWithoutUpdate().getBoolean(
                    SANZU_EXILE_MARKER)) {
                continue;
            }
            if (TroyArrivalScript.isFleetBusyForMutation(fleet)) {
                count++;
                continue;
            }
            if (fleet.isEmpty()) {
                sanzu.removeEntity(fleet);
                continue;
            }
            count++;
            if (count <= MAX_SANZU_EXILES) {
                configureSanzuExile(fleet, sanzu);
            }
        }
        return count;
    }

    /** A small Persean exploration patrol picked from a seed, for OrionSeededPatrols. */
    static CampaignFleetAPI createSeededLeagueExplorer(Random random, String id) {
        CampaignFleetAPI fleet = Global.getFactory().createEmptyFleet(
                Factions.PERSEAN, "Persean Exploration Patrol", true);
        FleetMemberAPI flagship = addReadyMember(fleet,
                SANZU_EXPLORER_ESCORTS[random.nextInt(SANZU_EXPLORER_ESCORTS.length)]);
        addReadyMember(fleet,
                SANZU_EXPLORER_SUPPORT[random.nextInt(SANZU_EXPLORER_SUPPORT.length)]);
        if (random.nextFloat() < 0.45f) {
            addReadyMember(fleet,
                    SANZU_EXPLORER_ESCORTS[random.nextInt(SANZU_EXPLORER_ESCORTS.length)]);
        }
        finishSmallFleet(fleet, flagship);
        fleet.setId(id);
        fleet.setName("Persean Exploration Patrol");
        fleet.setNoFactionInName(true);
        fleet.setTransponderOn(true);
        return fleet;
    }

    /** Same non-hostile flags as the former persistent exploration patrols. */
    static void configureSeededLeagueExplorer(CampaignFleetAPI fleet) {
        fleet.setFaction(Factions.PERSEAN, true);
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        memory.unset(MemFlags.MEMORY_KEY_MAKE_HOSTILE);
        memory.unset(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE);
        memory.unset(MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE);
        memory.unset(MemFlags.MEMORY_KEY_AVOID_PLAYER_SLOWLY);
        memory.set(MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE, true);
        memory.set(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE, true);
        memory.set(MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE, true);
        memory.set(MemFlags.MEMORY_KEY_MAKE_ALLOW_DISENGAGE, true);
        memory.set(MemFlags.MEMORY_KEY_NO_JUMP, true);
    }

    /**
     * Removes the persistent exploration patrols that the seeded patrols replace. Returns
     * true once none are left; a fleet in a battle or dialog waits for a later pass.
     */
    static boolean retireLegacyExplorers() {
        StarSystemAPI sanzu = OdysseyExpanseSystem.findSystemById(
                OdysseyExpanseSystem.SILENT_WAKE_ID);
        if (sanzu == null) return true;
        boolean done = true;
        for (CampaignFleetAPI fleet : new ArrayList<CampaignFleetAPI>(sanzu.getFleets())) {
            if (isPlayerControlledFleet(fleet)
                    || !fleet.getMemoryWithoutUpdate().getBoolean(SANZU_EXPLORER_MARKER)) continue;
            if (TroyArrivalScript.isFleetBusyForMutation(fleet)) {
                done = false;
                continue;
            }
            OdysseyPredatorScript.retireFleet(fleet);
        }
        return done;
    }

    private boolean spawnSanzuExile(
            StarSystemAPI sanzu,
            MemoryAPI memory) {
        CampaignFleetAPI fleet = Global.getFactory().createEmptyFleet(
                HegemonyExpeditionFaction.ID, "Hegemony Exile Patrol", true);
        FleetMemberAPI flagship = addBatteredExileMember(
                fleet,
                SANZU_EXILE_FRIGATES[
                        random.nextInt(SANZU_EXILE_FRIGATES.length)]);
        addBatteredExileMember(
                fleet,
                SANZU_EXILE_FRIGATES[
                        random.nextInt(SANZU_EXILE_FRIGATES.length)]);
        if (random.nextFloat() < 0.55f) {
            addBatteredExileMember(
                    fleet,
                    SANZU_EXILE_FRIGATES[
                            random.nextInt(SANZU_EXILE_FRIGATES.length)]);
        }
        if (random.nextFloat() < 0.3f) {
            flagship = addBatteredExileMember(fleet, "enforcer_Outdated");
        }
        finishSmallFleet(fleet, flagship);
        fleet.setId(nextFleetId(
                sanzu,
                memory,
                SANZU_EXILE_SERIAL,
                SANZU_EXILE_ID_PREFIX));
        fleet.setName("Hegemony Exile Patrol");
        fleet.setNoFactionInName(true);
        fleet.setTransponderOn(true);
        fleet.getMemoryWithoutUpdate().set(SANZU_EXILE_MARKER, true);
        sanzu.addEntity(fleet);
        placeSanzuPatrol(fleet);
        configureSanzuExile(fleet, sanzu);
        return true;
    }

    static FleetMemberAPI addReadyMember(
            CampaignFleetAPI fleet,
            String variantId) {
        FleetMemberAPI member = Global.getFactory().createFleetMember(
                FleetMemberType.SHIP, variantId);
        fleet.getFleetData().addFleetMember(member);
        member.getRepairTracker().setCR(
                member.getRepairTracker().getMaxCR());
        return member;
    }

    private FleetMemberAPI addBatteredExileMember(
            CampaignFleetAPI fleet,
            String variantId) {
        FleetMemberAPI member = Global.getFactory().createFleetMember(
                FleetMemberType.SHIP, variantId);
        fleet.getFleetData().addFleetMember(member);
        DModManager.addDMods(member, true, 1 + random.nextInt(2), random);
        DModManager.setDHull(member.getVariant());
        float maxCR = member.getRepairTracker().getMaxCR();
        member.getRepairTracker().setCR(
                Math.min(maxCR, 0.32f + random.nextFloat() * 0.27f));
        return member;
    }

    static void finishSmallFleet(
            CampaignFleetAPI fleet,
            FleetMemberAPI flagship) {
        if (flagship != null) fleet.getFleetData().setFlagship(flagship);
        fleet.getFleetData().setSyncNeeded();
        fleet.getFleetData().syncIfNeeded();
        fleet.updateCounts();
    }

    private void placeSanzuPatrol(CampaignFleetAPI fleet) {
        float angle = random.nextFloat() * 360f;
        float radius = 3800f + random.nextFloat() * 3800f;
        fleet.setLocation(
                (float) Math.cos(Math.toRadians(angle)) * radius,
                (float) Math.sin(Math.toRadians(angle)) * radius);
    }

    private void configureSanzuExile(
            CampaignFleetAPI fleet,
            StarSystemAPI sanzu) {
        // Count aided fleets until they leave Sanzu, but never replace their trip.
        if (ExileSupplyAid.hasReceivedAid(fleet)
                || TroyArrivalScript.isFleetBusyForMutation(fleet)) return;
        fleet.setFaction(HegemonyExpeditionFaction.ID, true);
        fleet.setNoAutoDespawn(true);
        fleet.setAbortDespawn(true);
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        memory.set(SANZU_EXILE_MARKER, true);
        boolean changedPosture = false;
        if (!memory.contains(SANZU_EXILE_AGGRESSIVE)) {
            memory.set(
                    SANZU_EXILE_AGGRESSIVE,
                    random.nextFloat() < 0.45f,
                    EXILE_POSTURE_MIN_DAYS
                            + random.nextFloat() * EXILE_POSTURE_RANDOM_DAYS);
            changedPosture = true;
        }
        boolean aggressive = memory.getBoolean(SANZU_EXILE_AGGRESSIVE);
        memory.set(MemFlags.MEMORY_KEY_NO_REP_IMPACT, true);
        memory.set(MemFlags.MEMORY_KEY_MAKE_ALLOW_DISENGAGE, true);
        memory.set(MemFlags.MEMORY_KEY_NO_JUMP, true);
        memory.unset(MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE);
        if (aggressive) {
            memory.unset(MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE);
            memory.unset(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE);
            memory.unset(MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE);
            memory.unset(MemFlags.MEMORY_KEY_AVOID_PLAYER_SLOWLY);
            memory.set(MemFlags.MEMORY_KEY_MAKE_HOSTILE, true);
            memory.set(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, true);
        } else {
            memory.unset(MemFlags.MEMORY_KEY_MAKE_HOSTILE);
            memory.unset(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE);
            memory.set(MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE, true);
            memory.set(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE, true);
            memory.set(MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE, true);
            memory.set(MemFlags.MEMORY_KEY_AVOID_PLAYER_SLOWLY, true);
        }
        String actionText = aggressive ? "seizing supplies" : "avoiding contact";
        if (changedPosture || fleet.getCurrentAssignment() == null) {
            fleet.clearAssignments();
            fleet.addAssignment(
                    FleetAssignment.PATROL_SYSTEM,
                    sanzu.getCenter(),
                    1000000f,
                    actionText);
        } else if (fleet.getCurrentAssignment().getAssignment()
                        == FleetAssignment.PATROL_SYSTEM
                && fleet.getCurrentAssignment().getTarget() == sanzu.getCenter()) {
            fleet.getCurrentAssignment().setActionText(actionText);
        }
    }

    private static String nextFleetId(
            StarSystemAPI system,
            MemoryAPI memory,
            String serialKey,
            String prefix) {
        int serial = memory.contains(serialKey)
                ? memory.getInt(serialKey) : 0;
        while (system.getEntityById(prefix + serial) != null) serial++;
        memory.set(serialKey, serial + 1);
        return prefix + serial;
    }

    private void scheduleNextSpawn(
            MemoryAPI memory,
            String key,
            float elapsedDays) {
        memory.set(
                key,
                elapsedDays + SANZU_PATROL_RESPAWN_MIN_DAYS
                        + random.nextFloat()
                                * SANZU_PATROL_RESPAWN_RANDOM_DAYS);
    }

    private void ensureHegemonyExpedition(
            MemoryAPI memory,
            float elapsedDays) {
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(
                OdysseyExpanseSystem.SYSTEM_ID);
        if (alpha == null) return;

        SectorEntityToken existing = armadaToken(alpha);
        if (existing != null) {
            CampaignFleetAPI fleet = existing instanceof CampaignFleetAPI
                    ? (CampaignFleetAPI) existing : null;
            if (fleet == null
                    || isPlayerControlledFleet(fleet)
                    || !fleet.getMemoryWithoutUpdate().getBoolean(
                            HEGEMONY_MARKER)) {
                if (!memory.getBoolean(HEGEMONY_CANONICAL_ID_BLOCKED_V1)) {
                    Global.getLogger(OdysseyStrandedFleetsScript.class).error(
                            "Hegemony expedition ID is claimed by "
                                    + "incompatible serialized state; "
                                    + "suppressing reconstruction");
                }
                memory.set(HEGEMONY_CANONICAL_ID_BLOCKED_V1, true);
                return;
            }
            memory.set(HEGEMONY_ARRIVED, true);
            SectorEntityToken camp = memory.getBoolean(HefStations.PALATINE_REPORTED)
                    && memory.getBoolean(HefArmadaYard.FINAL_ASSEMBLED) && HegemonyExpeditionQuest.isActive()
                    ? DriftingWallEncounter.find() : ensureHegemonyCampAnchor(alpha);
            if (TroyArrivalScript.isFleetBusyForMutation(fleet)) return;
            // Retire surrendered tankers only after the encounter releases the fleet.
            // Daud's intact armada still transfers to Ithaca.
            if (memory.getBoolean(HegemonyExpeditionQuest.DEFEATED)
                    && memory.getBoolean(HegemonyExpeditionQuest.VOSS_ARRESTED)
                    && memory.getBoolean(HefArmadaYard.FINAL_ASSEMBLED) && Misc.isFleetCivOnly(fleet)) {
                fleet.despawn(FleetDespawnReason.OTHER, null);
                return;
            }
            if (!fleet.isEmpty() && (camp != null || memory.getBoolean(HegemonyExpeditionQuest.VOSS_ARRESTED))) {
                configureHegemonyCamp(fleet, camp);
            } else if (camp == null && memory.getBoolean(HefStations.PALATINE_LOST)) {
                releaseStationOrbit(fleet);
            }
            return;
        }
        if (memory.getBoolean(HEGEMONY_ARRIVED)
                || !isHegemonyArrivalUnlocked()) {
            return;
        }

        SectorEntityToken camp = ensureHegemonyCampAnchor(alpha);
        if (camp == null) return;
        // Open the expedition and its patrols now. The yard deploys Voss at 100.
        memory.set(HEGEMONY_ARRIVED, true);
        OdysseyExpanseSystem.configureHegemonyFobBattlestation(camp, true);

        // The expedition's Intel entry announces arrival during the same upkeep.
    }

    /** Gives a new armada its identity and puts it on guard beside the forward base. */
    static void placeHegemonyArmada(CampaignFleetAPI fleet, StarSystemAPI alpha, SectorEntityToken camp) {
        fleet.setId(HEGEMONY_FLEET_ID);
        fleet.setName(HEGEMONY_ARMADA_NAME);
        fleet.setNoFactionInName(true);
        fleet.setTransponderOn(true);
        fleet.getMemoryWithoutUpdate().set(HEGEMONY_MARKER, true);
        fleet.getMemoryWithoutUpdate().set(HEGEMONY_COMPOSITION_V3, true);
        alpha.addEntity(fleet);
        fleet.setLocation(camp.getLocation().x - 900f, camp.getLocation().y);
        configureHegemonyCamp(fleet, camp);
    }

    static boolean isPerseanArrivalUnlocked() {
        return MenelausTrial.isAccepted()
                && MenelausTrial.isLaborReported(
                        MenelausTrial.LABOR_MOTHERSHIPS);
    }

    static boolean isHegemonyArrivalUnlocked() {
        return MenelausTrial.isAccepted()
                && MenelausTrial.isLaborReported(
                        MenelausTrial.LABOR_WALL);
    }

    /**
     * Voss's armada, built with vanilla SDFHegemony's recipe for the Core Worlds Armada
     * that patrols Aztlan: maximum fleet size at 1.25x, a large patrol, warships only,
     * officers on every ship, and the XIV variants. Ordinary ships roll 0–1 D-mods
     * before the loss of Cambra. Voss flies a Legion XIV with eight
     * S-mods; it is tagged no_autofit so the vanilla inflater leaves it as built.
     */
    static CampaignFleetAPI createHegemonyArmada(StarSystemAPI alpha, Random random) {
        PersonAPI voss = getOrCreateVoss();
        FleetCreatorMission m = new FleetCreatorMission(random);
        m.beginFleet();
        m.triggerCreateFleet(FleetSize.MAXIMUM, FleetQuality.DEFAULT,
                Factions.HEGEMONY, FleetTypes.PATROL_LARGE, alpha.getLocation());
        m.getPreviousCreateFleetAction().qualityOverride = HefArmadaYard.ARMADA_QUALITY;
        m.triggerSetFleetSizeFraction(1.25f);
        m.triggerSetFleetOfficers(OfficerNum.ALL_SHIPS, OfficerQuality.HIGHER);
        m.triggerSetFleetDoctrineComp(5, 0, 0);
        if (voss != null) m.triggerSetFleetCommander(voss);
        m.triggerFleetAddCommanderSkill(Skills.COORDINATED_MANEUVERS, 1);
        m.triggerFleetAddCommanderSkill(Skills.TACTICAL_DRILLS, 1);
        m.triggerFleetAddCommanderSkill(Skills.CREW_TRAINING, 1);
        m.triggerFleetAddCommanderSkill(Skills.CARRIER_GROUP, 1);
        m.triggerFleetAddCommanderSkill(Skills.OFFICER_TRAINING, 1);
        m.triggerFleetSetName(HEGEMONY_ARMADA_NAME);
        m.triggerFleetSetNoFactionInName();
        CampaignFleetAPI fleet = m.createFleet();
        if (fleet == null || fleet.isEmpty()) return null;

        FleetMemberAPI legion = null;
        for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
            String hull = member.getHullId();
            if ("legion".equals(hull)) {
                if (legion == null) legion = member;
                setStockVariant(member, VOSS_FLAGSHIP_VARIANT);
            } else if ("onslaught".equals(hull)) {
                setStockVariant(member, "onslaught_xiv_Elite");
            } else if ("eagle".equals(hull)) {
                setStockVariant(member, "eagle_xiv_Elite");
            } else if ("falcon".equals(hull)) {
                setStockVariant(member, random.nextFloat() < 0.5f
                        ? "falcon_xiv_Elite" : "falcon_xiv_Escort");
            } else if ("dominator".equals(hull)) {
                setStockVariant(member, "dominator_XIV_Elite");
            } else if ("enforcer".equals(hull)) {
                setStockVariant(member, "enforcer_XIV_Elite");
            }
        }
        if (legion == null) {
            legion = Global.getFactory().createFleetMember(
                    FleetMemberType.SHIP, VOSS_FLAGSHIP_VARIANT);
            fleet.getFleetData().addFleetMember(legion);
        }
        ShipVariantAPI flagshipVariant =
                Global.getSettings().getVariant(VOSS_FLAGSHIP_VARIANT).clone();
        flagshipVariant.setSource(VariantSource.REFIT);
        flagshipVariant.addTag(Tags.TAG_NO_AUTOFIT);
        addLegionSMods(flagshipVariant);
        legion.setVariant(flagshipVariant, false, false);
        fleet.getMemoryWithoutUpdate().set(VOSS_REFIT, true);

        FleetMemberAPI previous = fleet.getFlagship();
        if (previous != null && previous != legion) {
            previous.setCaptain(legion.getCaptain());
            previous.setFlagship(false);
        }
        fleet.getFleetData().setFlagship(legion);
        if (voss != null) {
            legion.setCaptain(voss);
            fleet.setCommander(voss);
        }
        legion.getRepairTracker().setCR(legion.getRepairTracker().getMaxCR());
        fleet.getFleetData().setSyncNeeded();
        fleet.getFleetData().syncIfNeeded();
        fleet.updateCounts();
        fleet.setFaction(HegemonyExpeditionFaction.ID, true);
        return fleet;
    }

    /** Vanilla SDFHegemony's XIV swap; the inflater applies quality to it later. */
    private static void setStockVariant(FleetMemberAPI member, String variantId) {
        member.setVariant(Global.getSettings().getVariant(variantId), false, false);
    }

    private static final String VOSS_REFIT = "$chief_navigator_voss_legion_refit_v1";

    static void addLegionSMods(ShipVariantAPI variant) {
        for (String mod : new String[] {"heavyarmor", "armoredweapons", "expanded_deck_crew",
                "eccm", "turretgyros", "hardenedshieldemitter", "fluxdistributor", "blast_doors"}) {
            variant.addPermaMod(mod, true);
        }
    }

    /** Bring a saved Legion up to date without changing its weapons, CR, damage or escorts. */
    static void refitVoss(CampaignFleetAPI fleet, PersonAPI voss) {
        if (fleet.getMemoryWithoutUpdate().getBoolean(VOSS_REFIT)) return;
        FleetMemberAPI legion = fleet.getFlagship();
        if (legion == null || legion.getVariant() == null || legion.getHullSpec() == null
                || !"legion_xiv".equals(legion.getHullSpec().getHullId())) return;
        ShipVariantAPI variant = legion.getVariant().clone();
        variant.setSource(VariantSource.REFIT);
        variant.addTag(Tags.TAG_NO_AUTOFIT);
        addLegionSMods(variant);
        legion.setVariant(variant, false, true);
        legion.setCaptain(voss);
        fleet.forceSync();
        fleet.getMemoryWithoutUpdate().set(VOSS_REFIT, true);
    }

    private static SectorEntityToken ensureHegemonyCampAnchor(
            StarSystemAPI system) {
        return OdysseyExpanseSystem.findHegemonyFobBattlestation(system);
    }

    /**
     * Turns Alpha Odyssey's abandoned battlestation into the expedition FOB
     * and maintains its hostile route-security cordon at Foxtrot Terminus.
     */
    private void maintainHegemonyInfrastructure(
            MemoryAPI sectorMemory) {
        if (sectorMemory.getBoolean(
                HEGEMONY_CANONICAL_ID_BLOCKED_V1)) return;
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(
                OdysseyExpanseSystem.SYSTEM_ID);
        if (alpha == null) return;

        // Patrol reductions, the report at Ithaca and the final muster still run after Palatine is gone.
        if (!sectorMemory.getBoolean(HEGEMONY_ARRIVED)) return;
        if (!sectorMemory.getBoolean(HefStations.PALATINE_LOST) && ensureHegemonyCampAnchor(alpha) == null) return;
        // Vanilla SeededFleetManager: real fleets only within 1 LY of Alpha Odyssey.
        OrionSeededPatrols.ensureInstalled(alpha, HEGEMONY_PATROL_KEY,
                OrionSeededPatrols.Kind.HEGEMONY, HEGEMONY_PATROL_COUNT,
                "enforcing the expedition's requisitions", 10f, 20f);

        // The Foxtrot cordon is seeded too. Saves that still carry the three
        // persistent patrols retire them first, so the two never overlap.
        if (!sectorMemory.getBoolean(FOXTROT_PATROLS_SEEDED)) {
            if (!retireLegacyFoxtrotPatrols(alpha)) return;
            sectorMemory.set(FOXTROT_PATROLS_SEEDED, true);
        }
        OrionSeededPatrols.ensureInstalled(alpha, FOXTROT_PATROL_KEY,
                OrionSeededPatrols.Kind.FOXTROT, FOXTROT_PATROL_COUNT,
                "guarding the route to Waypoint Troy", 10f, 20f);

        // Supply depots and haulers in Alpha, and the manned Pagasae shipyard
        // and cryosleeper.
        HegemonyExpeditionSites.maintain(alpha);
        // One Intel entry follows contact, hostility and the outcome.
        HegemonyExpeditionQuest.sync(null);
        // Patrols and crews that have had their say leave the player alone.
        HefPatrolHails.sync();
    }

    /**
     * Despawns the former persistent Foxtrot Terminus patrols. Returns true once none
     * are left; a fleet in a battle or dialog waits for a later pass.
     */
    private static boolean retireLegacyFoxtrotPatrols(StarSystemAPI alpha) {
        boolean done = true;
        for (CampaignFleetAPI fleet : new ArrayList<CampaignFleetAPI>(alpha.getFleets())) {
            MemoryAPI memory = fleet.getMemoryWithoutUpdate();
            if (isPlayerControlledFleet(fleet)
                    || !memory.getBoolean(HEGEMONY_TROY_PATROL_MARKER)
                    || memory.contains(OrionSeededPatrols.SEEDED_PATROL_MARKER)) continue;
            if (TroyArrivalScript.isFleetBusyForMutation(fleet)) {
                done = false;
                continue;
            }
            OdysseyPredatorScript.retireFleet(fleet);
        }
        return done;
    }

    private static CampaignFleetAPI createHegemonyTroyPatrol() {
        CampaignFleetAPI fleet = Global.getFactory().createEmptyFleet(
                HegemonyExpeditionFaction.ID,
                "Foxtrot Terminus Patrol",
                true);
        FleetMemberAPI flagship = addReadyMember(
                fleet, "enforcer_XIV_Elite");
        addReadyMember(fleet, "vanguard_Attack");
        addReadyMember(fleet, "wolf_hegemony_Assault");
        addReadyMember(fleet, "lasher_Standard");
        finishSmallFleet(fleet, flagship);
        return fleet;
    }

    /** A Foxtrot Terminus patrol from a seed: the same fixed four-ship roster. */
    static CampaignFleetAPI createSeededFoxtrotPatrol(Random random, String id) {
        CampaignFleetAPI fleet = createHegemonyTroyPatrol();
        if (fleet == null || fleet.isEmpty()) return null;
        fleet.setId(id);
        fleet.setName("Foxtrot Terminus Patrol");
        fleet.setNoFactionInName(true);
        fleet.setTransponderOn(true);
        return fleet;
    }

    /**
     * Personally hostile cordon on the Foxtrot Terminus. The Troy patrol marker keeps
     * Voss's requisition dialogue; passage uses the same expiring vanilla flags as the
     * other seeded expedition patrols.
     */
    static void configureSeededFoxtrotPatrol(CampaignFleetAPI fleet) {
        fleet.setFaction(HegemonyExpeditionFaction.ID, true);
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        memory.set(HEGEMONY_TROY_PATROL_MARKER, true);
        memory.set(MemFlags.MEMORY_KEY_PATROL_FLEET, true);
        memory.set(MemFlags.MEMORY_KEY_NO_JUMP, true);
        memory.unset(MemFlags.MEMORY_KEY_NO_REP_IMPACT);
        memory.set(MemFlags.MEMORY_KEY_MAKE_ALLOW_DISENGAGE, true);
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_HOSTILE,
                HEGEMONY_PATROL_REASON, true, -1f);
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE,
                HEGEMONY_PATROL_REASON, true, -1f);
        applyHegemonyPassage(fleet);
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(
                OdysseyExpanseSystem.SYSTEM_ID);
        SectorEntityToken terminus = alpha == null
                ? null : OdysseyExpanseSystem.findEntry(alpha);
        if (terminus == null) return;
        fleet.clearAssignments();
        fleet.addAssignment(FleetAssignment.GO_TO_LOCATION, terminus, 1000f,
                "taking station at Foxtrot Terminus");
        fleet.addAssignment(FleetAssignment.ORBIT_AGGRESSIVE, terminus, 1000000f,
                "guarding the route to Waypoint Troy");
        HegemonyExpeditionQuest.applyStandDown(fleet);
    }

    private static void configureHegemonyCamp(
            CampaignFleetAPI fleet,
            SectorEntityToken camp) {
        if (TroyArrivalScript.isFleetBusyForMutation(fleet)) return;
        if (Global.getSector().getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionQuest.VOSS_ARRESTED)) {
            postArmadaAtIthaca(fleet);
            return;
        }
        EncounterCombatChatter.configure(fleet, EncounterCombatChatter.HEGEMONY);
        // Voss's theme was removed; armadas saved while it was set drop the stale cue.
        if ("chief_navigator_voss_theme".equals(fleet.getMemoryWithoutUpdate().getString(
                com.fs.starfarer.api.impl.MusicPlayerPluginImpl.COMBAT_MUSIC_SET_MEM_KEY))) {
            fleet.getMemoryWithoutUpdate().unset(
                    com.fs.starfarer.api.impl.MusicPlayerPluginImpl.COMBAT_MUSIC_SET_MEM_KEY);
        }
        fleet.setFaction(HegemonyExpeditionFaction.ID, true);
        fleet.setNoAutoDespawn(true);
        fleet.setAbortDespawn(true);
        fleet.getMemoryWithoutUpdate().set(HEGEMONY_MARKER, true);
        fleet.getMemoryWithoutUpdate().set(HEGEMONY_COMPOSITION_V3, true);
        configureHegemonyAdmiral(fleet);
        fleet.getMemoryWithoutUpdate().unset(
                MemFlags.MEMORY_KEY_NO_REP_IMPACT);

        boolean atWall = DriftingWallEncounter.occupied(camp);
        // Short of vanilla Hostile a paid certificate counts, whatever the player's standing.
        boolean grace = (!HegemonyExpeditionQuest.isHefHostile()
                && fleet.getMemoryWithoutUpdate().getBoolean(
                        HEGEMONY_TRIBUTE_GRACE))
                || HegemonyExpeditionQuest.isStoodDown();
        MemoryAPI local = fleet.getMemoryWithoutUpdate();
        if (grace) {
            local.unset(MemFlags.MEMORY_KEY_MAKE_HOSTILE);
            local.set(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE, true);
        } else {
            local.unset(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE);
            local.set(MemFlags.MEMORY_KEY_MAKE_HOSTILE, true);
        }
        guardStation(fleet, camp, atWall ? "guarding the Drifting Wall" : "guarding the forward base");
        HegemonyExpeditionQuest.applyStandDown(fleet);
    }

    /** Keep the original armada, including Country Home, throughout its voyage and on reload. */
    static SectorEntityToken armadaToken(StarSystemAPI alpha) {
        SectorEntityToken fleet = alpha == null ? null : alpha.getEntityById(HEGEMONY_FLEET_ID);
        if (fleet != null || !Global.getSector().getMemoryWithoutUpdate()
                .getBoolean(HegemonyExpeditionQuest.VOSS_ARRESTED)) return fleet;
        StarSystemAPI destination = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.ASHEN_VERGE_ID);
        if (destination != null) fleet = destination.getEntityById(HEGEMONY_FLEET_ID);
        // The fleet can be between systems. Only search other locations while it is away.
        return fleet != null ? fleet : Global.getSector().getEntityById(HEGEMONY_FLEET_ID);
    }

    /** Daud's order changes the armada's station. Retry on upkeep if the fleet is busy. */
    static void postArmadaAtIthaca(CampaignFleetAPI fleet) {
        if (TroyArrivalScript.isFleetBusyForMutation(fleet) || !isHegemonyExpedition(fleet)
                || !HEGEMONY_FLEET_ID.equals(fleet.getId())) return;
        relieveCommand(fleet);
        fleet.setNoAutoDespawn(true);
        fleet.setAbortDespawn(true);
        releaseStationOrbit(fleet);
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        memory.unset(MemFlags.MEMORY_KEY_NO_JUMP);
        memory.unset(MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE);
        memory.unset(MemFlags.MEMORY_KEY_MAKE_HOSTILE);
        memory.unset(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE);
        memory.set(MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE, true);
        HegemonyExpeditionQuest.applyStandDown(fleet);
        SectorEntityToken ithaca = OdysseyExpanseSystem.getFobIthaca();
        if (ithaca == null) return;
        boolean arrived = fleet.getContainingLocation() == ithaca.getContainingLocation();
        ensureHegemonyAssignment(fleet, arrived ? FleetAssignment.ORBIT_PASSIVE : FleetAssignment.GO_TO_LOCATION,
                ithaca, arrived ? "orbiting FOB Ithaca" : "bound for FOB Ithaca");
    }

    /** True once the Hegemony expedition has arrived in Alpha Odyssey (after Labor III). */
    static boolean hasHegemonyArrived() {
        return Global.getSector() != null
                && Global.getSector().getMemoryWithoutUpdate().getBoolean(HEGEMONY_ARRIVED);
    }

    /** True once the HEF has arrived and Voss's armada no longer exists. */
    static boolean isHegemonyArmadaDestroyed() {
        if (!Global.getSector().getMemoryWithoutUpdate().getBoolean(HEGEMONY_ARRIVED)) return false;
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(
                OdysseyExpanseSystem.SYSTEM_ID);
        if (alpha == null) return false;
        SectorEntityToken armada = armadaToken(alpha);
        return !(armada instanceof CampaignFleetAPI)
                || !((CampaignFleetAPI) armada).isAlive()
                || ((CampaignFleetAPI) armada).isEmpty();
    }

    static void relieveCommand(CampaignFleetAPI fleet) {
        if (!isHegemonyExpedition(fleet) || !HEGEMONY_FLEET_ID.equals(fleet.getId())) return;
        MemoryAPI local = fleet.getMemoryWithoutUpdate();
        String relieved = "$chief_navigator_hef_command_relieved";
        if (local.getBoolean(relieved)) return;
        PersonAPI replacement = Global.getSector().getFaction(Factions.HEGEMONY).createRandomPerson();
        replacement.setFaction(HegemonyExpeditionFaction.ID);
        replacement.setRankId(Ranks.SPACE_CAPTAIN);
        replacement.setPostId(Ranks.POST_FLEET_COMMANDER);
        AviEagle.handOver(fleet);
        for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
            if (member.getCaptain() != null && VOSS_PERSON_ID.equals(member.getCaptain().getId())) {
                member.setCaptain(replacement);
            }
        }
        fleet.setCommander(replacement);
        fleet.forceSync();
        local.set(relieved, true);
    }

    private static void configureHegemonyAdmiral(CampaignFleetAPI fleet) {
        if (Global.getSector().getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionQuest.VOSS_ARRESTED)) {
            relieveCommand(fleet);
            return;
        }
        PersonAPI voss = getOrCreateVoss();
        if (voss != null) {
            fleet.setCommander(voss);
            refitVoss(fleet, voss);
        }
    }

    private static final String ON_STATION = "$chief_navigator_guarding_station";

    /** Keep these two command fleets on their station's moving orbit. Passive fleet AI
     * alone can still break orbit to flee, so let the orbit control campaign movement. */
    static void guardStation(CampaignFleetAPI fleet, SectorEntityToken station, String action) {
        if (station == null || TroyArrivalScript.isFleetBusyForMutation(fleet)
                || fleet.getContainingLocation() != station.getContainingLocation()) return;
        MemoryAPI local = fleet.getMemoryWithoutUpdate();
        local.unset(MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE);
        local.unset(MemFlags.MEMORY_KEY_PURSUE_PLAYER);
        local.unset(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE);
        local.set(MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE, true);
        local.set(MemFlags.MEMORY_KEY_NO_JUMP, true);
        ensureHegemonyAssignment(fleet, FleetAssignment.ORBIT_PASSIVE, station, action);
        fleet.setDoNotAdvanceAI(true);
        float radius = station.getRadius() + fleet.getRadius() + 20f;
        if (local.getBoolean(ON_STATION) && fleet.getOrbit() != null && fleet.getOrbitFocus() == station
                && Math.abs(fleet.getCircularOrbitRadius() - radius) < 1f) return;
        float angle = Misc.getAngleInDegreesStrict(station.getLocation(), fleet.getLocation());
        var point = OrionSeededPatrols.offset(station.getLocation(), angle, radius);
        fleet.setLocation(point.x, point.y);
        fleet.setVelocity(0f, 0f);
        fleet.setCircularOrbit(station, angle, radius, radius / 35f);
        local.set(ON_STATION, true);
    }

    private static void releaseStationOrbit(CampaignFleetAPI fleet) {
        MemoryAPI local = fleet.getMemoryWithoutUpdate();
        if (!local.getBoolean(ON_STATION)) return;
        local.unset(ON_STATION);
        fleet.setOrbit(null);
        fleet.setDoNotAdvanceAI(null);
        fleet.clearAssignments();
    }

    private static void ensureHegemonyAssignment(
            CampaignFleetAPI fleet,
            FleetAssignment assignment,
            SectorEntityToken target,
            String actionText) {
        if (TroyArrivalScript.isFleetBusyForMutation(fleet)) return;
        if (target == null) return;
        if (fleet.getCurrentAssignment() != null
                && fleet.getCurrentAssignment().getAssignment() == assignment
                && fleet.getCurrentAssignment().getTarget() == target) {
            fleet.getCurrentAssignment().setActionText(actionText);
            return;
        }
        fleet.clearAssignments();
        fleet.addAssignment(
                assignment,
                target,
                1000000f,
                actionText);
    }

    private static boolean isPlayerControlledFleet(CampaignFleetAPI fleet) {
        return fleet != null && (fleet.isPlayerFleet()
                || Global.getSector() != null
                        && fleet == Global.getSector().getPlayerFleet());
    }

    public static boolean isHegemonyExpedition(SectorEntityToken target) {
        return target instanceof CampaignFleetAPI
                && !isPlayerControlledFleet((CampaignFleetAPI) target)
                && (HEGEMONY_FLEET_ID.equals(target.getId())
                        && target.getMemoryWithoutUpdate().getBoolean(HEGEMONY_MARKER)
                    || target.getMemoryWithoutUpdate().getBoolean(HEGEMONY_TROY_PATROL_MARKER));
    }

    public static boolean isRescueEscortCandidate(SectorEntityToken target) {
        return target instanceof CampaignFleetAPI
                && !isPlayerControlledFleet((CampaignFleetAPI) target)
                && target.getMemoryWithoutUpdate().getBoolean(
                        SANZU_EXILE_MARKER);
    }

    /** Persistent identity shared by the Labor III conference and fleet. */
    public static PersonAPI getOrCreateVoss() {
        ImportantPeopleAPI people = Global.getSector().getImportantPeople();
        MemoryAPI sectorMemory = Global.getSector().getMemoryWithoutUpdate();
        PersonAPI voss = people.getPerson(VOSS_PERSON_ID);
        if (voss == null) {
            if (sectorMemory.getBoolean(VOSS_CREATION_LATCH)) return null;
            sectorMemory.set(VOSS_CREATION_LATCH, true);
            voss = Global.getFactory().createPerson();
            voss.setId(VOSS_PERSON_ID);
            voss.setName(new FullName(
                    "Oren", "Voss", FullName.Gender.MALE));
            voss.setGender(FullName.Gender.MALE);
            voss.setFaction(HegemonyExpeditionFaction.ID);
            voss.setRankId(Ranks.SPACE_ADMIRAL);
            voss.setPostId(Ranks.POST_FLEET_COMMANDER);
            voss.setImportance(PersonImportance.HIGH);
            voss.setPersonality(Personalities.AGGRESSIVE);
            voss.setPortraitSprite(Global.getSettings().getSpriteName(
                    "characters", "chief_navigator_voss"));
            voss.getMemoryWithoutUpdate().set(VOSS_OWNER_MARKER, true);
            people.addPerson(voss);
        } else if (!voss.getMemoryWithoutUpdate().getBoolean(
                VOSS_OWNER_MARKER)) {
            sectorMemory.set(VOSS_CREATION_LATCH, true);
            return null;
        } else {
            sectorMemory.set(VOSS_CREATION_LATCH, true);
        }
        voss.setFaction(HegemonyExpeditionFaction.ID);
        chiefnavigator.skills.VossSkills.train(voss.getStats());
        return voss;
    }

    /** Prevents the save-migration fallback from replaying the conference. */
    public static void markIthacaCommandSceneShown() {
        if (Global.getSector() != null) {
            Global.getSector().getMemoryWithoutUpdate().set(
                    HEGEMONY_ITHACA_SCENE_SHOWN, true);
        }
    }

    /**
     * Fourteen days of safe passage, for a donation at the forward base or a paid
     * patrol demand: the armada and Foxtrot patrols through the existing certificate,
     * and every live seeded patrol through vanilla's non-hostile flag.
     */
    public static void grantHegemonyPassage() {
        if (Global.getSector() == null) return;
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(
                OdysseyExpanseSystem.SYSTEM_ID);
        SectorEntityToken armada = armadaToken(alpha);
        if (armada instanceof CampaignFleetAPI && isHegemonyExpedition(armada)) {
            grantHegemonyTributeGrace((CampaignFleetAPI) armada);
        } else {
            Global.getSector().getMemoryWithoutUpdate().set(
                    HEGEMONY_TRIBUTE_GRACE, true, HEGEMONY_TRIBUTE_GRACE_DAYS);
        }
        // One payment covers every patrol, wherever it was made.
        for (String id : new String[] {OdysseyExpanseSystem.SYSTEM_ID, OdysseyExpanseSystem.PAGASAE_ID}) {
            StarSystemAPI system = OdysseyExpanseSystem.findSystemById(id);
            if (system == null) continue;
            for (CampaignFleetAPI fleet : system.getFleets()) {
                if (isSeededHegemonyPatrol(fleet)) applyHegemonyPassage(fleet);
            }
        }
    }

    /** Either seeded expedition kind: the roaming patrols or the Foxtrot cordon. */
    static boolean isSeededHegemonyPatrol(CampaignFleetAPI fleet) {
        if (fleet == null) return false;
        String key = fleet.getMemoryWithoutUpdate().getString(
                OrionSeededPatrols.SEEDED_PATROL_MARKER);
        return HEGEMONY_PATROL_KEY.equals(key) || FOXTROT_PATROL_KEY.equals(key)
                || HegemonyExpeditionSites.PAGASAE_PATROL_KEY.equals(key);
    }

    /** Vanilla MakeOtherFleetNonHostile flags, lasting as long as the certificate. */
    static void applyHegemonyPassage(CampaignFleetAPI fleet) {
        MemoryAPI sector = Global.getSector().getMemoryWithoutUpdate();
        if (!sector.getBoolean(HEGEMONY_TRIBUTE_GRACE)
                || HegemonyExpeditionQuest.isHefHostile()) return;
        float days = sector.getExpire(HEGEMONY_TRIBUTE_GRACE);
        if (days <= 0f) days = HEGEMONY_TRIBUTE_GRACE_DAYS;
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE,
                HEGEMONY_PASSAGE_REASON, true, days);
        memory.set(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE, true, days);
    }

    /** Combat with the expedition ends a seeded patrol's passage at once. */
    static void revokeHegemonyPassage(CampaignFleetAPI fleet) {
        if (!isSeededHegemonyPatrol(fleet)) return;
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE,
                HEGEMONY_PASSAGE_REASON, false, 0f);
        memory.unset(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE);
    }

    /**
     * A small Hegemony patrol from a seed, for OrionSeededPatrols: vanilla
     * FleetFactoryV3 with Hegemony doctrine and battered quality, then moved to the
     * expedition's faction. The same seed builds the same fleet.
     */
    static CampaignFleetAPI createSeededHegemonyPatrol(Random random, String id) {
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(
                OdysseyExpanseSystem.SYSTEM_ID);
        Vector2f locInHyper = alpha == null ? new Vector2f() : alpha.getLocation();
        float combatPoints = 30f + 10f * random.nextInt(4);
        FleetParamsV3 params = new FleetParamsV3(locInHyper, Factions.HEGEMONY,
                null, FleetTypes.PATROL_MEDIUM, combatPoints,
                0f, 0f, 0f, 0f, 0f, -0.5f);
        params.random = random;
        CampaignFleetAPI fleet = FleetFactoryV3.createFleet(params);
        if (fleet == null || fleet.isEmpty()) return null;
        fleet.setFaction(HegemonyExpeditionFaction.ID, true);
        fleet.setId(id);
        fleet.setName("Expeditionary Patrol");
        fleet.setNoFactionInName(true);
        fleet.setTransponderOn(true);
        return fleet;
    }

    /**
     * Personally hostile and aggressive like a Luddic Path patrol, so it closes and
     * hails with the demand from rules.csv; non-hostile while passage holds.
     */
    static void configureSeededHegemonyPatrol(CampaignFleetAPI fleet) {
        fleet.setFaction(HegemonyExpeditionFaction.ID, true);
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_HOSTILE,
                HEGEMONY_PATROL_REASON, true, -1f);
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE,
                HEGEMONY_PATROL_REASON, true, -1f);
        memory.set(MemFlags.MEMORY_KEY_NO_JUMP, true);
        memory.set(MemFlags.MEMORY_KEY_MAKE_ALLOW_DISENGAGE, true);
        applyHegemonyPassage(fleet);
        HegemonyExpeditionQuest.applyStandDown(fleet);
    }

    /** The armada's certificate; patrols receive theirs from grantHegemonyPassage. */
    private static void grantHegemonyTributeGrace(CampaignFleetAPI fleet) {
        if (fleet == null) return;
        fleet.getMemoryWithoutUpdate().set(
                HEGEMONY_TRIBUTE_GRACE,
                true,
                HEGEMONY_TRIBUTE_GRACE_DAYS);
        if (Global.getSector() != null) {
            Global.getSector().getMemoryWithoutUpdate().set(
                    HEGEMONY_TRIBUTE_GRACE,
                    true,
                    HEGEMONY_TRIBUTE_GRACE_DAYS);
        }
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(
                OdysseyExpanseSystem.SYSTEM_ID);
        if (alpha != null) {
            configureHegemonyCamp(
                    fleet,
                    ensureHegemonyCampAnchor(alpha));
        }
    }

    @Override public boolean isDone() { return false; }
    @Override public boolean runWhilePaused() { return false; }
}
