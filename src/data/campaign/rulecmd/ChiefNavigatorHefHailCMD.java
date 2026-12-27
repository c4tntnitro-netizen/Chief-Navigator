package data.campaign.rulecmd;

import chiefnavigator.quest.HefPatrolHails;
import chiefnavigator.quest.HegemonyExpeditionInteraction;
import chiefnavigator.quest.PeregriniInspections;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.rulecmd.BaseCommandPlugin;
import com.fs.starfarer.api.util.Misc.Token;
import java.util.List;
import java.util.Map;

/**
 * HEF patrols and the salvage crews of Avici and Anatolia (HefPatrolHails), from rules.csv.
 *   canHail                 - this fleet has something to say to the player now
 *   begin                   - stores which meeting it is in $chief_navigator_hef_hail
 *   letGo <days>            - the fleet leaves the player alone for this long
 *   forceFight              - the player can no longer simply leave
 *   engage / disengage      - after EndConversation: vanilla's own engage or way out
 *   handOver <supplies> <fuel> [gift]
 *                           - give these percentages of stores, optionally as a voluntary gift
 *   canGive / give          - 100 supplies and 100 fuel to a salvage crew
 *   canDemand               - this patrol may make Voss's demand now
 *   extorted                - a paid demand; Voss hears of it if the player had contributed
 *   canInspect / beginInspection / inspect / refuseInspection
 *                           - Task Force Peregrinus (PeregriniInspections)
 */
public final class ChiefNavigatorHefHailCMD extends BaseCommandPlugin {
    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params,
                           Map<String, MemoryAPI> memoryMap) {
        if (dialog == null || params.isEmpty() || Global.getSector() == null) return false;
        if (!(dialog.getInteractionTarget() instanceof CampaignFleetAPI)) return false;
        CampaignFleetAPI fleet = (CampaignFleetAPI) dialog.getInteractionTarget();
        String action = params.get(0).getString(memoryMap);
        if ("canHail".equals(action)) return HefPatrolHails.canHail(fleet);
        if ("begin".equals(action)) return HefPatrolHails.begin(fleet);
        if ("canDemand".equals(action)) return HefPatrolHails.canDemand(fleet);
        if ("canInspect".equals(action)) return PeregriniInspections.canInspect(fleet);
        if ("beginInspection".equals(action)) return PeregriniInspections.begin(fleet);
        if ("inspect".equals(action)) return PeregriniInspections.inspect(ruleId, dialog, fleet, memoryMap);
        if ("refuseInspection".equals(action)) {
            PeregriniInspections.refuse(fleet);
            return true;
        }
        if ("letGo".equals(action)) {
            HefPatrolHails.letGo(fleet, params.get(1).getFloat(memoryMap));
            return true;
        }
        if ("forceFight".equals(action)) {
            HefPatrolHails.forceFight(fleet);
            return true;
        }
        if ("engage".equals(action)) return HefPatrolHails.engage(dialog, fleet);
        if ("disengage".equals(action)) return HefPatrolHails.disengage(dialog);
        if ("handOver".equals(action)) {
            int given = HefPatrolHails.handOver(dialog.getTextPanel(),
                    params.get(1).getFloat(memoryMap) / 100f, params.get(2).getFloat(memoryMap) / 100f);
            if (given > 0 && params.size() == 3) {
                HegemonyExpeditionInteraction.noteExtortion(fleet);
            }
            return true;
        }
        if ("extorted".equals(action)) {
            HegemonyExpeditionInteraction.noteExtortion(fleet);
            return true;
        }
        if ("canGive".equals(action)) {
            return Global.getSector().getPlayerFleet().getCargo().getSupplies() >= 100
                    && Global.getSector().getPlayerFleet().getCargo().getFuel() >= 100;
        }
        if ("give".equals(action)) return HefPatrolHails.giveToCrew(fleet, dialog.getTextPanel());
        return false;
    }
}
