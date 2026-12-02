package data.campaign.rulecmd;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.VisualPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.rulecmd.BaseCommandPlugin;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.Misc.Token;
import java.util.List;
import java.util.Map;

/**
 * Shows a registered illustration whole, with two credit lines printed beneath
 * it, the same presentation as ChiefNavigatorSinniNebulaCMD. Presentation only;
 * the illustration choice and credit wording belong to rules.csv:
 * ChiefNavigatorSinniIllustrationCMD illustrationId "credit line 1" "credit line 2"
 */
public final class ChiefNavigatorSinniIllustrationCMD extends BaseCommandPlugin {
    static final float WIDTH = 480f;
    static final float IMAGE_HEIGHT = 300f;
    static final float CREDIT_TOP = 306f;
    static final float CREDIT_HEIGHT = 42f;

    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog,
            List<Token> params, Map<String, MemoryAPI> memoryMap) {
        if (dialog == null || dialog.getVisualPanel() == null
                || params.size() != 3) return false;

        String path = Global.getSettings().getSpriteName("illustrations",
                params.get(0).getString(memoryMap));
        if (path == null || path.isEmpty()) return false;
        SpriteAPI sprite = Global.getSettings().getSprite(path);
        if (sprite == null || sprite.getWidth() <= 0f
                || sprite.getHeight() <= 0f) return false;

        // Fit the whole artwork within the ordinary illustration area without
        // stretching, centered, with the readable two-line credit below.
        float scale = Math.min(WIDTH / sprite.getWidth(),
                IMAGE_HEIGHT / sprite.getHeight());
        float width = sprite.getWidth() * scale;
        float height = sprite.getHeight() * scale;

        dialog.showVisualPanel();
        VisualPanelAPI visual = dialog.getVisualPanel();
        visual.hideSecondPerson();
        visual.hideThirdPerson();
        CustomPanelAPI panel = visual.showCustomPanel(
                WIDTH, CREDIT_TOP + CREDIT_HEIGHT, null);
        if (panel == null) return false;
        TooltipMakerAPI image = panel.createUIElement(width, height, false);
        image.addImage(path, width, height, 0f);
        panel.addUIElement(image).inTL(
                (WIDTH - width) / 2f, (IMAGE_HEIGHT - height) / 2f);

        TooltipMakerAPI credit = panel.createUIElement(
                WIDTH, CREDIT_HEIGHT, false);
        credit.setParaSmallInsignia();
        credit.addPara(params.get(1).getString(memoryMap),
                Misc.getGrayColor(), 0f);
        credit.addPara(params.get(2).getString(memoryMap),
                Misc.getGrayColor(), 0f);
        panel.addUIElement(credit).inTL(0f, CREDIT_TOP);
        return true;
    }
}
