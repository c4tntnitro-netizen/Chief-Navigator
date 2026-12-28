package chiefnavigator.quest;

import chiefnavigator.console.ForceThirdLabor;
import org.lazywizard.console.BaseCommand.CommandContext;
import org.lazywizard.console.BaseCommand.CommandResult;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.comm.*;
import com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.campaign.rules.Memory;
import java.util.*;
import static chiefnavigator.quest.HefWarRegression.*;
import static chiefnavigator.quest.MenelausTrial.*;

public class LaborEventRegression {
    static void checkTitle(LaborEventIntel event, String title) {
        List<String> lines = new ArrayList<>();
        TooltipMakerAPI info = mock(TooltipMakerAPI.class, (name, args) -> {
            if (name.equals("addTitle") || name.equals("addPara")) lines.add((String) args[0]);
            return null;
        });
        var step = LaborEventIntel.Step.of(event.objective().stage());
        event.getStageTooltipImpl(step).createTooltip(info, false, null);
        check(lines.get(0).equals(title) && event.objective().getName().equals(title),
                "stage tooltip and current objective agree on " + title);
        lines.clear();
        new WaypointTroyIntel().createIntelInfo(info, null);
        check(lines.contains("Complete " + title), "story tracker shows " + title);
    }

    static void checkListeningPost(LaborEventIntel event) {
        List<String> paragraphs = new ArrayList<>();
        TooltipMakerAPI info = mock(TooltipMakerAPI.class, (name, args) -> {
            if (name.equals("addTitle")) throw new AssertionError("Duplicate Intel title");
            if (name.equals("addPara")) paragraphs.add((String) args[0]);
            return null;
        });
        for (LaborEventIntel.Step step : LaborEventIntel.Step.values()) {
            event.addStageDescriptionText(info, 656f, step);
        }
        check(!paragraphs.isEmpty() && paragraphs.get(0).equals(event.objective().getName())
                && Collections.frequency(paragraphs, event.objective().getName()) == 1,
                "one current Labor heading in the stage description");
        check(paragraphs.size() == 2 && paragraphs.get(1).equals("Reach 400 points and report to Menelaus."), "short Labor IV target");
        paragraphs.clear();
        event.afterStageDescriptions(info);
        check(!event.withMonthlyFactors() && !event.withOneTimeFactors()
                && paragraphs.size() == 7 && paragraphs.get(0).equals("Recent points"), "six latest credits");
        var latest = event.getFactors().get(5);
        check(paragraphs.get(1).equals("+" + latest.getProgress(event) + "   " + latest.getDesc(event))
                && !latest.isExpired(), "newest credit first");
    }
    static SectorEntityToken wall;
    static StarSystemAPI system(String id) {
        Memory m = new Memory();
        m.set("$chief_navigator_odyssey_authored_system_v1", true);
        return mock(StarSystemAPI.class, (n, a) -> switch(n) {
            case "getOptionalUniqueId", "getName" -> id;
            case "getEntityById" -> OdysseyExpanseSystem.SYSTEM_ID.equals(id)
                    && DriftingWallEncounter.FLEET_ID.equals(a[0]) ? wall : null;
            case "getMemoryWithoutUpdate" -> m;
            case "isEnteredByPlayer" -> true;
            default -> null;
        });
    }
    static CampaignFleetAPI foe(String id, boolean league) {
        Memory m = new Memory();
        if (league) m.set(OdysseyStrandedFleetsScript.SILENT_WAKE_LEAGUE_MARKER, true);
        FactionAPI faction = mock(FactionAPI.class, (n,a) -> n.equals("getId") ? id : null);
        return mock(CampaignFleetAPI.class, (n,a) -> switch(n) {
            case "getFaction" -> faction;
            case "getMemoryWithoutUpdate" -> m;
            default -> null;
        });
    }
    static void thirdLaborShortcut() throws Exception {
        var cmd = new ForceThirdLabor();
        var map = CommandContext.CAMPAIGN_MAP;
        sector.clear();
        intel.clear();
        check(java.nio.file.Files.readString(java.nio.file.Path.of("data/console/commands.csv"))
                .contains("ForceThirdLabor,chiefnavigator.console.ForceThirdLabor,"), "registered command");
        check(cmd.runCommand("", CommandContext.COMBAT_MISSION) == CommandResult.WRONG_CONTEXT
                && cmd.runCommand("3", map) == CommandResult.BAD_SYNTAX, "campaign command takes no arguments");
        check(cmd.runCommand("", map) == CommandResult.ERROR && !isAccepted(), "missing Wall leaves progress alone");
        sector.set(OdysseyExpanseSystem.ENTERED, true);
        var local = new Memory();
        local.set(DriftingWallEncounter.MARKER, true);
        wall = mock(SectorEntityToken.class, (n,a) -> switch(n) {
            case "getId" -> DriftingWallEncounter.FLEET_ID;
            case "getCustomEntityType" -> "chief_navigator_drifting_wall_station";
            case "getMemoryWithoutUpdate" -> local;
            default -> null;
        });
        check(cmd.runCommand("", map) == CommandResult.SUCCESS && isAccepted() && isWallLaborActive(),
                "jump before meeting Menelaus");
        var event = LaborEventIntel.current();
        checkTitle(event, "Labor III: Nostos");
        check(event.getProgress() == 200 && event.getMapLocation(null) == wall
                && !isLaborReportPending(LABOR_WALL) && !isLaborReported(LABOR_WALL), "Wall objective at 200 points");
        check(!areMothershipsCleared() && !isLaborReported(LABOR_MOTHERSHIPS)
                && !isLaborReported(LABOR_RESEARCH) && getResearchObjectiveProgress() == 0,
                "no fabricated kills, reports or upgrades");
        check(cmd.runCommand("", map) == CommandResult.SUCCESS && event.getProgress() == 200 && intel.size() == 1,
                "repeat command preserves the same event");
        reportWallDisabled(wall);
        check(event.getProgress() == 260 && !reportLabor(LABOR_WALL), "normal Wall scoring and report gate");
        LaborEventIntel.addConsolePoints(40);
        check(reportLabor(LABOR_WALL) && getCurrentLaborStage() == LABOR_SENSOR, "report advances to Labor IV");
        check(cmd.runCommand("", map) == CommandResult.ERROR && getCurrentLaborStage() == LABOR_SENSOR,
                "cannot rewind a later Labor");
        sector.set(MenelausSensorLabor.DEPLOYED, true);
        LaborEventIntel.addConsolePoints(40);
        check(reportLabor(LABOR_SENSOR) && isFinalLaborBriefingPending(), "final briefing remains reachable");

        sector.clear();
        intel.clear();
        sector.set(ACCEPTED, true);
        sector.set("$chief_navigator_menelaus_labor_reports_migrated_v1", true);
        MenelausTrialIntel.syncProgress(false);
        LaborEventIntel.addConsolePoints(100);
        check(cmd.runCommand("", map) == CommandResult.SUCCESS && LaborEventIntel.current().getProgress() == 230,
                "active Labor I keeps surplus points");

        sector.clear();
        intel.clear();
        sector.set(ACCEPTED, true);
        sector.set(MOTHERSHIPS_CLEARED, true);
        sector.set("$chief_navigator_menelaus_labor_i_reported_v1", true);
        sector.set("$chief_navigator_menelaus_labor_reports_migrated_v1", true);
        sector.set(WALL_FRIENDLY, true);
        sector.set(WALL_CLEARED_EARLY, true);
        wall = null;
        MenelausTrialIntel.syncProgress(false);
        check(isResearchLaborActive() && cmd.runCommand("", map) == CommandResult.SUCCESS
                && isLaborReportPending(LABOR_WALL), "Labor II with an early victory goes to the Wall report");
    }
    public static void main(String[] args) throws Exception {
        Global.setSettings(mock(SettingsAPI.class, (n,a) -> switch(n) {
            case "getColor" -> java.awt.Color.WHITE;
            case "getModManager" -> mock(com.fs.starfarer.api.ModManagerAPI.class, (m,b) -> null);
            default -> null;
        }));
        StarSystemAPI ao = system(OdysseyExpanseSystem.SYSTEM_ID);
        StarSystemAPI lace = system(OdysseyExpanseSystem.ASHEN_VERGE_ID);
        CampaignClockAPI clock = mock(CampaignClockAPI.class,(n,a)->null);
        IntelManagerAPI manager = mock(IntelManagerAPI.class, (n,a) -> {
            if (n.equals("getIntel")) return List.copyOf(intel);
            if (n.equals("addIntel")) intel.add((IntelInfoPlugin)a[0]);
            if (n.equals("removeIntel")) intel.remove(a[0]);
            return null;
        });
        Global.setSector(mock(SectorAPI.class, (n,a) -> switch(n) {
            case "getMemoryWithoutUpdate", "getMemory" -> sector;
            case "getPlayerFaction" -> mock(FactionAPI.class, (method, params) -> null);
            case "getIntelManager" -> manager;
            case "getStarSystems" -> List.of(ao, lace);
            case "getCurrentLocation" -> ao;
            case "getClock" -> clock;
            default -> null;
        }));
        LaborEventIntel.entered(ao);
        sector.set(OdysseyExpanseSystem.ENTERED, true);
        sector.set(ACCEPTED,true);
        sector.set("$chief_navigator_menelaus_labor_reports_migrated_v1",true);
        sector.set("$chief_navigator_ithaca_research_consumables_migrated_v2",true);
        intel.add(new MenelausTrialIntel());
        MenelausTrialIntel.syncProgress(false);
        LaborEventIntel e = LaborEventIntel.current();
        LaborEventIntel.entered(lace);
        MenelausTrialIntel.syncProgress(false);
        check(intel.size()==1 && intel.contains(e), "replace legacy Intel once");
        check(e.getIntelTags(null).containsAll(List.of("FOB Ithaca", "Major events", "Missions", "Accepted")),
                "The Labors appear under FOB Ithaca and their existing filters");
        check(e.getProgress()==70 && e.getMaxProgress()==400,"two systems with repeat visit and backfill");
        checkTitle(e, "Labor I: Kratos");
        check(new MenelausTrialIntel().getName().equals("The Labors of Menelaus"), "legacy event title");
        for(int i=0;i<4;i++) sector.set("$chief_navigator_sealed_mothership_defeated_"+i,true);
        sector.set(MOTHERSHIPS_CLEARED,true);
        MenelausTrialIntel.syncProgress(true);
        check(e.getProgress()==90 && !reportLabor(LABOR_MOTHERSHIPS),"field work alone");
        check(LaborEventIntel.remaining(LABOR_MOTHERSHIPS)==10,"first shortfall");
        SectorEntityToken mine = mock(SectorEntityToken.class,(n,a)->switch(n) {
            case "getId","getName" -> "mine";
            case "getContainingLocation" -> ao;
            case "getCustomEntityType" -> Entities.STATION_MINING_REMNANT;
            default -> null;
        });
        LaborEventIntel.looted(mine);
        LaborEventIntel.looted(mine);
        check(e.getProgress()==100 && isLaborReportPending(LABOR_MOTHERSHIPS),"one station finishes first bar");
        sector.set("$chief_navigator_menelaus_labor_i_reported_v1",true);
        MenelausTrialIntel.syncProgress(true);
        check(e.getProgress()==105,"carry five once");
        checkTitle(e, "Labor II: Gnosis");
        check(new LaborEventIntel.Gain("Labor II - Salvaged Knowledge", 10).getDesc(e).equals("Labor II: Gnosis"),
                "recent credits on existing saves use the current title");
        for (int i=0;i<2;i++) {
            sector.set("$chief_navigator_odyssey_research_station_salvaged_v2_chief_navigator_expanse_research_"+i,true);
        }
        LaborEventIntel.researchSalvaged();
        LaborEventIntel.researchSalvaged();
        check(e.getProgress()==135,"unique research salvage");
        CampaignFleetAPI threat = foe(Factions.THREAT,false);
        var destroyed = FleetDespawnReason.DESTROYED_BY_BATTLE;
        LaborEventIntel.destroyed(threat,destroyed,battle(false));
        LaborEventIntel.destroyed(foe(Factions.PERSEAN,false),destroyed,battle(true));
        check(e.getProgress()==135,"exclude AI and ordinary League");
        LaborEventIntel.destroyed(threat,destroyed,battle(true));
        LaborEventIntel.destroyed(threat,destroyed,battle(true));
        LaborEventIntel.destroyed(foe(Factions.PERSEAN,true),destroyed,battle(true));
        check(e.getProgress()==175,"two fleet credits");
        LaborEventIntel.destroyed(foe(IthacaThreatPolicy.FACTION_ID,false),destroyed,battle(true));
        LaborEventIntel.entered(system(OdysseyExpanseSystem.SILENT_WAKE_ID));
        check(e.getProgress()==200 && !reportLabor(LABOR_RESEARCH),"points cannot skip installation");
        sector.set("$chief_navigator_ithaca_research_component_mask_v1",15);
        check(isLaborReportPending(LABOR_RESEARCH),"four installed");
        check(e.objective().getName().equals("Labor II: Gnosis - Return to Menelaus"), "report reminder");
        sector.set("$chief_navigator_menelaus_labor_ii_reported_v1",true);
        MenelausTrialIntel.syncProgress(true);
        check(e.getProgress()==255,"research surplus");
        checkTitle(e, "Labor III: Nostos");
        sector.set(WALL_FRIENDLY,true);
        MenelausTrialIntel.syncProgress(true);
        check(e.getProgress()==300 && isLaborReportPending(LABOR_WALL),"wall");
        sector.set("$chief_navigator_menelaus_labor_iii_reported_v1",true);
        MenelausTrialIntel.syncProgress(true);
        checkTitle(e, "Labor IV: Akroasis");
        checkListeningPost(e);
        sector.set(MenelausSensorLabor.DEPLOYED,true);
        MenelausTrialIntel.syncProgress(true);
        check(e.getProgress()==375 && !isFinalLaborBriefingPending(),"hold final briefing");
        check(LaborEventIntel.addConsolePoints(-1)==0 && e.getProgress()==375,"reject negative points");
        check(LaborEventIntel.addConsolePoints(4)==4 && e.getProgress()==379,"console points");
        check(e.getFactors().get(5).getDesc(e).equals("Console"),"console log entry");
        LaborEventIntel.entered(system(OdysseyExpanseSystem.DEVOURED_REACH_ID));
        LaborEventIntel.entered(system(OdysseyExpanseSystem.MESSINA_ID));
        check(e.getProgress()==400 && isLaborReportPending(LABOR_SENSOR),"sensor threshold");
        checkListeningPost(e);
        check(LaborEventIntel.addConsolePoints(Integer.MAX_VALUE)==0,"console respects cap");
        check(LaborEventIntel.Step.II.score(140,4)==200,"four stations and installations cover 100");
        sector.set("$chief_navigator_menelaus_labor_iv_reported_v1",true);
        MenelausTrialIntel.syncProgress(false);
        checkTitle(e, "Labor V: Soteria");
        sector.set(FINAL_LABOR_FAILED,true);
        check(e.objective().getName().equals("Labor V: Soteria - Ithaca Breached"), "breach status");
        sector.unset(FINAL_LABOR_FAILED);
        sector.set(GAUTAMA_DEFEATED,true);
        check(e.objective().getName().equals("Labor V: Soteria - Return to Menelaus"), "final debrief status");
        check(LaborEventIntel.getLaborTitle(LABOR_COMPLETE) == null, "finished event is not a sixth Labor");
        thirdLaborShortcut();
        System.out.println(checks+" event checks passed");
    }
}
