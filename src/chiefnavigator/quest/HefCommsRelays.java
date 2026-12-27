package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.fleets.FleetFactoryV3;
import com.fs.starfarer.api.impl.campaign.fleets.FleetParamsV3;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.FleetTypes;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.util.Misc;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.lwjgl.util.vector.Vector2f;

/**
 * Breaking the HEF's encryption. Once the HEF arrive, an Expeditionary Comm Relay stands in
 * the Odyssey Expanse and another in Pagasae, each guarded by a Communications Fleet
 * (OrionSeededPatrols.Kind.HEF_COMMS). Relays and guards carry vanilla's "!" marker until
 * the player has a sample.
 *
 * The relays are vanilla comm relays with one more option, "Extract comms sample" (rules.csv
 * chiefNavigatorHefRelay*), blocked like vanilla's own while an HEF or hostile fleet nearby
 * is tracking the player. Sinni breaks the encryption at the relay and intercepts HEF combat chatter.
 *
 * A battle against a Communications Fleet near a jump anchor gets a Task Force Peregrinus jump-in
 * (HefBattleReinforcements.isAlwaysReinforced) while Cambra Peregrini stands.
 */
public final class HefCommsRelays {
    public static final String SAMPLE_ID = "chief_navigator_hef_comms_sample";
    /** Entity memory of both relays; rules.csv reads it. */
    static final String RELAY_KEY = "$chiefNavigatorHefRelay";
    /** Fleet memory: the ID of the relay a Communications Fleet guards. */
    static final String GUARD_KEY = "$chief_navigator_hef_comms_fleet";
    static final String BUILT = "$chief_navigator_hef_relays_built_v1";
    static final String BUILT_PAGASAE = "$chief_navigator_hef_relay_pagasae_built_v1";
    static final String SAMPLE_TAKEN = "$chief_navigator_hef_comms_sample_taken_v1";
    public static final String ENCRYPTION_BROKEN = "$chief_navigator_hef_encryption_broken_v1";

    static final String PATROL_KEY = "alpha_hef_comms";
    static final String PAGASAE_PATROL_KEY = "pagasae_hef_comms";
    static final String RELAY_TYPE = "chief_navigator_hef_comm_relay";
    static final String RELAY_PREFIX = "chief_navigator_hef_relay_";
    static final String FLEET_NAME = "Communications Fleet";
    static final String GUARD_TEXT = "guarding the expedition's comm relay";
    private static final String REASON = "chief_navigator_hef_comms";
    /** "1" only exists in saves from when the Odyssey Expanse had two. */
    static final String[] RELAYS = {"0", "1", "pagasae"};
    /** Angle, radius and orbit days around the star, clear of its worlds and installations. */
    static final float[] ALPHA_ORBIT = {290f, 4400f, 190f};
    static final float[] PAGASAE_ORBIT = {200f, 5400f, 240f};
    /** How far a guard wanders from its relay. Vanilla blocks the sniffer within 750 units of one that sees you. */
    private static final float LEASH = 900f;

    private HefCommsRelays() { }

    private static MemoryAPI sector() {
        return Global.getSector().getMemoryWithoutUpdate();
    }

    /** Builds the relays once, installs their guards and keeps the "!" markers current. */
    static void maintain(StarSystemAPI alpha) {
        maintain(alpha, BUILT, RELAYS[0], ALPHA_ORBIT, PATROL_KEY);
    }

    static void maintainPagasae(StarSystemAPI pagasae) {
        maintain(pagasae, BUILT_PAGASAE, RELAYS[2], PAGASAE_ORBIT, PAGASAE_PATROL_KEY);
    }

    private static void maintain(StarSystemAPI system, String built, String name, float[] orbit, String patrolKey) {
        if (!sector().getBoolean(built)) {
            if (isOver()) return;
            build(system, RELAY_PREFIX + name, orbit);
            sector().set(built, true);
        }
        boolean wanted = wantsMarkers();
        for (SectorEntityToken relay : findRelays(system)) setMarked(relay, wanted);
        if (isOver()) return;
        OrionSeededPatrols.ensureInstalled(system, patrolKey, OrionSeededPatrols.Kind.HEF_COMMS,
                1, GUARD_TEXT, 10f, 20f);
    }

    private static void build(StarSystemAPI system, String id, float[] orbit) {
        if (system.getEntityById(id) != null) return;
        SectorEntityToken relay = system.addCustomEntity(id, null, RELAY_TYPE, HegemonyExpeditionFaction.ID);
        relay.setCircularOrbitPointingDown(system.getCenter(), orbit[0], orbit[1], orbit[2]);
        relay.getMemoryWithoutUpdate().set(RELAY_KEY, true);
    }

    static List<SectorEntityToken> findRelays(StarSystemAPI system) {
        List<SectorEntityToken> relays = new ArrayList<SectorEntityToken>();
        for (String name : RELAYS) {
            SectorEntityToken relay = system.getEntityById(RELAY_PREFIX + name);
            if (relay != null) relays.add(relay);
        }
        return relays;
    }

    /** The HEF have been destroyed: no new Communications Fleets. */
    static boolean isOver() {
        return sector().getBoolean(HegemonyExpeditionQuest.DEFEATED);
    }

    static boolean wantsMarkers() {
        return !sector().getBoolean(SAMPLE_TAKEN) && !isOver();
    }

    private static void setMarked(SectorEntityToken entity, boolean wanted) {
        if (entity.getMemoryWithoutUpdate().getBoolean(MemFlags.ENTITY_MISSION_IMPORTANT) == wanted) return;
        if (wanted) Misc.makeImportant(entity, REASON);
        else Misc.makeUnimportant(entity, REASON);
    }

    // ----- Communications Fleets ---------------------------------------------------------

    static boolean isCommsFleet(CampaignFleetAPI fleet) {
        return fleet != null && fleet.getMemoryWithoutUpdate().contains(GUARD_KEY);
    }

    /** 50 to 70 combat points of Hegemony ships, in the Expeditionary Patrols' condition. */
    static CampaignFleetAPI create(StarSystemAPI system, Random random, String id) {
        FleetParamsV3 params = new FleetParamsV3(system.getLocation(), Factions.HEGEMONY, null,
                FleetTypes.PATROL_MEDIUM, 50f + 10f * random.nextInt(3), 0f, 0f, 0f, 0f, 5f, -0.5f);
        params.random = random;
        CampaignFleetAPI fleet = FleetFactoryV3.createFleet(params);
        if (fleet == null || fleet.isEmpty()) return null;
        fleet.setId(id);
        return fleet;
    }

    /** Hostility comes from the faction alone, as for the Task Force Peregrinus patrols. */
    static void configure(CampaignFleetAPI fleet, StarSystemAPI system, Random random) {
        fleet.setFaction(HegemonyExpeditionFaction.ID, true);
        fleet.setName(FLEET_NAME);
        fleet.setNoFactionInName(true);
        fleet.setTransponderOn(true);
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        memory.set(MemFlags.MEMORY_KEY_NO_JUMP, true);
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, REASON, true, -1f);
        HegemonyExpeditionQuest.applyStandDown(fleet);

        SectorEntityToken relay = pickRelay(system, fleet);
        memory.set(GUARD_KEY, relay == null ? "" : relay.getId());
        setMarked(fleet, wantsMarkers());
        // Without a relay OrionSeededPatrols gives its usual system patrol.
        if (relay == null) return;
        memory.set(MemFlags.FLEET_PATROL_DISTANCE, LEASH);
        fleet.addAssignment(FleetAssignment.DEFEND_LOCATION, relay, 1000000f, GUARD_TEXT);
        Vector2f post = OrionSeededPatrols.offset(relay.getLocation(), random.nextFloat() * 360f, LEASH);
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        // With the player near the relay the guard keeps the far spawn point and flies in.
        if (player == null || player.getContainingLocation() != system
                || Misc.getDistance(post, player.getLocation())
                        >= OrionSeededPatrols.MIN_SPAWN_DISTANCE_FROM_PLAYER) {
            fleet.setLocation(post.x, post.y);
        }
    }

    /** The first relay no other live Communications Fleet guards. */
    static SectorEntityToken pickRelay(StarSystemAPI system, CampaignFleetAPI forFleet) {
        List<SectorEntityToken> relays = findRelays(system);
        List<Object> guarded = new ArrayList<Object>();
        for (CampaignFleetAPI fleet : system.getFleets()) {
            if (fleet != forFleet && fleet.isAlive() && isCommsFleet(fleet)) {
                guarded.add(fleet.getMemoryWithoutUpdate().get(GUARD_KEY));
            }
        }
        for (SectorEntityToken relay : relays) {
            if (!guarded.contains(relay.getId())) return relay;
        }
        return relays.isEmpty() ? null : relays.get(0);
    }

    // ----- The sample --------------------------------------------------------------------

    private static CargoAPI playerCargo() {
        CampaignFleetAPI player = Global.getSector() == null ? null : Global.getSector().getPlayerFleet();
        return player == null ? null : player.getCargo();
    }

    public static boolean isEncryptionBroken() {
        return Global.getSector() != null && sector().getBoolean(ENCRYPTION_BROKEN);
    }

    /** This relay holds a sample the player still needs. */
    public static boolean canSample(SectorEntityToken relay) {
        return relay != null && relay.getMemoryWithoutUpdate().getBoolean(RELAY_KEY)
                && playerCargo() != null && !isEncryptionBroken();
    }

    public static boolean takeSample(SectorEntityToken relay) {
        if (!canSample(relay)) return false;
        decrypt();
        return true;
    }

    /** Before decryption happened at the relay, the sample was a mission item. */
    public static void reconcileLegacySample() {
        CargoAPI cargo = playerCargo();
        if (cargo == null) return;
        SpecialItemData sample = new SpecialItemData(SAMPLE_ID, null);
        float count = cargo.getQuantity(CargoAPI.CargoItemType.SPECIAL, sample);
        if (count > 0f) cargo.removeItems(CargoAPI.CargoItemType.SPECIAL, sample, count);
        if (!isEncryptionBroken() && (count > 0f || sector().getBoolean(SAMPLE_TAKEN))) decrypt();
    }

    private static void decrypt() {
        sector().set(ENCRYPTION_BROKEN, true);
        sector().set(SAMPLE_TAKEN, true);
        for (String id : new String[] {OdysseyExpanseSystem.SYSTEM_ID, OdysseyExpanseSystem.PAGASAE_ID}) {
            StarSystemAPI system = OdysseyExpanseSystem.findSystemById(id);
            if (system == null) continue;
            for (SectorEntityToken other : findRelays(system)) setMarked(other, false);
            for (CampaignFleetAPI fleet : system.getFleets()) {
                if (isCommsFleet(fleet)) setMarked(fleet, false);
            }
        }
        HefWarIntel.credit(HefWarIntel.Action.COMMS);
    }
}
