import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.VisualPanelAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.PositionAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import data.campaign.rulecmd.ChiefNavigatorSinniIllustrationCMD;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Sinni's stellar vignette illustrations show the whole picture with two
 * credit lines beneath it, like the nebula painting.
 */
public final class SinniIllustrationCreditRegression {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler h) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, h);
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == float.class) return 0f;
        if (type == double.class) return 0d;
        if (type == long.class) return 0L;
        if (type == void.class) return null;
        return 0;
    }

    /** Everything one execute() call drew. */
    static final class Drawn {
        float panelW, panelH;
        boolean visualShown, secondHidden, thirdHidden;
        final List<float[]> elements = new ArrayList<>();   // w, h, x, y
        final List<String> images = new ArrayList<>();
        final List<String> paras = new ArrayList<>();
        boolean smallInsignia;
    }

    static Drawn run(Map<String, String> registry, Map<String, int[]> sizes, String... params) {
        Drawn d = new Drawn();
        Global.setSettings(proxy(SettingsAPI.class, (p, m, a) -> {
            switch (m.getName()) {
                case "getSpriteName": return registry.get((String) a[1]);
                case "getSprite": {
                    int[] s = sizes.get((String) a[0]);
                    return proxy(SpriteAPI.class, (sp, sm, sa) ->
                            sm.getName().equals("getWidth") ? (float) s[0]
                            : sm.getName().equals("getHeight") ? (float) s[1]
                            : defaultValue(sm.getReturnType()));
                }
                case "getColor": return Color.GRAY;
                default: return defaultValue(m.getReturnType());
            }
        }));
        CustomPanelAPI panel = proxy(CustomPanelAPI.class, (p, m, a) -> {
            if (m.getName().equals("createUIElement")) {
                float[] element = {(Float) a[0], (Float) a[1], Float.NaN, Float.NaN};
                d.elements.add(element);
                return proxy(TooltipMakerAPI.class, (tp, tm, ta) -> {
                    if (tm.getName().equals("addImage")) d.images.add((String) ta[0]);
                    if (tm.getName().equals("addPara")) d.paras.add((String) ta[0]);
                    if (tm.getName().equals("setParaSmallInsignia")) d.smallInsignia = true;
                    return defaultValue(tm.getReturnType());
                });
            }
            if (m.getName().equals("addUIElement")) {
                float[] element = d.elements.get(d.elements.size() - 1);
                return proxy(PositionAPI.class, (pp, pm, pa) -> {
                    if (pm.getName().equals("inTL")) {
                        element[2] = (Float) pa[0];
                        element[3] = (Float) pa[1];
                    }
                    return pp;
                });
            }
            return defaultValue(m.getReturnType());
        });
        VisualPanelAPI visual = proxy(VisualPanelAPI.class, (p, m, a) -> {
            switch (m.getName()) {
                case "showCustomPanel":
                    d.panelW = (Float) a[0];
                    d.panelH = (Float) a[1];
                    return panel;
                case "hideSecondPerson": d.secondHidden = true; return null;
                case "hideThirdPerson": d.thirdHidden = true; return null;
                default: return defaultValue(m.getReturnType());
            }
        });
        InteractionDialogAPI dialog = proxy(InteractionDialogAPI.class, (p, m, a) -> {
            if (m.getName().equals("getVisualPanel")) return visual;
            if (m.getName().equals("showVisualPanel")) { d.visualShown = true; return null; }
            return defaultValue(m.getReturnType());
        });
        List<Misc.Token> tokens = new ArrayList<>();
        for (String s : params) tokens.add(new Misc.Token(s, Misc.TokenType.LITERAL));
        boolean ok = new ChiefNavigatorSinniIllustrationCMD().execute(
                "test", dialog, tokens, new HashMap<>());
        return ok ? d : null;
    }

    private static List<String> rulesRow(String csv, String id) {
        int start = csv.indexOf("\n" + id + ",");
        check(start >= 0, "Missing rule " + id);
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = start + 1; i < csv.length(); i++) {
            char c = csv.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < csv.length() && csv.charAt(i + 1) == '"') { cell.append(c); i++; }
                else quoted = !quoted;
            } else if (!quoted && c == ',') { row.add(cell.toString()); cell.setLength(0); }
            else if (!quoted && (c == '\n' || c == '\r')) { row.add(cell.toString()); return row; }
            else cell.append(c);
        }
        row.add(cell.toString());
        return row;
    }

    public static void main(String[] args) throws Exception {
        String settings = Files.readString(Path.of("data/config/settings.json"), StandardCharsets.UTF_8);
        String rules = Files.readString(Path.of("data/campaign/rules.csv"), StandardCharsets.UTF_8);
        String[][] pages = {
            {"chiefNavigatorSinniVignetteBlackHoleBridge", "chief_navigator_sinni_black_hole"},
            {"chiefNavigatorSinniVignetteNeutronStarBrace", "chief_navigator_sinni_neutron_star"},
            {"chiefNavigatorSinniVignetteWhiteDwarf", "chief_navigator_sinni_white_dwarf"},
            {"chiefNavigatorSinniVignetteWhiteDwarfReminded", "chief_navigator_sinni_white_dwarf"},
            {"chiefNavigatorSinniVignetteMainSequence", "chief_navigator_sinni_main_sequence"},
            {"chiefNavigatorSinniVignetteMainHomeworldEnd", "chief_navigator_sinni_main_sequence"},
            {"chiefNavigatorSinniVignetteGiantImageRed", "chief_navigator_sinni_red_supergiant"},
            {"chiefNavigatorSinniVignetteGiantImageBlue", "chief_navigator_sinni_blue_supergiant"},
            {"chiefNavigatorSinniVignetteTrinaryRelativity", "chief_navigator_sinni_trinary"},
        };
        Map<String, String> registry = new HashMap<>();
        Map<String, int[]> sizes = new HashMap<>();
        for (String[] page : pages) {
            String extension = page[1].equals("chief_navigator_sinni_main_sequence") ? ".jpg" : ".png";
            String path = "graphics/illustrations/" + page[1] + extension;
            check(settings.contains("\"" + page[1] + "\": \"" + path + "\""),
                    "settings.json must register " + page[1]);
            BufferedImage image = ImageIO.read(new File(path));
            check(image != null, "Illustration must be a readable image: " + path);
            registry.put(page[1], path);
            sizes.put(path, new int[] {image.getWidth(), image.getHeight()});
        }

        for (String[] page : pages) {
            List<String> row = rulesRow(rules, page[0]);
            // The picture command comes first; a page may go on to print or fire more rules.
            check(!row.get(3).contains("ChiefNavigatorPeopleCMD"), "One picture command per page: " + page[0]);
            String script = row.get(3).split("\\R")[0];
            String prefix = "ChiefNavigatorSinniIllustrationCMD " + page[1] + " \"";
            check(script.startsWith(prefix), "Wrong presentation command on " + page[0] + ": " + script);
            // Two quoted credit lines follow the illustration id.
            String rest = script.substring(prefix.length() - 1);
            String[] parts = rest.split("\" \"");
            check(parts.length == 2 && rest.startsWith("\"") && rest.endsWith("\""),
                    "Exactly two quoted credit lines on " + page[0] + ": " + rest);
            String line1 = parts[0].substring(1);
            String line2 = parts[1].substring(0, parts[1].length() - 1);

            Drawn d = run(registry, sizes, page[1], line1, line2);
            check(d != null, "Command must succeed for " + page[0]);
            check(d.visualShown && d.secondHidden && d.thirdHidden, "Visual panel reset like the nebula");
            check(d.panelW == 480f && d.panelH == 348f, "Nebula panel size 480x348");
            check(d.images.equals(List.of(registry.get(page[1]))), "Draws exactly its own picture");
            float[] img = d.elements.get(0);
            int[] s = sizes.get(registry.get(page[1]));
            check(img[0] <= 480.01f && img[1] <= 300.01f, "Picture fits 480x300: " + page[1]);
            check(Math.abs(img[0] / img[1] - (float) s[0] / s[1]) < 0.01f, "Picture is not stretched: " + page[1]);
            check(Math.abs(img[0] - 480f) < 0.01f || Math.abs(img[1] - 300f) < 0.01f, "Picture fills one dimension");
            check(Math.abs(img[2] - (480f - img[0]) / 2f) < 0.01f && Math.abs(img[3] - (300f - img[1]) / 2f) < 0.01f,
                    "Picture is centered: " + page[1]);
            float[] credit = d.elements.get(1);
            check(credit[0] == 480f && credit[2] == 0f && credit[3] == 306f, "Credit sits directly below the picture");
            check(d.smallInsignia && d.paras.equals(List.of(line1, line2)), "Both credit lines printed in order");
            System.out.println(page[1] + ": picture " + Math.round(img[0]) + "x" + Math.round(img[1])
                    + " | " + line1 + " / " + line2);
        }
        check(run(registry, sizes, pages[0][1], "only one line") == null, "Wrong parameter count draws nothing");
        System.out.println("Sinni illustration credits passed: registered images, unstretched centered pictures, two-line credits below.");
    }
}
