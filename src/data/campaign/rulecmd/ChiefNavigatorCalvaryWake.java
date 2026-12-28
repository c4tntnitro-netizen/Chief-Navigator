package data.campaign.rulecmd;

import chiefnavigator.quest.CalvaryChildren;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.rulecmd.BaseCommandPlugin;
import com.fs.starfarer.api.util.Misc.Token;
import java.util.List;
import java.util.Map;

/** The final page of the revival scene is when the children board. */
public final class ChiefNavigatorCalvaryWake extends BaseCommandPlugin {
    @Override public boolean execute(String ruleId, InteractionDialogAPI dialog,
            List<Token> params, Map<String, MemoryAPI> memoryMap) {
        return dialog != null && CalvaryChildren.board(dialog.getInteractionTarget());
    }
}
