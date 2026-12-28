package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import java.util.Random;

/** The console override is independent of the boarding decision and normal cooldowns. */
public final class CalvaryChildren {
    private static final String PREFIX = "$chief_navigator_calvary_children_";
    static final String ABOARD = PREFIX + "aboard";
    private static final String RAINBOW = PREFIX + "rainbow";
    static final String GATE = PREFIX + "gate_month";
    static final String JUMP = PREFIX + "jump_month";
    static final String PURCHASE = PREFIX + "purchase_month";
    private static final String SUPPLY_ROLL = PREFIX + "supply_roll_month";
    private static final String SUPPLY_CYCLE = PREFIX + "supply_cycle";

    private CalvaryChildren() {}

    public static boolean board(SectorEntityToken sleeper) {
        if (!CalvaryOmega.wake(sleeper)) return false;
        var memory = Global.getSector().getMemoryWithoutUpdate();
        memory.set(ABOARD, true);
        // The first full month starts at the next calendar rollover.
        memory.set(SUPPLY_ROLL, month());
        return true;
    }

    static boolean aboard() {
        return Global.getSector() != null && Global.getSector().getMemoryWithoutUpdate().getBoolean(ABOARD);
    }

    static boolean rainbow() {
        return Global.getSector() != null && Global.getSector().getMemoryWithoutUpdate().getBoolean(RAINBOW);
    }

    static boolean effectsActive() {
        return aboard() || rainbow();
    }

    public static boolean setRainbow(boolean enabled) {
        var sector = Global.getSector();
        if (sector == null || sector.getPlayerFleet() == null) return false;
        var memory = sector.getMemoryWithoutUpdate();
        if (enabled) {
            memory.set(RAINBOW, true);
            ensureRainbowUpkeep();
        } else {
            memory.unset(RAINBOW);
        }
        return true;
    }

    static void ensureRainbowUpkeep() {
        if (!rainbow()) return;
        var fleet = Global.getSector().getPlayerFleet();
        // Reuse a naturally won month so turning the override off preserves its original end date.
        if (fleet != null && !fleet.hasScriptOfClass(SupplyMonth.class)) {
            fleet.addScript(new SupplyMonth(-1));
        }
    }

    private static int month() {
        var clock = Global.getSector().getClock();
        return 12 * clock.getCycle() + clock.getMonth();
    }

    private static boolean stamped(MemoryAPI memory, String key, int period) {
        return memory.contains(key) && memory.getInt(key) == period;
    }

    /** Independent cooldowns. An unsuccessful roll leaves the next paid transaction eligible. */
    private static boolean free(String key, float paid, Random rng) {
        if (!(paid > 0f) || !Float.isFinite(paid)) return false;
        if (rainbow()) return true;
        if (!aboard()) return false;
        var memory = Global.getSector().getMemoryWithoutUpdate();
        int now = month();
        if (stamped(memory, key, now) || rng.nextInt(100) >= 5) return false;
        memory.set(key, now);
        return true;
    }

    static void fuel(CampaignFleetAPI fleet, String key, float cost, Random rng) {
        if (fleet != null && fleet == Global.getSector().getPlayerFleet() && free(key, cost, rng)) {
            fleet.getCargo().addFuel(cost);
        }
    }

    static void purchase(float netCredits, Random rng) {
        var fleet = Global.getSector().getPlayerFleet();
        if (fleet != null && free(PURCHASE, -netCredits, rng)) {
            fleet.getCargo().getCredits().add(-netCredits);
        }
    }

    static void monthStarted(Random rng) {
        if (rainbow() || !aboard()) return;
        var sector = Global.getSector();
        var fleet = sector.getPlayerFleet();
        var memory = sector.getMemoryWithoutUpdate();
        int now = month();
        if (fleet == null || stamped(memory, SUPPLY_ROLL, now)) return;
        memory.set(SUPPLY_ROLL, now);
        int cycle = sector.getClock().getCycle();
        if (stamped(memory, SUPPLY_CYCLE, cycle) || rng.nextInt(100) != 0) return;
        memory.set(SUPPLY_CYCLE, cycle);
        fleet.addScript(new SupplyMonth(now));
    }

    /**
     * Fleet scripts run just before LogisticsModule, sector scripts just after it.
     * Cover only this frame's native upkeep (including repairs and overcapacity).
     * Never pin the cargo total, which would undo trading, salvage or mission costs.
     */
    static final class SupplyMonth implements EveryFrameScript {
        private final int activeMonth;
        private transient Settlement settlement;

        SupplyMonth(int activeMonth) { this.activeMonth = activeMonth; }

        @Override public boolean runWhilePaused() { return false; }
        @Override public boolean isDone() { return !rainbow() && (!aboard() || month() != activeMonth); }

        @Override public void advance(float amount) {
            var sector = Global.getSector();
            var fleet = sector.getPlayerFleet();
            if (fleet == null || fleet.isAIMode() || amount <= 0f || isDone()) return;
            if (settlement == null) {
                settlement = new Settlement();
                sector.addTransientScript(settlement);
            }
            var cargo = fleet.getCargo();
            float days = sector.getClock().convertToDays(amount);
            // An empty hold would halt repairs and cause CR loss even with zero upkeep.
            float reserve = cargo.getSupplies() > 0f ? 0f : 1f;
            if (reserve > 0f) cargo.addSupplies(reserve);
            float cost = Math.min(cargo.getSupplies(), fleet.getLogistics().getTotalSuppliesPerDay() * days);
            settlement.cargo = cargo;
            settlement.cost = cost;
            settlement.reserve = reserve;
        }

        private final class Settlement implements EveryFrameScript {
            private CargoAPI cargo;
            private float cost;
            private float reserve;

            @Override public boolean runWhilePaused() { return false; }
            @Override public boolean isDone() { return cargo == null && SupplyMonth.this.isDone(); }

            @Override public void advance(float amount) {
                if (cargo == null) return;
                if (cost > 0f) cargo.addSupplies(cost);
                if (reserve > 0f) cargo.removeSupplies(reserve);
                cargo = null;
            }
        }
    }
}
