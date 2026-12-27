package chiefnavigator.console;

import chiefnavigator.quest.LaborEventIntel;
import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

public final class AddLaborPoints implements BaseCommand {
    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) {
            Console.showMessage("Use AddLaborPoints in the campaign.");
            return CommandResult.WRONG_CONTEXT;
        }
        int amount;
        try {
            amount = Integer.parseInt(args == null ? "" : args.trim());
        } catch (NumberFormatException e) {
            return CommandResult.BAD_SYNTAX;
        }
        if (amount <= 0) return CommandResult.BAD_SYNTAX;
        int added = LaborEventIntel.addConsolePoints(amount);
        if (added == 0) {
            Console.showMessage("Labor points require an active Labor below 400 points.");
            return CommandResult.ERROR;
        }
        Console.showMessage("Added " + added + " Labor points.");
        return CommandResult.SUCCESS;
    }
}
