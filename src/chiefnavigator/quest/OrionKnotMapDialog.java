package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCustomDialogDelegate;
import com.fs.starfarer.api.campaign.CustomDialogDelegate.CustomDialogCallback;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;

/** Use the available screen area, allowing for the dialog frame and dismissal row. */
public final class OrionKnotMapDialog {
    private OrionKnotMapDialog() { }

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
