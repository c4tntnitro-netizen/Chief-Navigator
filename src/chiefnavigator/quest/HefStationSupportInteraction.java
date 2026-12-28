package chiefnavigator.quest;

import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl;

/** Keep a station and its close guard together from the encounter preview through combat. */
final class HefStationSupportInteraction extends FleetInteractionDialogPluginImpl {
    private CampaignFleetAPI armada;
    private SectorEntityToken station;
    private CampaignFleetAPI defenders;

    private final SectorEntityToken assault;

    HefStationSupportInteraction(FIDConfig config) {
        this(config, null);
    }

    HefStationSupportInteraction(FIDConfig config, SectorEntityToken assault) {
        super(config);
        this.assault = assault;
    }

    @Override
    protected void pullInNearbyFleets() {
        CampaignFleetAPI target = otherFleet;
        BattleAPI battle = context.getBattle();
        if (assault != null) {
            // The station menu normally disables all nearby fleets. Its own guard still fights.
            if (!ongoingBattle) {
                target.setStationMode(true);
                HefStationGarrison.joinGuard(battle, target, assault);
            }
            super.pullInNearbyFleets();
            return;
        }
        if (OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID.equals(target.getId())) armada = target;
        station = stationFor(target);
        // Vanilla finds the live station and builds the initial roster.
        super.pullInNearbyFleets();
        if (station == null || !config.pullInStations || !config.pullInEnemies) return;
        CampaignFleetAPI current = station.getMemoryWithoutUpdate().getFleet(HefSiteDefense.DEFENDERS);
        if (current != null && current.getBattle() == battle && battle.onSameSide(target, current)) {
            if (!ongoingBattle) defenders = current;
            return;
        }
        // A commander may have been clicked before the first local upkeep.
        if (ongoingBattle) return;
        defenders = joinStation(battle, target, station);
        if (defenders == null) return;
        pulledIn.add(defenders);
        battle.genCombined();
        battle.takeSnapshots();
        playerFleet = battle.getPlayerCombined();
        otherFleet = battle.getNonPlayerCombined();
        if (!config.straightToEngage) {
            if (config.showPullInText) {
                boolean cambra = HefSiteDefense.isCambra(station);
                textPanel.addPara(cambra ? "%s is supporting Commodore Avi." : "%s is supporting Admiral Voss.",
                        defenders.getFaction().getBaseUIColor(), cambra ? HefSiteDefense.CAMBRA_NAME : "Palatine");
            }
            showFleetInfo();
        }
    }

    static SectorEntityToken stationFor(CampaignFleetAPI fleet) {
        if (HefAviFleet.isTaskForce(fleet)) return HefSiteDefense.findCambra();
        if (!OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID.equals(fleet.getId())) return null;
        return OdysseyExpanseSystem.findHegemonyFobBattlestation(
                OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.SYSTEM_ID));
    }

    static CampaignFleetAPI joinStation(BattleAPI battle, CampaignFleetAPI fleet, SectorEntityToken station) {
        if (battle.isStationInvolved() || !HefStationGarrison.canSupport(station, fleet)) return null;
        boolean cambra = HefSiteDefense.isCambra(station);
        CampaignFleetAPI existing = station.getMemoryWithoutUpdate().getFleet(HefSiteDefense.DEFENDERS);
        if (existing != null && existing.getBattle() != null) return null;
        CampaignFleetAPI support = cambra ? HefSiteDefense.getOrCreateDefenders(station)
                : HegemonyBaseInteraction.getOrCreateFortress(station);
        if (support == null || !battle.join(support, battle.pickSide(fleet))) return null;
        support.setStationMode(true);
        support.setLocation(station.getLocation().x, station.getLocation().y);
        support.inflateIfNeeded();
        return support;
    }

    @Override
    public void cleanUpBattle() {
        if (cleanedUp) return;
        boolean won = armada != null && context.isEngagedInHostilities()
                && context.didPlayerWinMostRecentBattleOfEncounter();
        super.cleanUpBattle();
        if (won) HegemonyExpeditionQuest.surrenderFinalArmada(armada);
        if (defenders != null) {
            HefSiteDefense.finishStationSupport(station, defenders, context.isEngagedInHostilities());
        }
    }
}
