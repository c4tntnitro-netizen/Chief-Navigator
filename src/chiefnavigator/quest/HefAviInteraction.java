package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl;
import com.fs.starfarer.api.util.Misc;

/** Cambra's defenders live in station memory, outside the native search for nearby fleets. */
final class HefAviInteraction extends FleetInteractionDialogPluginImpl {
    private SectorEntityToken cambra;
    private CampaignFleetAPI defenders;

    HefAviInteraction(FIDConfig config) {
        super(config);
    }

    @Override
    protected void pullInNearbyFleets() {
        if (!ongoingBattle && config.pullInStations && config.pullInEnemies) {
            cambra = HefSiteDefense.findCambra();
            defenders = joinCambra(context.getBattle(), otherFleet, cambra);
            if (defenders != null && config.showPullInText && !config.straightToEngage) {
                textPanel.addPara("%s is supporting Commodore Avi.", defenders.getFaction().getBaseUIColor(),
                        HefSiteDefense.CAMBRA_NAME);
            }
        }
        // Let the native dialog combine the fleets, take snapshots and build the preview once.
        super.pullInNearbyFleets();
    }

    static CampaignFleetAPI joinCambra(BattleAPI battle, CampaignFleetAPI avi, SectorEntityToken station) {
        if (!HefAviFleet.isTaskForce(avi) || !HefAviFleet.due() || battle.isStationInvolved()
                || !HefSiteDefense.isCambra(station) || !HefSiteDefense.canEngage(station)
                || HefStations.repairing(station)
                || Global.getSector().getMemoryWithoutUpdate().getBoolean(HefSiteDefense.AVI_LURED)
                || station.getContainingLocation() == null
                || station.getContainingLocation() != avi.getContainingLocation()
                || Misc.getDistance(avi.getLocation(), station.getLocation()) > Misc.getBattleJoinRange()) {
            return null;
        }
        CampaignFleetAPI existing = station.getMemoryWithoutUpdate().getFleet(HefSiteDefense.DEFENDERS);
        if (existing != null && existing.getBattle() != null) return null;
        CampaignFleetAPI support = HefSiteDefense.getOrCreateDefenders(station);
        if (support == null || !battle.join(support, battle.pickSide(avi))) return null;
        support.setStationMode(true);
        support.setLocation(station.getLocation().x, station.getLocation().y);
        support.inflateIfNeeded();
        return support;
    }

    @Override
    public void cleanUpBattle() {
        if (cleanedUp) return;
        super.cleanUpBattle();
        if (defenders != null) {
            HefSiteDefense.finishCambraSupport(cambra, defenders, context.isEngagedInHostilities());
        }
    }
}
