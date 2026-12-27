import com.fs.starfarer.api.impl.combat.threat.ThreatShipConstructionScript;
import java.util.Arrays;

/** Verify the real fleet manager call made by the installed version of vanilla. */
final class ThreatSpawnCheck {
    private static final boolean HAS_CR = Arrays.stream(ThreatShipConstructionScript.class.getConstructors())
            .anyMatch(c -> c.getParameterCount() == 5 && c.getParameterTypes()[1] == float.class);

    static void verify(Object[] args) {
        if (HAS_CR ? args.length != 7 || !Float.valueOf(-1f).equals(args[5]) || !Boolean.TRUE.equals(args[6])
                   : args.length != 5) {
            throw new AssertionError("Unexpected native spawnShipOrWing arguments " + Arrays.toString(args));
        }
    }
}
