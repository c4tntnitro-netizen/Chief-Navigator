package data.campaign.rulecmd;

import chiefnavigator.quest.HefCommsRelays;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.rulecmd.BaseCommandPlugin;
import com.fs.starfarer.api.util.Misc.Token;
import java.util.List;
import java.util.Map;

/**
 * The HEF's encrypted comms, from rules.csv.
 *   canSample  - this relay would yield a sample the player needs
 *   takeSample - Sinni decrypts the relay traffic and unlocks intercepts
 */
public final class ChiefNavigatorHefCommsCMD extends BaseCommandPlugin {
    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog,
            List<Token> params, Map<String, MemoryAPI> memoryMap) {
        if (dialog == null || params.isEmpty()) return false;
        String action = params.get(0).getString(memoryMap);
        if ("canSample".equals(action)) return HefCommsRelays.canSample(dialog.getInteractionTarget());
        if ("takeSample".equals(action)) {
            return HefCommsRelays.takeSample(dialog.getInteractionTarget());
        }
        return false;
    }
}
