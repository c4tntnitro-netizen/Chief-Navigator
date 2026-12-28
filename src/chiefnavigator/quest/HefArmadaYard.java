package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.loading.VariantSource;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.DModManager;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.util.Misc;
import java.util.ArrayList;
import java.util.Random;

/**
 * Keeps Voss's Expeditionary Armada supplied until Palatine falls or the megashipyard
 * shuts down. REBUILD_DAYS after its last loss the armada, even one
 * destroyed outright, is back at full strength beside the forward base. Full strength is
 * smaller for every supply depot destroyed (HegemonyExpeditionQuest.cutArmadaForDepots).
 * The two stations repair separately, using half of their industry build time.
 *
 * Voss deploys at 100 crisis points. Country Home joins at the final muster.
 *
 * After Kleon receives the report, Voss musters at the Wall with Country Home and
 * Commodore Muratani Avi in Nightraptor and her task force. From then on nothing is rebuilt. If Cambra
 * Peregrini has fallen, before or after, every ship in the final fleet but Voss's flagship,
 * Country Home and Nightraptor carries one or two D-mods in total.
 *
 * No script of its own: HegemonyExpeditionQuest.sync calls sync() about once a second.
 */
final class HefArmadaYard {
    static final float REBUILD_DAYS = 30f;
    /** Ships at full strength, Country Home not counted. */
    static final String FULL = "$chief_navigator_hef_armada_full";
    /** Ship count at the last check, on the same basis as FULL. */
    static final String LAST = "$chief_navigator_hef_armada_last";
    /** When the armada last lost a ship. */
    static final String LOSS_AT = "$chief_navigator_hef_armada_loss_at";
    static final String COUNTRY_HOME_JOINED = "$chief_navigator_hef_armada_country_home_v1";
    /** Sector memory: Voss's final fleet has been gathered / weakened by Cambra's fall. */
    static final String FINAL_ASSEMBLED = "$chief_navigator_hef_final_fleet_v1";
    static final String FINAL_WEAKENED = "$chief_navigator_hef_final_weakened_v1";
    /** Sector memory: when the forward base last fell. */
    static final String PALATINE_LOST_AT = "$chief_navigator_hef_palatine_lost_at";
    static final float ARMADA_QUALITY = 1f;
    private static final String WEAR_UPDATED = "$chief_navigator_armada_wear_v2";
    static final String SILENT_RAPTOR_HULL = "chief_navigator_silent_raptor";

    private HefArmadaYard() { }

    private static MemoryAPI sector() {
        return Global.getSector().getMemoryWithoutUpdate();
    }

    static boolean unlocked() {
        return HefStations.unlocked(false)
                || sector().getBoolean(HefWarIntel.FINAL_READY)
                || sector().getBoolean(FINAL_ASSEMBLED);
    }

    /** The yard and Palatine are both required for ordinary replacements. */
    static boolean canRebuild() {
        return unlocked() && !sector().getBoolean(HefWarIntel.FINAL_READY) && !HefStations.yardOff()
                && !sector().getBoolean(HegemonyExpeditionQuest.DONE)
                && !sector().getBoolean(HegemonyExpeditionQuest.DEFEATED);
    }

    static boolean isSilentRaptor(FleetMemberAPI member) {
        return member != null && member.getHullSpec() != null
                && SILENT_RAPTOR_HULL.equals(member.getHullSpec().getBaseHullId());
    }

    /** Ships in the fleet other than Country Home. */
    static int count(CampaignFleetAPI fleet) {
        if (fleet == null) return 0;
        int ships = 0;
        for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
            if (!member.isFighterWing() && !CountryHome.isCountryHome(member)) ships++;
        }
        return ships;
    }

    /** What one destroyed depot takes from an armada of this many ships. */
    static int depotCut(int ships) {
        return (int) Math.ceil(Math.max(0, ships - 1) * HegemonyExpeditionQuest.ARMADA_CUT_PER_DEPOT);
    }

    static void sync() {
        MemoryAPI memory = sector();
        if (!memory.getBoolean(HefRequisitionCrews.HEGEMONY_ARRIVED)) return;
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.SYSTEM_ID);
        var palatine = alpha == null ? null : OdysseyExpanseSystem.findHegemonyFobBattlestation(alpha);
        HefStations.sync(palatine);
        var cambra = HefSiteDefense.findCambra();
        HefStations.sync(cambra);
        HefAviFleet.sync();
        HefStationGarrison.sync(cambra);
        if (palatine == null) HefStationGarrison.retirePalatine(alpha);
        else HefStationGarrison.sync(palatine);
        CampaignFleetAPI armada = HefBattleReinforcements.findArmada();
        if (armada != null && TroyArrivalScript.isFleetBusyForMutation(armada)) return;
        if (!unlocked() && !memory.getBoolean(HegemonyExpeditionQuest.DONE)) {
            // Older saves deployed Voss with the base. Retire only the owned, idle armada.
            if (armada != null && armada.getMemoryWithoutUpdate().getBoolean(OdysseyStrandedFleetsScript.HEGEMONY_MARKER)
                    && OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID.equals(armada.getId())) {
                armada.despawn(com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason.OTHER, null);
            }
            memory.unset(FULL);
            memory.unset(LOSS_AT);
            return;
        }
        boolean assembled = memory.getBoolean(FINAL_ASSEMBLED);
        // Older saves could put Country Home in the first armada, even before the war.
        // Keep a ship already bound for Ithaca after Daud's order for the rogue mission.
        if (armada != null && (CountryHome.isRogue() || (!assembled && !HegemonyExpeditionQuest.isStoodDown()))) {
            FleetMemberAPI early = CountryHome.findIn(armada);
            if (early != null) {
                armada.getFleetData().removeFleetMember(early);
                armada.getFleetData().sort();
                armada.forceSync();
                memory.unset(COUNTRY_HOME_JOINED);
            }
        }
        if (memory.getBoolean(HefWarIntel.FINAL_READY) && !assembled
                && !memory.getBoolean(HegemonyExpeditionQuest.DONE)) {
            if (memory.getBoolean(HefStations.PALATINE_REPORTED) && HefAviFleet.find() == null) assembleFinal(armada);
            return;
        }
        // The first deployment is independent of later replacements and yard shutdown.
        if (armada == null && !memory.contains(FULL) && !assembled
                && HegemonyExpeditionQuest.isActive()
                && HefStations.unlocked(false)) {
            SectorEntityToken camp = OdysseyExpanseSystem.findHegemonyFobBattlestation(alpha);
            if (camp == null || alpha.getEntityById(OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID) != null
                    || Global.getSector().getCampaignUI().getCurrentInteractionDialog() != null) return;
            CampaignFleetAPI fleet = OdysseyStrandedFleetsScript.createHegemonyArmada(alpha, new Random());
            if (fleet != null && !fleet.isEmpty()) replace(alpha, camp, fleet);
            return;
        }
        if (armada != null && assembled && HegemonyExpeditionQuest.isActive()
                && memory.getBoolean(HefStations.PALATINE_REPORTED)) {
            HefAviFleet.upgradeEscorts(armada, true);
        }
        if (armada != null) updateWear(armada);
        int ships = count(armada);
        if (armada != null && !memory.contains(FULL)) memory.set(FULL, ships);
        boolean whole = armada != null && ships >= memory.getInt(FULL);
        if (whole || !canRebuild()) {
            memory.unset(LOSS_AT);
            memory.set(LAST, ships);
            return;
        }
        // The count starts over with every further loss.
        if (!memory.contains(LOSS_AT) || ships < memory.getInt(LAST)) {
            memory.set(LOSS_AT, Global.getSector().getClock().getTimestamp());
        }
        memory.set(LAST, ships);
        if (Global.getSector().getClock().getElapsedDaysSince(memory.getLong(LOSS_AT)) >= REBUILD_DAYS) {
            rebuild(armada);
        }
    }

    /** A fresh armada takes the place of what is left, out of the player's sight. */
    private static void rebuild(CampaignFleetAPI old) {
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.SYSTEM_ID);
        SectorEntityToken camp = alpha == null
                ? null : OdysseyExpanseSystem.findHegemonyFobBattlestation(alpha);
        if (camp == null || CountryHome.isPlayerNear(camp, 5000f)
                || old != null && CountryHome.isPlayerNear(old, 5000f)) return;
        CampaignFleetAPI fleet = OdysseyStrandedFleetsScript.createHegemonyArmada(alpha, new Random());
        if (fleet == null || fleet.isEmpty()) {
            // Try again after another full interval rather than every second.
            sector().unset(LOSS_AT);
            return;
        }
        replace(alpha, camp, fleet);
        if (HegemonyExpeditionQuest.isActive()) {
            Global.getSector().getCampaignUI().addMessage(
                    "Admiral Voss's armada has been rebuilt.", Misc.getNegativeHighlightColor());
        }
    }

    /**
     * After the report at Ithaca, assemble out of sight. Voss brings his system defense
     * fleet and Avi brings her task force. Both contribute escorts to the depot cuts.
     */
    private static void assembleFinal(CampaignFleetAPI old) {
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.SYSTEM_ID);
        SectorEntityToken wall = DriftingWallEncounter.find();
        if (wall == null) return;
        if (!DriftingWallEncounter.occupied(wall)) DriftingWallEncounter.occupy();
        if (CountryHome.isPlayerNear(wall, 5000f)
                || old != null && CountryHome.isPlayerNear(old, 5000f)) return;
        Random random = new Random();
        FleetMemberAPI raptor = Global.getFactory().createFleetMember(FleetMemberType.SHIP,
                HefSiteDefense.SILENT_RAPTOR_VARIANT);
        CampaignFleetAPI escorts = HefAviFleet.createEscorts(alpha, raptor, random);
        if (escorts == null || escorts.isEmpty()) return;
        CampaignFleetAPI fleet = OdysseyStrandedFleetsScript.createHegemonyArmada(alpha, random);
        if (fleet == null || fleet.isEmpty()) return;
        replace(alpha, wall, fleet);
        gatherFinal(fleet, FobIthacaContacts.createAviCommander(fleet, random), raptor, escorts);
        HegemonyExpeditionQuest.cutArmadaForDepots();
    }

    /** Country Home and Avi join; from here on nothing is rebuilt. */
    static void gatherFinal(CampaignFleetAPI fleet, PersonAPI avi, FleetMemberAPI raptor, CampaignFleetAPI escorts) {
        MemoryAPI memory = sector();
        if (!CountryHome.isRogue() && CountryHome.findIn(fleet) == null) CountryHome.addTo(fleet);
        memory.set(COUNTRY_HOME_JOINED, true);
        HefAviFleet.joinEscorts(fleet, escorts);
        raptor.setShipName(HefSiteDefense.SILENT_RAPTOR_NAME);
        HefAviFleet.recovery(raptor, memory.getBoolean(HefWarIntel.FINAL_READY));
        raptor.setCaptain(avi);
        fleet.getFleetData().addFleetMember(raptor);
        raptor.getRepairTracker().setCR(raptor.getRepairTracker().getMaxCR());
        HefSiteDefense.withdrawAvi();
        fleet.getFleetData().sort();
        fleet.forceSync();
        memory.set(FULL, count(fleet));
        memory.set(FINAL_ASSEMBLED, true);
        Global.getSector().getCampaignUI().addMessage(
                "Admiral Voss has gathered his final fleet at the Drifting Wall.", Misc.getNegativeHighlightColor());
        Global.getLogger(HefArmadaYard.class).info("Voss's final fleet: " + count(fleet) + " ships");
        updateWear(fleet);
    }

    static void refreshWear(CampaignFleetAPI fleet) {
        fleet.getMemoryWithoutUpdate().unset(WEAR_UPDATED);
        updateWear(fleet);
    }

    /** Correct old armadas once, then apply Cambra's penalty once to the final fleet. */
    static void updateWear(CampaignFleetAPI fleet) {
        MemoryAPI memory = sector();
        MemoryAPI local = fleet.getMemoryWithoutUpdate();
        boolean weakened = memory.getBoolean(FINAL_WEAKENED);
        boolean applyPenalty = !weakened && memory.getBoolean(FINAL_ASSEMBLED) && HefSiteDefense.isCambraDestroyed();
        if (local.getBoolean(WEAR_UPDATED) && !applyPenalty) return;
        if (TroyArrivalScript.isFleetBusyForMutation(fleet)) return;
        if (fleet.getInflater() != null) fleet.getInflater().setQuality(ARMADA_QUALITY);
        // Finish vanilla autofit before adding damage, or it can replace the modified variants.
        if (applyPenalty || weakened) fleet.inflateIfNeeded();
        Random random = new Random(fleet.getId().hashCode());
        boolean changed = false;
        for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
            if (member.isFighterWing() || member.getVariant() == null) continue;
            boolean penalized = (applyPenalty || weakened) && wears(fleet, member);
            int count = DModManager.getNumNonBuiltInDMods(member.getVariant());
            int target = penalized ? 1 + random.nextInt(2) : Math.min(count, 1);
            if (count == target && !penalized) continue;
            ShipVariantAPI variant = member.getVariant().clone();
            variant.setSource(VariantSource.REFIT);
            if (count > target) {
                for (String id : new ArrayList<>(variant.getHullMods())) {
                    if (variant.getHullSpec().getBuiltInMods().contains(id)
                            || !DModManager.getMod(id).hasTag(Tags.HULLMOD_DMOD)) continue;
                    DModManager.removeDMod(variant, id);
                    if (--count == target) break;
                }
            } else if (count < target) {
                DModManager.setDHull(variant);
                DModManager.addDMods(variant, false, target - count, random);
            }
            if (penalized) variant.addTag(Tags.TAG_NO_AUTOFIT);
            member.setVariant(variant, false, true);
            changed = true;
        }
        if (changed) fleet.forceSync();
        local.set(WEAR_UPDATED, true);
        if (!applyPenalty) return;
        memory.set(FINAL_WEAKENED, true);
        Global.getLogger(HefArmadaYard.class).info("Cambra Peregrini has fallen: Voss's final fleet weakened");
    }

    /** Every ship but Voss's flagship, Country Home and Nightraptor takes the D-mods. */
    static boolean wears(CampaignFleetAPI fleet, FleetMemberAPI member) {
        return member != fleet.getFlagship() && !member.isFighterWing()
                && !CountryHome.isCountryHome(member) && !isSilentRaptor(member);
    }

    static void replace(StarSystemAPI alpha, SectorEntityToken camp, CampaignFleetAPI fleet) {
        MemoryAPI memory = sector();
        SectorEntityToken stale = alpha.getEntityById(OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID);
        if (stale != null) alpha.removeEntity(stale);
        OdysseyStrandedFleetsScript.placeHegemonyArmada(fleet, alpha, camp);
        // Full size first; cutArmadaForDepots, which runs next, takes every destroyed depot's share.
        memory.set(FULL, count(fleet));
        memory.unset(HegemonyExpeditionQuest.ARMADA_DEPOT_CUTS);
        memory.unset(COUNTRY_HOME_JOINED);
        memory.unset(LOSS_AT);
        memory.set(LAST, 0);
        Global.getLogger(HefArmadaYard.class).info("Expeditionary Armada rebuilt: " + count(fleet)
                + " ships before depot losses");
    }
}
