package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import java.util.ArrayList;

/**
 * Persistent state and outcomes for the expedition. HefWarIntel follows it from first
 * contact through the war. This old Intel type remains loadable for pre-event saves.
 * The first hostile act against a neutral fleet or reaching Hostile locks relations.
 * Daud can lift the lock after the Aztlan interception.
 */
public final class HegemonyExpeditionQuest extends BaseIntelPlugin {
    public static final String PACKAGE_ID = "chief_navigator_peregrini_package";
    /** Global memory; rules.csv reads $global.chief_navigator_hef_stood_down. */
    public static final String STOOD_DOWN = "$chief_navigator_hef_stood_down";
    static final String STARTED = "$chief_navigator_hef_quest_started";
    static final String DONE = "$chief_navigator_hef_quest_done";
    /** Voss lost the final battle. */
    public static final String DEFEATED = "$chief_navigator_hef_defeated_v1";
    /** Task Force Peregrinus is defeated when Cambra Peregrini, its base, falls. */
    public static final String TFP_DEFEATED = "$chief_navigator_tfp_defeated_v1";
    /**
     * Set with TFP_DEFEATED when Adept of the Stars and Waves' final mission (Menelaus's
     * final debrief, MenelausTrial.FINAL_DEBRIEF_COMPLETE) was not yet complete. Stays set
     * afterwards. Historical flag retained for older saves.
     */
    public static final String TFP_DEFEATED_BEFORE_ADEPT_FINAL =
            "$chief_navigator_tfp_defeated_before_adept_final_v1";
    static final String LOCKED = "$chief_navigator_hef_hostility_locked";
    /** The war's two endings: Voss's final fleet destroyed, or Daud's stand-down. */
    public static final String VOSS_KILLED = "$chief_navigator_voss_killed_v1";
    public static final String AVI_KILLED = "$chief_navigator_avi_killed_v1";
    public static final String VOSS_ARRESTED = "$chief_navigator_voss_arrested_v1";
    /** Fleet memory, set when a dialog opens with an HEF fleet that is not hostile. */
    static final String MET_NON_HOSTILE = "$chief_navigator_hef_met_non_hostile";
    static final String STAND_DOWN_REASON = "chief_navigator_hef_stood_down";
    private static final float ATTACK_RELATION = -1f;
    private static final float HOSTILE_RELATION = -0.5f;
    /** Sector memory: how many destroyed depots have already cut the armada. */
    static final String ARMADA_DEPOT_CUTS = "$chief_navigator_hef_armada_depot_cuts";
    /** Share of the armada's remaining ships (Voss's flagship excepted) lost per depot. */
    static final float ARMADA_CUT_PER_DEPOT = 0.2f;

    private String outcome;

    public HegemonyExpeditionQuest() { }

    private static FactionAPI hef() {
        return Global.getSector().getFaction(HegemonyExpeditionFaction.ID);
    }

    private static MemoryAPI sector() {
        return Global.getSector().getMemoryWithoutUpdate();
    }

    public static boolean isStoodDown() {
        return Global.getSector() != null && sector().getBoolean(STOOD_DOWN);
    }

    /**
     * Domain Authority: Menelaus confers it with the final Labor debrief. It clears
     * Chicomoztoc's screening so Baikal Daud takes the player's call himself.
     */
    public static boolean hasDomainAuthority() {
        return Global.getSector() != null
                && sector().getBoolean(MenelausTrial.FINAL_DEBRIEF_COMPLETE);
    }

    /** Global memory; set by the Chicomoztoc bar fixer's rules once paid. */
    public static final String DAUD_ACCESS_BOUGHT = "$chief_navigator_hef_daud_access_bought";

    /** Domain Authority, or a meeting bought from the Chicomoztoc bar fixer. */
    public static boolean hasDaudAccess() {
        return hasDomainAuthority()
                || (Global.getSector() != null && sector().getBoolean(DAUD_ACCESS_BOUGHT));
    }

    public static boolean isActive() {
        return Global.getSector() != null && sector().getBoolean(STARTED)
                && !sector().getBoolean(DONE);
    }

    /** Daud's ceasefire governs fleet behavior even at Hostile or Vengeful standing. */
    static boolean isHefHostile() {
        FactionAPI hef = hef();
        return hef != null && !isStoodDown() && hef.isHostileTo(Factions.PLAYER);
    }

    /** About once a second from the HEF upkeep, and after reputation changes. */
    public static void sync(TextPanelAPI text) {
        if (Global.getSector() == null || hef() == null) return;
        HegemonyExpeditionFaction.withdrawFromLacedaemon();
        MemoryAPI memory = sector();
        // A reputation change alone cannot announce an expedition that has yet to arrive.
        boolean deployed = memory.getBoolean(STARTED) || OdysseyStrandedFleetsScript.hasHegemonyArrived();
        if (deployed) clampLockedRelation();
        PeregriniFleets.syncFactionRelations();
        if (deployed) lockWhenHostile();
        // Establish the event before the yard decides whether it may still rebuild.
        if (deployed && !memory.getBoolean(DONE)) {
            boolean opening = !memory.getBoolean(STARTED) && isHefHostile();
            if (opening) memory.set(STARTED, true);
            HefWarIntel.ensure(text).syncCampaign(opening, text);
        }
        HefArmadaYard.sync();
        cutArmadaForDepots();
        HefVossTrust.sync();
        CountryHome.sync();
        TroyAnchorageSiege.sync();
        HefRequisitionCrews.sync();
        // Reputation changes can run sync before vanilla reports the winner. Leave a player
        // engagement to onFinalBattle. An off-screen loss retains the old outcome.
        if (isActive() && finalFleetLost() && !playerInEncounter()) {
            memory.set(VOSS_KILLED, true);
            memory.set(AVI_KILLED, true);
            complete("destroyed", text);
        }
        HefAztlanAmbush.sync();
    }

    private static boolean playerInEncounter() {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        return (player != null && player.getBattle() != null)
                || Global.getSector().getCampaignUI().isShowingDialog();
    }

    /** Check the original fleet, since the combined side can contain unrelated reinforcements. */
    static void onFinalBattle(CampaignFleetAPI winner, BattleAPI battle) {
        if (!isActive() || !sector().getBoolean(HefArmadaYard.FINAL_ASSEMBLED)
                || winner == null || !battle.isOnPlayerSide(winner)) return;
        for (CampaignFleetAPI enemy : battle.getNonPlayerSideSnapshot()) {
            if (OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID.equals(enemy.getId())) {
                surrenderFinalArmada(enemy);
                return;
            }
        }
    }

    /** A victorious player need not chase civilian tankers. All callbacks share one award. */
    static void surrenderFinalArmada(CampaignFleetAPI fleet) {
        if (!isActive() || !sector().getBoolean(HefArmadaYard.FINAL_ASSEMBLED)
                || !OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID.equals(fleet.getId())
                || fleet.isPlayerFleet()) return;
        if (fleet.isAlive() && !fleet.isEmpty() && !Misc.isFleetCivOnly(fleet)) return;
        sector().set(VOSS_ARRESTED, true);
        AviColonyQuest.arrest();
        complete("destroyed", null);
        HefVictoryScene.queue();
    }

    private static boolean finalFleetLost() {
        return sector().getBoolean(HefArmadaYard.FINAL_ASSEMBLED)
                && OdysseyStrandedFleetsScript.isHegemonyArmadaDestroyed();
    }

    /** Depots left standing; only counts once the HEF has built them. */
    static int depotsRemaining() {
        if (!HegemonyExpeditionSites.areDepotsBuilt()) return HegemonyExpeditionSites.DEPOT_COUNT;
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.SYSTEM_ID);
        if (alpha == null) return HegemonyExpeditionSites.DEPOT_COUNT;
        int standing = 0;
        for (SectorEntityToken depot : HegemonyExpeditionSites.findDepots(alpha)) {
            // A beaten depot counts as destroyed before it is cleared away.
            if (!depot.getMemoryWithoutUpdate().getBoolean(HefSiteDefense.DEFEATED)) standing++;
        }
        return standing;
    }

    /**
     * Each destroyed depot strips a fifth of the armada's ships, chosen at random, never
     * Voss's flagship. Applied once per depot; waits while the armada is in a battle or dialog.
     */
    static void cutArmadaForDepots() {
        if (!HegemonyExpeditionSites.areDepotsBuilt()) return;
        int destroyed = HegemonyExpeditionSites.DEPOT_COUNT - depotsRemaining();
        int applied = sector().getInt(ARMADA_DEPOT_CUTS);
        if (destroyed <= applied) return;
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.SYSTEM_ID);
        SectorEntityToken token = OdysseyStrandedFleetsScript.armadaToken(alpha);
        if (!(token instanceof CampaignFleetAPI)) return;
        CampaignFleetAPI armada = (CampaignFleetAPI) token;
        if (!armada.isAlive() || armada.isEmpty()) {
            sector().set(ARMADA_DEPOT_CUTS, destroyed);
            return;
        }
        if (TroyArrivalScript.isFleetBusyForMutation(armada)) return;
        for (int cut = applied; cut < destroyed; cut++) {
            java.util.List<com.fs.starfarer.api.fleet.FleetMemberAPI> members =
                    new ArrayList<com.fs.starfarer.api.fleet.FleetMemberAPI>();
            for (com.fs.starfarer.api.fleet.FleetMemberAPI member
                    : armada.getFleetData().getMembersListCopy()) {
                if (member != armada.getFlagship() && !member.isFighterWing()
                        && !CountryHome.isCountryHome(member)
                        && !HefArmadaYard.isSilentRaptor(member)) members.add(member);
            }
            int remove = (int) Math.ceil(members.size() * ARMADA_CUT_PER_DEPOT);
            java.util.Collections.shuffle(members, new java.util.Random(
                    armada.getId().hashCode() * 31L + cut));
            for (int i = 0; i < remove && i < members.size(); i++) {
                armada.getFleetData().removeFleetMember(members.get(i));
            }
            Global.getLogger(HegemonyExpeditionQuest.class).info("Supply depot " + (cut + 1)
                    + " destroyed: Expeditionary Armada loses " + remove + " ships");
        }
        armada.getFleetData().sort();
        armada.forceSync();
        sector().set(ARMADA_DEPOT_CUTS, destroyed);
        // The shipyard rebuilds it only to the smaller size.
        if (sector().contains(HefArmadaYard.FULL)) {
            int full = sector().getInt(HefArmadaYard.FULL);
            for (int cut = applied; cut < destroyed; cut++) full -= HefArmadaYard.depotCut(full);
            sector().set(HefArmadaYard.FULL, full);
        }
    }

    /** Cambra Peregrini has fallen: records Task Force Peregrinus's defeat once. */
    static void onTaskForceDefeated() {
        MemoryAPI memory = sector();
        if (memory.getBoolean(TFP_DEFEATED)) return;
        memory.set(TFP_DEFEATED, true);
        if (!memory.getBoolean(MenelausTrial.FINAL_DEBRIEF_COMPLETE)) {
            memory.set(TFP_DEFEATED_BEFORE_ADEPT_FINAL, true);
        }
    }

    /** Daud can be asked: the war screen is full and the Aztlan ambush is destroyed. */
    public static boolean isStandDownReady() {
        return HefAztlanAmbush.enabled() && isActive() && sector().getBoolean(HefWarIntel.FINAL_READY)
                && HefAztlanAmbush.isBeaten() && !finalFleetLost();
    }

    /**
     * Daud's order reaches Voss: the HEF stands down and the quest completes. Voss accepts
     * arrest; Avi is arrested too and held at FOB Ithaca.
     */
    public static boolean standDown(TextPanelAPI text) {
        if (!isStandDownReady() || !hasDaudAccess()) return false;
        MemoryAPI memory = sector();
        memory.set(STOOD_DOWN, true);
        memory.set(VOSS_ARRESTED, true);
        AviColonyQuest.arrest();
        HefSiteDefense.withdrawAvi();
        CampaignFleetAPI armada = HefBattleReinforcements.findArmada();
        if (armada == null) AviEagle.handOver(null);
        else OdysseyStrandedFleetsScript.postArmadaAtIthaca(armada);
        memory.unset(LOCKED);
        // Stand down through fleet orders. Reputation stays where the war left it.
        memory.unset(CountryHome.PEACE_SINCE);
        PeregriniFleets.syncFactionRelations();
        for (CampaignFleetAPI fleet : allHefFleets()) applyStandDown(fleet);
        complete("stood down", text);
        return true;
    }

    /** Called from every HEF fleet configuration; makes the fleet non-hostile after the order. */
    static void applyStandDown(CampaignFleetAPI fleet) {
        if (fleet == null || !isStoodDown()) return;
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE,
                STAND_DOWN_REASON, true, -1f);
        memory.set(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE, true);
        memory.unset(MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE);
    }

    private static void clearStandDown(CampaignFleetAPI fleet) {
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE,
                STAND_DOWN_REASON, false, 0f);
        memory.unset(MemFlags.NON_HOSTILE_OVERRIDES_MAKE_HOSTILE);
    }

    /** A confirmed attack, including pursuit or a station assault, breaks a stand-down. */
    static void commitAttack(TextPanelAPI text) {
        FactionAPI faction = hef();
        if (faction == null) return;
        MemoryAPI memory = sector();
        float before = faction.getRelationship(Factions.PLAYER);
        if (before <= ATTACK_RELATION && memory.getBoolean(LOCKED) && !memory.getBoolean(STOOD_DOWN)) return;
        if (memory.getBoolean(STOOD_DOWN)) {
            memory.unset(STOOD_DOWN);
            for (CampaignFleetAPI fleet : allHefFleets()) clearStandDown(fleet);
        }
        memory.set(LOCKED, true);
        faction.setRelationship(Factions.PLAYER, ATTACK_RELATION);
        HefReputation.enforce(faction, Global.getSector().getFaction(PeregriniFleets.TEMPLATE_FACTION));
        if (text != null && before > ATTACK_RELATION) {
            com.fs.starfarer.api.impl.campaign.CoreReputationPlugin.addAdjustmentMessage(
                    ATTACK_RELATION - before, faction, null, text, null, null, true, 0f);
        }
    }

    static void lockHostility(TextPanelAPI text) {
        commitAttack(text);
        sync(text);
    }

    /**
     * Hostility with the HEF is permanent: once it turns Hostile, reputation is held there.
     * Only Daud's stand-down order ends it.
     */
    static void lockWhenHostile() {
        if (sector().getBoolean(LOCKED) || sector().getBoolean(STOOD_DOWN) || !isHefHostile()) return;
        sector().set(LOCKED, true);
        Global.getLogger(HegemonyExpeditionQuest.class).info("HEF hostility is now permanent");
    }

    /** While locked, reputation cannot rise above hostile. */
    static void clampLockedRelation() {
        if (!sector().getBoolean(LOCKED) || sector().getBoolean(STOOD_DOWN)) return;
        if (hef().getRelationship(Factions.PLAYER) > HOSTILE_RELATION) {
            hef().setRelationship(Factions.PLAYER, HOSTILE_RELATION);
        }
    }

    private static java.util.List<CampaignFleetAPI> allHefFleets() {
        java.util.List<CampaignFleetAPI> result = new ArrayList<CampaignFleetAPI>();
        for (LocationAPI location : Global.getSector().getAllLocations()) {
            for (CampaignFleetAPI fleet : location.getFleets()) {
                if (fleet.isPlayerFleet()) continue;
                if (!HegemonyExpeditionFaction.isExpeditionFaction(fleet.getFaction())) continue;
                result.add(fleet);
            }
        }
        return result;
    }

    private static void complete(String outcome, TextPanelAPI text) {
        if (sector().getBoolean(DONE)) return;
        sector().set(DONE, true);
        boolean destroyed = "destroyed".equals(outcome);
        if (destroyed) sector().set(DEFEATED, true);
        DriftingWallEncounter.liberate(destroyed && !sector().getBoolean(AVI_KILLED));
        TroyAnchorageSiege.sync();
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player != null) {
            player.getCargo().addSpecial(new SpecialItemData(PACKAGE_ID, null), 1f);
            if (text != null) {
                com.fs.starfarer.api.impl.campaign.rulecmd.AddRemoveCommodity
                        .addItemGainText(new SpecialItemData(PACKAGE_ID, null), 1, text);
            }
        }
        HefWarIntel.end(outcome, text);
    }

    // Kept solely for deserializing and displaying a legacy entry before the next upkeep.
    @Override
    public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
        info.addPara(getName(), getTitleColor(mode), 0f);
    }

    @Override
    public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        info.addPara(outcome == null ? getName() : "stood down".equals(outcome)
                ? "Daud ordered the HEF to stand down." : "Voss's final fleet was destroyed.", 10f);
    }

    @Override
    public String getName() {
        return HefWarIntel.TITLE + (outcome == null ? "" : " - Complete");
    }

    @Override
    public String getIcon() {
        return FobIthacaContacts.commanderPortrait();
    }
}
