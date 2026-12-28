package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.events.BaseEventIntel;
import com.fs.starfarer.api.impl.campaign.intel.events.BaseOneTimeFactor;
import com.fs.starfarer.api.ui.IntelUIAPI;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Set;

/**
 * One entry from the expedition's arrival to either ending. Neutral relations use a
 * compact briefing. Hostility opens the same entry as a vanilla campaign event.
 * The original stage IDs, factor type and sector keys are part of existing saves.
 */
public final class HefWarIntel extends BaseEventIntel {
    static final String TITLE = "Hegemony Expeditionary Conflict";
    static final String KEY = "$chief_navigator_hef_war_ref";
    /** Milestones consumed by Cambra, the shipyard and Daud. */
    public static final String LURE_READY = "$chief_navigator_hef_war_lure_v1";
    static final String PALATINE_READY = "$chief_navigator_hef_palatine_ready_v1";
    /** Legacy saves with FINAL_READY are already in the finale. New wars require Palatine's fall. */
    public static final String FINAL_READY = "$chief_navigator_hef_war_final_v1";

    /** OdysseyStrandedFleetsScript's marker on the Foxtrot Terminus patrols. */
    private static final String FOXTROT_MARKER = "$chief_navigator_hegemony_troy_patrol";

    static final int MAX = 100;
    static final int LURE = 50;
    static final int PATROL_POINTS = 1;
    static final int CONVOY_POINTS = 10;
    static final int CREW_POINTS = 5;
    static final int DEPOT_POINTS = 15;

    // BaseEventIntel compares enum ordinals when an award crosses several stages.
    public enum Stage { START, SENSOR, LURE_AVI, SENSOR_DETAIL, FINAL_FLEET }

    private static final String CREDIT = "$chief_navigator_hef_credit_";
    private static final String COUNTED = "$chief_navigator_hef_counted_v1";
    private static final String SWITCH_TARGET = "chief_navigator_hef_switch_target";
    private String outcome;
    private Boolean trackDaud;
    private transient boolean reconciled;
    // Preserve points earned above 50 on older saves while Pagasae is still contested.
    private int savedProgress;

    // One-time strategic gains. Keep these separate from the temporary factor history.
    enum Action {
        COMMS("HEF encryption broken", 10),
        RECON("Pagasae supply route traced", 5),
        BEACON("Troy minefield charted", 5),
        LURE("Nightraptor diverted", 5),
        CAMBRA("Cambra Peregrini taken", 15),
        CAMBRA_EARLY("Cambra Peregrini disabled", 25),
        BASE("Palatine disabled", 25),
        AVI("Avi's shutdown codes recovered", 10),
        YARD("Pagasae megashipyard shut down", 10),
        ARMADA("Expeditionary Armada defeated", 15);

        final String description;
        final int points;

        Action(String description, int points) {
            this.description = description;
            this.points = points;
        }

        boolean credited() {
            return memory().getBoolean(CREDIT + name());
        }
    }

    static final String YARD = "$chief_navigator_hef_yard_inspected";
    static final String SLEEPER = "$chief_navigator_hef_sleeper_scouted";

    private static MemoryAPI memory() {
        return Global.getSector().getMemoryWithoutUpdate();
    }

    public static HefWarIntel get() {
        if (Global.getSector() == null) return null;
        Object ref = Global.getSector().getMemoryWithoutUpdate().get(KEY);
        return ref instanceof HefWarIntel ? (HefWarIntel) ref : null;
    }

    /** Retire the original checklist, including saves on which the event reference was lost. */
    static HefWarIntel ensure(TextPanelAPI text) {
        HefWarIntel intel = get();
        if (intel != null && !intel.isEnding() && !intel.isEnded()) return intel;
        for (IntelInfoPlugin old : new ArrayList<IntelInfoPlugin>(
                Global.getSector().getIntelManager().getIntel(HegemonyExpeditionQuest.class))) {
            Global.getSector().getIntelManager().removeIntel(old);
        }
        for (IntelInfoPlugin old : Global.getSector().getIntelManager().getIntel(HefWarIntel.class)) {
            if (old instanceof HefWarIntel && !old.isEnding() && !old.isEnded()) {
                memory().set(KEY, old);
                return (HefWarIntel) old;
            }
        }
        HefWarIntel created = new HefWarIntel(text);
        // The retired checklist had no points. Recover only verifiable, permanent losses.
        if (HegemonyExpeditionQuest.isActive() && HegemonyExpeditionSites.areDepotsBuilt()) {
            int lost = HegemonyExpeditionSites.DEPOT_COUNT - HegemonyExpeditionQuest.depotsRemaining();
            if (lost > 0) add("Supply depots already destroyed", lost * DEPOT_POINTS);
        }
        return created;
    }

    private HefWarIntel(TextPanelAPI text) {
        super();
        Global.getSector().getMemoryWithoutUpdate().set(KEY, this);
        setup();
        if (HegemonyExpeditionQuest.isActive()) setImportant(Boolean.TRUE);
        Global.getSector().getIntelManager().addIntel(this, false, text);
    }

    private void setup() {
        stages.clear();
        setMaxProgress(MAX);
        addStage(Stage.START, 0);
        addStage(Stage.SENSOR, 25, StageIconSize.SMALL);
        addStage(Stage.LURE_AVI, LURE, StageIconSize.MEDIUM);
        addStage(Stage.SENSOR_DETAIL, 75, StageIconSize.SMALL);
        addStage(Stage.FINAL_FLEET, MAX, StageIconSize.LARGE);
        getDataFor(Stage.SENSOR).keepIconBrightWhenLaterStageReached = true;
        getDataFor(Stage.LURE_AVI).keepIconBrightWhenLaterStageReached = true;
        getDataFor(Stage.SENSOR_DETAIL).keepIconBrightWhenLaterStageReached = true;
    }

    protected Object readResolve() {
        reconciled = false;
        // Older saves used just the start, Avi and Palatine. Preserve points and factor history.
        if (getDataFor(Stage.SENSOR) == null || getDataFor(Stage.SENSOR_DETAIL) == null
                || getDataFor(Stage.FINAL_FLEET) == null) {
            setup();
            for (EventStageData stage : stages) stage.wasEverReached = stage.progress <= progress;
        }
        return this;
    }

    static boolean pastPagasae() {
        MemoryAPI state = memory();
        return (state.getBoolean(HegemonyExpeditionQuest.TFP_DEFEATED) && HefAviFleet.defeated())
                || state.getBoolean(FINAL_READY) || state.getBoolean(HefStations.PALATINE_LOST)
                || state.getBoolean(HefArmadaYard.FINAL_ASSEMBLED);
    }

    private static int progressLimit() {
        return pastPagasae() ? MAX : LURE;
    }

    public static boolean waitingAtPagasae() {
        HefWarIntel intel = get();
        return intel != null && intel.getProgress() >= LURE && HegemonyExpeditionQuest.isActive() && !pastPagasae();
    }

    @Override
    public void setProgress(int value) {
        super.setProgress(value > LURE ? Math.min(value, progressLimit()) : value);
    }

    @Override
    protected void notifyStageReached(EventStageData stage) {
        MemoryAPI memory = Global.getSector().getMemoryWithoutUpdate();
        if (stage.id == Stage.LURE_AVI) memory.set(LURE_READY, true);
        if (stage.id == Stage.FINAL_FLEET) memory.set(PALATINE_READY, true);
    }

    @Override
    protected void notifyEnded() {
        super.notifyEnded();
        if (get() == this) memory().unset(KEY);
    }

    /** The war is over one way or the other; the screen closes. */
    static void end(String outcome, TextPanelAPI text) {
        HefWarIntel intel = get();
        if (intel == null || intel.isEnding() || intel.isEnded()) return;
        intel.outcome = outcome;
        intel.sendUpdateIfPlayerHasIntel("completed", text);
        intel.endAfterDelay();
    }

    /** On load or the first hostile encounter, recognize work done before this event existed. */
    void syncCampaign(boolean opening, TextPanelAPI text) {
        if (reconciled || !HegemonyExpeditionQuest.isActive()) return;
        reconciled = true;
        if (opening) {
            setImportant(Boolean.TRUE);
            sendUpdateIfPlayerHasIntel("hostile", text);
        }
        if (memory().getBoolean(FINAL_READY) || memory().getBoolean(HefArmadaYard.FINAL_ASSEMBLED)
                || memory().getBoolean(PALATINE_READY) || memory().getBoolean(HefStations.PALATINE_LOST)) {
            progress = MAX;
        } else if (memory().getBoolean(LURE_READY)) {
            progress = Math.max(progress, LURE);
        }
        if (!memory().getBoolean(HegemonyExpeditionQuest.TFP_DEFEATED) && HefSiteDefense.isCambraDestroyed()) {
            HegemonyExpeditionQuest.onTaskForceDefeated();
        }
        if (progress > LURE && !pastPagasae()) {
            savedProgress = progress;
            progress = LURE;
            memory().unset(PALATINE_READY);
        }
        if (progress >= LURE) memory().set(LURE_READY, true);
        if (progress >= MAX) memory().set(PALATINE_READY, true);
        if (memory().getBoolean(HefArmadaYard.FINAL_ASSEMBLED) || memory().getBoolean(HefStations.PALATINE_LOST)) {
            memory().set(FINAL_READY, true);
        }
        if (memory().getBoolean(HefSiteDefense.AVI_LURED)) credit(Action.LURE);
        if (memory().contains(HefStations.CAMBRA_LOST_AT)) credit(Action.CAMBRA_EARLY);
        if (memory().contains(HefArmadaYard.PALATINE_LOST_AT)) credit(Action.BASE);
        reconcileObjectives();
    }

    // Both battle callbacks and save reconciliation use the same permanent victory flags.
    // At 50, the first victory waits for the second. Each one-time award is then paid once.
    static void reconcileObjectives() {
        HefWarIntel intel = get();
        if (intel == null || !scoring()) return;
        if (intel.savedProgress > 0 && pastPagasae()) {
            int saved = intel.savedProgress;
            intel.savedProgress = 0;
            intel.setProgress(saved);
        }
        if (memory().getBoolean(HegemonyExpeditionQuest.TFP_DEFEATED)
                && !Action.CAMBRA_EARLY.credited()) credit(Action.CAMBRA);
        if (memory().getBoolean(HefAviFleet.CODES)) credit(Action.AVI);
        if (HefStations.yardOff()) credit(Action.YARD);
        if (HefCommsRelays.isEncryptionBroken()) credit(Action.COMMS);
        checkRecon();
    }

    /** The occupied yard's empty cradle and the sleeper's shuttles are complementary clues. */
    public static boolean scout(SectorEntityToken site) {
        if (site == null || !OdysseyStrandedFleetsScript.hasHegemonyArrived()
                || memory().getBoolean(HegemonyExpeditionQuest.DONE)) return false;
        if (OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID.equals(site.getId())) memory().set(YARD, true);
        else if (OdysseyExpanseSystem.PAGASAE_CRYOSLEEPER_ID.equals(site.getId())) {
            if (!site.getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionSites.MANNED_KEY)) return false;
            memory().set(SLEEPER, true);
        } else return false;
        checkRecon();
        return true;
    }

    private static void checkRecon() {
        if (memory().getBoolean(YARD) && memory().getBoolean(SLEEPER)) credit(Action.RECON);
    }

    private static boolean scoring() {
        HefWarIntel intel = get();
        return intel != null && intel.getProgress() < progressLimit() && !intel.isEnding() && !intel.isEnded()
                && HegemonyExpeditionQuest.isActive() && !HegemonyExpeditionQuest.isStoodDown();
    }

    static void credit(Action action) {
        if (!scoring() || action.credited()) return;
        memory().set(CREDIT + action.name(), true);
        add(action.description, action.points);
    }

    public static int addConsolePoints(int points) {
        return add("Console", points);
    }

    private static int add(String desc, int points) {
        if (points <= 0 || !scoring()) return 0;
        HefWarIntel intel = get();
        int credit = Math.min(points, progressLimit() - intel.getProgress());
        intel.addFactor(new Kill(desc, credit));
        RecentPoints.trim(intel);
        return credit;
    }

    static void onDepotDestroyed(TextPanelAPI text) {
        add("Supply depot destroyed", DEPOT_POINTS);
    }

    /** Vanilla despawns empty fleets on both sides, including an ally the player tried to save. */
    static boolean playerDestroyed(CampaignFleetAPI fleet, FleetDespawnReason reason, Object param) {
        if (fleet == null || reason != FleetDespawnReason.DESTROYED_BY_BATTLE
                || !(param instanceof BattleAPI) || fleet.isPlayerFleet()) return false;
        BattleAPI battle = (BattleAPI) param;
        if (!battle.isPlayerInvolved()) return false;
        if (battle.hasSnapshots()) {
            return battle.getNonPlayerSideSnapshot() != null && battle.getNonPlayerSideSnapshot().contains(fleet);
        }
        return !battle.isOnPlayerSide(fleet);
    }

    static void onFleetDespawned(CampaignFleetAPI fleet, FleetDespawnReason reason, Object param) {
        if (!HegemonyExpeditionQuest.isActive() || !playerDestroyed(fleet, reason, param)) return;
        MemoryAPI local = fleet.getMemoryWithoutUpdate();
        if (local.getBoolean(HefAviFleet.MARKER)) {
            HefAviFleet.recoverCodes();
            return;
        }
        if (!scoring()) return;
        if (local.getBoolean(COUNTED)) return;
        String kind = kindOf(fleet);
        if (kind == null) return;
        local.set(COUNTED, true);
        switch (kind) {
            case "crew": add("Salvage crew destroyed", CREW_POINTS); break;
            case "convoy": add("Convoy destroyed", CONVOY_POINTS); break;
            case "relay": add("Communications Fleet destroyed", PATROL_POINTS); break;
            case "troy": add("Troy ambush broken", 10); break;
            case "hunter": add("Peregrinus interception defeated", 10); break;
            case "armada": credit(Action.ARMADA); break;
            case "patrol": add("Patrol destroyed", PATROL_POINTS); break;
        }
    }

    static String kindOf(CampaignFleetAPI fleet) {
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        if (memory.getBoolean(HefAviFleet.MARKER)) return null;
        if (memory.getBoolean(HefRequisitionCrews.MARKER)) return "crew";
        if (memory.getBoolean(HefQShipRouteManager.MARKER)
                || Misc.flagHasReason(memory, MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE,
                        HefHaulerRouteManager.ROUTE_SOURCE)) return "convoy";
        if (memory.getBoolean(FOXTROT_MARKER)) return "patrol";
        if (memory.getBoolean(TroyAnchorageSiege.AMBUSH_MARKER)) return TroyAnchorageSiege.enabled() ? "troy" : null;
        if (OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID.equals(fleet.getId())
                && OdysseyStrandedFleetsScript.isHegemonyExpedition(fleet)) return "armada";
        String key = memory.getString(OrionSeededPatrols.SEEDED_PATROL_MARKER);
        if (HefCommsRelays.isCommsFleet(fleet) || HefCommsRelays.PATROL_KEY.equals(key)
                || HefCommsRelays.PAGASAE_PATROL_KEY.equals(key)) return "relay";
        if (OdysseyStrandedFleetsScript.HEGEMONY_PATROL_KEY.equals(key)
                || OdysseyStrandedFleetsScript.FOXTROT_PATROL_KEY.equals(key)
                || HegemonyExpeditionSites.PAGASAE_PATROL_KEY.equals(key)
                || PeregriniPatrols.PAGASAE_KEY.equals(key)
                || PeregriniPatrols.ALPHA_KEY.equals(key)) return "patrol";
        if (memory.getBoolean(PeregriniFleets.MARKER)
                && !memory.getBoolean(HefAztlanAmbush.MARKER)) return "hunter";
        return null;
    }

    /** Keep the actual credit, including a clipped final award. */
    public static final class Kill extends BaseOneTimeFactor {
        private final String desc;

        @Override public boolean isExpired() { return false; }

        Kill(String desc, int points) {
            super(points);
            this.desc = desc;
        }

        @Override
        public String getDesc(BaseEventIntel intel) {
            return desc;
        }
    }

    // ----- Presentation ------------------------------------------------------------------

    @Override
    protected String getName() {
        return TITLE + (outcome == null ? "" : " - Complete");
    }

    @Override
    public String getIcon() {
        return FobIthacaContacts.commanderPortrait();
    }

    @Override
    protected String getStageIconImpl(Object stageId) {
        if (stageId == Stage.SENSOR || stageId == Stage.SENSOR_DETAIL) {
            return Global.getSettings().getSpecialItemSpec(TransverseDetector.ITEM_ID).getIconName();
        }
        if (stageId == Stage.LURE_AVI) {
            return Global.getSettings().getSpriteName("characters", "chief_navigator_muratani_avi");
        }
        if (stageId == Stage.FINAL_FLEET) {
            return Global.getSettings().getSpriteName("characters", "chief_navigator_voss");
        }
        return getIcon();
    }

    @Override
    public Color getBarColor() {
        return Misc.interpolateColor(Global.getSector().getFaction(HegemonyExpeditionFaction.ID).getBaseUIColor(),
                Color.black, 0.25f);
    }

    HefObjective objective() {
        return HefObjective.current(getProgress(), trackDaud);
    }

    /** The Palatine debrief and the Intel map use the same current objective. */
    public static boolean recommends(String step) {
        HefWarIntel intel = get();
        return intel != null && HegemonyExpeditionQuest.isActive() && intel.objective().step.name().equals(step);
    }

    @Override
    public boolean hasLargeDescription() {
        return outcome == null && HegemonyExpeditionQuest.isActive();
    }

    @Override
    public boolean hasSmallDescription() {
        return !hasLargeDescription();
    }

    @Override
    protected void addBulletPoints(TooltipMakerAPI info, ListInfoMode mode, boolean isUpdate,
                                   Color tc, float initPad) {
        if (outcome != null) {
            info.addPara("stood down".equals(outcome) ? "Daud ordered a stand-down" : "Voss's final fleet defeated",
                    tc, initPad);
            info.addPara("Peregrinus blueprint package received", Misc.getPositiveHighlightColor(), 3f);
        } else if (isUpdate && getListInfoParam() instanceof EventStageData stage
                && (stage.id == Stage.SENSOR || stage.id == Stage.SENSOR_DETAIL)) {
            info.addPara(stage.id == Stage.SENSOR ? "Pre-battle sensor reports unlocked"
                    : "Detailed sensor reports unlocked", tc, initPad);
        } else if (!addEventFactorBulletPoints(info, mode, isUpdate, tc, initPad)) {
            info.addPara(objective().step.title, tc, initPad);
        }
    }

    @Override
    public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        Color h = Misc.getHighlightColor();
        if (outcome != null) {
            if ("stood down".equals(outcome)) {
                info.addPara("Daud ordered the HEF to FOB Ithaca. Voss, Avi, Task Force Peregrinus and many senior officers were placed under martial arrest.", 10f);
            } else if (memory().getBoolean(HegemonyExpeditionQuest.VOSS_ARRESTED)) {
                info.addPara("Admiral Voss and Commodore Muratani surrendered. Both were taken to FOB Ithaca.", 10f);
            } else if (AviColonyQuest.isCaptured()) {
                info.addPara("Admiral Voss went down with his flagship. Commodore Muratani surrendered.", 10f);
            } else {
                info.addPara("Admiral Voss and Commodore Avi died in the final battle.", 10f);
            }
            if (AviColonyQuest.isAtIthaca()) {
                info.addPara("Speak to %s at %s.", 10f, h, "Muratani Avi", "FOB Ithaca");
            }
            info.addPara("You received the %s.", 10f, h,
                    "Task Force Peregrinus blueprint package");
            return;
        }
        if (memory().getBoolean(FINAL_READY)) {
            info.addPara(objective().step.title, 10f);
            return;
        }
        info.addPara("Admiral Voss commands the expedition from %s in Alpha Odyssey. "
                + "Commodore Muratani Avi established a base at %s.", 10f, h, "Palatine", "Pagasae");
    }

    // BaseEventIntel normally stacks all reached stages. Show one current order instead.
    @Override
    public void addStageDescriptionWithImage(TooltipMakerAPI main, Object stageId) {
        addStageDescriptionText(main, getBarWidth(), stageId);
    }

    @Override
    public void addStageDescriptionText(TooltipMakerAPI info, float width, Object stageId) {
        if (!isStageActiveAndLast(stageId)) return;
        HefObjective.Step step = objective().step;
        String order = step == HefObjective.Step.REPORT_PALATINE
                ? "Report Palatine's destruction to " + FobIthacaContacts.commanderName() + " at FOB Ithaca"
                : step.title;
        info.addPara(order, Misc.getHighlightColor(), 10f);
    }

    @Override public boolean withMonthlyFactors() { return false; }
    @Override public boolean withOneTimeFactors() { return false; }

    // Kept only to deserialize saves made with the old expandable panel.
    @Deprecated private boolean details;

    @Override
    public void afterStageDescriptions(TooltipMakerAPI info) {
        if (getProgress() < MAX && !memory().getBoolean(FINAL_READY)) {
            RecentPoints.showGrouped(this, info);
        } else if (memory().getBoolean(FINAL_READY) && !HefStations.reportPending() && HefAztlanAmbush.enabled()) {
            info.addButton(HefObjective.preferDaud(trackDaud) ? "Track Voss's fleet" : "Track the route to Daud",
                    SWITCH_TARGET, Math.min(280f, getBarWidth()), 24f, 8f);
        }
    }

    @Override
    public void buttonPressConfirmed(Object buttonId, IntelUIAPI ui) {
        if (SWITCH_TARGET.equals(buttonId) && memory().getBoolean(FINAL_READY)) {
            if (!HefAztlanAmbush.enabled()) return;
            trackDaud = !HefObjective.preferDaud(trackDaud);
        } else {
            super.buttonPressConfirmed(buttonId, ui);
            return;
        }
        if (ui != null) ui.updateUIForItem(this);
    }

    @Override
    public TooltipMakerAPI.TooltipCreator getStageTooltipImpl(Object stageId) {
        final EventStageData esd = getDataFor(stageId);
        if (esd == null || stageId == Stage.START) return null;
        return new com.fs.starfarer.api.impl.campaign.intel.events.BaseFactorTooltip() {
            @Override
            public void createTooltip(TooltipMakerAPI tooltip, boolean expanded, Object tooltipParam) {
                if (esd.id == Stage.SENSOR) {
                    tooltip.addTitle("Sensor reports");
                    tooltip.addPara("Your crew checks for threats before you engage the HEF or Task Force Peregrinus.", 10f);
                } else if (esd.id == Stage.SENSOR_DETAIL) {
                    tooltip.addTitle("Detailed sensor reports");
                    tooltip.addPara("Your crew adds a risk assessment to each sensor report.", 10f);
                } else if (esd.id == Stage.LURE_AVI) {
                    tooltip.addTitle("Commodore Muratani Avi");
                    tooltip.addPara("Progress stops at 50 until you destroy Cambra Peregrini and defeat Avi's fleet. "
                            + "Together, these victories earn 25 points.", 10f);
                } else {
                    tooltip.addTitle("Admiral Oren Voss");
                    tooltip.addPara("Voss deploys his armada at Palatine. You can attack the star fortress.", 10f);
                }
                esd.addProgressReq(tooltip, 10f);
            }
        };
    }

    @Override
    public SectorEntityToken getMapLocation(SectorMapAPI map) {
        return outcome == null ? objective().target : null;
    }

    @Override
    public Set<String> getIntelTags(SectorMapAPI map) {
        Set<String> tags = super.getIntelTags(map);
        tags.add(OdysseyExpanseSystem.FOB_ITHACA_INTEL_TAG);
        tags.add(Tags.INTEL_MISSIONS);
        if (hasLargeDescription()) tags.add(Tags.INTEL_ACCEPTED);
        else tags.remove(Tags.INTEL_MAJOR_EVENT);
        return tags;
    }
}
