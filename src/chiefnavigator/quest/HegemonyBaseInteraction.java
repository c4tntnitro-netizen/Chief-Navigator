package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CoreInteractionListener;
import com.fs.starfarer.api.campaign.CoreUITabId;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.BattleCreationContext;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.FleetEncounterContext;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl.BaseFIDDelegate;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl.FIDConfig;
import com.fs.starfarer.api.impl.campaign.rulecmd.FireAll;
import com.fs.starfarer.api.impl.campaign.rulecmd.FireBest;
import com.fs.starfarer.api.impl.campaign.rulecmd.ShowDefaultVisual;
import com.fs.starfarer.api.util.Misc;
import java.util.Map;

/**
 * Battle for the Hegemony Expeditionary Forward Base above Old Milix.
 *
 * Palatine shares one station fleet between direct assaults and nearby campaign battles.
 * The base keeps its damaged defenders for ten days.
 *
 * The fight carries the normal reputation loss with the Hegemony Expeditionary Fleet.
 */
public final class HegemonyBaseInteraction {
    static final String FORTRESS_VARIANT = "station3_Standard";
    static final String FORTRESS_NAME = "HEF Expeditionary Base Palatine";
    static final String DEFENDERS = "$defenderFleet";
    static final String DEFEATED = "$defenderFleetDefeated";
    static final String DESTROYED_TRIGGER = "ChiefNavigatorHegemonyBaseDestroyed";
    static final float DAMAGED_FORTRESS_DAYS = 10f;
    private static final String RESTORED = "$chief_navigator_hegemony_fob_restored";

    private HegemonyBaseInteraction() { }

    /**
     * The occupied base, once the player has entered the Orion Knot. The abandoned
     * Domain Derelict Battlestation keeps its own inspection until the HEF arrives.
     */
    public static boolean isActiveBase(SectorEntityToken target) {
        return target != null
                && OdysseyExpanseSystem.HEGEMONY_FOB_ID.equals(target.getId())
                && target.getMemoryWithoutUpdate().getBoolean(RESTORED)
                && OdysseyStrandedFleetsScript.hasEnteredOrionKnot();
    }

    public static boolean canEngage(SectorEntityToken base) {
        if (!isActiveBase(base) || base.getMemoryWithoutUpdate().getBoolean(DEFEATED)
                || HefStations.repairing(base) || !HefStations.unlocked(false)) return false;
        MemoryAPI state = Global.getSector().getMemoryWithoutUpdate();
        return !state.getBoolean(HefStations.PALATINE_LOST) && !state.getBoolean(HefWarIntel.FINAL_READY)
                && !state.getBoolean(HefArmadaYard.FINAL_ASSEMBLED);
    }

    /** The fortress held in the base's memory, built on first use. Null once destroyed. */
    static CampaignFleetAPI getOrCreateFortress(SectorEntityToken base) {
        MemoryAPI memory = base.getMemoryWithoutUpdate();
        if (memory.getBoolean(DEFEATED)) return null;
        CampaignFleetAPI fortress = memory.getFleet(DEFENDERS);
        if (fortress != null && (fortress.getBattle() != null || fortress.isPlayerFleet()
                || fortress == Global.getSector().getPlayerFleet())) return null;
        if (fortress != null && !fortress.isEmpty()) return fortress;

        fortress = Global.getFactory().createEmptyFleet(
                HegemonyExpeditionFaction.ID, FORTRESS_NAME, true);
        fortress.setNoFactionInName(true);
        FleetMemberAPI core = Global.getFactory().createFleetMember(
                FleetMemberType.SHIP, FORTRESS_VARIANT);
        fortress.getFleetData().addFleetMember(core);
        core.getRepairTracker().setCR(core.getRepairTracker().getMaxCR());
        fortress.getFleetData().sort();
        fortress.setLocation(base.getLocation().x, base.getLocation().y);
        // Campaign upkeep makes this persistent when it registers the station.
        memory.set(DEFENDERS, fortress, 0f);
        return fortress;
    }

    /** Cargo, ships and refit aboard, for a player Voss trusts (HefVossTrust). */
    public static boolean openDock(final InteractionDialogAPI dialog, final Map<String, MemoryAPI> memoryMap) {
        if (dialog == null || !isActiveBase(dialog.getInteractionTarget()) || !HefVossTrust.hasAccess()
                || dialog.getInteractionTarget().getMemoryWithoutUpdate().getBoolean(DEFEATED)) {
            return false;
        }
        dialog.getOptionPanel().clearOptions();
        FobIthacaStorageDialog.show(dialog, CoreUITabId.CARGO, "chief_navigator_hef_base_storage_view",
                dialog.getInteractionTarget().getName(), HegemonyExpeditionFaction.ID,
                new CoreInteractionListener() {
                    @Override
                    public void coreUIDismissed() {
                        new ShowDefaultVisual().execute(null, dialog, null, memoryMap);
                        FireAll.fire(null, dialog, memoryMap, "ChiefNavigatorHegemonyBaseDock");
                    }
                });
        Misc.stopPlayerFleet();
        return true;
    }

    /** Starts the vanilla fleet battle against the fortress. */
    public static boolean engage(
            final InteractionDialogAPI dialog,
            final Map<String, MemoryAPI> memoryMap) {
        if (dialog == null) return false;
        final SectorEntityToken base = dialog.getInteractionTarget();
        if (!canEngage(base)) return false;
        final MemoryAPI memory = base.getMemoryWithoutUpdate();
        final CampaignFleetAPI fortress = getOrCreateFortress(base);
        if (fortress == null) return false;
        // Attacking the base while the HEF is not hostile makes hostility permanent.
        if (!HegemonyExpeditionQuest.isHefHostile()) {
            fortress.getMemoryWithoutUpdate().set(HegemonyExpeditionQuest.MET_NON_HOSTILE, true, 0f);
        }

        dialog.setInteractionTarget(fortress);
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
        config.firstTimeEngageOptionText = "Engage the star fortress";
        config.afterFirstTimeEngageOptionText = "Re-engage the star fortress";
        config.noSalvageLeaveOptionText = "Continue";
        config.dismissOnLeave = false;
        config.printXPToDialog = true;

        final FleetInteractionDialogPluginImpl plugin =
                new HefStationSupportInteraction(config, base);
        final InteractionDialogPlugin originalPlugin = dialog.getPlugin();
        config.delegate = new BaseFIDDelegate() {
            @Override
            public void notifyLeave(InteractionDialogAPI dialog) {
                if (!HefStationGarrison.owns(fortress)) fortress.getMemoryWithoutUpdate().clear();
                fortress.clearAssignments();
                fortress.deflate();
                dialog.setPlugin(originalPlugin);
                dialog.setInteractionTarget(base);

                FleetEncounterContext context = plugin.getContext() instanceof FleetEncounterContext
                        ? (FleetEncounterContext) plugin.getContext() : null;
                if (context != null && context.isEngagedInHostilities()
                        && !HefStationGarrison.hasStation(fortress)) {
                    memory.unset(DEFENDERS);
                    HefStations.victory(base);
                    FireBest.fire(null, dialog, memoryMap, DESTROYED_TRIGGER);
                    return;
                }
                if (context != null && context.isEngagedInHostilities()
                        && wasDamaged(fortress)) {
                    memory.expire(DEFENDERS, DAMAGED_FORTRESS_DAYS);
                }
                dialog.dismiss();
            }

            @Override
            public void battleContextCreated(
                    InteractionDialogAPI dialog,
                    BattleCreationContext bcc) {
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

    private static boolean wasDamaged(CampaignFleetAPI fortress) {
        if (!Misc.getSnapshotMembersLost(fortress).isEmpty()) return true;
        for (FleetMemberAPI member : fortress.getFleetData().getMembersListCopy()) {
            if (member.getStatus().needsRepairs()) return true;
        }
        return false;
    }
}
