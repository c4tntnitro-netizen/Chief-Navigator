package data.campaign.rulecmd;

import chiefnavigator.quest.HegemonyExpeditionQuest;
import chiefnavigator.quest.HefWarIntel;
import chiefnavigator.quest.HefStations;
import chiefnavigator.quest.OdysseyExpanseSystem;
import chiefnavigator.quest.FobIthacaContacts;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemKeys;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.rulecmd.BaseCommandPlugin;
import com.fs.starfarer.api.util.Misc.Token;
import java.util.List;
import java.util.Map;

/**
 * Expedition briefing, reconnaissance and Daud's order from rules.csv.
 *   objective STEP   - match the current recommendation on the war screen
 *   reportPalatine   - conclude the debrief with the current commander at Ithaca
 *   scout            - record an inspection at the yard or cryosleeper
 *   active           - the quest is running (Kleon, Menelaus and Daud options)
 *   domainAuthority  - Menelaus has granted Domain Authority (main story complete)
 *   daudAccess       - Domain Authority, or a meeting bought from the Chicomoztoc fixer
 *   standDownReady   - the war screen is full and the Aztlan ambush destroyed
 *   standDown  - Daud orders Voss to stand down; completes the quest
 */
public final class ChiefNavigatorHefQuestCMD extends BaseCommandPlugin {
    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog,
            List<Token> params, Map<String, MemoryAPI> memoryMap) {
        if (params.isEmpty()) return false;
        String action = params.get(0).getString(memoryMap);
        if ("active".equals(action)) return HegemonyExpeditionQuest.isActive();
        if ("objective".equals(action)) {
            return params.size() == 2 && HefWarIntel.recommends(params.get(1).getString(memoryMap));
        }
        if ("reportPalatine".equals(action)) {
            if (dialog == null || dialog.getPlugin() == null
                    || !OdysseyExpanseSystem.isFobIthaca(dialog.getInteractionTarget())
                    || !(dialog.getPlugin().getContext() instanceof PersonAPI person)
                    || !FobIthacaContacts.isSpartanCommander(person)) return false;
            MemoryAPI local = memoryMap.get(MemKeys.LOCAL);
            if (local == null || local != person.getMemoryWithoutUpdate()) return false;
            String reply = local.getString("$option");
            return ("chief_navigator_hef_palatine_traded".equals(reply)
                    || "chief_navigator_hef_palatine_what_else".equals(reply))
                    && HefStations.reportPalatine();
        }
        if ("repairTimer".equals(action) && dialog != null) {
            HefStations.showCountdown(dialog);
            return true;
        }
        if ("canFinish".equals(action)) return dialog != null && HefStations.canFinish(dialog.getInteractionTarget());
        if ("finish".equals(action)) return dialog != null && HefStations.finish(dialog.getInteractionTarget());
        if ("canShutdown".equals(action)) return dialog != null && HefStations.canShutdown(dialog.getInteractionTarget());
        if ("shutdown".equals(action)) return dialog != null && HefStations.shutdown(dialog.getInteractionTarget());
        if ("scout".equals(action)) {
            return dialog != null && HefWarIntel.scout(dialog.getInteractionTarget());
        }
        if ("domainAuthority".equals(action)) return HegemonyExpeditionQuest.hasDomainAuthority();
        if ("daudAccess".equals(action)) return HegemonyExpeditionQuest.hasDaudAccess();
        if ("diplomacyEnabled".equals(action)) return chiefnavigator.quest.HefAztlanAmbush.enabled();
        if ("standDownReady".equals(action)) return HegemonyExpeditionQuest.isStandDownReady();
        if ("standDown".equals(action)) {
            MemoryAPI local = memoryMap.get(MemKeys.LOCAL);
            if (local == null || !"chief_navigator_hef_daud_stand_down".equals(local.getString("$option"))) {
                return false;
            }
            return HegemonyExpeditionQuest.standDown(dialog == null ? null : dialog.getTextPanel());
        }
        return false;
    }
}
