package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCustomDialogDelegate;
import com.fs.starfarer.api.campaign.CustomDialogDelegate.CustomDialogCallback;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import java.awt.Color;

/** Use the available screen area, allowing for the dialog frame and dismissal row. */
public final class OrionKnotMapDialog {
    static final String MAXIMA_NAME = "Sinni's Orion Knot Maxima Map";
    static final Color MAXIMA_TEXT = new Color(255, 145, 145);
    private static final Color MAXIMA_BACKGROUND = new Color(103, 22, 29);

    private OrionKnotMapDialog() { }

    static boolean isSuperiorUnlocked() {
        var sector = Global.getSector();
        var memory = sector == null ? null : sector.getMemoryWithoutUpdate();
        return memory != null && memory.getBoolean(MenelausTrial.FINAL_DEBRIEF_COMPLETE);
    }

    static void addIntelButton(TooltipMakerAPI info, String id, float width) {
        if (isSuperiorUnlocked()) {
            info.addButton(MAXIMA_NAME, id, MAXIMA_TEXT, MAXIMA_BACKGROUND, width, 20f, 10f);
        } else {
            info.addButton("Open Sinni's Orion Knot map", id, width, 20f, 10f);
        }
    }

    public static void show(InteractionDialogAPI dialog) {
        if (dialog == null) return;
        float width = Global.getSettings().getScreenWidth() - 84f;
        float height = Global.getSettings().getScreenHeight() - 146f;
        dialog.showCustomDialog(width, height,
                new MapDelegate(dialog, width, height));
    }

    private static final class MapDelegate extends BaseCustomDialogDelegate {
        private final InteractionDialogAPI dialog;
        private final OrionKnotChartPanelPlugin plugin;

        private MapDelegate(InteractionDialogAPI dialog,
                float width, float height) {
            this.dialog = dialog;
            this.plugin = new OrionKnotChartPanelPlugin(width, height);
        }

        @Override
        public void createCustomDialog(CustomPanelAPI panel,
                CustomDialogCallback callback) {
            plugin.init(panel);
        }

        @Override
        public String getConfirmText() {
            return "Close chart.";
        }

        @Override
        public boolean hasCancelButton() {
            return false;
        }

        @Override
        public void customDialogConfirm() {
            plugin.closeAdvisory();
            dialog.dismiss();
        }

        @Override
        public void customDialogCancel() {
            plugin.closeAdvisory();
            dialog.dismissAsCancel();
        }

        @Override
        public OrionKnotChartPanelPlugin getCustomPanelPlugin() {
            return plugin;
        }
    }
}
