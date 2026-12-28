package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.util.Misc;

/** The custom entity owns the artwork and click target. Vanilla finds its non-market
 * station by looking for a station-mode fleet in the local campaign fleet list. */
final class HefStationGarrison {
    private static final String CAMBRA_ID = "chief_navigator_cambra_garrison";
    private static final String PALATINE_ID = "chief_navigator_palatine_garrison";

    private HefStationGarrison() {}

    static boolean owns(CampaignFleetAPI fleet) {
        return fleet != null && (CAMBRA_ID.equals(fleet.getId()) || PALATINE_ID.equals(fleet.getId()))
                && !fleet.isPlayerFleet() && fleet != Global.getSector().getPlayerFleet();
    }

    static boolean operational(SectorEntityToken site) {
        if (!HegemonyExpeditionQuest.isActive() || HefStations.repairing(site)) return false;
        if (HefStations.isCambra(site)) return HefSiteDefense.canEngage(site);
        return HegemonyBaseInteraction.canEngage(site);
    }

    static boolean canSupport(SectorEntityToken site, CampaignFleetAPI guard) {
        if (guard == null || !operational(site) || guard.isDespawning() || guard.isEmpty()
                || site.getContainingLocation() == null
                || guard.getContainingLocation() != site.getContainingLocation()) return false;
        if (HefStations.isCambra(site)) {
            if (!HefAviFleet.isTaskForce(guard)) return false;
        } else if (!OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID.equals(guard.getId())
                || !OdysseyStrandedFleetsScript.isHegemonyExpedition(guard)) return false;
        float gap = Misc.getDistance(guard.getLocation(), site.getLocation()) - guard.getRadius() - site.getRadius();
        return gap <= Misc.getBattleJoinRange();
    }

    static CampaignFleetAPI nearbyGuard(SectorEntityToken site) {
        CampaignFleetAPI guard = HefStations.isCambra(site) ? HefAviFleet.find() : HefBattleReinforcements.findArmada();
        return canSupport(site, guard) ? guard : null;
    }

    // Palatine's custom entity disappears on destruction. Retry after battle cleanup if needed.
    static void retirePalatine(LocationAPI location) {
        if (location != null && location.getEntityById(PALATINE_ID) instanceof CampaignFleetAPI fleet
                && owns(fleet) && !TroyArrivalScript.isFleetBusyForMutation(fleet)) {
            location.removeEntity(fleet);
        }
    }

    /** Called by the regular HEF upkeep. A damaged fleet and its repair timer survive save/load. */
    static void sync(SectorEntityToken site) {
        if (site == null || site.getContainingLocation() == null) return;
        var location = site.getContainingLocation();
        var memory = site.getMemoryWithoutUpdate();
        boolean cambra = HefStations.isCambra(site);
        if (!cambra && !HefStations.isPalatine(site)) return;
        String id = cambra ? CAMBRA_ID : PALATINE_ID;
        var token = location.getEntityById(id);
        if (token != null) {
            if (!(token instanceof CampaignFleetAPI fleet) || !owns(fleet)
                    || TroyArrivalScript.isFleetBusyForMutation(fleet)) return;
            boolean current = operational(site) && memory.getFleet(HefSiteDefense.DEFENDERS) == fleet;
            if (current && hasStation(fleet)) return;
            location.removeEntity(fleet);
            // A station can fall in an ordinary nearby battle with surviving escorts.
            if (current) HefStations.victory(site);
            if (memory.getFleet(HefSiteDefense.DEFENDERS) == fleet) memory.unset(HefSiteDefense.DEFENDERS);
            return;
        }
        if (!operational(site)) return;
        // An empty garrison can despawn before the next upkeep. Don't rebuild a defeated station.
        CampaignFleetAPI previous = memory.getFleet(HefSiteDefense.DEFENDERS);
        if (owns(previous) && previous.getBattle() == null && !hasStation(previous)) {
            HefStations.victory(site);
            return;
        }
        var player = Global.getSector().getPlayerFleet();
        if (player == null || player.getContainingLocation() != location) return;
        if (Global.getSector().getCampaignUI().getCurrentInteractionDialog() != null) return;
        CampaignFleetAPI fleet = cambra ? HefSiteDefense.getOrCreateDefenders(site)
                : HegemonyBaseInteraction.getOrCreateFortress(site);
        if (fleet == null || fleet.isPlayerFleet() || fleet == player || fleet.getBattle() != null) return;
        if (!hasStation(fleet)) {
            HefStations.victory(site);
            return;
        }
        // The custom entity draws the station. As at Ithaca, suppress only
        // its campaign sprite. Combat and the roster use the station hull and variant.
        for (var member : fleet.getFleetData().getMembersListCopy()) {
            if (member.isStation()) member.setSpriteOverride("graphics/fx/empty.png");
        }
        fleet.setId(id);
        fleet.setStationMode(true);
        fleet.setNoAutoDespawn(true);
        fleet.setDoNotAdvanceAI(true);
        fleet.setTransponderOn(false);
        fleet.setSensorProfile(0f);
        fleet.setForceNoSensorProfileUpdate(true);
        fleet.addTag(Tags.NON_CLICKABLE);
        fleet.addTag(Tags.NO_ENTITY_TOOLTIP);
        fleet.setLocation(site.getLocation().x, site.getLocation().y);
        fleet.setCircularOrbit(site, 0f, 0f, 1f);
        location.addEntity(fleet);
        // Uninjured salvage defenders normally expire as soon as a dialog closes.
        if (memory.getExpire(HefSiteDefense.DEFENDERS) == 0f) memory.set(HefSiteDefense.DEFENDERS, fleet);
    }

    static boolean hasStation(CampaignFleetAPI fleet) {
        for (var member : fleet.getFleetData().getMembersListCopy()) {
            if (member.isStation()) return true;
        }
        return false;
    }

    static boolean joinGuard(BattleAPI battle, CampaignFleetAPI defenders, SectorEntityToken site) {
        CampaignFleetAPI guard = nearbyGuard(site);
        if (TroyArrivalScript.isFleetBusyForMutation(guard)) return false;
        if (!battle.join(guard, battle.pickSide(defenders))) return false;
        guard.inflateIfNeeded();
        return true;
    }
}
