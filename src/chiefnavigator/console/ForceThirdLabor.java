package chiefnavigator.console;

import chiefnavigator.quest.LaborEventIntel;
import chiefnavigator.quest.MenelausTrial;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

/** Campaign shortcut to Menelaus's Drifting Wall briefing. */
public final class ForceThirdLabor implements BaseCommand {
    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign() || Global.getSector() == null) {
            Console.showMessage("Use ForceThirdLabor in the campaign.");
            return CommandResult.WRONG_CONTEXT;
        }
        if (args != null && !args.isBlank()) return CommandResult.BAD_SYNTAX;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player != null && player.getBattle() != null) {
            Console.showMessage("Leave the battle before starting Labor III.");
            return CommandResult.ERROR;
        }
        int stage = MenelausTrial.getCurrentLaborStage();
        if (stage == MenelausTrial.LABOR_WALL) {
            Console.showMessage("Labor III is already active.");
            return CommandResult.SUCCESS;
        }
        if (stage == MenelausTrial.LABOR_SENSOR || stage == MenelausTrial.LABOR_GAUTAMA
                || stage == MenelausTrial.LABOR_COMPLETE) {
            Console.showMessage("You have already passed Labor III.");
            return CommandResult.ERROR;
        }
        if (!MenelausTrial.forceThirdLaborForTesting()) {
            Console.showMessage("Could not find the Drifting Wall in Alpha Odyssey.");
            return CommandResult.ERROR;
        }
        Console.showMessage(LaborEventIntel.getLaborTitle(MenelausTrial.LABOR_WALL)
                + (MenelausTrial.isWallFriendly() ? " is ready to report to Menelaus."
                        : " is active. Speak to Menelaus at FOB Ithaca."));
        return CommandResult.SUCCESS;
    }
}
