package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.listeners.FleetEventListener;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.DerelictShipEntityPlugin.DerelictShipData;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.procgen.themes.BaseThemeGenerator;
import com.fs.starfarer.api.impl.campaign.procgen.themes.SalvageSpecialAssigner;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial.PerShipData;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial.ShipCondition;
import com.fs.starfarer.api.util.Misc;
import java.util.Random;

/**
 * Giant or massive star vignette ambush (November 30, 2026).
 *
 * Choosing "All hands to battle stations!" completes the vignette and sends
 * one hostile pirate formation (Cerberus, Hound, pristine Kite (S)) at the
 * player. Destroying the whole formation leaves exactly one pristine Kite (S)
 * wreck with a guaranteed recovery, like the retired main-sequence ambush.
 * Ordinary battle recovery is off, so the wreck is the reward.
 *
 * Spawning and the reward are each one-time per campaign; the latches commit
 * before any factory call so a failure can never repeat.
 */
final class SinniGiantAmbush {
    static final String FLEET_ID = "chief_navigator_vignette_giant_ambush";
    static final String FLEET_MARKER = "$chief_navigator_vignette_giant_ambush";
    static final String WRECK_ID = "chief_navigator_vignette_giant_kite_wreck";
    static final String WRECK_MARKER = "$chief_navigator_vignette_giant_kite_wreck";
    static final String SPAWNED = "$chief_navigator_vignette_giant_ambush_spawned_v1";
    static final String WRECK_CREATED = "$chief_navigator_vignette_giant_kite_wreck_created_v1";
    static final String INVALID = "$chief_navigator_vignette_giant_ambush_invalid_v1";
    static final String WRECK_IMPORTANT = "chief_navigator_vignette_giant_kite";

    static final String CERBERUS_VARIANT = "cerberus_d_pirates_Standard";
    static final String HOUND_VARIANT = "hound_d_pirates_Standard";
    static final String KITE_VARIANT = "kite_original_Stock";

    /** Spawn distance behind the player's heading, as the old ambush. */
    static final float SPAWN_DISTANCE = 2400f;

    private SinniGiantAmbush() { }

    /** Called once the giant or massive star vignette is completed. */
    static void spawn(CampaignFleetAPI player) {
        if (Global.getSector() == null || player == null
                || memory().getBoolean(SPAWNED)
                || !(player.getContainingLocation() instanceof StarSystemAPI)) {
            return;
        }
        StarSystemAPI system = (StarSystemAPI) player.getContainingLocation();
        // Commit before touching factory or variant data: a broken dependency
        // forfeits this encounter but can never become a respawn loop.
        memory().set(SPAWNED, true);
        if (system.getEntityById(FLEET_ID) != null
                || system.getEntityById(WRECK_ID) != null) {
            invalidate("Giant-star ambush IDs are already claimed; not spawning");
            return;
        }
        if (player.getLocation() == null) {
            invalidate("Giant-star ambush has no player position; not spawning");
            return;
        }

        try {
            // Everything after the latch stays inside this guard: a failure
            // must never escape into the vignette's completion choice.
            float angle = (float) Math.toRadians(player.getFacing() + 150f);
            float x = player.getLocation().x + (float) Math.cos(angle) * SPAWN_DISTANCE;
            float y = player.getLocation().y + (float) Math.sin(angle) * SPAWN_DISTANCE;
            CampaignFleetAPI fleet = Global.getFactory().createEmptyFleet(
                    Factions.PIRATES, "Pirate Raiders", true);
            fleet.setId(FLEET_ID);
            fleet.setNoFactionInName(true);
            fleet.setTransponderOn(false);
            fleet.setNoAutoDespawn(true);
            fleet.setAbortDespawn(true);
            MemoryAPI fleetMemory = fleet.getMemoryWithoutUpdate();
            fleetMemory.set(FLEET_MARKER, true);
            fleetMemory.set(MemFlags.MEMORY_KEY_MAKE_HOSTILE, true);
            fleetMemory.set(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, true);
            fleetMemory.set(MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE, true);
            fleetMemory.set(MemFlags.MEMORY_KEY_NO_REP_IMPACT, true);
            fleetMemory.set(MemFlags.MEMORY_KEY_NO_SHIP_RECOVERY, true);
            fleetMemory.set(MemFlags.MEMORY_KEY_NO_JUMP, true);

            PersonAPI captain = fleet.getFaction().createRandomPerson();
            fleet.setCommander(captain);
            FleetMemberAPI flagship = addMember(fleet, CERBERUS_VARIANT);
            addMember(fleet, HOUND_VARIANT);
            addMember(fleet, KITE_VARIANT);
            fleet.getFleetData().setFlagship(flagship);
            flagship.setCaptain(captain);
            fleet.getFleetData().setSyncNeeded();
            fleet.getFleetData().syncIfNeeded();

            system.addEntity(fleet);
            fleet.setLocation(x, y);
            fleet.addAssignment(FleetAssignment.INTERCEPT, player, 1000000f,
                    "closing on your fleet");
            fleet.addEventListener(new DefeatListener());
        } catch (RuntimeException failure) {
            memory().set(INVALID, true);
            Global.getLogger(SinniGiantAmbush.class).error(
                    "Giant-star ambush construction failed; not retrying", failure);
        }
    }

    private static FleetMemberAPI addMember(CampaignFleetAPI fleet, String variant) {
        FleetMemberAPI member = Global.getFactory().createFleetMember(
                FleetMemberType.SHIP, variant);
        fleet.getFleetData().addFleetMember(member);
        member.getStatus().repairFully();
        member.getRepairTracker().setCR(member.getRepairTracker().getMaxCR());
        return member;
    }

    /** Creates the guaranteed pristine Kite wreck once the formation is gone. */
    static void onDefeated(CampaignFleetAPI fleet) {
        if (Global.getSector() == null || !isOwnedFleet(fleet)
                || !memory().getBoolean(SPAWNED)
                || memory().getBoolean(INVALID)
                || memory().getBoolean(WRECK_CREATED)) {
            return;
        }
        LocationAPI location = fleet.getContainingLocation();
        if (!(location instanceof StarSystemAPI)) {
            invalidate("Giant-star ambush was defeated outside a star system");
            return;
        }
        if (location.getEntityById(WRECK_ID) != null) {
            invalidate("Giant-star Kite wreck ID is already claimed");
            return;
        }
        // Consume the reward before factory or recovery code. Repeated battle
        // callbacks, despawn callbacks and reloads can never add a second wreck.
        memory().set(WRECK_CREATED, true);
        try {
            PerShipData ship = new PerShipData(KITE_VARIANT, ShipCondition.PRISTINE, 0f);
            ship.nameAlwaysKnown = true;
            SectorEntityToken wreck = BaseThemeGenerator.addSalvageEntity(
                    location, Entities.WRECK, Factions.NEUTRAL,
                    new DerelictShipData(ship, false));
            wreck.setId(WRECK_ID);
            wreck.getMemoryWithoutUpdate().set(WRECK_MARKER, true);
            wreck.setName("Pristine Kite (S) Wreck");
            SalvageSpecialAssigner.ShipRecoverySpecialCreator creator =
                    new SalvageSpecialAssigner.ShipRecoverySpecialCreator(
                            new Random(0x4b69746547414eL), 0, 0, false, null, null);
            Misc.setSalvageSpecial(wreck, creator.createSpecial(wreck, null));
            wreck.setFixedLocation(fleet.getLocation().x, fleet.getLocation().y);
            wreck.setFacing(fleet.getFacing());
            wreck.setDiscoverable(null);
            wreck.setSensorProfile(null);
            Misc.makeImportant(wreck, WRECK_IMPORTANT);
        } catch (RuntimeException failure) {
            memory().set(INVALID, true);
            Global.getLogger(SinniGiantAmbush.class).error(
                    "Giant-star Kite wreck construction failed; not retrying", failure);
        }
    }

    static boolean isOwnedFleet(CampaignFleetAPI fleet) {
        return fleet != null && !fleet.isPlayerFleet()
                && fleet != Global.getSector().getPlayerFleet()
                && FLEET_ID.equals(fleet.getId())
                && fleet.getMemoryWithoutUpdate() != null
                && fleet.getMemoryWithoutUpdate().getBoolean(FLEET_MARKER);
    }

    private static void invalidate(String message) {
        memory().set(INVALID, true);
        Global.getLogger(SinniGiantAmbush.class).error(message);
    }

    private static MemoryAPI memory() {
        return Global.getSector().getMemoryWithoutUpdate();
    }

    /** Saved with the fleet; fires once the whole formation is destroyed. */
    static final class DefeatListener implements FleetEventListener {
        @Override
        public void reportBattleOccurred(CampaignFleetAPI fleet,
                CampaignFleetAPI primaryWinner, BattleAPI battle) {
            if (battle == null || fleet == null || !fleet.isEmpty()) return;
            onDefeated(fleet);
        }

        @Override
        public void reportFleetDespawnedToListener(CampaignFleetAPI fleet,
                FleetDespawnReason reason, Object param) {
            if (reason != FleetDespawnReason.DESTROYED_BY_BATTLE) return;
            onDefeated(fleet);
        }
    }
}
