package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Static departure record. Preserve the roster and any reports received on earlier builds. */
public final class HorusWingIntel extends BaseIntelPlugin {
    private final CampaignFleetAPI fleet;
    private final List<String> log = new ArrayList<>();

    // Keep the previous serialized field names and types for saves with an active timer.
    private Random random;
    private float days;
    private int reports;
    private int lastDiscovery, lastEncounter;

    HorusWingIntel(CampaignFleetAPI fleet) {
        this.fleet = fleet;
    }

    static void start(CampaignFleetAPI fleet, TextPanelAPI text) {
        HorusWingIntel intel = new HorusWingIntel(fleet);
        Global.getSector().getIntelManager().addIntel(intel, false, text);
    }

    // Unregister an old save's EveryFrameScript while leaving the Intel entry visible.
    @Override public boolean isDone() { return true; }

    String latest() {
        return log.isEmpty() ? "Muratani Avi has set out for the Orion Sector." : log.get(0);
    }

    @Override public String getName() { return "HorusWing"; }

    @Override public String getIcon() {
        return Global.getSettings().getSpriteName("characters", "chief_navigator_muratani_avi");
    }

    @Override public Set<String> getIntelTags(SectorMapAPI map) {
        Set<String> tags = super.getIntelTags(map);
        tags.add(Tags.INTEL_EXPLORATION);
        return tags;
    }

    @Override public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
        info.addPara(getName(), getTitleColor(mode), 0f);
        info.addPara(latest(), 3f);
    }

    @Override public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        info.addPara("Muratani Avi commands an independent survey fleet in the Orion Sector.", 0f);
        for (var ship : fleet.getFleetData().getMembersListCopy()) {
            info.addPara("%s", 4f, Misc.getHighlightColor(), ship.getShipName());
        }
        for (String report : log) info.addPara(report, 10f);
    }
}
