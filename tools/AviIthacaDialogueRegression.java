package chiefnavigator.quest;

import chiefnavigator.campaign.DevouredRingEntityPlugin;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.econ.CommoditySpecAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.campaign.rules.Memory;
import java.awt.Color;
import java.util.Objects;
import static chiefnavigator.quest.MenelausFlowRegression.mock;

/** Click through the actual Ithaca contact plugin and native Starsector rules. */
public final class AviIthacaDialogueRegression {
    private static final String AVI = "chief_navigator_muratani_";
    private static final String LEAVE = "chief_navigator_kleon_menelaus_leave";
    private static final String SERVICES = "chief_navigator_kleon_station_services";

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static String transcript(IthacaPrototypeRewardRegression.Fixture f) {
        return String.join("\n", f.base.history);
    }

    private static void choose(IthacaPrototypeRewardRegression.Fixture f, String option) {
        f.choose(AVI + option);
        while (f.base.options.size() == 1) {
            String only = f.base.options.keySet().iterator().next();
            if (!only.startsWith("chief_navigator_auto_page_")) break;
            f.choose(only);
        }
    }

    private static void avi(boolean scan, boolean overLimit, boolean killed) throws Exception {
        var f = new IthacaPrototypeRewardRegression.Fixture();
        Memory local = new Memory();
        local.set(FobIthacaContacts.AVI_MARKER, true);
        local.set("$chief_navigator_ithaca_contact_resident", true);
        PersonAPI avi = mock(PersonAPI.class, (name, args) -> switch (name) {
            case "getMemoryWithoutUpdate" -> local;
            case "getId" -> FobIthacaContacts.AVI_PERSON_ID;
            default -> null;
        });
        f.base.global.set(HegemonyExpeditionQuest.DONE, true);
        f.base.global.set(AviColonyQuest.CAPTURED, true);
        f.base.global.set(HegemonyExpeditionQuest.VOSS_KILLED, killed);
        f.base.global.set("$chief_navigator_original_expedition_broken_v1", true);
        f.base.global.set("$chief_navigator_original_expedition_over_limit", overLimit);
        if (scan) f.base.global.set(DevouredRingEntityPlugin.PATH_INFORMATION_GAINED, true);
        f.open(avi);
        check(transcript(f).contains("A smile lights up her face."),
                "Old Troy penalties must not change Avi's greeting");
        check(!transcript(f).contains("Again?") && f.base.options.size() == 4, "First greeting and menu");
        f.base.history.clear();
        f.base.global.set(AviColonyQuest.GREETINGS, 1 << 3);
        f.open(avi);
        Global.setSettings(mock(SettingsAPI.class, (name, args) -> switch (name) {
            case "getColor" -> Color.WHITE;
            case "getCommoditySpec" -> mock(CommoditySpecAPI.class, (m,a) -> m.equals("getName") ? args[0] : null);
            default -> null;
        }));
        check(transcript(f).replaceAll("\\s+", " ").contains(
                "\"Hey, Captain. Settle something for us, will you?\" Avi turns her dataslate around. "
                + "You catch the glimpse of a familiar blue spark zip back into a nearby console. "
                + "\"Actually, never mind. He's right. Damn it.\"") && f.base.options.size() == 4,
                "The entire blue spark exchange must play as one greeting and open the menu");
        for (String id : new String[]{"next", "next_2", "menu", "recruit"}) {
            choose(f, id);
            if (!id.equals("menu")) {
                check(f.base.options.containsKey(AVI+"expedition") == scan, "Ring gate on " + id);
                String tip = f.base.tooltips.get(AVI+"expedition");
                check(scan ? f.base.disabledOptions.contains(AVI+"expedition") && tip != null
                        && tip.contains("Eagle (Silent)") && tip.contains("0 / 1,000") && !tip.contains("50 DP")
                        : tip == null, "Missing cargo must disable the invitation after the scan on " + id);
            }
        }
        choose(f, "recruit_offer");
        check(transcript(f).contains("You beat us, Captain."), "Recruitment independent of Troy DP");
        f.base.options.clear();
        f.open(avi);
        choose(f, "voss");
        check(transcript(f).contains(killed ? "Now that he's croaked?" : "The Admiral?"), "Wrong Voss reply");
    }

    private static void kleon() throws Exception {
        var f = new IthacaPrototypeRewardRegression.Fixture();
        f.base.aias.getMemoryWithoutUpdate().set("$chief_navigator_ithaca_contact_resident", true);
        f.open();
        check(!f.base.options.containsKey(LEAVE) && !f.base.options.containsKey(SERVICES), "Premature leave topic");
        f.base.global.set(AviColonyQuest.EXPEDITION_SENT, true);
        f.open();
        check(Objects.equals(f.base.options.get(LEAVE), "\"Where's Menelaus?\""), "Missing leave topic");
        f.choose(LEAVE);
        check(transcript(f).contains("The Spartan commodore betrays nothing.")
                && transcript(f).contains("\"On leave.\"") && !transcript(f).contains("rare smirk"),
                "First reply must end on leave");
        check(Objects.equals(f.base.options.get(LEAVE+"_2"), "\"Then... who's commanding the station?\""),
                "Missing follow-up");
        f.choose(LEAVE+"_2");
        String lines = transcript(f).replaceAll("\\s+", " ");
        check(lines.contains("\"I am.\" Aias Kleon permits himself a rare smirk. \"Until the Strategos returns.\""),
                "Wrong command reply: " + lines);
        f.choose("chief_navigator_kleon_menelaus_return");
        check(!f.base.options.containsKey(LEAVE) && f.base.options.containsKey("chief_navigator_ithaca_directory_back"),
                "Continue must restore Kleon's menu and retire the question");
        f.open();
        check(!f.base.options.containsKey(LEAVE), "Question already answered");
        f.choose(SERVICES);
        check(f.base.options.containsKey("chief_navigator_fob_ithaca_repair"), "Repair access after departure");
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("log4j.defaultInitOverride", "true");
        IthacaPrototypeRewardRegression.initializeNativeRules();
        kleon();
        for (boolean scan : new boolean[]{false,true}) {
            for (boolean oldPenalty : new boolean[]{false,true}) {
                avi(scan, oldPenalty, false);
                avi(scan, oldPenalty, true);
            }
        }
        System.out.println("PASS: Kleon's two replies and services, Avi's menu, three Ring gates, Voss and recruitment");
    }
}
