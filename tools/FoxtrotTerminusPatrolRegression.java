package chiefnavigator.quest;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Static contract checks for the Foxtrot Terminus patrol cordon. */
public final class FoxtrotTerminusPatrolRegression {
    private static final Path ROOT = Path.of("").toAbsolutePath();

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void contains(String text, String expected, String message) {
        check(text.contains(expected), message + ": " + expected);
    }

    public static void main(String[] args) throws Exception {
        String source = Files.readString(
                ROOT.resolve("src/chiefnavigator/quest/"
                        + "OdysseyStrandedFleetsScript.java"),
                StandardCharsets.UTF_8);

        String seeded = Files.readString(
                ROOT.resolve("src/chiefnavigator/quest/OrionSeededPatrols.java"),
                StandardCharsets.UTF_8);

        contains(source, "FOXTROT_PATROL_COUNT = 3;",
                "The seeded cordon must keep three patrols");
        contains(source, "OrionSeededPatrols.Kind.FOXTROT, FOXTROT_PATROL_COUNT,",
                "The cordon must be a vanilla seeded fleet manager");
        contains(source, "if (!retireLegacyFoxtrotPatrols(alpha)) return;",
                "Persistent patrols must be retired before the seeded cordon starts");
        contains(source, "memory.contains(OrionSeededPatrols.SEEDED_PATROL_MARKER)) continue;",
                "Retirement must leave seeded patrols alone");
        contains(seeded, "case FOXTROT: OdysseyStrandedFleetsScript.configureSeededFoxtrotPatrol(fleet); break;",
                "Seeded Foxtrot fleets must be configured on spawn");
        contains(source, "memory.set(HEGEMONY_TROY_PATROL_MARKER, true);",
                "Seeded Foxtrot fleets must keep Voss's requisition routing");
        contains(source, "Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_HOSTILE,",
                "Every terminus patrol must be personally hostile");
        contains(source, "Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE,",
                "Every terminus patrol must engage the player");
        contains(source,
                "memory.unset(MemFlags.MEMORY_KEY_NO_REP_IMPACT);",
                "Patrol combat must affect its independent expedition faction");
        contains(source,
                "memory.set(MemFlags.MEMORY_KEY_NO_JUMP, true);",
                "The patrols must remain in Alpha Odyssey");
        contains(source, "\"guarding the route to Waypoint Troy\");",
                "The cordon must hold Foxtrot Terminus");
        int start = source.indexOf("static void configureSeededFoxtrotPatrol(");
        check(start >= 0, "The seeded Foxtrot configuration must exist");
        String body = source.substring(start, source.indexOf("\n    }\n", start));
        check(!body.contains("setAbortDespawn") && !body.contains("setNoAutoDespawn"),
                "Seeded Foxtrot fleets must allow vanilla despawn");

        System.out.println(
                "Foxtrot Terminus patrol regression checks passed.");
    }
}
