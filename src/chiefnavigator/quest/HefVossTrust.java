package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.util.Misc;
import java.lang.ref.WeakReference;
import java.util.List;

/**
 * Suspended friendly route (CN-068). The way to his battlestation was to step into fights between an HEF
 * fleet and the Starving Threat, the Unmoored drones or the Persean League Survivors, on the
 * HEF's side. The short truces used by inspections and requisitions stay active.
 *
 * HEF crews, patrols and the armada are personally hostile to the player, which would keep
 * vanilla from offering the HEF's side. While one of them is in such a fight near the
 * player it is made non-hostile; one the player has helped holds off for HELPED_DAYS.
 *
 * Access lasts until the player turns on the HEF. While it does, every HEF fleet leaves the
 * player alone. HegemonyExpeditionQuest.sync calls sync() about once a second.
 */
public final class HefVossTrust {
    static final int HELPS_FOR_ACCESS = 5;
    static final float HELPED_DAYS = 7f;
    /** Sector memory. rules.csv reads $global.chief_navigator_hef_base_access. */
    static final String HELPS = "$chief_navigator_hef_helps";
    public static final String ACCESS = "$chief_navigator_hef_base_access";
    static final String TRANSFER_PENDING = "$chief_navigator_hef_return_stores_v1";

    private static final String REASON = "chief_navigator_hef_trust";
    /** Fleet memory: this class set NON_HOSTILE_OVERRIDES_MAKE_HOSTILE. */
    static final String OURS = "$chief_navigator_hef_trust_override";
    /** Outlasts the gap between two syncs. */
    static final float MOMENT_DAYS = 0.5f;

    private static WeakReference<BattleAPI> lastCounted = new WeakReference<BattleAPI>(null);

    private HefVossTrust() { }

    /** TODO CN-068: revisit the friendly route. HefReputation separately prevents gains. */
    static boolean enabled() {
        return false;
    }

    private static MemoryAPI sector() {
        return Global.getSector().getMemoryWithoutUpdate();
    }

    static boolean hasAccess() {
        return enabled() && Global.getSector() != null && sector().getBoolean(ACCESS);
    }

    private static boolean earnsAccess() {
        MemoryAPI memory = sector();
        return memory.getInt(HELPS) >= HELPS_FOR_ACCESS
                && !memory.getBoolean(HegemonyExpeditionQuest.LOCKED)
                && !memory.getBoolean(HegemonyExpeditionQuest.DEFEATED)
                && !HegemonyExpeditionFaction.isHostile();
    }

    /** The three enemies Voss will thank the player for. */
    static boolean isFoe(CampaignFleetAPI fleet) {
        if (fleet == null || fleet.isPlayerFleet() || fleet.getFaction() == null) return false;
        String faction = fleet.getFaction().getId();
        return Factions.THREAT.equals(faction) || IthacaThreatPolicy.FACTION_ID.equals(faction)
                || Factions.DERELICT.equals(faction)
                || OdysseyStrandedFleetsScript.isLeagueSurvivorFleet(fleet);
    }

    private static boolean isHef(CampaignFleetAPI fleet) {
        return fleet != null && !fleet.isPlayerFleet()
                && HegemonyExpeditionFaction.isExpeditionFaction(fleet.getFaction());
    }

    private static boolean hasFoe(List<CampaignFleetAPI> side) {
        if (side == null) return false;
        for (CampaignFleetAPI fleet : side) {
            if (isFoe(fleet)) return true;
        }
        return false;
    }

    static void sync() {
        if (!enabled()) {
            retireAccess();
            return;
        }
        boolean access = earnsAccess();
        if (access != hasAccess()) setAccess(access);
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        LocationAPI here = player == null ? null : player.getContainingLocation();
        if (here == null || HegemonyExpeditionQuest.isHefHostile()) return;
        for (CampaignFleetAPI fleet : here.getFleets()) {
            if (!isHef(fleet)) continue;
            BattleAPI battle = fleet.getBattle();
            boolean joinable = battle != null && !battle.isPlayerInvolved()
                    && hasFoe(battle.getOtherSideFor(fleet));
            if (joinable) {
                // Vanilla: the player may join this side with the transponder off.
                fleet.getMemoryWithoutUpdate().set(
                        MemFlags.MEMORY_KEY_ALLOW_PLAYER_BATTLE_JOIN_TOFF, true, MOMENT_DAYS);
            }
            // The salvage crews of Avici and Anatolia are past caring who the player is.
            if (joinable || access && !fleet.getMemoryWithoutUpdate().getBoolean(HefRequisitionCrews.BEG)) {
                befriend(fleet, MOMENT_DAYS);
            }
        }
        // Keeps the armada and the seeded patrols honouring the player's certificate.
        if (access && sector().getExpire(OdysseyStrandedFleetsScript.HEGEMONY_TRIBUTE_GRACE) < 2f) {
            OdysseyStrandedFleetsScript.grantHegemonyPassage();
        }
    }

    /** Leaves the player alone for this long. Never shortens an earlier or permanent truce. */
    static void befriend(CampaignFleetAPI fleet, float days) {
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        boolean ours = memory.contains(OURS);
        if (ours && memory.getExpire(OURS) > days) return;
        if (ours || !memory.getBoolean(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE)) {
            memory.set(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE, true, days);
            memory.set(OURS, true, days);
        }
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE, REASON, true, days);
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE, REASON, true, days);
    }

    /** True for a fleet the player has just helped, or any HEF fleet once the base is open. */
    static boolean isFriendly(CampaignFleetAPI fleet) {
        return hasAccess() || fleet != null && fleet.getMemoryWithoutUpdate().contains(OURS);
    }

    /** Counts a won fight the player joined on the HEF's side, once per battle. */
    static void onBattle(CampaignFleetAPI winner, BattleAPI battle) {
        if (!enabled() || battle == null || !battle.isPlayerInvolved() || battle.isPlayerInvolvedAtStart()
                || lastCounted.get() == battle || HegemonyExpeditionQuest.isHefHostile()) return;
        List<CampaignFleetAPI> side = battle.getPlayerSideSnapshot();
        if (side == null || !side.contains(winner) || !hasFoe(battle.getNonPlayerSideSnapshot())) return;
        boolean helped = false;
        for (CampaignFleetAPI fleet : side) {
            if (!isHef(fleet)) continue;
            helped = true;
            befriend(fleet, HELPED_DAYS);
            // The patrols' requisition hail skips a fleet that has already asked.
            fleet.getMemoryWithoutUpdate().set("$chief_navigator_hegemony_demand_asked", true, HELPED_DAYS);
        }
        if (!helped) return;
        lastCounted = new WeakReference<BattleAPI>(battle);
        int helps = sector().getInt(HELPS) + 1;
        sector().set(HELPS, helps);
        if (helps < HELPS_FOR_ACCESS) {
            Global.getSector().getCampaignUI().addMessage("The Expeditionary Fleet logs your help: "
                    + helps + " of " + HELPS_FOR_ACCESS + " fights.", Misc.getPositiveHighlightColor());
        }
    }

    private static void setAccess(boolean access) {
        if (access) {
            sector().set(ACCESS, true);
            Global.getSector().getCampaignUI().addMessage("Admiral Voss has opened the forward base in "
                    + "Alpha Odyssey to your fleet.", Misc.getPositiveHighlightColor());
            return;
        }
        sector().unset(ACCESS);
        sector().set(TRANSFER_PENDING, true);
        moveStoresToIthaca();
    }

    /** Close the old docking branch immediately, including on load before the first tick. */
    static void retireAccess() {
        if (enabled()) return;
        if (sector().getBoolean(ACCESS)) setAccess(false);
        else if (sector().getBoolean(TRANSFER_PENDING)) moveStoresToIthaca();
    }

    /** Losing the base does not cost the player what they left in its storage. */
    private static void moveStoresToIthaca() {
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.SYSTEM_ID);
        SectorEntityToken base = alpha == null
                ? null : OdysseyExpanseSystem.findHegemonyFobBattlestation(alpha);
        SectorEntityToken ithaca = OdysseyExpanseSystem.getFobIthaca();
        if (base == null || ithaca == null) return;
        if (!FobIthacaStorageDialog.hasStore(base)) {
            sector().unset(TRANSFER_PENDING);
            return;
        }
        CargoAPI stores = FobIthacaStorageDialog.getStoredCargo(base);
        if (!stores.isEmpty() || !stores.getMothballedShips().getMembersListCopy().isEmpty()) {
            FobIthacaStorageDialog.getStoredCargo(ithaca).addAll(stores, true);
            stores.clear();
            stores.getMothballedShips().clear();
            Global.getSector().getCampaignUI().addMessage("Your stores at the forward base have been moved "
                    + "to FOB Ithaca.", Misc.getHighlightColor());
        }
        sector().unset(TRANSFER_PENDING);
    }
}
