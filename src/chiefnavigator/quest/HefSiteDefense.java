package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.BattleCreationContext;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.MusicPlayerPluginImpl;
import com.fs.starfarer.api.impl.campaign.FleetEncounterContext;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl.BaseFIDDelegate;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl.FIDConfig;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.rulecmd.FireBest;
import com.fs.starfarer.api.impl.campaign.terrain.DebrisFieldTerrainPlugin.DebrisFieldParams;
import com.fs.starfarer.api.impl.campaign.terrain.DebrisFieldTerrainPlugin.DebrisFieldSource;
import com.fs.starfarer.api.util.Misc;
import java.util.Map;
import java.util.Random;

/**
 * Station defenders at the HEF's supply depots and at Cambra Peregrini, the Task Force
 * Peregrini battlestation beside the Pagasae shipyard: the targets of Captain Aias Kleon's quest.
 *
 * The depots keep a vanilla $defenderFleet in memory. Cambra uses that same fleet
 * for station assaults and nearby campaign battles. It is a battlestation
 * with a Peregrini garrison. A beaten depot is removed and leaves a debris field; Cambra
 * Peregrini repairs early losses. Avi's codes control the separate shipyard.
 */
public final class HefSiteDefense {
    public static final String CAMBRA_NAME = "Cambra Peregrini";
    /** The battlestation beside the Pagasae shipyard (HegemonyExpeditionSites.ensureCambra). */
    static final String CAMBRA_ID = "chief_navigator_cambra_peregrini";
    static final String DEPOT_VARIANT = "station1_Standard";
    static final String CAMBRA_VARIANT = "station2_Standard";
    static final float CAMBRA_GARRISON_DP = 120f;
    /** Historical award only. This flag no longer affects combat or orbit. */
    static final String AVI_LURED = "$chief_navigator_avi_lured_v1";

    /** Commodore Muratani Avi's personal Eagle (Silent). */
    static final String SILENT_RAPTOR_VARIANT = "chief_navigator_silent_raptor_Elite";
    static final String SILENT_RAPTOR_NAME = "Nightraptor";
    static final String DEFENDERS = "$defenderFleet";
    static final String DEFEATED = "$defenderFleetDefeated";
    static final String DESTROYED_TRIGGER = "ChiefNavigatorHefSiteDestroyed";
    static final float DAMAGED_DEFENDER_DAYS = 10f;

    private HefSiteDefense() { }

    static boolean isDepot(SectorEntityToken site) {
        return site != null && "depot".equals(
                site.getMemoryWithoutUpdate().getString(HegemonyExpeditionSites.SITE_KEY));
    }

    static boolean isCambra(SectorEntityToken site) {
        return site != null
                && CAMBRA_ID.equals(site.getId())
                && site.getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionSites.MANNED_KEY);
    }

    /** Depots can be attacked immediately. Cambra opens at the halfway milestone. */
    public static boolean canEngage(SectorEntityToken site) {
        if (site == null || site.getMemoryWithoutUpdate().getBoolean(DEFEATED)) return false;
        return isDepot(site) || (isCambra(site) && HefStations.unlocked(true));
    }

    static SectorEntityToken findCambra() {
        return findInPagasae(CAMBRA_ID);
    }

    static SectorEntityToken findInPagasae(String id) {
        StarSystemAPI pagasae = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.PAGASAE_ID);
        return pagasae == null ? null : pagasae.getEntityById(id);
    }

    /** The shipyard carries the flag too: it did before the battlestation was its own station. */
    public static boolean isCambraDestroyed() {
        SectorEntityToken cambra = findCambra();
        return (isBeaten(cambra) && !HefStations.repairing(cambra))
                || (!HefStations.yardOff() && isBeaten(HefAviFleet.yard()));
    }

    static boolean cambraOffline() {
        return isBeaten(findCambra()) || isCambraDestroyed();
    }

    private static boolean isBeaten(SectorEntityToken site) {
        return site != null && site.getMemoryWithoutUpdate().getBoolean(DEFEATED);
    }

    /** Defender fleet held in the site's memory, built on first use. Null once beaten. */
    static CampaignFleetAPI getOrCreateDefenders(SectorEntityToken site) {
        MemoryAPI memory = site.getMemoryWithoutUpdate();
        if (memory.getBoolean(DEFEATED)) return null;
        CampaignFleetAPI defenders = memory.getFleet(DEFENDERS);
        if (defenders != null && (defenders.getBattle() != null || defenders.isPlayerFleet()
                || defenders == Global.getSector().getPlayerFleet())) return null;
        if (defenders != null && !defenders.isEmpty()) {
            if (isCambra(site)) {
                if (isAviGone()) withdrawAvi();
                else for (FleetMemberAPI member : defenders.getFleetData().getMembersListCopy()) {
                    if (HefArmadaYard.isSilentRaptor(member)) HefAviFleet.recovery(member, false);
                }
            }
            return defenders;
        }

        boolean cambra = isCambra(site);
        // Cambra Peregrini is Task Force Peregrinus's base and flies its colours.
        defenders = Global.getFactory().createEmptyFleet(
                cambra ? PeregriniFleets.TEMPLATE_FACTION : HegemonyExpeditionFaction.ID,
                cambra ? CAMBRA_NAME : site.getName(), true);
        defenders.setNoFactionInName(true);
        FleetMemberAPI station = Global.getFactory().createFleetMember(FleetMemberType.SHIP,
                cambra ? CAMBRA_VARIANT : DEPOT_VARIANT);
        station.setShipName(cambra ? CAMBRA_NAME : site.getName());
        defenders.getFleetData().addFleetMember(station);
        if (cambra) addGarrison(defenders, site);
        for (FleetMemberAPI member : defenders.getFleetData().getMembersListCopy()) {
            member.getRepairTracker().setCR(member.getRepairTracker().getMaxCR());
        }
        defenders.getFleetData().sort();
        defenders.setLocation(site.getLocation().x, site.getLocation().y);
        memory.set(DEFENDERS, defenders, 0f);
        return defenders;
    }

    /**
     * Avi in Nightraptor, commanding Task Force Peregrinus ships moved from a built
     * Peregrini fleet into the defenders. Her ship counts toward the garrison's size.
     */
    private static void addGarrison(CampaignFleetAPI defenders, SectorEntityToken site) {
        Random random = new Random();
        // Reserve Nightraptor's berth even after she joins the mobile fleet.
        FleetMemberAPI raptor = Global.getFactory().createFleetMember(FleetMemberType.SHIP,
                SILENT_RAPTOR_VARIANT);
        raptor.setShipName(SILENT_RAPTOR_NAME);

        SectorEntityToken anchor = site.getStarSystem() != null
                ? site.getStarSystem().getHyperspaceAnchor() : null;
        CampaignFleetAPI garrison = PeregriniFleets.createAmbushFleet(
                anchor != null ? anchor.getLocation() : site.getLocationInHyperspace(),
                CAMBRA_GARRISON_DP - raptor.getDeploymentPointsCost(), random, PeregriniFleets.LEGION);
        if (garrison == null) {
            defenders.getFleetData().addFleetMember(PeregriniFleets.LEGION);
        } else {
            for (FleetMemberAPI member : garrison.getFleetData().getMembersListCopy()) {
                garrison.getFleetData().removeFleetMember(member);
                defenders.getFleetData().addFleetMember(member);
            }
        }

        if (isAviGone()) {
            if (garrison != null && garrison.getCommander() != null) defenders.setCommander(garrison.getCommander());
            return;
        }
        HefAviFleet.recovery(raptor, false);
        defenders.getFleetData().addFleetMember(raptor);
        defenders.setCommander(FobIthacaContacts.createAviCommander(defenders, random));
        defenders.getFleetData().setFlagship(raptor); // also makes Avi its captain
    }

    static boolean isAviGone() {
        return Global.getSector().getMemoryWithoutUpdate().getBoolean(HefWarIntel.LURE_READY)
                || Global.getSector().getMemoryWithoutUpdate().getBoolean(HefArmadaYard.FINAL_ASSEMBLED)
                || Global.getSector().getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionQuest.DONE);
    }

    public static boolean aviAtCambra(SectorEntityToken site) {
        return isCambra(site) && HefStationGarrison.nearbyGuard(site) != null;
    }

    /** Takes Nightraptor and Avi out of a garrison Cambra Peregrini is holding. */
    static void withdrawAvi() {
        SectorEntityToken cambra = findCambra();
        CampaignFleetAPI defenders = cambra == null ? null
                : cambra.getMemoryWithoutUpdate().getFleet(DEFENDERS);
        if (defenders == null) return;
        for (FleetMemberAPI member : defenders.getFleetData().getMembersListCopy()) {
            if (!HefArmadaYard.isSilentRaptor(member)) continue;
            defenders.getFleetData().removeFleetMember(member);
        }
        defenders.getFleetData().sort();
        FleetMemberAPI flagship = defenders.getFlagship();
        if (flagship != null && flagship.getCaptain() != null) defenders.setCommander(flagship.getCaptain());
    }

    /** Starts the vanilla fleet battle against the site's defenders. */
    public static boolean engage(final InteractionDialogAPI dialog,
            final Map<String, MemoryAPI> memoryMap) {
        if (dialog == null) return false;
        final SectorEntityToken site = dialog.getInteractionTarget();
        if (!canEngage(site)) return false;
        final MemoryAPI memory = site.getMemoryWithoutUpdate();
        final CampaignFleetAPI defenders = getOrCreateDefenders(site);
        if (defenders == null) return false;
        final boolean cambra = isCambra(site);
        // Refresh the theme on re-engagement too, including defenders from older saves.
        if (cambra) {
            defenders.getMemoryWithoutUpdate().set(
                    MusicPlayerPluginImpl.COMBAT_MUSIC_SET_MEM_KEY, PeregriniFleets.BATTLE_MUSIC);
        }
        // Attacking while the HEF is not hostile makes hostility permanent.
        if (!HegemonyExpeditionQuest.isHefHostile()) {
            defenders.getMemoryWithoutUpdate().set(HegemonyExpeditionQuest.MET_NON_HOSTILE, true, 0f);
        }

        dialog.setInteractionTarget(defenders);
        final FIDConfig config = new FIDConfig();
        config.leaveAlwaysAvailable = true;
        config.showCommLinkOption = false;
        config.showEngageText = false;
        config.showFleetAttitude = false;
        config.showTransponderStatus = false;
        config.showWarningDialogWhenNotHostile = false;
        config.alwaysAttackVsAttack = true;
        config.impactsAllyReputation = true;
        config.impactsEnemyReputation = true;
        config.pullInAllies = false;
        config.pullInEnemies = false;
        config.pullInStations = false;
        config.lootCredits = false;
        String defense = cambra ? "the battlestation and its defenders" : "the orbital station";
        config.firstTimeEngageOptionText = "Engage " + defense;
        config.afterFirstTimeEngageOptionText = "Re-engage " + defense;
        config.noSalvageLeaveOptionText = "Continue";
        config.dismissOnLeave = false;
        config.printXPToDialog = true;

        final FleetInteractionDialogPluginImpl plugin = cambra
                ? new HefStationSupportInteraction(config, site) : new FleetInteractionDialogPluginImpl(config);
        final InteractionDialogPlugin originalPlugin = dialog.getPlugin();
        config.delegate = new BaseFIDDelegate() {
            @Override
            public void notifyLeave(InteractionDialogAPI dialog) {
                if (!HefStationGarrison.owns(defenders)) defenders.getMemoryWithoutUpdate().clear();
                defenders.clearAssignments();
                defenders.deflate();
                dialog.setPlugin(originalPlugin);
                dialog.setInteractionTarget(site);

                FleetEncounterContext context = plugin.getContext() instanceof FleetEncounterContext
                        ? (FleetEncounterContext) plugin.getContext() : null;
                if (context != null && (cambra
                        ? context.isEngagedInHostilities() && !HefStationGarrison.hasStation(defenders)
                        : context.didPlayerWinEncounterOutright())) {
                    memory.unset(DEFENDERS);
                    if (cambra) {
                        HefStations.victory(site);
                    } else {
                        memory.set(DEFEATED, true);
                        HefWarIntel.onDepotDestroyed(dialog.getTextPanel());
                    }
                    HegemonyExpeditionQuest.sync(dialog.getTextPanel());
                    FireBest.fire(null, dialog, memoryMap, DESTROYED_TRIGGER);
                    return;
                }
                if (context != null && context.isEngagedInHostilities() && wasDamaged(defenders)) {
                    memory.expire(DEFENDERS, DAMAGED_DEFENDER_DAYS);
                }
                dialog.dismiss();
            }

            @Override
            public void battleContextCreated(InteractionDialogAPI dialog, BattleCreationContext bcc) {
                if (bcc.getPlayerGoal() == com.fs.starfarer.api.fleet.FleetGoal.ATTACK) {
                    HegemonyExpeditionQuest.commitAttack(dialog.getTextPanel());
                }
                bcc.aiRetreatAllowed = false;
                bcc.objectivesAllowed = false;
                bcc.enemyDeployAll = true;
            }
        };
        dialog.setPlugin(plugin);
        plugin.init(dialog);
        // This dialog is not opened through the campaign UI, so the shown-dialog report
        // does not fire; show the sensor report here instead.
        HefBattleReinforcements.onEncounterShown(dialog);
        return true;
    }

    /** A command fleet can escape or lose without its supporting station falling. */
    static void finishStationSupport(SectorEntityToken site, CampaignFleetAPI defenders, boolean fought) {
        if (!HefStationGarrison.owns(defenders)) defenders.setStationMode(false);
        MemoryAPI memory = site.getMemoryWithoutUpdate();
        if (!fought || memory.getFleet(DEFENDERS) != defenders) return;
        if (!HefStationGarrison.hasStation(defenders)) {
            HefStations.victory(site);
        } else if (wasDamaged(defenders)) {
            memory.expire(DEFENDERS, isCambra(site) ? DAMAGED_DEFENDER_DAYS
                    : HegemonyBaseInteraction.DAMAGED_FORTRESS_DAYS);
        }
    }

    /** Legacy saves only. The old combined station and yard had already fallen. */
    static void abandonCambra(SectorEntityToken cambra) {
        goDark(cambra);
        goDark(findInPagasae(OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID));
    }

    static void goDark(SectorEntityToken site) {
        if (site == null) return;
        site.setFaction(Factions.NEUTRAL);
        site.getMemoryWithoutUpdate().set(HegemonyExpeditionSites.MANNED_KEY, false);
        site.getMemoryWithoutUpdate().set(DEFEATED, true);
        if (CAMBRA_ID.equals(site.getId())) HegemonyExpeditionSites.setCryosleeperActive(false);
    }

    /** Removes a beaten depot and leaves a debris field where it stood. */
    public static boolean removeBeatenDepot(SectorEntityToken depot) {
        if (!isDepot(depot) || !depot.getMemoryWithoutUpdate().getBoolean(DEFEATED)) return false;
        LocationAPI location = depot.getContainingLocation();
        if (location == null) return false;
        DebrisFieldParams params = new DebrisFieldParams(350f, -1f, 10000000f, 0f);
        params.source = DebrisFieldSource.BATTLE;
        SectorEntityToken debris = Misc.addDebrisField(location, params, new Random());
        if (debris != null) {
            if (depot.getOrbit() != null && depot.getOrbitFocus() != null) {
                debris.setCircularOrbit(depot.getOrbitFocus(),
                        Misc.getAngleInDegrees(depot.getOrbitFocus().getLocation(), depot.getLocation()),
                        Misc.getDistance(depot.getOrbitFocus(), depot),
                        depot.getCircularOrbitPeriod());
            } else {
                debris.setLocation(depot.getLocation().x, depot.getLocation().y);
            }
        }
        location.removeEntity(depot);
        return true;
    }

    private static boolean wasDamaged(CampaignFleetAPI fleet) {
        if (!Misc.getSnapshotMembersLost(fleet).isEmpty()) return true;
        for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
            if (member.getStatus().needsRepairs()) return true;
        }
        return false;
    }
}
