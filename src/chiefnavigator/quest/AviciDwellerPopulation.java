package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.ai.ModularFleetAIAPI;
import com.fs.starfarer.api.campaign.listeners.FleetEventListener;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.util.Misc;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.lwjgl.util.vector.Vector2f;

/**
 * Avici's Dweller patrols. They are seeded patrols (OrionSeededPatrols, Kind.DWELLERS)
 * that exist only while the player is near Avici; this class builds and configures them.
 *
 * The six persistent slot patrols this class used to maintain are retired once by
 * retireLegacyPatrols. LossListener stays, inert, because saved old fleets carry it.
 */
public final class AviciDwellerPopulation {
    public static final String PATROL_MARKER = "$chief_navigator_avici_manifestation_v1";
    private static final String PREFIX = "chief_navigator_avici_manifestation_";
    static final String SEEDED_PREFIX = "chief_navigator_avici_dwellers_";
    private static final String TENDRIL = "shrouded_tendril_Roiling";
    private static final String EYE = "shrouded_eye_Darkened";
    private static final String MAELSTROM = "shrouded_maelstrom_Menacing";
    private static final String MAW = "shrouded_maw_Ravenous";
    private static final String[] SUFFIXES = {
        "lesser_0", "lesser_1", "lesser_2", "greater_0", "greater_1", "transcendent_0"
    };
    private static final int[] TIERS = {0, 0, 0, 1, 1, 2};
    private static final String[] NAMES = {
        "Lesser Manifestation", "Greater Manifestation", "Transcendent Manifestation"
    };

    private AviciDwellerPopulation() { }

    /** Retired: Avici's patrols are seeded now. Kept so existing callers stay valid. */
    public static void install() {
    }

    /**
     * Removes the six persistent slot patrols that the seeded patrols replace. Returns
     * true once none are left; a fleet in a battle or dialog waits for a later pass.
     */
    static boolean retireLegacyPatrols() {
        StarSystemAPI avici = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.MESSINA_ID);
        if (avici == null) return true;
        boolean done = true;
        for (int slot = 0; slot < SUFFIXES.length; slot++) {
            SectorEntityToken claim = avici.getEntityById(id(slot));
            if (!isOwnedFleet(claim)) continue;
            CampaignFleetAPI fleet = (CampaignFleetAPI) claim;
            if (TroyArrivalScript.isFleetBusyForMutation(fleet)) {
                done = false;
                continue;
            }
            OdysseyPredatorScript.retireFleet(fleet);
        }
        return done;
    }

    /** A seeded Dweller patrol: tier rolled 3:2:1 Lesser/Greater/Transcendent like the old slots. */
    static CampaignFleetAPI createSeededPatrol(Random random, String id) {
        int slot = random.nextInt(SUFFIXES.length);
        List<String> variants = roster(slot, random);
        for (String variant : variants) {
            if (Global.getSettings().getVariant(variant) == null) return null;
        }
        String name = NAMES[TIERS[slot]];
        CampaignFleetAPI fleet = Global.getFactory().createEmptyFleet(Factions.DWELLER, name, true);
        if (fleet == null) return null;
        for (String variant : variants) {
            FleetMemberAPI member = Global.getFactory().createFleetMember(FleetMemberType.SHIP, variant);
            if (member == null) return null;
            fleet.getFleetData().addFleetMember(member);
            member.getRepairTracker().setCR(member.getRepairTracker().getMaxCR());
        }
        fleet.setId(id);
        fleet.setName(name);
        fleet.setNoFactionInName(true);
        fleet.setTransponderOn(false);
        fleet.setInflater(null);
        fleet.getMemoryWithoutUpdate().set(PATROL_MARKER, true);
        fleet.getFleetData().setSyncNeeded();
        fleet.getFleetData().syncIfNeeded();
        fleet.getFleetData().sort();
        return fleet;
    }

    /** Same flags, patrol order and jump point / Kshaya avoidance as the old slot patrols. */
    static void configureSeededPatrol(CampaignFleetAPI fleet, StarSystemAPI avici) {
        configurePatrol(fleet, avici);
    }

    /**
     * Far out in Avici like the old slots (18,000-27,000 from the black hole), clear of
     * Kshaya, the jump points and the player. Null if no point passes.
     */
    static Vector2f seededSpawnLocation(StarSystemAPI avici, Random random) {
        if (avici == null || avici.getCenter() == null) return null;
        Vector2f center = avici.getCenter().getLocation();
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        boolean playerHere = player != null && player.getContainingLocation() == avici;
        SectorEntityToken habitat = avici.getEntityById(AviciHabitatEncounter.HABITAT_ID);
        for (int attempt = 0; attempt < 24; attempt++) {
            double angle = Math.toRadians(random.nextFloat() * 360f);
            float radius = 18000f + random.nextFloat() * 9000f;
            Vector2f point = new Vector2f(center.x + (float) Math.cos(angle) * radius,
                    center.y + (float) Math.sin(angle) * radius);
            if (habitat != null && Misc.getDistance(point, habitat.getLocation()) < 8000f) continue;
            if (playerHere && Misc.getDistance(point, player.getLocation())
                    < OrionSeededPatrols.MIN_SPAWN_DISTANCE_FROM_PLAYER) continue;
            boolean clear = true;
            for (SectorEntityToken jump : avici.getJumpPoints()) {
                if (jump != null && Misc.getDistance(point, jump.getLocation()) < 6000f) clear = false;
            }
            if (clear) return point;
        }
        return null;
    }

    /**
     * Exact IDs (an old slot or a seeded patrol) and our own marker are both required; a
     * Dweller faction alone grants no ownership.
     */
    public static boolean isOwnedFleet(SectorEntityToken entity) {
        if (!(entity instanceof CampaignFleetAPI)) return false;
        CampaignFleetAPI fleet = (CampaignFleetAPI) entity;
        String id = fleet.getId();
        boolean owned = slot(id) >= 0 || id != null && id.startsWith(SEEDED_PREFIX);
        return owned && !isPlayer(fleet)
                && fleet.getFaction() != null && Factions.DWELLER.equals(fleet.getFaction().getId())
                && fleet.getMemoryWithoutUpdate().getBoolean(PATROL_MARKER);
    }

    private static boolean isPlayer(CampaignFleetAPI fleet) {
        return fleet.isPlayerFleet() || Global.getSector() != null
                && fleet == Global.getSector().getPlayerFleet();
    }

    static String id(int slot) { return PREFIX + SUFFIXES[slot]; }
    private static int slot(String id) {
        for (int slot = 0; slot < SUFFIXES.length; slot++) if (id(slot).equals(id)) return slot;
        return -1;
    }

    private static List<String> roster(int slot, Random random) {
        List<String> variants = new ArrayList<String>();
        int tier = TIERS[slot];
        add(variants, TENDRIL, tier == 0 ? 6 + random.nextInt(3)
                : tier == 1 ? 9 + random.nextInt(4) : 11 + random.nextInt(4));
        int eyes = tier == 2 ? 2 + random.nextInt(2) : 1;
        add(variants, EYE, eyes);
        int min = tier == 0 ? 1 : tier == 1 ? 2 - eyes : 3 - eyes;
        int max = tier == 0 ? 2 : tier == 1 ? 3 - eyes : 5 - eyes;
        add(variants, MAELSTROM, min + random.nextInt(max - min + 1));
        if (tier > 0) add(variants, MAW, 1);
        return variants;
    }

    private static void add(List<String> variants, String variant, int count) {
        for (int i = 0; i < count; i++) variants.add(variant);
    }

    private static void configurePatrol(CampaignFleetAPI fleet, StarSystemAPI avici) {
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        fleet.setNoAutoDespawn(true);
        memory.set(MemFlags.MEMORY_KEY_MAKE_HOSTILE, true);
        memory.unset(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE);
        memory.unset(MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE);
        memory.unset(MemFlags.MEMORY_KEY_PURSUE_PLAYER);
        memory.set(MemFlags.MEMORY_KEY_NO_REP_IMPACT, true);
        memory.set(MemFlags.MEMORY_KEY_NO_SHIP_RECOVERY, true);
        memory.set(MemFlags.MEMORY_KEY_NO_JUMP, true);
        memory.set(MemFlags.MAY_GO_INTO_ABYSS, true);
        if (fleet.getCurrentAssignment() == null
                || fleet.getCurrentAssignment().getAssignment() != FleetAssignment.PATROL_SYSTEM
                || fleet.getCurrentAssignment().getTarget() != avici.getCenter()) {
            fleet.clearAssignments();
            fleet.addAssignment(FleetAssignment.PATROL_SYSTEM, avici.getCenter(), 1000000f,
                    "manifesting within Avici");
        }
        if (fleet.getAI() instanceof ModularFleetAIAPI) {
            ModularFleetAIAPI ai = (ModularFleetAIAPI) fleet.getAI();
            if (ai.getNavModule() != null) {
                for (SectorEntityToken jump : avici.getJumpPoints()) {
                    if (jump != null) ai.getNavModule().avoidEntity(jump, 3000f, 6000f, 3f);
                }
                SectorEntityToken habitat = avici.getEntityById(AviciHabitatEncounter.HABITAT_ID);
                if (habitat != null) ai.getNavModule().avoidEntity(habitat, 4000f, 8000f, 3f);
            }
        }
    }

    /** Saved old slot fleets still carry this listener; it no longer does anything. */
    private static final class LossListener implements FleetEventListener {
        @Override public void reportBattleOccurred(CampaignFleetAPI fleet,
                CampaignFleetAPI primaryWinner, BattleAPI battle) {
        }

        @Override public void reportFleetDespawnedToListener(CampaignFleetAPI fleet,
                FleetDespawnReason reason, Object param) {
        }
    }
}
