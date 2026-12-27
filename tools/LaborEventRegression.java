package chiefnavigator.quest;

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
    static StarSystemAPI system(String id) {
        Memory m = new Memory();
        m.set("$chief_navigator_odyssey_authored_system_v1", true);
        return mock(StarSystemAPI.class, (n, a) -> switch(n) {
            case "getOptionalUniqueId", "getName" -> id;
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
    public static void main(String[] args) {
        Global.setSettings(mock(SettingsAPI.class, (n,a) -> n.equals("getColor") ? java.awt.Color.WHITE : null));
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
            case "getIntelManager" -> manager;
            case "getStarSystems" -> List.of(ao, lace);
            case "getCurrentLocation" -> ao;
            case "getClock" -> clock;
            default -> null;
        }));
        LaborEventIntel.entered(ao);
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
        sector.set("$chief_navigator_menelaus_labor_ii_reported_v1",true);
        MenelausTrialIntel.syncProgress(true);
        check(e.getProgress()==255,"research surplus");
        sector.set(WALL_FRIENDLY,true);
        MenelausTrialIntel.syncProgress(true);
        check(e.getProgress()==300 && isLaborReportPending(LABOR_WALL),"wall");
        sector.set("$chief_navigator_menelaus_labor_iii_reported_v1",true);
        MenelausTrialIntel.syncProgress(true);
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
        System.out.println(checks+" event checks passed");
    }
}
