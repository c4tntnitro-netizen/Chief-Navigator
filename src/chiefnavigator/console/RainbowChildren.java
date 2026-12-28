package chiefnavigator.console;

import chiefnavigator.quest.CalvaryChildren;
import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

/** Force the children's benefits independently of the cryosleeper quest. */
public final class RainbowChildren implements BaseCommand {
    @Override public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) return CommandResult.WRONG_CONTEXT;
        String mode = args == null ? "" : args.trim();
        boolean enable = mode.isEmpty() || mode.equalsIgnoreCase("on");
        if (!enable && !mode.equalsIgnoreCase("off")) return CommandResult.BAD_SYNTAX;
        if (!CalvaryChildren.setRainbow(enable)) return CommandResult.ERROR;
        Console.showMessage(enable ? "All Calvary children bonuses are guaranteed."
                : "Calvary children bonuses follow their normal rules.");
        return CommandResult.SUCCESS;
    }
}
