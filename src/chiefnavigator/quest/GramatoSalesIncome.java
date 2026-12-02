package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.econ.MonthlyReport;
import com.fs.starfarer.api.campaign.econ.MonthlyReport.FDNode;
import com.fs.starfarer.api.campaign.listeners.EconomyTickListener;
import com.fs.starfarer.api.campaign.listeners.ListenerManagerAPI;
import com.fs.starfarer.api.impl.campaign.shared.SharedData;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI.TooltipCreator;
import com.fs.starfarer.api.util.Misc;

/**
 * Monthly Gramato Sales income, shown in the monthly report under the fleet
 * node, following vanilla's Galatian Academy stipend pattern. The listener is
 * saved with the campaign, so it is registered once and guarded by a sector
 * memory flag.
 */
public final class GramatoSalesIncome implements EconomyTickListener, TooltipCreator {
    static final int MONTHLY_INCOME = 500;
    static final String REGISTERED_FLAG = "$chief_navigator_gramato_sales_registered_v1";
    static final String NODE_ID = "chief_navigator_gramato_sales";
    static final String NODE_NAME = "Gramato Sales";

    private GramatoSalesIncome() { }

    /** Registers the listener once, after the Main Sequence vignette completes. */
    static void ensureRegistered() {
        if (Global.getSector() == null) return;
        if (Global.getSector().getMemoryWithoutUpdate().getBoolean(REGISTERED_FLAG)) return;
        ListenerManagerAPI listeners = Global.getSector().getListenerManager();
        if (listeners == null) return;
        listeners.addListener(new GramatoSalesIncome());
        Global.getSector().getMemoryWithoutUpdate().set(REGISTERED_FLAG, true);
    }

    @Override
    public void reportEconomyTick(int iterIndex) {
        int lastIterInMonth = (int) Global.getSettings().getFloat("economyIterPerMonth") - 1;
        if (iterIndex != lastIterInMonth) return;

        MonthlyReport report = SharedData.getData().getCurrentReport();
        FDNode fleetNode = report.getNode(MonthlyReport.FLEET);
        FDNode salesNode = report.getNode(fleetNode, NODE_ID);
        salesNode.income = MONTHLY_INCOME;
        salesNode.name = NODE_NAME;
        salesNode.icon = Global.getSettings().getSpriteName("income_report", "generic_income");
        salesNode.tooltipCreator = this;
    }

    @Override
    public void reportEconomyMonthEnd() {
    }

    @Override
    public void createTooltip(TooltipMakerAPI tooltip, boolean expanded, Object tooltipParam) {
        tooltip.addPara("Sinni's gramato harvest, sold each month through the ship's stores: %s credits.",
                0f, Misc.getHighlightColor(), Misc.getDGSCredits(MONTHLY_INCOME));
    }

    @Override
    public float getTooltipWidth(Object tooltipParam) {
        return 450;
    }

    @Override
    public boolean isTooltipExpandable(Object tooltipParam) {
        return false;
    }
}
