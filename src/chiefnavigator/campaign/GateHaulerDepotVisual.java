package chiefnavigator.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignEngineLayers;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.BaseCustomEntityPlugin;

import java.awt.Color;

/** Draw independently of the old depot's 480 x 480 dimensions stored in campaign saves. */
public final class GateHaulerDepotVisual extends BaseCustomEntityPlugin {
    private transient SpriteAPI fortress;

    @Override
    public void render(CampaignEngineLayers layer, ViewportAPI viewport) {
        if (layer != CampaignEngineLayers.STATIONS) return;
        if (fortress == null) {
            var spec = Global.getSettings().getCustomEntitySpec("station_lowtech3");
            fortress = Global.getSettings().getSprite(spec.getSpriteName());
            fortress.setSize(2f * spec.getSpriteWidth(), 2f * spec.getSpriteHeight());
        }
        Color light = entity.getLightColor();
        fortress.setColor(light == null ? Color.WHITE : light);
        fortress.setAlphaMult(viewport.getAlphaMult() * entity.getSensorFaderBrightness()
                * entity.getSensorContactFaderBrightness());
        fortress.setAngle(entity.getFacing() - 90f);
        fortress.renderAtCenter(entity.getLocation().x, entity.getLocation().y);
    }
}
