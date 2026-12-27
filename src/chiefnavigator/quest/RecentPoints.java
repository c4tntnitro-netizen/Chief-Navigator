package chiefnavigator.quest;

import com.fs.starfarer.api.impl.campaign.intel.events.BaseEventIntel;
import com.fs.starfarer.api.impl.campaign.intel.events.EventFactor;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import java.util.LinkedHashMap;

/** Both crisis screens keep their last six credits in the event's saved factor list. */
final class RecentPoints {
    private static final int LIMIT = 6;

    static void trim(BaseEventIntel event) {
        var gains = event.getFactors();
        while (gains.size() > LIMIT) event.removeFactor(gains.get(0));
    }

    /** Collapse repeated HEF credits for display only. Preserve the individual awards in the save. */
    static void showGrouped(BaseEventIntel event, TooltipMakerAPI info) {
        var gains = event.getFactors();
        if (gains.isEmpty()) return;
        var totals = new LinkedHashMap<String, Integer>();
        for (int i = gains.size() - 1; i >= Math.max(0, gains.size() - LIMIT); i--) {
            EventFactor gain = gains.get(i);
            totals.merge(gain.getDesc(event), gain.getProgress(event), Integer::sum);
        }
        info.addPara("Recent points", Misc.getHighlightColor(), 16f);
        totals.forEach((label, points) -> info.addPara("+" + points + "   " + label, 5f));
    }

    static void show(BaseEventIntel event, TooltipMakerAPI info) {
        var gains = event.getFactors();
        if (gains.isEmpty()) return;
        info.addPara("Recent points", Misc.getHighlightColor(), 16f);
        for (int i = gains.size() - 1; i >= Math.max(0, gains.size() - LIMIT); i--) {
            EventFactor gain = gains.get(i);
            info.addPara("+" + gain.getProgress(event) + "   " + gain.getDesc(event), 5f);
        }
    }
}
