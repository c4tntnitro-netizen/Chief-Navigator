package chiefnavigator.quest;

import chiefnavigator.campaign.DomainSecurityIFFAuthorization;
import chiefnavigator.weapons.IthacaResearchUpgrades;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.PersonImportance;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.characters.FullName;
import com.fs.starfarer.api.characters.ImportantPeopleAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.util.Misc;

/** Persistent campaign state for Menelaus's Labors. */
public final class MenelausTrial {
    public static final String PERSON_ID = "chief_navigator_menelaus";
    public static final String STRATEGOS_RANK_ID =
            "chief_navigator_strategos";
    public static final String STRATEGOS_POST_ID =
            "chief_navigator_strategic_intelligence";
    public static final String PERSON_OWNER_MARKER =
            "$chief_navigator_menelaus_owned_v1";
    private static final String PERSON_CREATION_LATCH =
            "$chief_navigator_menelaus_created_v1";
    public static final String ACCEPTED =
            "$chief_navigator_menelaus_trial_accepted";
    public static final String MOTHERSHIPS_CLEARED =
            "$chief_navigator_menelaus_motherships_cleared";
    static final String BREACH_STATION_LOST = "$chief_navigator_labor_v_station_lost_v1";
    static final String ALL_SPARTAN_SHIPS_RETURNED = "$chief_navigator_labor_v_all_ships_returned_v1";
    public static final String GAUTAMA_DEFEATED =
            "$chief_navigator_menelaus_gautama_defeated";
    public static final String FINAL_LABOR_REVEALED =
            "$chief_navigator_menelaus_final_labor_revealed";
    public static final String FINAL_LABOR_BRIEFED =
            "$chief_navigator_menelaus_final_labor_briefed_v2";
    private static final String LEGACY_FINAL_LABOR_BRIEFED =
            "$chief_navigator_menelaus_final_labor_briefed";
    public static final String FINAL_DEBRIEF_COMPLETE =
            "$chief_navigator_menelaus_final_debrief_complete_v1";
    public static final String DOMAIN_EPIC = "$chief_navigator_domain_epic_v1";
    public static final String FINAL_LABOR_FAILED =
            "$chief_navigator_menelaus_final_labor_failed_v1";
    public static final String FINAL_LABOR_GATE_SCAN_FAILED =
            "$chief_navigator_menelaus_final_labor_gate_scan_failed_v1";
    private static final String LABOR_REPORT_MIGRATION =
            "$chief_navigator_menelaus_labor_reports_migrated_v1";
    private static final String LABOR_I_REPORTED =
            "$chief_navigator_menelaus_labor_i_reported_v1";
    private static final String LABOR_II_REPORTED =
            "$chief_navigator_menelaus_labor_ii_reported_v1";
    private static final String LABOR_III_REPORTED =
            "$chief_navigator_menelaus_labor_iii_reported_v1";
    private static final String LABOR_IV_REPORTED =
            "$chief_navigator_menelaus_labor_iv_reported_v1";
    private static final String THIRD_LABOR_FORCED_FOR_TESTING =
            "$chief_navigator_menelaus_third_labor_forced_v1";
    private static final String FINAL_LABOR_FORCED_FOR_TESTING =
            "$chief_navigator_menelaus_final_labor_forced_v1";
    public static final String WALL_FRIENDLY =
            "$chief_navigator_drifting_wall_friendly";
    static final String WALL_CLEARED_EARLY =
            "$chief_navigator_drifting_wall_cleared_early_v1";
    private static final String WALL_EARLY_REACTION_ACKNOWLEDGED =
            "$chief_navigator_drifting_wall_early_reaction_v1";
    public static final String MOTHERSHIP_MARKER =
            "$chief_navigator_sealed_mothership_poi";
    public static final String ASHEN_ESCALATED =
            "$chief_navigator_menelaus_ashen_escalated";
    private static final String WORLD_INITIALIZED_V1 =
            "$chief_navigator_menelaus_world_initialized_v1";

    public static final int LABOR_NONE = 0;
    public static final int LABOR_WALL = 1;
    public static final int LABOR_RESEARCH = 2;
    public static final int LABOR_MOTHERSHIPS = 3;
    public static final int LABOR_GAUTAMA = 4;
    // Added after the original four-stage save format. Keep Gautama at 4 so
    // serialized Intel entries remain readable; sequence is derived below.
    public static final int LABOR_SENSOR = 5;
    public static final int LABOR_COMPLETE = 6;

    private static final String PORTRAIT_CATEGORY = "characters";
    private static final String PORTRAIT_ID = "chief_navigator_menelaus";
    private static final String MOTHERSHIP_PREFIX =
            "chief_navigator_sealed_mothership_";
    private static final String MOTHERSHIP_SPAWNED_PREFIX =
            "$chief_navigator_sealed_mothership_spawned_";
    private static final String MOTHERSHIP_DEFEATED_PREFIX =
            "$chief_navigator_sealed_mothership_defeated_";
    private static final String MOTHERSHIP_INVALID_PREFIX =
            "$chief_navigator_sealed_mothership_invalid_v1_";
    private static final String MOTHERSHIP_INDEX =
            "$chief_navigator_sealed_mothership_index";
    private static final String MOTHERSHIP_FRIENDLY =
            "$chief_navigator_restored_mothership_friendly_v1";
    private static final String MOTHERSHIP_COMBAT_PROXY_SUFFIX =
            "_combat_proxy";
    private static final String MOTHERSHIP_COMBAT_PROXY_MARKER =
            "$chief_navigator_mothership_combat_proxy_v1";
    // The station leads each roster. Count only the drones, in order of victories.
    private static final int[] MOTHERSHIP_ESCORT_COUNTS = {5, 6, 7, 9};
    private static final String[] MOTHERSHIP_DEFENSE = {
        "station_derelict_survey_mothership_Standard",
        "warden_Defense", "defender_PD", "sentry_FS", "bastillon_Standard", "rampart_Standard",
        "warden_Defense", "bastillon_Standard", "defender_PD", "sentry_FS"
    };
    private static final String ROAMER_PREFIX =
            "chief_navigator_wall_derelict_roamer_";
    private static final String FRIENDLY_PREFIX =
            "chief_navigator_unsealed_guard_";
    private static final String FRIENDLY_INVALID_PREFIX =
            "$chief_navigator_unsealed_guard_invalid_v1_";
    private static final String FRIENDLY_SPAWNED_PREFIX =
            "$chief_navigator_unsealed_guard_spawned_v1_";
    public static final String FRIENDLY_DRONE_PATROL_MARKER =
            "$chief_navigator_friendly_drone_patrol_v1";
    private static final String TRIAL_IMPORTANT =
            "chief_navigator_menelaus_first_trial";
    private static final String ASHEN_ROAMER_PREFIX =
            "chief_navigator_ashen_trial_roamer_";

    private static final String[] MOTHERSHIP_NAMES = {
        "Aegis", "Argos", "Daedalus", "Pylos"
    };
    private static final float[][] MOTHERSHIP_OFFSETS = {
        {5200f, 4700f}, {-7000f, 4000f},
        {6500f, -4800f}, {-7600f, -5000f}
    };
    private static final float[][] ROAMER_OFFSETS = {
        {2600f, 900f}, {1900f, 3100f}, {-1800f, 3300f},
        {-3500f, 1500f}, {-3300f, -1800f}, {-1400f, -3500f},
        {2300f, -3200f}, {3900f, -1200f}, {4400f, 2100f},
        {-4700f, 300f}
    };
    private static final String[][] ROAMER_LOADOUTS = {
        {"defender_PD", "sentry_FS", "picket_Assault"},
        {"bastillon_Standard", "sentry_FS", "warden_Defense"},
        {"warden_Defense", "defender_PD", "defender_PD"},
        {"berserker_Assault", "picket_Assault", "sentry_FS"},
        {"bastillon_Standard", "warden_Defense", "warden_Defense"},
        {"defender_PD", "sentry_FS", "picket_Assault"},
        {"bastillon_Standard", "defender_PD", "picket_Assault"},
        {"berserker_Assault", "sentry_FS", "sentry_FS"},
        {"picket_Assault", "warden_Defense", "defender_PD"},
        {"bastillon_Standard", "picket_Assault", "picket_Assault"}
    };
    private static final String[] FRIENDLY_VARIANTS = {
        "berserker_Assault",
        "defender_PD",
        "picket_Assault",
        "sentry_FS",
        "warden_Defense"
    };
    private static final float[][] ASHEN_ROAMER_OFFSETS = {
        {8000f, 3800f}, {0f, 6500f}, {-7000f, 4200f},
        {-7500f, -3500f}, {0f, -6500f}, {8500f, -3600f}
    };

    private MenelausTrial() { }

    /** Creates the Labor population once during initial world generation. */
    public static void ensureWorld(StarSystemAPI system) {
        if (system == null || Global.getSector() == null) return;
        if (system.getMemoryWithoutUpdate().getBoolean(
                WORLD_INITIALIZED_V1)) return;
        // Commit before construction. A partial failure is left visible and
        // unsupported instead of being retried as a destructive repair pass.
        system.getMemoryWithoutUpdate().set(WORLD_INITIALIZED_V1, true);
        reconcileLegacyLaborReports();
        getOrCreateMenelaus();
        // Lacedaemon drone patrols and the Odyssey Expanse's unmoored drone packs
        // are now seeded patrols (OrionSeededPatrols) that exist only while the
        // player is near, so world generation no longer creates them.
        SectorEntityToken wall = system.getEntityById(
                DriftingWallEncounter.FLEET_ID);
        if (!DriftingWallEncounter.isDriftingWall(wall)) return;

        for (int i = 0; i < MOTHERSHIP_NAMES.length; i++) {
            ensureMothership(system, wall, i);
        }
        refreshProgress(system);
        if (isAccepted()) MenelausSensorLabor.ensureWorld();
    }

    /**
     * Historical compatibility entry point. Cross-location fleet repair was
     * retired; serialized fleet placement is authoritative.
     */
    static boolean relocateEscapedDerelict(CampaignFleetAPI fleet) {
        return false;
    }

    /** Reconciles objective POIs and unlocked allies after relevant quest/world events. */
    public static void refreshProgress(StarSystemAPI system) {
        if (system == null || Global.getSector() == null) return;
        reconcileLegacyLaborReports();
        if (getMothershipsDefeated() >= MOTHERSHIP_NAMES.length) {
            memory().set(MOTHERSHIPS_CLEARED, true);
        }
        if (isAccepted()) {
            MenelausSensorLabor.refreshWorldState();
            revealFinalLaborIfReady();
            if (isLaborReported(LABOR_MOTHERSHIPS)) {
                ensureFriendlyArmy(system, MOTHERSHIP_NAMES.length * 2);
            }
            MenelausTrialIntel.syncProgress(true);
            if (isComplete()) ensurePostTrialConsequences();
        }
        // Reconcile markers even before the first Labor is accepted. This
        // clears serialized objective reasons from older saves instead of
        // leaving motherships or later-Labor POIs prematurely marked.
        markLiveObjectivesImportant(system);
    }

    public static PersonAPI getOrCreateMenelaus() {
        ImportantPeopleAPI people = Global.getSector().getImportantPeople();
        PersonAPI person = people.getPerson(PERSON_ID);
        if (person == null) {
            if (memory().getBoolean(PERSON_CREATION_LATCH)) return null;
            // Commit before construction so a partial failure cannot turn a
            // later menu/timer lookup into an unbounded recreation loop.
            memory().set(PERSON_CREATION_LATCH, true);
            person = Global.getFactory().createPerson();
            person.setId(PERSON_ID);
            person.setName(new FullName(
                    "Menelaus", "", FullName.Gender.ANY));
            person.setGender(FullName.Gender.ANY);
            person.setFaction(TaskForceSpartanFaction.ID);
            person.setPostId(STRATEGOS_POST_ID);
            person.setImportance(PersonImportance.VERY_HIGH);
            person.setAICoreId(Commodities.ALPHA_CORE);
            person.setPortraitSprite(Global.getSettings().getSpriteName(
                    PORTRAIT_CATEGORY, PORTRAIT_ID));
            person.getMemoryWithoutUpdate().set(PERSON_OWNER_MARKER, true);
            people.addPerson(person);
        } else if (!isOwnedMenelaus(person)) {
            memory().set(PERSON_CREATION_LATCH, true);
            return null;
        } else {
            memory().set(PERSON_CREATION_LATCH, true);
        }
        // Reapply these for serialized people created before Strategos and
        // Strategic Intelligence became Menelaus's canonical identity. In
        // particular, removing the Base Commander post keeps vanilla colony
        // administration options out of his Labors conversation.
        person.setRankId(STRATEGOS_RANK_ID);
        person.setPostId(STRATEGOS_POST_ID);
        return person;
    }

    public static boolean isOwnedMenelaus(PersonAPI person) {
        return person != null && PERSON_ID.equals(person.getId())
                && (person.getMemoryWithoutUpdate().getBoolean(
                            PERSON_OWNER_MARKER)
                    || person.getMemoryWithoutUpdate().getBoolean(
                            FobIthacaContacts.MENELAUS_MARKER));
    }

    public static void accept() {
        accept(null);
    }

    public static void accept(TextPanelAPI text) {
        recordAcceptance();
        MenelausTrialIntel.ensureExists(text);
        StarSystemAPI system = OdysseyExpanseSystem.findExisting();
        if (system != null) {
            refreshProgress(system);
            markLiveObjectivesImportant(system);
        }
    }

    private static void recordAcceptance() {
        boolean newlyAccepted = !isAccepted();
        memory().set(ACCEPTED, true);
        MenelausTrialScript.requestReconciliation();
        if (newlyAccepted) {
            // New campaigns use explicit Menelaus report gates. Older saves
            // are reconciled separately from the stage they had reached.
            memory().set(LABOR_REPORT_MIGRATION, true);
        }
        DomainSecurityIFFAuthorization.grant();
    }

    public static boolean isAccepted() {
        return Global.getSector() != null
                && memory().getBoolean(ACCEPTED);
    }

    public static boolean areMothershipsCleared() {
        return Global.getSector() != null
                && memory().getBoolean(MOTHERSHIPS_CLEARED);
    }

    public static boolean canAssaultWall() {
        return !isWallFriendly();
    }

    public static boolean isWallLaborActive() {
        return getCurrentLaborStage() == LABOR_WALL;
    }

    public static boolean isResearchLaborActive() {
        return getCurrentLaborStage() == LABOR_RESEARCH;
    }

    public static boolean isMothershipLaborActive() {
        return getCurrentLaborStage() == LABOR_MOTHERSHIPS;
    }

    public static boolean canAssaultMothership(SectorEntityToken entity) {
        return isMothershipLaborActive() && isMothershipPOI(entity);
    }

    public static boolean isGautamaDefeated() {
        return Global.getSector() != null
                && memory().getBoolean(GAUTAMA_DEFEATED);
    }

    public static boolean isWallFriendly() {
        return Global.getSector() != null
                && memory().getBoolean(WALL_FRIENDLY);
    }

    public static boolean shouldAcknowledgeEarlyWall() {
        return isAccepted()
                && memory().getBoolean(WALL_CLEARED_EARLY)
                && !memory().getBoolean(WALL_EARLY_REACTION_ACKNOWLEDGED);
    }

    public static void acknowledgeEarlyWall() {
        if (Global.getSector() != null) {
            memory().set(WALL_EARLY_REACTION_ACKNOWLEDGED, true);
        }
    }

    /** The four preparatory Labors, including their Menelaus reports. */
    public static boolean areInitialLaborsComplete() {
        return isAccepted()
                && (memory().getBoolean(FINAL_LABOR_FORCED_FOR_TESTING)
                    || isWallFriendly()
                    && pendingFirstTwoLabors() == LABOR_NONE
                    && MenelausSensorLabor.isComplete()
                    && isLaborReported(LABOR_WALL)
                    && isLaborReported(LABOR_SENSOR));
    }

    public static boolean isFinalLaborRevealed() {
        return areInitialLaborsComplete();
    }

    public static boolean isFinalLaborActive() {
        return getCurrentLaborStage() == LABOR_GAUTAMA
                && isFinalLaborBriefed()
                && !isGautamaDefeated()
                && !isFinalLaborFailed();
    }

    public static boolean isFinalLaborFailed() {
        return Global.getSector() != null
                && memory().getBoolean(FINAL_LABOR_FAILED);
    }

    /** Legacy failure entry point retained for existing integrations. */
    public static boolean failFinalLabor() {
        if (Global.getSector() == null || isGautamaDefeated()
                || isFinalLaborFailed()) {
            return false;
        }
        memory().set(FINAL_LABOR_FAILED, true);
        MenelausTrialScript.requestReconciliation();
        memory().unset(FINAL_DEBRIEF_COMPLETE);
        MenelausTrialIntel.syncProgress(true);
        return true;
    }

    public static boolean isFinalLaborGateScanFailed() {
        return Global.getSector() != null
                && memory().getBoolean(FINAL_LABOR_GATE_SCAN_FAILED);
    }

    /** Failure is now earned only by the completed, interruptible Gate scan. */
    public static boolean failFinalLaborGateScan() {
        if (Global.getSector() == null || isGautamaDefeated() || isFinalLaborFailed()) return false;
        memory().set(FINAL_LABOR_GATE_SCAN_FAILED, true);
        return failFinalLabor();
    }

    /** The Heavenly Strike is dead, but the player has not reported back. */
    public static boolean isFinalDebriefPending() {
        return Global.getSector() != null
                && !isFinalLaborFailed()
                && isGautamaDefeated()
                && !memory().getBoolean(FINAL_DEBRIEF_COMPLETE);
    }

    public static boolean canReceiveDomainEpic() {
        return Global.getSector() != null && memory().getBoolean(FINAL_DEBRIEF_COMPLETE)
                && !memory().getBoolean(DOMAIN_EPIC);
    }

    public static boolean receiveDomainEpic() {
        return canReceiveDomainEpic() && chiefnavigator.compat.PeerlessRewards.awardOnce(DOMAIN_EPIC);
    }

    /** Commits Labor V only when the player finishes Menelaus's debrief. */
    public static boolean completeFinalDebrief() {
        if (!isFinalDebriefPending()) return false;
        memory().set(FINAL_DEBRIEF_COMPLETE, true);
        var people = Global.getSector().getImportantPeople();
        if (people != null) SinniOfficerTraining.upgradeAfterDebrief(people.getPerson(SinniContact.PERSON_ID));
        OrionFrontier.ensureGenerated(OdysseyExpanseSystem.findExisting());
        MenelausTrialScript.requestReconciliation();
        receiveDomainEpic();
        PostLaborHuntIntel.sync(null);
        MenelausCompletionDialogPlugin.request();
        return true;
    }

    /** Commits Labor V only after the player selects its acceptance option. */
    public static boolean acceptFinalLabor(TextPanelAPI text) {
        if (!isFinalLaborRevealed() || isFinalLaborBriefed()
                || isGautamaDefeated() || isFinalLaborFailed()) {
            return false;
        }
        memory().set(FINAL_LABOR_BRIEFED, true);
        MenelausTrialScript.requestReconciliation();
        MenelausTrialIntel.ensureExists(text);
        FinalLaborMusic.playMissionStart();
        return true;
    }

    /** Legacy entry point retained for console and old integration callers. */
    public static void acknowledgeFinalLabor() {
        acceptFinalLabor(null);
    }

    public static boolean isFinalLaborBriefed() {
        return Global.getSector() != null
                && memory().getBoolean(FINAL_LABOR_BRIEFED);
    }

    /** All five sequential Labors are complete. */
    public static boolean isComplete() {
        return getCurrentLaborStage() == LABOR_COMPLETE;
    }

    /**
     * Derives the active quest from durable objective and report flags.
     */
    public static int getCurrentLaborStage() {
        if (!isAccepted()) return LABOR_NONE;
        reconcileLegacyLaborReports();
        repairPrematureFinalLaborBriefing();
        if (memory().getBoolean(FINAL_LABOR_FORCED_FOR_TESTING)) {
            return isGautamaDefeated()
                    && memory().getBoolean(FINAL_DEBRIEF_COMPLETE)
                            ? LABOR_COMPLETE : LABOR_GAUTAMA;
        }
        int pending = pendingFirstTwoLabors();
        if (pending != LABOR_NONE) return pending;
        if (!isWallFriendly() || !isLaborReported(LABOR_WALL)) {
            return LABOR_WALL;
        }
        if (!MenelausSensorLabor.isComplete()
                || !isLaborReported(LABOR_SENSOR)) {
            return LABOR_SENSOR;
        }
        if (!isGautamaDefeated()) return LABOR_GAUTAMA;
        return memory().getBoolean(FINAL_DEBRIEF_COMPLETE)
                ? LABOR_COMPLETE : LABOR_GAUTAMA;
    }

    private static int pendingFirstTwoLabors() {
        if (memory().getBoolean(THIRD_LABOR_FORCED_FOR_TESTING)) return LABOR_NONE;
        if (!areMothershipsCleared()
                || !isLaborReported(LABOR_MOTHERSHIPS)) {
            return LABOR_MOTHERSHIPS;
        }
        if (!isResearchLaborComplete()
                || !isLaborReported(LABOR_RESEARCH)) {
            return LABOR_RESEARCH;
        }
        return LABOR_NONE;
    }

    /** Skip only the first two gates. The Wall, Mara and the final defense keep their normal reports. */
    public static boolean forceThirdLaborForTesting() {
        if (Global.getSector() == null) return false;
        int stage = getCurrentLaborStage();
        if (stage != LABOR_NONE && stage != LABOR_MOTHERSHIPS && stage != LABOR_RESEARCH) return false;
        StarSystemAPI expanse = OdysseyExpanseSystem.findExisting();
        if (expanse == null || (!isWallFriendly() && DriftingWallEncounter.find() == null)) return false;

        if (!isAccepted()) recordAcceptance();
        // Backfill exploration and salvage before supplying only the missing field credit.
        MenelausTrialIntel.ensureExists(null);
        LaborEventIntel.addConsolePoints(LaborEventIntel.remaining(LABOR_RESEARCH));
        memory().set(THIRD_LABOR_FORCED_FOR_TESTING, true);
        MenelausTrialScript.requestReconciliation();
        refreshProgress(expanse);
        return isWallLaborActive();
    }

    /** True while Labor V is revealed by a report but not yet briefed. */
    public static boolean isFinalLaborBriefingPending() {
        if (Global.getSector() == null || !isAccepted()
                || memory().getBoolean(FINAL_LABOR_FORCED_FOR_TESTING)) {
            return false;
        }
        if (isLaborReportPending(LABOR_SENSOR)) {
            return true;
        }
        return areInitialLaborsComplete() && !isFinalLaborBriefed();
    }

    /**
     * Console-test hook: skips prerequisite gating without consuming or
     * deleting any of the earlier Labors' authored objectives.
     */
    public static boolean forceFinalLaborAvailableForTesting() {
        if (Global.getSector() == null) return false;
        if (!isAccepted()) accept();
        memory().set(FINAL_LABOR_FORCED_FOR_TESTING, true);
        memory().unset(GAUTAMA_DEFEATED);
        memory().unset(BREACH_STATION_LOST);
        memory().unset(ALL_SPARTAN_SHIPS_RETURNED);
        memory().unset(FINAL_LABOR_FAILED);
        memory().unset(FINAL_LABOR_GATE_SCAN_FAILED);
        memory().unset(FINAL_DEBRIEF_COMPLETE);
        MenelausCompletionDialogPlugin.resetForTesting();
        FinalLaborGateScanFailureDialogPlugin.resetForTesting();
        memory().set(FINAL_LABOR_REVEALED, true);
        memory().set(FINAL_LABOR_BRIEFED, true);

        StarSystemAPI expanse = OdysseyExpanseSystem.findExisting();
        if (expanse != null) refreshProgress(expanse);
        MenelausSensorLabor.ensureWorld();
        MenelausTrialIntel.syncProgress(true);
        return isFinalLaborActive();
    }

    public enum FinalLaborResult { COMPLETED, ALREADY_COMPLETE, BUSY, MISSING_WORLD }

    /** Console shortcut. Commit the normal debrief without starting a new invasion. */
    public static FinalLaborResult completeFinalLaborForTesting() {
        if (Global.getSector() == null) return FinalLaborResult.MISSING_WORLD;
        if (memory().getBoolean(FINAL_DEBRIEF_COMPLETE)) return FinalLaborResult.ALREADY_COMPLETE;
        StarSystemAPI ashen = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.ASHEN_VERGE_ID);
        if (OdysseyExpanseSystem.findExisting() == null || ashen == null
                || !OdysseyExpanseSystem.isFobIthaca(ashen.getEntityById(IthacaSectionEncounter.FOB_ENTITY_ID))) {
            return FinalLaborResult.MISSING_WORLD;
        }
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player == null || player.getBattle() != null
                || !OdysseyPredatorScript.resolveFinalLaborForTesting(ashen)) {
            return FinalLaborResult.BUSY;
        }

        if (!isAccepted()) recordAcceptance();
        if (!areInitialLaborsComplete()) memory().set(FINAL_LABOR_FORCED_FOR_TESTING, true);
        memory().set(FINAL_LABOR_REVEALED, true);
        memory().set(FINAL_LABOR_BRIEFED, true);
        memory().unset(FINAL_LABOR_FAILED);
        memory().unset(FINAL_LABOR_GATE_SCAN_FAILED);
        FinalLaborGateScanFailureDialogPlugin.resetForTesting();
        memory().set(GAUTAMA_DEFEATED, true);
        completeFinalDebrief();
        MenelausTrialIntel.syncProgress(true);
        ensurePostTrialConsequences();
        FinalLaborMusic.releaseMissionMusic();
        return FinalLaborResult.COMPLETED;
    }

    public static int getMothershipObjectiveTotal() {
        return MOTHERSHIP_NAMES.length;
    }

    public static int getWallObjectiveProgress() {
        return isWallFriendly() ? 1 : 0;
    }

    public static int getGautamaObjectiveProgress() {
        return OdysseyPredatorScript.getFinalLaborInvasionProgress();
    }

    public static int getGautamaObjectiveTarget() {
        return OdysseyPredatorScript.getFinalLaborInvasionTarget();
    }

    public static int getResearchStationsResearched() {
        return OdysseyExpanseSystem.getResearchedStationCount();
    }

    public static int getResearchStationTotal() {
        return OdysseyExpanseSystem.getResearchStationTotal();
    }

    /** Labor II needs any four of the six unique components installed. */
    public static int getResearchObjectiveTarget() {
        return 4;
    }

    /** Required Labor progress counts delivery and installation, not salvage. */
    public static int getResearchObjectiveProgress() {
        return IthacaResearchUpgrades.getInstalledCount();
    }

    /** True when the parts in hand can finish Labor II at Menelaus's ledger. */
    public static boolean canCompleteResearchLaborAtIthaca() {
        return getResearchObjectiveProgress()
                + IthacaResearchUpgrades.getAvailableCount()
                >= getResearchObjectiveTarget();
    }

    public static boolean isResearchLaborComplete() {
        if (Global.getSector() == null) return false;
        // A reported Labor is durable completion state. This preserves saves
        // which passed Labor II under the historical five-station rule before
        // components became physical, consumable upgrades.
        return memory().getBoolean(LABOR_II_REPORTED)
                || getResearchObjectiveProgress()
                        >= getResearchObjectiveTarget();
    }

    public static int getMothershipsDefeated() {
        if (Global.getSector() == null) return 0;
        int result = 0;
        for (int i = 0; i < MOTHERSHIP_NAMES.length; i++) {
            if (memory().getBoolean(MOTHERSHIP_DEFEATED_PREFIX + i)) {
                result++;
            }
        }
        return result;
    }

    public static int getMothershipsRemaining() {
        return MOTHERSHIP_NAMES.length - getMothershipsDefeated();
    }

    public static int getFriendlyFleetCount() {
        return isLaborReported(LABOR_MOTHERSHIPS)
                ? MOTHERSHIP_NAMES.length * 2 : 0;
    }

    /** True when a Labor's field objective is finished. */
    public static boolean isLaborObjectiveComplete(int stage) {
        if (stage == LABOR_MOTHERSHIPS) return areMothershipsCleared();
        if (stage == LABOR_RESEARCH) return isResearchLaborComplete();
        if (stage == LABOR_WALL) return isWallFriendly();
        if (stage == LABOR_SENSOR) return MenelausSensorLabor.isComplete();
        if (stage == LABOR_GAUTAMA) return isGautamaDefeated();
        return false;
    }

    /** True after the player has returned to Menelaus for this Labor. */
    public static boolean isLaborReported(int stage) {
        if (Global.getSector() == null) return false;
        reconcileLegacyLaborReports();
        if (stage == LABOR_MOTHERSHIPS) {
            return memory().getBoolean(LABOR_I_REPORTED);
        }
        if (stage == LABOR_RESEARCH) {
            return memory().getBoolean(LABOR_II_REPORTED);
        }
        if (stage == LABOR_WALL) {
            return memory().getBoolean(LABOR_III_REPORTED);
        }
        if (stage == LABOR_SENSOR) {
            return memory().getBoolean(LABOR_IV_REPORTED);
        }
        if (stage == LABOR_GAUTAMA) {
            return memory().getBoolean(FINAL_DEBRIEF_COMPLETE);
        }
        return false;
    }

    /** Field work is complete, but advancement awaits a report at Ithaca. */
    public static boolean isLaborReportPending(int stage) {
        return getCurrentLaborStage() == stage
                && isLaborObjectiveComplete(stage)
                && !isLaborReported(stage)
                && LaborEventIntel.remaining(stage) == 0;
    }

    /** Commits one preparatory Labor only from its Menelaus report scene. */
    public static boolean reportLabor(int stage) {
        if (Global.getSector() == null || !isLaborReportPending(stage)) {
            return false;
        }
        String flag = getLaborReportFlag(stage);
        if (flag == null) return false;
        memory().set(flag, true);
        MenelausTrialScript.requestReconciliation();

        StarSystemAPI expanse = OdysseyExpanseSystem.findExisting();
        if (expanse != null) {
            if (stage == LABOR_MOTHERSHIPS) {
                applyMothershipReportOutcome(expanse);
            }
            MenelausSensorLabor.ensureWorld();
            refreshProgress(expanse);
        } else {
            revealFinalLaborIfReady();
            MenelausTrialIntel.syncProgress(true);
        }
        return true;
    }

    /** True only for one of the four fixed Domain mothership POIs. */
    public static boolean isMothershipPOI(SectorEntityToken entity) {
        if (entity == null || entity.getMemoryWithoutUpdate() == null
                || !entity.getMemoryWithoutUpdate().getBoolean(
                        MOTHERSHIP_MARKER)) return false;
        int index = getMothershipIndex(entity);
        return index >= 0 && index < MOTHERSHIP_NAMES.length
                && (MOTHERSHIP_PREFIX + index).equals(entity.getId());
    }

    /** True for a post-report mothership rebuilt under Menelaus's IFF. */
    public static boolean isFriendlyMothership(SectorEntityToken entity) {
        return isMothershipPOI(entity)
                && entity.getMemoryWithoutUpdate().getBoolean(
                        MOTHERSHIP_FRIENDLY);
    }

    public static String getMothershipDisplayName(SectorEntityToken entity) {
        int index = getMothershipIndex(entity);
        if (index < 0 || index >= MOTHERSHIP_NAMES.length) {
            return "Sealed Domain Mothership";
        }
        return (isFriendlyMothership(entity)
                ? "Restored Guard Mothership "
                : "Sealed Domain Mothership ") + MOTHERSHIP_NAMES[index];
    }

    /** Each mothership has one Rampart and a growing screen of lighter drones. */
    public static CampaignFleetAPI createMothershipCombatProxy(
            SectorEntityToken poi) {
        if (!canAssaultMothership(poi)
                || poi.getContainingLocation() == null) {
            return null;
        }
        int index = getMothershipIndex(poi);
        if (index < 0 || index >= MOTHERSHIP_NAMES.length
                || memory().getBoolean(MOTHERSHIP_DEFEATED_PREFIX + index)) {
            return null;
        }

        String proxyId = MOTHERSHIP_PREFIX + index
                + MOTHERSHIP_COMBAT_PROXY_SUFFIX;
        LocationAPI location = poi.getContainingLocation();
        SectorEntityToken stale = location.getEntityById(proxyId);
        if (stale != null) {
            if (!(stale instanceof CampaignFleetAPI)
                    || ((CampaignFleetAPI) stale).isPlayerFleet()
                    || stale == Global.getSector().getPlayerFleet()
                    || !stale.getMemoryWithoutUpdate().getBoolean(
                            MOTHERSHIP_COMBAT_PROXY_MARKER)
                    || TroyArrivalScript.isFleetBusyForMutation(
                            (CampaignFleetAPI) stale)) {
                return null;
            }
            location.removeEntity(stale);
        }

        CampaignFleetAPI fleet = createFleet(
                Factions.DERELICT,
                proxyId,
                getMothershipDisplayName(poi) + " Defense",
                java.util.Arrays.copyOf(MOTHERSHIP_DEFENSE,
                        1 + MOTHERSHIP_ESCORT_COUNTS[getMothershipsDefeated()]));
        configureHostileFleet(fleet);
        fleet.getMemoryWithoutUpdate().set(
                MOTHERSHIP_COMBAT_PROXY_MARKER, true);
        location.addEntity(fleet);
        fleet.setLocation(poi.getLocation().x, poi.getLocation().y);
        return fleet;
    }

    /** Removes the temporary fleet and commits victory against its POI. */
    public static void finishMothershipCombat(
            SectorEntityToken poi, CampaignFleetAPI proxy) {
        boolean ownedProxy = proxy != null
                && !proxy.isPlayerFleet()
                && proxy != Global.getSector().getPlayerFleet()
                && proxy.getMemoryWithoutUpdate().getBoolean(
                        MOTHERSHIP_COMBAT_PROXY_MARKER);
        boolean defeated = ownedProxy && isMothershipDestroyed(proxy);
        LocationAPI location = poi == null ? null : poi.getContainingLocation();
        if (ownedProxy && proxy.getContainingLocation() != null) {
            proxy.getContainingLocation().removeEntity(proxy);
        }
        if (!defeated || !isMothershipPOI(poi)) return;

        int index = getMothershipIndex(poi);
        if (index < 0 || index >= MOTHERSHIP_NAMES.length) return;
        memory().set(MOTHERSHIP_DEFEATED_PREFIX + index, true);
        if (location != null) {
            Misc.makeUnimportant(poi, TRIAL_IMPORTANT);
            if (location instanceof StarSystemAPI) {
                StarSystemAPI system = (StarSystemAPI) location;
                location.removeEntity(poi);
                refreshProgress(system);
            } else {
                location.removeEntity(poi);
            }
        }
    }

    /** Victory is the loss of the mothership hull, not every disabled escort. */
    private static boolean isMothershipDestroyed(CampaignFleetAPI proxy) {
        if (proxy == null) return false;
        for (FleetMemberAPI member
                : proxy.getFleetData().getMembersListCopy()) {
            if ("station_derelict_survey_mothership".equals(
                    member.getHullId())) {
                return false;
            }
        }
        return true;
    }

    /** Completes the Wall Labor and permanently changes its campaign IFF. */
    public static void reportWallDisabled(SectorEntityToken wall) {
        if (!DriftingWallEncounter.isDriftingWall(wall)
                || !canAssaultWall()) return;
        if (!isWallLaborActive()) {
            memory().set(WALL_CLEARED_EARLY, true);
        }
        memory().set(WALL_FRIENDLY, true);
        wall.setFaction(Factions.PLAYER);
        wall.getMemoryWithoutUpdate().set(
                MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE, true);
        wall.getMemoryWithoutUpdate().unset(
                MemFlags.MEMORY_KEY_MAKE_HOSTILE);
        wall.getMemoryWithoutUpdate().unset(
                MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE);
        Misc.makeUnimportant(wall, TRIAL_IMPORTANT);
        if (wall.getContainingLocation() instanceof StarSystemAPI) {
            markLiveObjectivesImportant(
                    (StarSystemAPI) wall.getContainingLocation());
        }
        revealFinalLaborIfReady();
        MenelausTrialIntel.syncProgress(true);
    }

    /**
     * Returns an uploaded objective location, falling back to FOB Ithaca.
     */
    public static SectorEntityToken getCurrentObjectiveLocation() {
        return getObjectiveLocationForStage(getCurrentLaborStage());
    }

    /** Return the current objective, or leave the route open while earning points. */
    public static SectorEntityToken getObjectiveLocationForStage(int stage) {
        if (LaborEventIntel.needsPoints(stage)) return null;
        if (isLaborReportPending(stage)) {
            return getFobIthaca();
        }
        StarSystemAPI expanse = OdysseyExpanseSystem.findExisting();
        if (stage == LABOR_WALL && expanse != null) {
            SectorEntityToken wall = expanse.getEntityById(
                    DriftingWallEncounter.FLEET_ID);
            if (DriftingWallEncounter.isDriftingWall(wall)) return wall;
        }
        if (stage == LABOR_RESEARCH) {
            // Once the player is carrying enough uninstalled components, the
            // actionable objective is delivery at Ithaca rather than another
            // optional station.
            if (canCompleteResearchLaborAtIthaca()) {
                SectorEntityToken ithaca = getFobIthaca();
                if (ithaca != null) return ithaca;
            }
            for (SectorEntityToken station :
                    OdysseyExpanseSystem.getRemainingResearchStations()) {
                if (station != null) return station;
            }
            if (expanse != null) return expanse.getCenter();
        }
        if (stage == LABOR_MOTHERSHIPS && expanse != null) {
            for (int i = 0; i < MOTHERSHIP_NAMES.length; i++) {
                SectorEntityToken poi = expanse.getEntityById(MOTHERSHIP_PREFIX + i);
                if (isMothershipPOI(poi)) return poi;
            }
            return expanse.getCenter();
        }
        if (stage == LABOR_SENSOR) {
            SectorEntityToken array = MenelausSensorLabor.getSensorArray();
            if (array != null) return array;
            StarSystemAPI devoured = OdysseyExpanseSystem.findSystemById(
                    OdysseyExpanseSystem.DEVOURED_REACH_ID);
            if (devoured != null) return devoured.getCenter();
        }
        if (stage == LABOR_GAUTAMA) {
            if (isFinalDebriefPending()) {
                StarSystemAPI ashen = OdysseyExpanseSystem.findSystemById(
                        OdysseyExpanseSystem.ASHEN_VERGE_ID);
                SectorEntityToken ithaca = getFobIthaca();
                if (ithaca != null) return ithaca;
            }
            SectorEntityToken objective = OdysseyPredatorScript
                    .getFinalLaborObjective();
            if (objective != null) return objective;
        }
        if (expanse != null) {
            if (!isWallFriendly()) {
                SectorEntityToken wall = expanse.getEntityById(
                        DriftingWallEncounter.FLEET_ID);
                if (DriftingWallEncounter.isDriftingWall(wall)) return wall;
            }
        }
        return getFobIthaca();
    }

    private static SectorEntityToken getFobIthaca() {
        return OdysseyExpanseSystem.getFobIthaca();
    }

    /** Completes the historical post-Labors latch without enlarging patrols. */
    public static void ensurePostTrialConsequences() {
        if (!isComplete() || Global.getSector() == null) return;
        // Lacedaemon drone patrols are seeded patrols now; keep only the latch.
        memory().set(ASHEN_ESCALATED, true);
    }

    private static void ensureMothership(
            StarSystemAPI system, SectorEntityToken wall, int index) {
        if (memory().getBoolean(MOTHERSHIP_DEFEATED_PREFIX + index)) {
            SectorEntityToken proxy = system.getEntityById(
                    MOTHERSHIP_PREFIX + index
                            + MOTHERSHIP_COMBAT_PROXY_SUFFIX);
            if (proxy instanceof CampaignFleetAPI
                    && !isPlayerControlledFleet((CampaignFleetAPI) proxy)
                    && proxy.getMemoryWithoutUpdate().getBoolean(
                            MOTHERSHIP_COMBAT_PROXY_MARKER)
                    && !TroyArrivalScript.isFleetBusyForMutation(
                            (CampaignFleetAPI) proxy)) {
                system.removeEntity(proxy);
            }
            if (isLaborReported(LABOR_MOTHERSHIPS)) {
                ensureFriendlyMothership(system, wall, index);
            } else {
                SectorEntityToken poi = system.getEntityById(
                        MOTHERSHIP_PREFIX + index);
                if (isMothershipPOI(poi)) system.removeEntity(poi);
            }
            return;
        }
        SectorEntityToken existing = system.getEntityById(
                MOTHERSHIP_PREFIX + index);
        if (isMothershipPOI(existing)) {
            configureMothershipPOI(existing, wall, index);
            memory().set(MOTHERSHIP_SPAWNED_PREFIX + index, true);
            return;
        }
        if (existing != null) {
            logInvalidMothershipOnce(index,
                    "objective ID contains incompatible serialized state");
            memory().set(MOTHERSHIP_SPAWNED_PREFIX + index, true);
            return;
        }

        SectorEntityToken poi = system.addCustomEntity(
                MOTHERSHIP_PREFIX + index,
                "Sealed Domain Mothership " + MOTHERSHIP_NAMES[index],
                Entities.DERELICT_MOTHERSHIP,
                Factions.DERELICT);
        configureMothershipPOI(poi, wall, index);
        memory().set(MOTHERSHIP_SPAWNED_PREFIX + index, true);
    }

    private static void configureMothershipPOI(
            SectorEntityToken poi, SectorEntityToken wall, int index) {
        float x = wall.getLocation().x + MOTHERSHIP_OFFSETS[index][0];
        float y = wall.getLocation().y + MOTHERSHIP_OFFSETS[index][1];
        poi.setFixedLocation(x, y);
        poi.getVelocity().set(0f, 0f);
        poi.setFacing(45f * index);
        poi.setFaction(Factions.DERELICT);
        boolean active = isMothershipLaborActive();
        poi.setDiscoverable(active ? null : Boolean.TRUE);
        poi.setSensorProfile(active ? null : Float.valueOf(600f));
        poi.getMemoryWithoutUpdate().set(MOTHERSHIP_MARKER, true);
        poi.getMemoryWithoutUpdate().set(MOTHERSHIP_INDEX, index);
        poi.getMemoryWithoutUpdate().unset(MOTHERSHIP_FRIENDLY);
        poi.getMemoryWithoutUpdate().unset(
                MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE);
        poi.getMemoryWithoutUpdate().set(
                MemFlags.MEMORY_KEY_NO_REP_IMPACT, true);
    }

    /** Restores a defeated mothership at its authored location after report. */
    private static void ensureFriendlyMothership(
            StarSystemAPI system, SectorEntityToken wall, int index) {
        String id = MOTHERSHIP_PREFIX + index;
        SectorEntityToken poi = system.getEntityById(id);
        if (poi != null && !isMothershipPOI(poi)) {
            logInvalidMothershipOnce(index,
                    "friendly objective ID contains incompatible "
                            + "serialized state");
            return;
        }
        if (poi == null) {
            poi = system.addCustomEntity(
                    id,
                    "Restored Guard Mothership " + MOTHERSHIP_NAMES[index],
                    Entities.DERELICT_MOTHERSHIP,
                    IthacaSectionEncounter.COMBAT_GUARD_FACTION_ID);
            poi.getMemoryWithoutUpdate().set(MOTHERSHIP_MARKER, true);
            poi.getMemoryWithoutUpdate().set(MOTHERSHIP_INDEX, index);
        }
        float x = wall.getLocation().x + MOTHERSHIP_OFFSETS[index][0];
        float y = wall.getLocation().y + MOTHERSHIP_OFFSETS[index][1];
        poi.setName("Restored Guard Mothership " + MOTHERSHIP_NAMES[index]);
        poi.setFixedLocation(x, y);
        poi.getVelocity().set(0f, 0f);
        poi.setFacing(45f * index);
        poi.setFaction(IthacaSectionEncounter.COMBAT_GUARD_FACTION_ID);
        poi.setDiscoverable(null);
        poi.setSensorProfile(null);
        poi.getMemoryWithoutUpdate().set(MOTHERSHIP_MARKER, true);
        poi.getMemoryWithoutUpdate().set(MOTHERSHIP_INDEX, index);
        poi.getMemoryWithoutUpdate().set(MOTHERSHIP_FRIENDLY, true);
        poi.getMemoryWithoutUpdate().set(
                MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE, true);
        poi.getMemoryWithoutUpdate().unset(
                MemFlags.MEMORY_KEY_MAKE_HOSTILE);
        poi.getMemoryWithoutUpdate().unset(
                MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE);
        poi.getMemoryWithoutUpdate().set(
                MemFlags.MEMORY_KEY_NO_REP_IMPACT, true);
    }

    private static void applyMothershipReportOutcome(
            StarSystemAPI system) {
        SectorEntityToken wall = system == null ? null
                : system.getEntityById(DriftingWallEncounter.FLEET_ID);
        if (!DriftingWallEncounter.isDriftingWall(wall)) return;
        for (int index = 0; index < MOTHERSHIP_NAMES.length; index++) {
            if (memory().getBoolean(MOTHERSHIP_DEFEATED_PREFIX + index)) {
                ensureFriendlyMothership(system, wall, index);
            }
        }
    }

    private static void logInvalidMothershipOnce(
            int index, String reason) {
        String key = MOTHERSHIP_INVALID_PREFIX + index;
        if (memory().getBoolean(key)) return;
        memory().set(key, true);
        Global.getLogger(MenelausTrial.class).error(
                "Guard Mothership " + index + ": " + reason
                        + "; refusing replacement");
    }

    private static int getMothershipIndex(SectorEntityToken entity) {
        if (entity == null) return -1;
        if (entity.getMemoryWithoutUpdate().contains(MOTHERSHIP_INDEX)) {
            return entity.getMemoryWithoutUpdate().getInt(MOTHERSHIP_INDEX);
        }
        String id = entity.getId();
        if (id == null || !id.startsWith(MOTHERSHIP_PREFIX)) return -1;
        try {
            return Integer.parseInt(id.substring(MOTHERSHIP_PREFIX.length()));
        } catch (RuntimeException ex) {
            return -1;
        }
    }

    /** Each restored mothership releases two finite, friendly drone patrols. */
    private static void ensureFriendlyArmy(
            StarSystemAPI system, int desiredCount) {
        SectorEntityToken wall = system.getEntityById(
                DriftingWallEncounter.FLEET_ID);
        if (!DriftingWallEncounter.isDriftingWall(wall)) return;
        int count = Math.min(desiredCount, MOTHERSHIP_NAMES.length * 2);
        for (int i = 0; i < count; i++) {
            SectorEntityToken existing = system.getEntityById(
                    FRIENDLY_PREFIX + i);
            CampaignFleetAPI fleet = existing instanceof CampaignFleetAPI
                    ? (CampaignFleetAPI) existing : null;
            if (existing != null && fleet == null) {
                String invalidKey = FRIENDLY_INVALID_PREFIX + i;
                if (!memory().getBoolean(invalidKey)) {
                    memory().set(invalidKey, true);
                    Global.getLogger(MenelausTrial.class).error(
                            "Guard patrol ID " + i + " contains "
                                    + "incompatible serialized state; "
                                    + "refusing replacement");
                }
                continue;
            }
            if (fleet != null && (isPlayerControlledFleet(fleet)
                    || !fleet.getMemoryWithoutUpdate().getBoolean(
                            OdysseyPredatorScript
                                    .AUTHORED_MOBILE_DERELICT_MARKER)
                    || TroyArrivalScript.isFleetBusyForMutation(fleet))) {
                continue;
            }
            if (fleet != null && !fleet.isEmpty()) {
                memory().set(FRIENDLY_SPAWNED_PREFIX + i, true);
                configureFriendlyFleet(fleet, system);
                continue;
            }
            if (existing != null) system.removeEntity(existing);
            // Ships transferred to the player, and patrols lost in combat,
            // stay gone. Population refresh never replenishes their rosters.
            if (memory().getBoolean(FRIENDLY_SPAWNED_PREFIX + i)) continue;
            memory().set(FRIENDLY_SPAWNED_PREFIX + i, true);
            String[] loadout = {
                FRIENDLY_VARIANTS[i % FRIENDLY_VARIANTS.length],
                FRIENDLY_VARIANTS[(i + 1) % FRIENDLY_VARIANTS.length],
                FRIENDLY_VARIANTS[(i + 3) % FRIENDLY_VARIANTS.length]
            };
            fleet = createFleet(
                    IthacaSectionEncounter.COMBAT_GUARD_FACTION_ID,
                    FRIENDLY_PREFIX + i,
                    MOTHERSHIP_NAMES[i / 2] + " Drone Patrol "
                            + (i % 2 + 1),
                    loadout);
            system.addEntity(fleet);
            SectorEntityToken mothership = system.getEntityById(
                    MOTHERSHIP_PREFIX + i / 2);
            SectorEntityToken source = isFriendlyMothership(mothership)
                    ? mothership : wall;
            double releaseAngle = Math.toRadians(45d + 180d * (i % 2));
            fleet.setLocation(
                    source.getLocation().x
                            + (float) Math.cos(releaseAngle) * 700f,
                    source.getLocation().y
                            + (float) Math.sin(releaseAngle) * 700f);
            configureFriendlyFleet(fleet, system);
        }
    }

    /** Only the authored post-Labor-I patrols offer drone reassignment. */
    public static boolean isFriendlyDronePatrol(SectorEntityToken entity) {
        if (!(entity instanceof CampaignFleetAPI)) return false;
        CampaignFleetAPI fleet = (CampaignFleetAPI) entity;
        if (isPlayerControlledFleet(fleet)
                || !fleet.getMemoryWithoutUpdate().getBoolean(
                        FRIENDLY_DRONE_PATROL_MARKER)) return false;
        for (int i = 0; i < MOTHERSHIP_NAMES.length * 2; i++) {
            if ((FRIENDLY_PREFIX + i).equals(fleet.getId())) return true;
        }
        return false;
    }

    /**
     * A small unmoored (vanilla Derelict) drone pack picked from a seed, for the seeded
     * Alpha Odyssey patrols in OrionSeededPatrols. Same stock loadouts and hostile
     * configuration as the authored roamers; recovery stays allowed.
     */
    /** A small Lacedaemon Domain Combat Guard patrol picked from a seed. */
    static CampaignFleetAPI createSeededGuardPatrol(java.util.Random random, String id) {
        return createFleet(IthacaSectionEncounter.COMBAT_GUARD_FACTION_ID, id,
                "Lacedaemon Drone Patrol",
                ROAMER_LOADOUTS[random.nextInt(ROAMER_LOADOUTS.length)]);
    }

    /** Same campaign flags as the former persistent Lacedaemon drone patrols. */
    static void configureSeededGuardPatrol(CampaignFleetAPI fleet) {
        configureAshenAlliedFleet(fleet);
    }

    /**
     * Removes the persistent drone packs that world generation used to create, now that
     * seeded patrols replace them. Returns true once none are left; a fleet that is in a
     * battle or dialog is left for a later pass.
     */
    static boolean retireLegacyDronePatrols() {
        boolean done = true;
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.SYSTEM_ID);
        for (int i = 0; i < ROAMER_OFFSETS.length; i++) {
            done &= retireLegacyDroneFleet(alpha, ROAMER_PREFIX + i);
        }
        StarSystemAPI ashen = OdysseyExpanseSystem.findSystemById(
                OdysseyExpanseSystem.ASHEN_VERGE_ID);
        for (int i = 0; i < ASHEN_ROAMER_OFFSETS.length; i++) {
            done &= retireLegacyDroneFleet(ashen, ASHEN_ROAMER_PREFIX + i);
        }
        return done;
    }

    private static boolean retireLegacyDroneFleet(StarSystemAPI system, String id) {
        if (system == null) return true;
        SectorEntityToken token = system.getEntityById(id);
        if (!(token instanceof CampaignFleetAPI)) return true;
        CampaignFleetAPI fleet = (CampaignFleetAPI) token;
        if (isPlayerControlledFleet(fleet)
                || !fleet.getMemoryWithoutUpdate().getBoolean(
                        OdysseyPredatorScript.AUTHORED_MOBILE_DERELICT_MARKER)) return true;
        if (TroyArrivalScript.isFleetBusyForMutation(fleet)) return false;
        OdysseyPredatorScript.retireFleet(fleet);
        return true;
    }

    static CampaignFleetAPI createSeededDronePack(java.util.Random random, String id) {
        CampaignFleetAPI fleet = createFleet(Factions.DERELICT, id, "Derelict Drone Pack",
                ROAMER_LOADOUTS[random.nextInt(ROAMER_LOADOUTS.length)]);
        configureHostileFleet(fleet);
        return fleet;
    }

    private static CampaignFleetAPI createFleet(
            String factionId, String id, String name, String[] variants) {
        CampaignFleetAPI fleet = Global.getFactory().createEmptyFleet(
                factionId, name, true);
        fleet.setId(id);
        fleet.setName(name);
        fleet.setNoFactionInName(true);
        fleet.setTransponderOn(false);
        if (id != null && (id.startsWith(ROAMER_PREFIX)
                || id.startsWith(FRIENDLY_PREFIX)
                || id.startsWith(ASHEN_ROAMER_PREFIX))) {
            fleet.getMemoryWithoutUpdate().set(
                    OdysseyPredatorScript.AUTHORED_MOBILE_DERELICT_MARKER,
                    true);
        }
        for (String variant : variants) addMember(fleet, variant);
        if (!fleet.getFleetData().getMembersListCopy().isEmpty()) {
            fleet.getFleetData().setFlagship(
                    fleet.getFleetData().getMembersListCopy().get(0));
        }
        fleet.getFleetData().setSyncNeeded();
        fleet.getFleetData().syncIfNeeded();
        return fleet;
    }

    private static boolean isPlayerControlledFleet(CampaignFleetAPI fleet) {
        return fleet != null && (fleet.isPlayerFleet()
                || Global.getSector() != null
                        && fleet == Global.getSector().getPlayerFleet());
    }

    private static void addMember(CampaignFleetAPI fleet, String variantId) {
        FleetMemberAPI member = Global.getFactory().createFleetMember(
                FleetMemberType.SHIP, variantId);
        fleet.getFleetData().addFleetMember(member);
        member.getRepairTracker().setCR(member.getRepairTracker().getMaxCR());
    }

    private static void configureHostileFleet(CampaignFleetAPI fleet) {
        // These packs never accepted Menelaus's restored command partition.
        // Vanilla Derelict and Domain Combat Guard are mutually hostile.
        fleet.setNoAutoDespawn(true);
        fleet.setAbortDespawn(true);
        fleet.getMemoryWithoutUpdate().set(
                MemFlags.MEMORY_KEY_MAKE_HOSTILE, true);
        fleet.getMemoryWithoutUpdate().set(
                MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, true);
        fleet.getMemoryWithoutUpdate().set(
                MemFlags.MEMORY_KEY_NO_REP_IMPACT, true);
        fleet.getMemoryWithoutUpdate().unset(
                MemFlags.MEMORY_KEY_NO_SHIP_RECOVERY);
        fleet.getMemoryWithoutUpdate().set(
                MemFlags.MEMORY_KEY_NO_JUMP, true);
    }

    private static void configureFriendlyFleet(
            CampaignFleetAPI fleet,
            StarSystemAPI system) {
        fleet.setNoAutoDespawn(true);
        fleet.setAbortDespawn(true);
        fleet.getMemoryWithoutUpdate().set(
                MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE, true);
        fleet.getMemoryWithoutUpdate().unset(
                MemFlags.MEMORY_KEY_MAKE_HOSTILE);
        fleet.getMemoryWithoutUpdate().unset(
                MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE);
        fleet.getMemoryWithoutUpdate().unset(
                MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE);
        fleet.getMemoryWithoutUpdate().set(
                MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE, true);
        fleet.getMemoryWithoutUpdate().set(
                FRIENDLY_DRONE_PATROL_MARKER, true);
        fleet.getMemoryWithoutUpdate().set(
                MemFlags.MEMORY_KEY_NO_REP_IMPACT, true);
        fleet.getMemoryWithoutUpdate().unset(
                MemFlags.MEMORY_KEY_NO_SHIP_RECOVERY);
        fleet.getMemoryWithoutUpdate().set(
            MemFlags.MEMORY_KEY_NO_JUMP, true);

        // The restored drones roam the system; they are not an assault force
        // or a Wall-centered reinforcement ring. Native movement owns them.
        if (fleet.getCurrentAssignment() == null
                || fleet.getCurrentAssignment().getTarget() != system.getCenter()
                || fleet.getCurrentAssignment().getAssignment()
                        != com.fs.starfarer.api.campaign.FleetAssignment
                                .PATROL_SYSTEM) {
            fleet.clearAssignments();
            fleet.addAssignment(
                    com.fs.starfarer.api.campaign.FleetAssignment
                            .PATROL_SYSTEM,
                    system.getCenter(), 1000000f,
                    "roaming the Odyssey Expanse");
        }
    }

    /** Keeps Lacedaemon's autonomous Derelicts on the player's side. */
    private static void configureAshenAlliedFleet(CampaignFleetAPI fleet) {
        fleet.setNoAutoDespawn(true);
        fleet.setAbortDespawn(true);
        fleet.getMemoryWithoutUpdate().set(
                MemFlags.MEMORY_KEY_MAKE_NON_HOSTILE, true);
        fleet.getMemoryWithoutUpdate().unset(
                MemFlags.MEMORY_KEY_MAKE_HOSTILE);
        fleet.getMemoryWithoutUpdate().unset(
                MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE);
        fleet.getMemoryWithoutUpdate().unset(
                MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE);
        fleet.getMemoryWithoutUpdate().set(
                MemFlags.MEMORY_KEY_NO_REP_IMPACT, true);
        fleet.getMemoryWithoutUpdate().unset(
                MemFlags.MEMORY_KEY_NO_SHIP_RECOVERY);
        fleet.getMemoryWithoutUpdate().set(
                MemFlags.MEMORY_KEY_NO_JUMP, true);
    }

    private static void markLiveObjectivesImportant(StarSystemAPI system) {
        int stage = getCurrentLaborStage();
        boolean reportPending = isLaborObjectiveComplete(stage);
        for (int i = 0; i < MOTHERSHIP_NAMES.length; i++) {
            SectorEntityToken entity = system.getEntityById(
                    MOTHERSHIP_PREFIX + i);
            if (isMothershipPOI(entity)) {
                if (stage == LABOR_MOTHERSHIPS && !reportPending
                        && !isFriendlyMothership(entity)) {
                    entity.setDiscoverable(null);
                    entity.setSensorProfile(null);
                    entity.setExtendedDetectedAtRange(null);
                    Misc.makeImportant(entity, TRIAL_IMPORTANT);
                } else {
                    Misc.makeUnimportant(entity, TRIAL_IMPORTANT);
                }
            }
        }
        SectorEntityToken wall = system.getEntityById(
                DriftingWallEncounter.FLEET_ID);
        if (DriftingWallEncounter.isDriftingWall(wall)
                && stage == LABOR_WALL && !reportPending) {
            Misc.makeImportant(wall, TRIAL_IMPORTANT);
        } else if (DriftingWallEncounter.isDriftingWall(wall)) {
            Misc.makeUnimportant(wall, TRIAL_IMPORTANT);
        }
        for (SectorEntityToken station :
                OdysseyExpanseSystem.getRemainingResearchStations()) {
            if (stage == LABOR_RESEARCH && !reportPending) {
                Misc.makeImportant(station, TRIAL_IMPORTANT);
            } else {
                Misc.makeUnimportant(station, TRIAL_IMPORTANT);
            }
        }
        StarSystemAPI devoured = OdysseyExpanseSystem.findSystemById(
                OdysseyExpanseSystem.DEVOURED_REACH_ID);
        SectorEntityToken oldStrike = devoured == null ? null
                : devoured.getEntityById(
                        TroyArrivalScript.STARVING_THREAT_FLEET_ID);
        if (oldStrike instanceof CampaignFleetAPI
                && OdysseyPredatorScript.isAuthoredStarvingThreatFleet(
                        (CampaignFleetAPI) oldStrike)) {
            Misc.makeUnimportant(oldStrike, TRIAL_IMPORTANT);
        }
        for (SectorEntityToken invasion
                : OdysseyPredatorScript.getFinalLaborObjectives()) {
            if (stage == LABOR_GAUTAMA) {
                Misc.makeImportant(invasion, TRIAL_IMPORTANT);
            } else {
                Misc.makeUnimportant(invasion, TRIAL_IMPORTANT);
            }
        }
    }

    private static void revealFinalLaborIfReady() {
        if (areInitialLaborsComplete()) {
            memory().set(FINAL_LABOR_REVEALED, true);
        }
    }

    /** Repairs saves where completing the Mara field work leaked the brief. */
    private static void repairPrematureFinalLaborBriefing() {
        if (memory().getBoolean(FINAL_LABOR_FORCED_FOR_TESTING)) return;
        // The original flag was set as soon as Labor IV's prerequisites were
        // inferred, even if the player never returned to Ithaca. Preserve it
        // only when the player has already made material Labor V progress.
        if (!memory().getBoolean(FINAL_LABOR_BRIEFED)
                && memory().getBoolean(LEGACY_FINAL_LABOR_BRIEFED)
                && memory().getBoolean(LABOR_IV_REPORTED)
                && (OdysseyPredatorScript.getFinalLaborInvasionProgress() > 0
                    || isGautamaDefeated())) {
            memory().set(FINAL_LABOR_BRIEFED, true);
        }
        if (MenelausSensorLabor.isComplete()
                && !memory().getBoolean(LABOR_IV_REPORTED)) {
            memory().unset(FINAL_LABOR_REVEALED);
            memory().unset(FINAL_LABOR_BRIEFED);
        }
    }

    private static String getLaborReportFlag(int stage) {
        if (stage == LABOR_MOTHERSHIPS) return LABOR_I_REPORTED;
        if (stage == LABOR_RESEARCH) return LABOR_II_REPORTED;
        if (stage == LABOR_WALL) return LABOR_III_REPORTED;
        if (stage == LABOR_SENSOR) return LABOR_IV_REPORTED;
        return null;
    }

    /**
     * Preserves the stage reached by saves made before explicit report gates.
     * Only Labors preceding the old active stage are treated as reported; the
     * old active Labor still requires its new debrief once its field work is
     * complete.
     */
    private static void reconcileLegacyLaborReports() {
        if (Global.getSector() == null
                || !memory().getBoolean(ACCEPTED)
                || memory().getBoolean(LABOR_REPORT_MIGRATION)) {
            return;
        }

        int legacyStage;
        if (!areMothershipsCleared()) {
            legacyStage = LABOR_MOTHERSHIPS;
        } else if (!isResearchLaborComplete()
                && !meetsHistoricalResearchSalvageThreshold()) {
            legacyStage = LABOR_RESEARCH;
        } else if (!isWallFriendly()) {
            legacyStage = LABOR_WALL;
        } else if (!MenelausSensorLabor.isComplete()) {
            legacyStage = LABOR_SENSOR;
        } else if (!isGautamaDefeated()
                || !memory().getBoolean(FINAL_DEBRIEF_COMPLETE)) {
            legacyStage = LABOR_GAUTAMA;
        } else {
            legacyStage = LABOR_COMPLETE;
        }

        if (legacyStage != LABOR_MOTHERSHIPS) {
            memory().set(LABOR_I_REPORTED, true);
        }
        if (legacyStage == LABOR_WALL || legacyStage == LABOR_SENSOR
                || legacyStage == LABOR_GAUTAMA
                || legacyStage == LABOR_COMPLETE) {
            memory().set(LABOR_II_REPORTED, true);
        }
        if (legacyStage == LABOR_SENSOR || legacyStage == LABOR_GAUTAMA
                || legacyStage == LABOR_COMPLETE) {
            memory().set(LABOR_III_REPORTED, true);
        }
        if (legacyStage == LABOR_GAUTAMA || legacyStage == LABOR_COMPLETE) {
            memory().set(LABOR_IV_REPORTED, true);
        }
        memory().set(LABOR_REPORT_MIGRATION, true);
    }

    /** Historical pre-component Labor II completion used five of six POIs. */
    private static boolean meetsHistoricalResearchSalvageThreshold() {
        return getResearchStationsResearched()
                >= (int) Math.ceil(getResearchStationTotal() * 0.70d);
    }

    private static com.fs.starfarer.api.campaign.rules.MemoryAPI memory() {
        return Global.getSector().getMemoryWithoutUpdate();
    }
}
