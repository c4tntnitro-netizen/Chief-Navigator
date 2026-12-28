package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.JumpPointAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.ui.IntelUIAPI;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import java.util.Set;

/** The travel objective ends on first arrival. The chart and jump point remain. */
public final class CalvaryIntel extends BaseIntelPlugin {
    private static final String CHART = "chief_navigator_calvary_chart";
    private final JumpPointAPI entrance;

    private CalvaryIntel(JumpPointAPI entrance) {
        this.entrance = entrance;
    }

    static void start(JumpPointAPI entrance) {
        CalvaryIntel intel = new CalvaryIntel(entrance);
        intel.setImportant(Boolean.TRUE);
        // Sinni's final reply announces the quest. Do not reveal its name before the conversation.
        Global.getSector().getIntelManager().addIntel(intel, true);
    }

    static void arrived() {
        for (var item : Global.getSector().getIntelManager().getIntel(CalvaryIntel.class)) {
            if (item instanceof CalvaryIntel intel && !intel.isEnding() && !intel.isEnded()) {
                intel.endAfterDelay();
                Global.getSector().addScript(intel);
                intel.sendUpdateIfPlayerHasIntel("arrived", false);
            }
        }
    }

    @Override public String getName() { return "Calvary"; }
    @Override public String getIcon() { return SinniContact.getPortraitSprite(); }

    @Override public Set<String> getIntelTags(SectorMapAPI map) {
        var tags = super.getIntelTags(map);
        tags.add(Tags.INTEL_MISSIONS);
        tags.add(Tags.INTEL_EXPLORATION);
        if (!isEnding()) tags.add(Tags.INTEL_ACCEPTED);
        return tags;
    }

    @Override public SectorEntityToken getMapLocation(SectorMapAPI map) {
        return isEnding() || entrance.isExpired() ? null : entrance;
    }

    @Override public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
        info.addPara(getName(), getTitleColor(mode), 0f);
        info.addPara(isEnding() ? "Reached Calvary" : "Investigate the uncharted system", 3f);
    }

    @Override public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        info.addImage(getIcon(), width, 128f, 0f);
        info.addPara("Sinni has detected a star system in the southwest of Superior. "
                + "It's missing from the charts Menelaus gave you.", 10f);
        info.addPara("That should be impossible. The charts were last updated no earlier than the Collapse.", 10f);
        info.addPara(isEnding() ? "Your fleet has reached %s." : "Sinni has marked the system on your chart as %s.",
                10f, Misc.getHighlightColor(), getName());
        OrionKnotMapDialog.addIntelButton(info, CHART, width);
    }

    @Override public void buttonPressConfirmed(Object buttonId, IntelUIAPI ui) {
        if (CHART.equals(buttonId)) {
            ui.showDialog(null, "ChiefNavigatorSinniOrionKnotMap");
        } else {
            super.buttonPressConfirmed(buttonId, ui);
        }
    }
}
