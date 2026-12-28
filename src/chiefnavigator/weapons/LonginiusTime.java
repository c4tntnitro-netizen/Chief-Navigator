package chiefnavigator.weapons;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.MutableStat;
import com.fs.starfarer.api.combat.ShipAPI;
import java.util.IdentityHashMap;
import java.util.Map;

/** Overlapping charges and cuts share the strongest slow. Each shooter cancels it once. */
public final class LonginiusTime {
    private static final String KEY = LonginiusShard.ID + "_slow";
    private static final float MIN_SPEED = 0.2f;
    private final Map<Object, Pulse> pulses = new IdentityHashMap<>();

    private static final class Pulse {
        final ShipAPI source;
        float speed;

        Pulse(ShipAPI source) { this.source = source; }
    }

    public static void playSlowdownSound() {
        Global.getSoundPlayer().playUISound("chief_navigator_omega_time_freeze", 1f, 0.5f);
    }

    /** Returns true on the first frame of this owner's slowdown. */
    static boolean update(CombatEngineAPI engine, Object owner, ShipAPI source, float strength) {
        var active = (LonginiusTime) engine.getCustomData().computeIfAbsent(KEY, k -> new LonginiusTime());
        Pulse pulse = active.pulses.get(owner);
        boolean started = pulse == null;
        if (started) {
            pulse = new Pulse(source);
            active.pulses.put(owner, pulse);
        }
        float t = Math.max(0f, Math.min(1f, strength));
        pulse.speed = MIN_SPEED + (1f - MIN_SPEED) * (1f - t * t * (3f - 2f * t));
        active.apply(engine);
        return started;
    }

    static void remove(CombatEngineAPI engine, Object owner) {
        var active = (LonginiusTime) engine.getCustomData().get(KEY);
        if (active == null) return;
        Pulse pulse = active.pulses.remove(owner);
        if (pulse == null) return;
        pulse.source.getMutableStats().getTimeMult().unmodifyMult(KEY);
        if (active.pulses.isEmpty()) {
            engine.getTimeMult().unmodifyMult(KEY);
            engine.getCustomData().remove(KEY, active);
        } else {
            active.apply(engine);
        }
    }

    private void apply(CombatEngineAPI engine) {
        float speed = 1f;
        for (Pulse pulse : pulses.values()) speed = Math.min(speed, pulse.speed);
        engine.getTimeMult().modifyMult(KEY, speed);
        for (Pulse pulse : pulses.values()) {
            pulse.source.getMutableStats().getTimeMult().modifyMult(KEY, 1f / speed);
        }
    }

    /** Independent time-stop systems must only compensate for their own clocks. */
    public static float withoutSword(MutableStat clock) {
        var modifier = clock.getMultStatMod(KEY);
        return modifier == null ? clock.getModifiedValue() : clock.getModifiedValue() / modifier.value;
    }
}
