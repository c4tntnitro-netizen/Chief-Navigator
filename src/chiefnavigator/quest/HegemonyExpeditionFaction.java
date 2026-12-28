package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCampaignEventListener;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.JumpPointAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.CoreReputationPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import java.util.ArrayList;

/** Diplomacy belongs to the isolated expedition, not the Core Hegemony. */
public final class HegemonyExpeditionFaction extends BaseCampaignEventListener {
    public static final String ID = "chief_navigator_hegemony_expedition";
    private static final String INITIALIZED =
            "$chief_navigator_expedition_diplomacy_initialized_v1";
    /**
     * The Threat (and the Ashen Starving faction), the Dwellers, the Derelict drones and the
     * Persean League, whose survivors hold out in Sanzu.
     * Left neutral, drones and HEF fleets join the same side against the player.
     */
    static final String[] ENEMY_FACTIONS = {
        Factions.THREAT, IthacaThreatPolicy.FACTION_ID, Factions.DWELLER, Factions.DERELICT,
        Factions.PERSEAN
    };

    public HegemonyExpeditionFaction() { super(false); }

    static boolean avoids(LocationAPI location) {
        return location instanceof StarSystemAPI system
                && OdysseyExpanseSystem.ASHEN_VERGE_ID.equals(system.getOptionalUniqueId());
    }

    private static boolean withdrawalPending;

    /** Retire saved roaming fleets on a safe upkeep pass. Daud's surrendered armada stays at Ithaca. */
    static void withdrawFromLacedaemon() {
        if (!withdrawalPending) return;
        withdrawalPending = false;
        StarSystemAPI system = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.ASHEN_VERGE_ID);
        if (system == null) return;
        for (CampaignFleetAPI fleet : new ArrayList<>(system.getFleets())) {
            if (fleet.isPlayerFleet() || fleet == Global.getSector().getPlayerFleet()
                    || fleet.getContainingLocation() != system || fleet.isDespawning()) continue;
            if (!fleet.getMemoryWithoutUpdate().getBoolean(HefRequisitionCrews.MARKER)
                    && !PeregriniFleets.isHunter(fleet)) continue;
            if (TroyArrivalScript.isFleetBusyForMutation(fleet)) {
                withdrawalPending = true;
                continue;
            }
            OdysseyPredatorScript.retireFleet(fleet);
        }
    }

    public static void install() {
        if (Global.getSector() == null) return;
        FactionAPI faction = Global.getSector().getFaction(ID);
        if (faction == null) return;
        // Seeded managers are serialized with their system, even when none of their crews are live.
        StarSystemAPI lacedaemon = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.ASHEN_VERGE_ID);
        withdrawalPending = lacedaemon != null;
        if (lacedaemon != null) lacedaemon.removeScriptsOfClass(HefRequisitionCrews.class);
        if (!Global.getSector().getMemoryWithoutUpdate().getBoolean(INITIALIZED)) {
            for (FactionAPI other : Global.getSector().getAllFactions()) {
                if (ID.equals(other.getId())) continue;
                if (Factions.PLAYER.equals(other.getId())) continue;
                faction.setRelationship(other.getId(), 0f);
                other.setRelationship(ID, 0f);
            }
            Global.getSector().getMemoryWithoutUpdate().set(INITIALIZED, true);
        }
        declareWar(faction);
        HefVossTrust.retireAccess();
        Global.getSector().getListenerManager().removeListenerOfClass(
                HegemonyExpeditionFaction.class);
        Global.getSector().addTransientListener(new HegemonyExpeditionFaction());
        // Task Force Peregrinus: the Aztlan guard fleet and the HEF-hostility ambush.
        PeregriniFleets.syncFactionRelations();
        PeregriniFleets.install();
        PeregriniDebutScene.install();
        HefVictoryScene.install();
    }

    /** At war with every faction in ENEMY_FACTIONS; set on every load. */
    static void declareWar(FactionAPI faction) {
        for (String enemyId : ENEMY_FACTIONS) {
            FactionAPI enemy = Global.getSector().getFaction(enemyId);
            if (enemy == null) continue;
            faction.setRelationship(enemyId, -1f);
            enemy.setRelationship(ID, -1f);
        }
    }

    /** The HEF or Task Force Peregrinus, its hidden special-forces faction. */
    static boolean isExpeditionFaction(FactionAPI faction) {
        return faction != null && (ID.equals(faction.getId())
                || PeregriniFleets.TEMPLATE_FACTION.equals(faction.getId()));
    }

    public static boolean isHostile() {
        return !HegemonyExpeditionQuest.isStoodDown()
                && Global.getSector().getFaction(ID).getRelationship(Factions.PLAYER) < 0f;
    }

    /** Show the hidden expedition's standing once per encounter, before any choice changes it. */
    @Override
    public void reportShownInteractionDialog(com.fs.starfarer.api.campaign.InteractionDialogAPI dialog) {
        HefBattleReinforcements.onEncounterShown(dialog);
        SectorEntityToken target = dialog == null ? null : dialog.getInteractionTarget();
        FactionAPI faction = target == null ? null : target.getFaction();
        if (!isExpeditionFaction(faction)) return;
        if (ID.equals(faction.getId()) && dialog.getTextPanel() != null) {
            CoreReputationPlugin.addCurrentStanding(faction, null, dialog.getTextPanel(), null, null, 0f);
        }
        if (!(target instanceof CampaignFleetAPI fleet)) return;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player == null || fleet.isHostileTo(player)) return;
        fleet.getMemoryWithoutUpdate().set(HegemonyExpeditionQuest.MET_NON_HOSTILE, true, 0.5f);
    }

    @Override
    public void reportPlayerReputationChange(String faction, float delta) {
        if (ID.equals(faction)) {
            HegemonyExpeditionQuest.sync(null);
        } else if (PeregriniFleets.TEMPLATE_FACTION.equals(faction)) {
            PeregriniFleets.onPeregriniReputationChange(delta);
        }
    }

    @Override
    public void reportFleetJumped(CampaignFleetAPI fleet, SectorEntityToken from, JumpPointAPI.JumpDestination to) {
        if (fleet == null || fleet.isPlayerFleet()) return;
        if (avoids(fleet.getContainingLocation())) {
            // A jump may already have been in progress when the game was saved.
            if (PeregriniFleets.isHunter(fleet)) withdrawalPending = true;
        } else if (fleet.isInHyperspace()
                && CampaignMaintenanceEvents.isPlayerInOrionSystem(OdysseyExpanseSystem.ASHEN_VERGE_ID)) {
            PeregriniFleets.holdHunter(fleet, true);
        }
    }

    /** HEF patrols, convoys and salvage crews the player destroys fill the war screen. */
    @Override
    public void reportFleetDespawned(CampaignFleetAPI fleet,
            com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason reason, Object param) {
        // Pursuit and autoresolve can despawn the enemy without a normal battle report.
        if (fleet != null && OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID.equals(fleet.getId())
                && HefWarIntel.playerDestroyed(fleet, reason, param)) {
            HegemonyExpeditionQuest.surrenderFinalArmada(fleet);
        }
        HefWarIntel.onFleetDespawned(fleet, reason, param);
        HefAztlanAmbush.onFleetDespawned(fleet, reason, param);
    }

    @Override
    public void reportBattleOccurred(CampaignFleetAPI primaryWinner, BattleAPI battle) {
        if (battle == null || !battle.isPlayerInvolved()) return;
        CountryHome.onBattle(battle);
        HegemonyExpeditionQuest.onFinalBattle(primaryWinner, battle);
        HefVossTrust.onBattle(primaryWinner, battle);
        HefAviFleet.battle(primaryWinner, battle);
        // Backup for neutral encounters resolved without a combat frame. The attack
        // hooks have already set standing for regular fights and station assaults.
        for (CampaignFleetAPI enemy : battle.getNonPlayerSideSnapshot()) {
            if (!isExpeditionFaction(enemy.getFaction())) continue;
            if (!enemy.getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionQuest.MET_NON_HOSTILE)) continue;
            if (enemy.getMemoryWithoutUpdate().getBoolean(OdysseyStrandedFleetsScript.SANZU_EXILE_MARKER)) continue;
            HegemonyExpeditionQuest.lockHostility(null);
            break;
        }
        for (CampaignFleetAPI enemy : battle.getNonPlayerSideSnapshot()) {
            if (!isExpeditionFaction(enemy.getFaction())) continue;
            // The certificate never covered the salvage crews, so fighting one off keeps it.
            if (enemy.getMemoryWithoutUpdate().getBoolean(HefRequisitionCrews.MARKER)) continue;
            // Revoke the expedition's previously issued certificate after combat.
            Global.getSector().getMemoryWithoutUpdate().unset(
                    OdysseyStrandedFleetsScript.HEGEMONY_TRIBUTE_GRACE);
            for (com.fs.starfarer.api.campaign.LocationAPI location
                    : Global.getSector().getAllLocations()) {
                for (CampaignFleetAPI fleet : location.getFleets()) {
                    if (fleet.isPlayerFleet()
                            || fleet == Global.getSector().getPlayerFleet()) continue;
                    if (ID.equals(fleet.getFaction().getId())) {
                        fleet.getMemoryWithoutUpdate().unset(
                                OdysseyStrandedFleetsScript.HEGEMONY_TRIBUTE_GRACE);
                        OdysseyStrandedFleetsScript.revokeHegemonyPassage(fleet);
                    }
                }
            }
            return;
        }
    }
}
