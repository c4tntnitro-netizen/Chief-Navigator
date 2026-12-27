package chiefnavigator.config;

import lunalib.lunaSettings.LunaSettings;
import lunalib.lunaSettings.LunaSettingsListener;

/** Isolates optional LunaLib symbols from the campaign settings facade. */
final class ChiefNavigatorLunaSettings {
    private ChiefNavigatorLunaSettings() { }

    static Integer getTroyFleetDPLimit() {
        String value = LunaSettings.getString(ChiefNavigatorSettings.MOD_ID,
                ChiefNavigatorSettings.TROY_FLEET_DP_LIMIT);
        if (value == null || value.isBlank()) return null;
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    static Boolean getBoolean(String key) {
        return LunaSettings.getBoolean(ChiefNavigatorSettings.MOD_ID, key);
    }

    static void listenForMusicChanges(Runnable refresh) {
        register(modId -> {
            if (ChiefNavigatorSettings.MOD_ID.equals(modId)) refresh.run();
        });
    }

    static void listenForDescriptionChanges(Runnable refresh) {
        register(modId -> {
            if (ChiefNavigatorSettings.MOD_ID.equals(modId)) refresh.run();
        });
    }

    private static void register(LunaSettingsListener listener) {
        if (!LunaSettings.hasSettingsListenerOfClass(listener.getClass())) {
            LunaSettings.addSettingsListener(listener);
        }
    }
}
