package chiefnavigator.console;

import chiefnavigator.quest.CalvaryDiscovery;
import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

/** Trigger Sinni's discovery without altering exploration history. */
public final class StartCalvary implements BaseCommand {
    @Override public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) return CommandResult.WRONG_CONTEXT;
        if (args != null && !args.isBlank()) return CommandResult.BAD_SYNTAX;
        return switch (CalvaryDiscovery.start()) {
            case STARTED -> {
                Console.showMessage("Sinni has charted Calvary. Open Intel to plot a course.");
                yield CommandResult.SUCCESS;
            }
            case ALREADY_DISCOVERED -> {
                Console.showMessage("Sinni has already charted Calvary.");
                yield CommandResult.SUCCESS;
            }
            case SUPERIOR_LOCKED -> {
                Console.showMessage("Unlock Superior at Menelaus's final debrief first.");
                yield CommandResult.ERROR;
            }
            case BLOCKED -> {
                Console.showMessage("Calvary could not be added to this campaign.");
                yield CommandResult.ERROR;
            }
        };
    }
}
