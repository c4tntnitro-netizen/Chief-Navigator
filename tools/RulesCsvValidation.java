import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** External build check against the installed game's actual CSV parser. */
public final class RulesCsvValidation {
    /** The obfuscated loader name differs between game builds (RC7: void.o00000, RC8: G.o00000, RC10: void.super). */
    static java.lang.reflect.Method nativeCsvParser() throws Exception {
        for (String name : new String[] {"com.fs.starfarer.loading.G", "com.fs.starfarer.loading.void"}) {
            for (String method : new String[] {"o00000", "super"}) {
                try {
                    java.lang.reflect.Method parser = Class.forName(name).getMethod(method, String.class);
                    if (java.lang.reflect.Modifier.isStatic(parser.getModifiers())
                            && parser.getReturnType() == JSONArray.class) return parser;
                } catch (ClassNotFoundException | NoSuchMethodException ignored) {
                    // Try the next known build's name.
                }
            }
        }
        throw new ClassNotFoundException("Installed Starsector CSV loader not found (tried loading.G/void, o00000/super)");
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Expected rules.csv path");
        String source = Files.readString(Path.of(args[0]), StandardCharsets.UTF_8);
        JSONArray rows;
        try {
            // This installed loader appears in the startup crash stack. Keep
            // engine internals confined to this external verification tool.
            rows = (JSONArray) nativeCsvParser().invoke(null, source);
        } catch (InvocationTargetException ex) {
            throw new IllegalStateException("Starsector rejected " + args[0], ex.getCause());
        }
        if (rows == null || rows.length() == 0) throw new AssertionError("No dialogue rules");
        Set<String> ids = new HashSet<>();
        for (int index = 0; index < rows.length(); index++) {
            JSONObject row = rows.getJSONObject(index);
            String id = row.optString("id").trim();
            if (id.isEmpty() || !ids.add(id)) {
                throw new AssertionError("Missing or duplicate rule id at row " + index + ": " + id);
            }
            if (!row.has("trigger") || !row.has("text") || !row.has("options")) {
                throw new AssertionError("Incomplete native CSV row: " + id);
            }
        }
        System.out.println("PASS: installed Starsector CSV loader accepted " + rows.length()
                + " complete, unique dialogue rules.");
    }
}
