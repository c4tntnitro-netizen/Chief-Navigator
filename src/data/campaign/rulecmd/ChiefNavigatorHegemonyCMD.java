package data.campaign.rulecmd;

import chiefnavigator.quest.CountryHome;
import chiefnavigator.quest.HefSiteDefense;
import chiefnavigator.quest.HegemonyBaseInteraction;
import chiefnavigator.quest.OdysseyStrandedFleetsScript;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.rulecmd.BaseCommandPlugin;
import com.fs.starfarer.api.util.Misc.Token;
import java.util.List;
import java.util.Map;

/**
 * Hegemony Expeditionary Fleet actions that vanilla rule commands do not cover.
 *   ChiefNavigatorHegemonyCMD canEngageBase Palatine is open to attack at 100 war points
 *   ChiefNavigatorHegemonyCMD engageBase    fight the forward base's Star Fortress
 *   ChiefNavigatorHegemonyCMD canEngageSite a depot or Cambra Peregrini that still stands
 *   ChiefNavigatorHegemonyCMD engageSite    fight a depot's or Cambra Peregrini's defenders
 *   ChiefNavigatorHegemonyCMD removeDepot   clear a beaten depot, leaving a debris field
 *   ChiefNavigatorHegemonyCMD grantPassage  fourteen days of safe passage from the
 *                                           armada, the Foxtrot patrols and the
 *                                           expedition's seeded patrols
 *   ChiefNavigatorHegemonyCMD openDock      the forward base's storage and refit
 *   ChiefNavigatorHegemonyCMD playerHasCountryHome   current fleet and stored hulls
 *   ChiefNavigatorHegemonyCMD canBriefCountryHome / briefCountryHome
 *                                           Menelaus's mission against Country Home
 * Cargo checks and removal use vanilla PlayerHasCargo and AddRemoveCommodity in rules.csv.
 */
public final class ChiefNavigatorHegemonyCMD extends BaseCommandPlugin {
    @Override
    public boolean execute(
            String ruleId,
            InteractionDialogAPI dialog,
            List<Token> params,
            Map<String, MemoryAPI> memoryMap) {
        if (params == null || params.isEmpty()) return false;
        String command = params.get(0).getString(memoryMap);
        if ("canEngageBase".equals(command)) {
            return dialog != null && HegemonyBaseInteraction.canEngage(dialog.getInteractionTarget());
        }
        if ("engageBase".equals(command)) {
            return HegemonyBaseInteraction.engage(dialog, memoryMap);
        }
        if ("canEngageSite".equals(command)) {
            return dialog != null && HefSiteDefense.canEngage(dialog.getInteractionTarget());
        }
        if ("engageSite".equals(command)) {
            return HefSiteDefense.engage(dialog, memoryMap);
        }
        if ("aviAtCambra".equals(command)) {
            return dialog != null && HefSiteDefense.aviAtCambra(dialog.getInteractionTarget());
        }
        if ("removeDepot".equals(command)) {
            return dialog != null && HefSiteDefense.removeBeatenDepot(dialog.getInteractionTarget());
        }
        if ("openDock".equals(command)) {
            return HegemonyBaseInteraction.openDock(dialog, memoryMap);
        }
        if ("playerHasCountryHome".equals(command)) return CountryHome.playerHasShip();
        if ("canBriefCountryHome".equals(command)) return CountryHome.canBrief();
        if ("briefCountryHome".equals(command)) {
            return CountryHome.brief(dialog == null ? null : dialog.getTextPanel());
        }
        if ("grantPassage".equals(command)) {
            OdysseyStrandedFleetsScript.grantHegemonyPassage();
            return true;
        }
        return false;
    }
}
