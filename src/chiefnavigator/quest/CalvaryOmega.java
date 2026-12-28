package chiefnavigator.quest;

import chiefnavigator.weapons.LonginiusShard;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.FleetEncounterContextPlugin;
import com.fs.starfarer.api.campaign.FleetEncounterContextPlugin.Status;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.ids.Personalities;
import com.fs.starfarer.api.impl.campaign.ids.Ranks;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.misc.CryosleeperIntel;
import com.fs.starfarer.api.util.Misc;

/** The Facet's original member ID records both placement and the one eligible casualty. */
final class CalvaryOmega {
    static final String BOSS_NAME = "Ish";
    private static final String FLEET = "chief_navigator_calvary_omega";
    private static final String SLEEPER = "chief_navigator_calvary_cryosleeper";
    private static final String FACET = "$chief_navigator_calvary_facet_id";
    private static final String DROPPED = "$chief_navigator_calvary_shard_dropped";
    private static final String AWAKE = "$chief_navigator_calvary_awake";
    private static final float ORBIT_GAP = 10f;
    private static final float ORBIT_DAYS = 20f;

    static void place(StarSystemAPI system) {
        if (system == null || !CalvaryDiscovery.ID.equals(system.getOptionalUniqueId())
                || !system.hasTag(CalvaryDiscovery.ID)) return;
        var memory = Global.getSector().getMemoryWithoutUpdate();
        // Earlier campaigns may already have the patrol or have won its unique drop.
        boolean defeated = memory.getBoolean(DROPPED);
        SectorEntityToken sleeper = cryosleeper(system, defeated);
        CalvaryWrecks.place(system, sleeper);
        if (defeated) return;
        var existing = system.getEntityById(FLEET);
        if (existing instanceof CampaignFleetAPI patrol && memory.contains(FACET)) {
            if (TroyArrivalScript.isFleetBusyForMutation(patrol)) return;
            // Update the original fleet in place, including saves with an active patrol.
            String bossId = memory.getString(FACET);
            for (var member : patrol.getFleetData().getMembersListCopy()) {
                if (member.getId().equals(bossId)) {
                    patrol.setName(BOSS_NAME);
                    member.setShipName(BOSS_NAME);
                    orbitSleeper(patrol, sleeper);
                    break;
                }
            }
        }
        if (memory.contains(FACET) || existing != null) return;

        var fleet = Global.getFactory().createEmptyFleet(Factions.OMEGA, BOSS_NAME, true);
        fleet.setId(FLEET);
        fleet.setNoFactionInName(true);
        fleet.setTransponderOn(false);
        fleet.setNoAutoDespawn(true);

        var boss = add(fleet, "chief_navigator_time_freeze_facet_Attack");
        boss.setShipName(BOSS_NAME);
        add(fleet, "tesseract_Attack");
        add(fleet, "tesseract_Defense");
        var captain = boss.getCaptain();
        captain.setPersonality(Personalities.STEADY);
        captain.setRankId(Ranks.SPACE_COMMANDER);
        captain.setPostId(Ranks.POST_FLEET_COMMANDER);
        fleet.setCommander(captain);
        fleet.getFleetData().setFlagship(boss);
        fleet.getFleetData().setSyncNeeded();
        fleet.getFleetData().syncIfNeeded();
        for (var member : fleet.getFleetData().getMembersListCopy()) {
            member.getRepairTracker().setCR(member.getRepairTracker().getMaxCR());
        }

        system.addEntity(fleet);
        orbitSleeper(fleet, sleeper);
        memory.set(FACET, boss.getId());
    }

    private static void orbitSleeper(CampaignFleetAPI fleet, SectorEntityToken sleeper) {
        var flags = fleet.getMemoryWithoutUpdate();
        flags.set("$chief_navigator_calvary_ish", true);
        flags.set(FleetInteractionDialogPluginImpl.DO_NOT_AUTO_SHOW_FC_PORTRAIT, true);
        flags.set(MemFlags.MEMORY_KEY_SKIP_TRANSPONDER_STATUS_INFO, true);
        flags.unset(MemFlags.MEMORY_KEY_MAKE_HOSTILE);
        flags.unset(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE);
        flags.unset(MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE);
        flags.unset(MemFlags.MEMORY_KEY_PURSUE_PLAYER);
        flags.unset(MemFlags.FLEET_PATROL_DISTANCE);
        flags.set(MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE, true);
        Misc.makeNonHostileToFaction(fleet, Factions.PLAYER, -1f);
        flags.set(MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE, true);
        flags.set(MemFlags.MEMORY_KEY_MAKE_HOLD_VS_STRONGER, true);
        flags.set(MemFlags.FLEET_IGNORES_OTHER_FLEETS, true);
        flags.set(MemFlags.FLEET_IGNORED_BY_OTHER_FLEETS, true);
        flags.set(MemFlags.MEMORY_KEY_NO_REP_IMPACT, true);
        flags.set(MemFlags.MEMORY_KEY_NO_SHIP_RECOVERY, true);
        flags.set(MemFlags.MEMORY_KEY_NO_JUMP, true);

        // Leave the encounter AI available when challenged. The orbit alone moves Ish.
        fleet.setDoNotAdvanceAI(true);
        fleet.setInteractionTarget(null);
        var order = fleet.getCurrentAssignment();
        if (order == null || order.getAssignment() != FleetAssignment.ORBIT_PASSIVE
                || order.getTarget() != sleeper) {
            fleet.clearAssignments();
            fleet.addAssignment(FleetAssignment.ORBIT_PASSIVE, sleeper, 1000000f);
        }
        float radius = sleeper.getRadius() + fleet.getRadius() + ORBIT_GAP;
        if (fleet.getOrbitFocus() == sleeper && Math.abs(fleet.getCircularOrbitRadius() - radius) < 1f) return;
        fleet.setVelocity(0f, 0f);
        fleet.setCircularOrbit(sleeper, 0f, radius, ORBIT_DAYS);
    }

    private static SectorEntityToken cryosleeper(StarSystemAPI system, boolean defeated) {
        SectorEntityToken sleeper = system.getEntityById(SLEEPER);
        if (sleeper == null) {
            sleeper = system.addCustomEntity(SLEEPER, null, Entities.DERELICT_CRYOSLEEPER, Factions.DERELICT);
            sleeper.setLocation(0f, 0f);
            sleeper.setSensorProfile(null);
            sleeper.setDiscoverable(null);
            sleeper.getMemoryWithoutUpdate().set(MemFlags.SALVAGE_SEED, Misc.random.nextLong());
            system.addTag(Tags.THEME_DERELICT_CRYOSLEEPER);
        }
        if (!Entities.DERELICT_CRYOSLEEPER.equals(sleeper.getCustomEntityType())) return sleeper;
        var local = sleeper.getMemoryWithoutUpdate();
        // Earlier builds used vanilla salvage. Remove only this ship's colony benefit and marker.
        local.unset("$usable");
        var intel = Global.getSector().getIntelManager();
        for (var entry : intel.getIntel(CryosleeperIntel.class)) {
            if (entry instanceof CryosleeperIntel cryo && cryo.getEntity() == sleeper) {
                intel.removeIntel(cryo);
                break;
            }
        }
        if (defeated) local.set("$defenderFleetDefeated", true);
        setBoardable(sleeper, defeated && !local.getBoolean(AWAKE));
        return sleeper;
    }

    private static void setBoardable(SectorEntityToken sleeper, boolean boardable) {
        if (boardable) {
            sleeper.removeTag(Tags.NON_CLICKABLE);
            sleeper.addTag(Tags.HAS_INTERACTION_DIALOG);
        } else {
            sleeper.addTag(Tags.NON_CLICKABLE);
            sleeper.removeTag(Tags.HAS_INTERACTION_DIALOG);
        }
    }

    static boolean wake(SectorEntityToken sleeper) {
        if (sleeper == null || !SLEEPER.equals(sleeper.getId())
                || !Entities.DERELICT_CRYOSLEEPER.equals(sleeper.getCustomEntityType())
                || !Global.getSector().getMemoryWithoutUpdate().getBoolean(DROPPED)
                || sleeper.getMemoryWithoutUpdate().getBoolean(AWAKE)) return false;
        sleeper.getMemoryWithoutUpdate().set(AWAKE, true);
        setBoardable(sleeper, false);
        return true;
    }

    private static FleetMemberAPI add(CampaignFleetAPI fleet, String variant) {
        var member = fleet.getFleetData().addFleetMember(variant);
        var plugin = Misc.getAICoreOfficerPlugin(Commodities.OMEGA_CORE);
        member.setCaptain(plugin.createPerson(Commodities.OMEGA_CORE, Factions.OMEGA, Misc.random));
        return member;
    }

    static void addLoot(FleetEncounterContextPlugin context, CargoAPI loot) {
        var memory = Global.getSector().getMemoryWithoutUpdate();
        String id = memory.getString(FACET);
        if (id == null || memory.getBoolean(DROPPED) || context == null || loot == null) return;
        var winner = context.getWinnerData();
        if (winner == null || context.getBattle() == null
                || !context.getBattle().isOnPlayerSide(winner.getFleet())) return;
        for (var casualty : winner.getEnemyCasualties()) {
            if (casualty.getStatus() != Status.DESTROYED && casualty.getStatus() != Status.DISABLED) continue;
            if (casualty.getMember() == null || !id.equals(casualty.getMember().getId())) continue;
            if (loot.getNumWeapons(LonginiusShard.ID) == 0) loot.addWeapons(LonginiusShard.ID, 1);
            memory.set(DROPPED, true);
            place(Global.getSector().getStarSystem(CalvaryDiscovery.ID));
            return;
        }
    }
}
