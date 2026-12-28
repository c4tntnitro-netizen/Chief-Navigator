package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.events.*;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import java.awt.Color;
import java.util.Set;
import static chiefnavigator.quest.MenelausTrial.*;

/** One campaign event. Field work and points are both required at each debrief. */
public final class LaborEventIntel extends BaseEventIntel {
    private static final String PREFIX = "$chief_navigator_labor_event_";
    private static final String REF = PREFIX + "intel";
    private static final String FIELD = PREFIX + "field";
    private static final String RESEARCH = PREFIX + "stations";
    static final int STATION = 15, FLEET = 20;

    enum Step {
        I(LABOR_MOTHERSHIPS, "Kratos", 5, 4),
        II(LABOR_RESEARCH, "Gnosis", 10, 4),
        III(LABOR_WALL, "Nostos", 60, 1),
        IV(LABOR_SENSOR, "Akroasis", 60, 1),
        V(LABOR_GAUTAMA, "Soteria", 0, 0);

        final int id, award, count;
        final String title;
        Step(int id, String title, int award, int count) {
            this.id = id;
            this.title = "Labor " + name() + ": " + title;
            this.award = award;
            this.count = count;
        }
        int start() { return ordinal() * 100; }
        int target() { return Math.min(400, start() + 100); }
        int score(int field, int done) {
            for (Step prior : values()) {
                if (prior == this) break;
                field += prior.award * prior.count;
            }
            return Math.min(400, field + award * Math.min(count, done));
        }
        static Step of(int stage) {
            return switch (stage) {
                case LABOR_MOTHERSHIPS -> I;
                case LABOR_RESEARCH -> II;
                case LABOR_WALL -> III;
                case LABOR_SENSOR -> IV;
                default -> V;
            };
        }
    }

    /** The event's scoring fallback for non-Labor stages has no display title. */
    public static String getLaborTitle(int stage) {
        Step step = Step.of(stage);
        return step.id == stage ? step.title : null;
    }

    private static MemoryAPI memory() { return Global.getSector().getMemoryWithoutUpdate(); }
    static LaborEventIntel current() {
        return (LaborEventIntel) memory().get(REF);
    }

    static int discovery(String id) {
        return OdysseyExpanseSystem.SYSTEM_ID.equals(id)
                || OdysseyExpanseSystem.ASHEN_VERGE_ID.equals(id) ? 35 : 20;
    }

    // Entry and loot can precede the first conversation with Menelaus.
    static void entered(StarSystemAPI system) {
        String id = system.getOptionalUniqueId();
        once("system_" + id, system.getName() + " explored", discovery(id));
    }

    static void looted(SectorEntityToken site) {
        if (site == null || site.getId() == null
                || !OdysseyExpanseSystem.isInside(site.getContainingLocation())) return;
        String type = site.getCustomEntityType();
        if (Entities.STATION_MINING_REMNANT.equals(type)
                || Entities.ORBITAL_HABITAT_REMNANT.equals(type)) {
            once("site_" + site.getId(), site.getName() + " salvaged", STATION);
        }
    }

    private static void once(String key, String label, int points) {
        if (memory().getBoolean(PREFIX + key)) return;
        memory().set(PREFIX + key, true);
        earn(label, points);
    }

    static void destroyed(CampaignFleetAPI fleet, CampaignEventListener.FleetDespawnReason reason,
                          Object param) {
        if (!HefWarIntel.playerDestroyed(fleet, reason, param)
                || !OdysseyExpanseSystem.isInside(Global.getSector().getCurrentLocation())
                || fleet.getFaction() == null) return;
        String faction = fleet.getFaction().getId();
        boolean league = OdysseyStrandedFleetsScript.isLeagueSurvivorFleet(fleet);
        if (!league && !Factions.THREAT.equals(faction)
                && !IthacaThreatPolicy.FACTION_ID.equals(faction)) return;
        MemoryAPI local = fleet.getMemoryWithoutUpdate();
        if (local.getBoolean(FIELD)) return;
        local.set(FIELD, true);
        earn(league ? "Persean League Survivors defeated" : "Threat fleet destroyed", FLEET);
    }

    private static void earn(String label, int points) {
        int field = memory().getInt(FIELD);
        if (field >= 400 || memory().getBoolean(FINAL_DEBRIEF_COMPLETE)) return;
        memory().set(FIELD, Math.min(400, field + points));
        LaborEventIntel event = current();
        if (event != null) event.refresh(label, true);
        MenelausTrialScript.requestReconciliation();
    }

    /** Adds field credit through the normal scoring and carry-over path. */
    public static int addConsolePoints(int amount) {
        LaborEventIntel event = current();
        if (amount <= 0 || event == null || !isAccepted() || memory().getBoolean(FINAL_DEBRIEF_COMPLETE)) return 0;
        int stage = getCurrentLaborStage();
        Step step = Step.of(stage);
        if (step == Step.V) return 0;
        int score = step.score(memory().getInt(FIELD), MenelausTrialIntel.getProgress(stage));
        int credit = Math.min(amount, 400 - score);
        if (credit > 0) earn("Console", credit);
        return credit;
    }

    // Research stations already have durable, per-site salvage flags.
    static void researchSalvaged() {
        int count = getResearchStationsResearched();
        int delta = count - memory().getInt(RESEARCH);
        if (delta <= 0) return;
        memory().set(RESEARCH, count);
        earn("Research station salvaged", delta * STATION);
    }

    static int remaining(int stage) {
        Step step = Step.of(stage);
        if (step == Step.V) return 0;
        return Math.max(0, step.target() - step.score(memory().getInt(FIELD), step.count));
    }

    public static boolean needsPoints(int stage) {
        return remaining(stage) > 0 && isLaborObjectiveComplete(stage);
    }

    public static String guidance(int stage) {
        return "Earn " + remaining(stage) + " more points in the Orion Knot. Explore a new system, "
                + "salvage a station or habitat, or defeat a Threat or Persean League Survivor fleet.";
    }

    static void sync(TextPanelAPI text, boolean announce) {
        int stage = getCurrentLaborStage();
        LaborEventIntel event = current();
        if (stage == LABOR_COMPLETE) {
            if (event != null) {
                memory().unset(REF);
                event.setImportant(false);
                event.endAfterDelay();
            }
            return;
        }
        // Labor II's report immediately dispatches the Wall report if the player
        // already reclaimed it. Fill only the missing points, including on old saves.
        if (stage == LABOR_WALL && isWallFriendly() && memory().getBoolean(WALL_CLEARED_EARLY)) {
            int missing = remaining(stage);
            if (missing > 0) memory().set(FIELD, memory().getInt(FIELD) + missing);
        }
        if (event != null) {
            event.refresh(null, announce);
            return;
        }
        MenelausTrialIntel.retireLegacy();
        for (StarSystemAPI system : Global.getSector().getStarSystems()) {
            if (system.isEnteredByPlayer() && OdysseyExpanseSystem.isInside(system)) entered(system);
        }
        researchSalvaged();
        Step step = Step.of(stage);
        // Keep previously unlocked Labors and pending reports on pre-event saves.
        int floor = step.start();
        if (isLaborObjectiveComplete(stage)) floor = step.target() - step.award * step.count;
        memory().set(FIELD, Math.max(memory().getInt(FIELD), floor - step.score(0, 0)));
        event = new LaborEventIntel();
        memory().set(REF, event);
        event.refresh(null, false);
        event.setImportant(true);
        Global.getSector().getIntelManager().addIntel(event, false, text);
    }

    private MenelausTrialIntel objective;
    MenelausTrialIntel objective() { return objective; }
    private LaborEventIntel() {
        setMaxProgress(400);
        for (Step step : Step.values()) {
            addStage(step, step.start(), step == Step.V ? StageIconSize.LARGE : StageIconSize.MEDIUM);
        }
    }

    private void refresh(String label, boolean announce) {
        int stage = getCurrentLaborStage();
        Step step = Step.of(stage);
        boolean changed = objective == null || objective.stage() != stage;
        if (changed) objective = new MenelausTrialIntel(stage);
        int done = MenelausTrialIntel.getProgress(stage);
        // Keep future markers dark until the report. Excess field points stay in memory.
        int total = step == Step.V ? 400 : Math.min(step.target(), step.score(memory().getInt(FIELD), done));
        int delta = total - progress;
        boolean updated = objective.updateProgress(done);
        if (delta > 0) {
            String source = label != null ? label : changed ? "Carried forward" : step.title;
            Gain gain = new Gain(source, delta);
            if (announce) {
                addFactor(gain);
            } else {
                if (!changed || progress > 0) getFactors().add(gain);
                setProgress(total);
            }
            RecentPoints.trim(this);
        }
        if (delta <= 0 || !announce) {
            if (announce && (changed || updated)) sendUpdateIfPlayerHasIntel("objective", false);
        }
    }

    public static final class Gain extends BaseOneTimeFactor {
        private final String label;
        Gain(String label, int points) { super(points); this.label = label; }
        @Override public String getDesc(BaseEventIntel intel) {
            // Old saves store the full English title in each recent point award.
            if (label != null && label.startsWith("Labor ")) {
                for (Step step : Step.values()) {
                    if (label.startsWith("Labor " + step.name() + " - ")) return step.title;
                }
            }
            return label;
        }
        @Override public boolean isExpired() { return false; }
    }

    @Override protected String getName() { return "The Labors of Menelaus"; }
    @Override public String getIcon() { return objective.getIcon(); }
    @Override protected String getStageIconImpl(Object id) {
        return switch ((Step) id) {
            case I -> getIcon();
            case II -> Global.getSettings().getCommoditySpec("heavy_machinery").getIconName();
            case III -> Global.getSettings().getIndustrySpec("orbitalstation").getImageName();
            case IV -> Global.getSettings().getAbilitySpec("sensor_burst").getIconName();
            case V -> Global.getSector().getFaction(Factions.THREAT).getCrest();
        };
    }
    @Override public SectorEntityToken getMapLocation(SectorMapAPI map) {
        if (objective.stage() == LABOR_GAUTAMA && !isFinalLaborBriefed()) {
            return OdysseyExpanseSystem.getFobIthaca();
        }
        return objective.getMapLocation(map);
    }
    @Override public Set<String> getIntelTags(SectorMapAPI map) {
        Set<String> tags = super.getIntelTags(map);
        tags.add(OdysseyExpanseSystem.FOB_ITHACA_INTEL_TAG);
        tags.add(Tags.INTEL_MISSIONS);
        tags.add(Tags.INTEL_ACCEPTED);
        return tags;
    }
    @Override protected void addBulletPoints(TooltipMakerAPI info, ListInfoMode mode,
            boolean update, Color color, float pad) {
        if (!addEventFactorBulletPoints(info, mode, update, color, pad)) {
            info.addPara(isComplete() ? "Labors complete" : objective.getName(), color, pad);
        }
    }
    @Override public TooltipMakerAPI.TooltipCreator getStageTooltipImpl(Object id) {
        Step step = (Step) id;
        return new BaseFactorTooltip() {
            @Override public void createTooltip(TooltipMakerAPI tip, boolean expanded, Object param) {
                tip.addTitle(step.title);
                if (step != Step.I) tip.addPara("Reach " + step.start()
                        + " points and report the preceding Labor to Menelaus.", 10f);
            }
        };
    }
    @Override public void addStageDescriptionWithImage(TooltipMakerAPI main, Object id) {
        // The bar can reach the next milestone before Menelaus accepts the report.
        if (Step.of(objective.stage()) == id) super.addStageDescriptionWithImage(main, id);
    }
    @Override public void addStageDescriptionText(TooltipMakerAPI info, float width, Object id) {
        if (Step.of(objective.stage()) != id) return;
        boolean complete = isComplete();
        info.addPara(complete ? "Labors complete" : objective.getName(), Misc.getHighlightColor(), 0f);
        if (complete) return;
        Step step = (Step) id;
        if (step != Step.V) {
            info.addPara("Reach " + step.target() + " points and report to Menelaus.", 10f);
        } else if (!isFinalLaborBriefed()) {
            info.addPara("Speak to Menelaus at FOB Ithaca for the final briefing.", 10f);
        } else {
            objective.describe(info);
        }
    }

    @Override public boolean withMonthlyFactors() { return false; }
    @Override public boolean withOneTimeFactors() { return false; }

    @Override public void afterStageDescriptions(TooltipMakerAPI info) {
        RecentPoints.show(this, info);
    }
}
