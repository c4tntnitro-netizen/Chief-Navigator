package chiefnavigator.console;

import chiefnavigator.quest.MenelausTrial;
import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

/** Campaign testing shortcut for the post-Labors quest state. */
public final class CompleteFinalLabor implements BaseCommand {
    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) return CommandResult.WRONG_CONTEXT;
        if (args != null && !args.isBlank()) return CommandResult.BAD_SYNTAX;
        return switch (MenelausTrial.completeFinalLaborForTesting()) {
            case COMPLETED -> {
                Console.showMessage("Labor V and Menelaus's final debrief are complete.");
                yield CommandResult.SUCCESS;
            }
            case ALREADY_COMPLETE -> {
                Console.showMessage("Labor V is already complete.");
                yield CommandResult.SUCCESS;
            }
            case BUSY -> {
                Console.showMessage("Wait until the player and Labor V fleets are free of battle or interaction.");
                yield CommandResult.ERROR;
            }
            case MISSING_WORLD -> {
                Console.showMessage("This command requires the Odyssey Sector and FOB Ithaca.");
                yield CommandResult.ERROR;
            }
        };
    }
}
