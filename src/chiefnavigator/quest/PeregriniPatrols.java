package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.MusicPlayerPluginImpl;
import com.fs.starfarer.api.impl.campaign.fleets.FleetFactoryV3;
import com.fs.starfarer.api.impl.campaign.fleets.FleetParamsV3;
import com.fs.starfarer.api.impl.campaign.ids.FleetTypes;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.util.Misc;
import java.util.Arrays;
import java.util.Random;
import org.lwjgl.util.vector.Vector2f;

/**
 * Task Force Peregrinus patrols on the campaign map: two around Cambra Peregrini at
 * Pagasae and one roaming Alpha Odyssey. They run on OrionSeededPatrols (Kind.PEREGRINI),
 * installed from HegemonyExpeditionSites.maintain once the HEF has arrived.
 *
 * Each is led by an Eagle or Falcon (Peregrini) with at least one Enforcer (Peregrini) and
 * has no capital ships: a Legion would make it a launch point for long-range strikes
 * (HefBattleReinforcements.planStrike).
 *
 * The faction keeps its relationships in lockstep with the HEF: until the HEF is Hostile a
 * patrol stops the player for a damaging inspection (PeregriniInspections), and once it is
 * they attack on sight. No new patrols appear once
 * Cambra Peregrini has fallen or the HEF is destroyed.
 */
final class PeregriniPatrols {
    static final String PAGASAE_KEY = "pagasae_peregrini";
    static final String ALPHA_KEY = "alpha_peregrini";
    static final int PAGASAE_COUNT = 2;
    static final int ALPHA_COUNT = 1;
    private static final float TOP_UP_MIN_DAYS = 10f;
    private static final float TOP_UP_MAX_DAYS = 20f;

    static final String[] LEADS = {
        "chief_navigator_eagle_peregrini_Elite",
        "chief_navigator_falcon_peregrini_Elite"
    };
    static final String ESCORT = "chief_navigator_enforcer_peregrini_Elite";
    static final String REASON = "chief_navigator_peregrini_patrol";
    static final String CAMBRA_TEXT = "patrolling around Cambra Peregrini";
    static final String ALPHA_TEXT = "scouting for Admiral Voss";

    private PeregriniPatrols() { }

    /** The task force also stops sending patrols when Daud puts it under arrest. */
    static boolean isOver() {
        MemoryAPI memory = Global.getSector().getMemoryWithoutUpdate();
        return memory.getBoolean(HegemonyExpeditionQuest.VOSS_ARRESTED)
                || memory.getBoolean(HegemonyExpeditionQuest.TFP_DEFEATED)
                || memory.getBoolean(HegemonyExpeditionQuest.DEFEATED);
    }

    /** Adds the Alpha Odyssey patrol once. */
    static void installInAlpha(StarSystemAPI alpha) {
        if (isOver()) return;
        OrionSeededPatrols.ensureInstalled(alpha, ALPHA_KEY, OrionSeededPatrols.Kind.PEREGRINI,
                ALPHA_COUNT, ALPHA_TEXT, TOP_UP_MIN_DAYS, TOP_UP_MAX_DAYS);
    }

    /** Adds the Cambra Peregrini patrols once. */
    static void installInPagasae(StarSystemAPI pagasae) {
        if (isOver()) return;
        OrionSeededPatrols.ensureInstalled(pagasae, PAGASAE_KEY, OrionSeededPatrols.Kind.PEREGRINI,
                PAGASAE_COUNT, CAMBRA_TEXT, TOP_UP_MIN_DAYS, TOP_UP_MAX_DAYS);
    }

    /** 40 to 60 combat points, cruisers at most, led by an Eagle or Falcon (Peregrini). */
    static FleetParamsV3 params(Vector2f locInHyper, Random random) {
        FleetParamsV3 params = new FleetParamsV3(locInHyper, PeregriniFleets.TEMPLATE_FACTION,
                null, FleetTypes.PATROL_MEDIUM, 40f + 10f * random.nextInt(3),
                0f, 0f, 0f, 0f, 0f, 0f);
        params.random = random;
        params.maxShipSize = 3;
        params.addShips = Arrays.asList(ESCORT);
        params.flagshipVariantId = LEADS[random.nextInt(LEADS.length)];
        return params;
    }

    /** A patrol from a seed: the same seed builds the same fleet. */
    static CampaignFleetAPI create(StarSystemAPI system, Random random, String id) {
        CampaignFleetAPI fleet = FleetFactoryV3.createFleet(params(system.getLocation(), random));
        if (fleet == null || fleet.isEmpty()) return null;
        for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
            if (member.getHullSpec().getHullSize() == HullSize.CAPITAL_SHIP) {
                fleet.getFleetData().removeFleetMember(member);
            }
        }
        if (fleet.isEmpty()) return null;
        fleet.setId(id);
        return fleet;
    }

    /**
     * Hostility comes from the faction alone. The aggressive flag only decides that the
     * patrol attacks when it is already hostile.
     */
    static void configure(CampaignFleetAPI fleet, StarSystemAPI system, Random random) {
        fleet.setFaction(PeregriniFleets.TEMPLATE_FACTION, true);
        fleet.setName(PeregriniFleets.FLEET_NAME);
        fleet.setNoFactionInName(true);
        fleet.setTransponderOn(true);
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        memory.set(PeregriniFleets.MARKER, true);
        memory.set(MusicPlayerPluginImpl.COMBAT_MUSIC_SET_MEM_KEY, PeregriniFleets.BATTLE_MUSIC);
        memory.set(MemFlags.MEMORY_KEY_NO_JUMP, true);
        // As vanilla Remnants: recognises the player with the transponder off.
        memory.set(MemFlags.MEMORY_KEY_SAW_PLAYER_WITH_TRANSPONDER_ON, true);
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, REASON, true, -1f);
        HegemonyExpeditionQuest.applyStandDown(fleet);

        SectorEntityToken cambra = system.getEntityById(HefSiteDefense.CAMBRA_ID);
        // Elsewhere OrionSeededPatrols gives its usual system patrol.
        if (cambra == null) return;
        // Vanilla's patrol leash: the fleet circles Cambra at about this distance.
        float leash = 1200f + random.nextFloat() * 1400f;
        memory.set(MemFlags.FLEET_PATROL_DISTANCE, leash);
        fleet.addAssignment(FleetAssignment.DEFEND_LOCATION, cambra, 1000000f, CAMBRA_TEXT);
        Vector2f post = OrionSeededPatrols.offset(cambra.getLocation(), random.nextFloat() * 360f, leash);
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        // With the player near Cambra the patrol keeps the far spawn point and flies in.
        if (player == null || player.getContainingLocation() != system
                || Misc.getDistance(post, player.getLocation())
                        >= OrionSeededPatrols.MIN_SPAWN_DISTANCE_FROM_PLAYER) {
            fleet.setLocation(post.x, post.y);
        }
    }
}
