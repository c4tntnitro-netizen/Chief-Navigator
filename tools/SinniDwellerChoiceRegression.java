import com.fs.starfarer.api.*;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.rules.*;
import com.fs.starfarer.api.impl.campaign.rulecmd.FireAll;
import com.fs.starfarer.api.impl.campaign.rulecmd.FireBest;
import com.fs.starfarer.campaign.rules.ooOO;
import java.awt.Color;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import org.json.*;

/** Actual authored CSV predicates and native rule dispatch; campaign/UI are API fixtures. */
public final class SinniDwellerChoiceRegression {
    interface Call { Object invoke(String name, Object[] args); }
    static <T> T mock(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, m, a) -> {
            if (m.getName().equals("hashCode")) return System.identityHashCode(p);
            if (m.getName().equals("equals")) return p == a[0];
            Object result = call.invoke(m.getName(), a);
            if (result != null) return result;
            if (m.getReturnType() == boolean.class) return false;
            if (m.getReturnType() == int.class) return 0;
            if (m.getReturnType() == float.class) return 0f;
            if (m.getReturnType() == long.class) return 0L;
            return null;
        }));
    }
    static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    // The native expression class has a Java keyword for a name in RC10.
    @SuppressWarnings("unchecked")
    static void addExpressions(ooOO rule, String getter, String source) throws ReflectiveOperationException {
        Method method = ooOO.class.getMethod(getter);
        var type = (ParameterizedType) method.getGenericReturnType();
        var constructor = ((Class<?>) type.getActualTypeArguments()[0]).getConstructor(String.class);
        var expressions = (List<ExpressionAPI>) method.invoke(rule);
        for (String line : source.split("\\R")) {
            if (!line.isBlank()) expressions.add((ExpressionAPI) constructor.newInstance(line));
        }
    }
    static boolean matches(ooOO rule, InteractionDialogAPI dialog, Map<String, MemoryAPI> scope) {
        try {
            for (Object condition : (List<?>) ooOO.class.getMethod("getConditions").invoke(rule)) {
                Method test = condition.getClass().getMethod("isTrueFor", String.class, InteractionDialogAPI.class, Map.class);
                if (!(boolean) test.invoke(condition, rule.getId(), dialog, scope)) return false;
            }
            return true;
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(rule.getId(), ex);
        }
    }
    static MemoryAPI memory(Map<String, Object> values) {
        return mock(MemoryAPI.class, (n, a) -> {
            if (n.equals("getBoolean")) return Boolean.TRUE.equals(values.get(a[0]));
            if (n.equals("get")) return values.get(a[0]);
            if (n.equals("set")) values.put((String) a[0], a[1]);
            return null;
        });
    }
    public static void main(String[] args) throws Exception {
        Global.setSettings(mock(SettingsAPI.class, (n, a) -> n.equals("getColor") ? Color.WHITE : null));
        JSONObject config = new JSONObject().put("ruleCommandPackages", new JSONArray()
                .put("com.fs.starfarer.api.impl.campaign.rulecmd"));
        for (Field field : Class.forName("com.fs.starfarer.settings.StarfarerSettings").getDeclaredFields()) {
            if (field.getType() == JSONObject.class && Modifier.isStatic(field.getModifiers())) {
                field.setAccessible(true); field.set(null, config);
            }
        }
        Class<?> store = Class.forName("com.fs.starfarer.loading.scripts.ScriptStore");
        for (Field field : store.getDeclaredFields()) {
            if (field.getType() == org.codehaus.janino.JavaSourceClassLoader.class) {
                field.setAccessible(true); field.set(null, new org.codehaus.janino.JavaSourceClassLoader(
                        SinniDwellerChoiceRegression.class.getClassLoader()));
            }
        }
        @SuppressWarnings("unchecked") Map<String, Class<?>> scripts = (Map<String, Class<?>>) java.util.Arrays.stream(store.getFields()).filter(field -> field.getType() == java.util.Map.class).findFirst().orElseThrow().get(null);
        scripts.put(FireAll.class.getName(), FireAll.class);
        Map<String, Object> local = new HashMap<>(), player = new HashMap<>(), global = new HashMap<>();
        Map<String, MemoryAPI> scope = new HashMap<>(Map.of(MemKeys.LOCAL, memory(local),
                MemKeys.PLAYER, memory(player), MemKeys.GLOBAL, memory(global)));
        Map<String, String> options = new LinkedHashMap<>();
        OptionPanelAPI panel = mock(OptionPanelAPI.class, (n, a) -> {
            if (n.equals("clearOptions")) options.clear();
            if (n.equals("addOption")) {
                check(options.put((String) a[1], (String) a[0]) == null, "Duplicate option " + a[1]);
            }
            return null;
        });
        TextPanelAPI text = mock(TextPanelAPI.class, (n, a) -> null);
        InteractionDialogAPI dialog = mock(InteractionDialogAPI.class, (n, a) -> {
            if (n.equals("getOptionPanel")) return panel;
            if (n.equals("getTextPanel")) return text;
            return null;
        });
        Path csv = Path.of(args.length == 0 ? "data/campaign/rules.csv" : args[0]);
        JSONArray rows = (JSONArray) RulesCsvValidation.nativeCsvParser().invoke(null, Files.readString(csv));
        Set<String> triggers = Set.of("ChiefNavigatorSinniIntro_monsters",
                "ChiefNavigatorSinniIntro_monsterOptions", "ChiefNavigatorSinniIntro_endgame");
        List<ooOO> authored = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            if (!triggers.contains(row.optString("trigger"))) continue;
            ooOO rule = new ooOO(row.getString("id"), row.getString("trigger"), row.optString("conditions"));
            addExpressions(rule, "getConditions", row.optString("conditions"));
            addExpressions(rule, "getScript", row.optString("script"));
            rule.getText().add(row.optString("text"));
            for (String line : row.optString("options").split("\\R")) {
                if (line.isBlank()) continue;
                String[] parts = line.split(":", 3);
                Option option = new Option(); option.order = Float.parseFloat(parts[0]); option.id = parts[1]; option.text = parts[2];
                rule.getOptions().add(option);
            }
            authored.add(rule);
        }
        RulesAPI rules = mock(RulesAPI.class, (n, a) -> {
            if (n.equals("performTokenReplacement")) return a[1];
            if (n.equals("getBestMatching") || n.equals("getAllMatching")) {
                List<RuleAPI> matches = new ArrayList<>();
                for (ooOO rule : authored) if (rule.getTrigger().equals(a[1]) && matches(rule, dialog, scope)) matches.add(rule);
                return n.equals("getAllMatching") ? matches : matches.isEmpty() ? null : matches.get(0);
            }
            return null;
        });
        Global.setSector(mock(SectorAPI.class, (n, a) -> n.equals("getRules") ? rules : null));
        Boolean[] states = {null, false, true};
        String wisdom = "chief_navigator_sinni_endgame";
        for (Boolean dweller : states) for (Boolean mk1 : states) {
            player.clear();
            global.clear();
            local.clear();
            if (dweller != null) player.put("$encounteredDweller", dweller);
            if (mk1 != null) global.put("$foundOneslaught", mk1);
            local.put("$encounteredDweller", true);
            global.put("$encounteredDweller", true);
            local.put("$foundOneslaught", true);
            player.put("$foundOneslaught", true);
            player.put("$encounteredThreat", true);
            options.clear();
            check(FireBest.fire(null, dialog, scope, "ChiefNavigatorSinniIntro_monsters"), "Show Sinni's question");
            List<String> expected = new ArrayList<>();
            if (Boolean.TRUE.equals(dweller)) expected.add("chief_navigator_sinni_dwellers");
            if (Boolean.TRUE.equals(mk1)) expected.add("chief_navigator_sinni_threat");
            expected.add(wisdom);
            check(expected.equals(new ArrayList<>(options.keySet())),
                    "Dweller=" + dweller + ", Mk.I=" + mk1 + ": " + options);
            check("\"Spacer's Wisdom. Everyone knows that.\"".equals(options.get(wisdom)), "Spacer reply wording");
        }
        check(FireBest.fire(null, dialog, scope, "ChiefNavigatorSinniIntro_endgame")
                && options.keySet().equals(Set.of("chief_navigator_sinni_still_going")), "Spacer reply continues the scene");
        System.out.println("PASS: independent Dweller and Mk.I replies in all nine flag states, with the spacer reply always available.");
    }
}
