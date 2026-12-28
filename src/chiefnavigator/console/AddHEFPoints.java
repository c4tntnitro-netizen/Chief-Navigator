package chiefnavigator.console;

import chiefnavigator.quest.HefWarIntel;
import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

public final class AddHEFPoints implements BaseCommand {
    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) {
            Console.showMessage("Use AddHEFPoints in the campaign.");
            return CommandResult.WRONG_CONTEXT;
        }
        int amount;
        try {
            amount = Integer.parseInt(args == null ? "" : args.trim());
        } catch (NumberFormatException e) {
            return CommandResult.BAD_SYNTAX;
        }
        if (amount <= 0) return CommandResult.BAD_SYNTAX;
        int added = HefWarIntel.addConsolePoints(amount);
        if (added == 0) {
            Console.showMessage(HefWarIntel.waitingAtPagasae()
                    ? "Progress stops at 50 until you destroy Cambra Peregrini and defeat Avi's fleet."
                    : "HEF points require an active crisis below 100 points.");
            return CommandResult.ERROR;
        }
        Console.showMessage("Added " + added + " HEF crisis points.");
        return CommandResult.SUCCESS;
    }
}
