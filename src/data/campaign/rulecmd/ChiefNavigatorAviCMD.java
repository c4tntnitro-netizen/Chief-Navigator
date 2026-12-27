package data.campaign.rulecmd;

import chiefnavigator.quest.AviColonyQuest;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemKeys;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.rulecmd.BaseCommandPlugin;
import com.fs.starfarer.api.util.Misc.Token;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Rules own the conversation. All three expedition invitations use the same live manifest. */
public final class ChiefNavigatorAviCMD extends BaseCommandPlugin {
    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params,
                           Map<String, MemoryAPI> memoryMap) {
        if (params.isEmpty()) return false;
        String action = params.get(0).getString(memoryMap);
        String arg = params.size() > 1 ? params.get(1).getString(memoryMap) : null;
        return switch (action) {
            case "available" -> AviColonyQuest.isAtIthaca();
            case "greet" -> {
                int count = (int) params.get(1).getFloat(memoryMap);
                int returnOnly = (int) params.get(2).getFloat(memoryMap);
                memoryMap.get(MemKeys.LOCAL).set("$murataniHello",
                        AviColonyQuest.greeting(ThreadLocalRandom.current(), count, returnOnly), 0f);
                yield true;
            }
            case "vossAlive" -> AviColonyQuest.vossAlive();
            case "canRecruit" -> AviColonyQuest.canRecruit();
            case "recruit" -> AviColonyQuest.recruit(dialog == null ? null : dialog.getTextPanel());
            case "recruited" -> AviColonyQuest.isRecruited();
            case "fleetInteractions" -> AviColonyQuest.fleetInteractionsUnlocked();
            case "pathKnown" -> AviColonyQuest.pathKnown();
            case "ready" -> AviColonyQuest.canFulfilDream(null);
            case "manifest" -> {
                if (dialog == null || arg == null || !AviColonyQuest.pathKnown()) yield false;
                String selection = params.size() > 2 ? params.get(2).getString(memoryMap) : null;
                dialog.getOptionPanel().setEnabled(arg, AviColonyQuest.canFulfilDream(selection));
                dialog.getOptionPanel().setTooltip(arg, AviColonyQuest.requirements(selection));
                yield true;
            }
            case "canDream" -> arg != null && AviColonyQuest.canFulfilDream(arg);
            case "dream" -> AviColonyQuest.fulfilDream(arg, dialog == null ? null : dialog.getTextPanel());
            default -> false;
        };
    }
}
