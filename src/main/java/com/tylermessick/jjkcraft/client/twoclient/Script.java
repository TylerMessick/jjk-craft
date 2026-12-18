package com.tylermessick.jjkcraft.client.twoclient;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

/**
 * A scenario's steps, each at a tick counted from the scenario's start on the server's game clock. Steps at the same
 * tick run in the order they were added. {@link #end} is the scenario's length; the next scenario starts after it.
 */
public final class Script {
    record Step(int tick, int order, Runnable action) {}

    private final String scenario;
    final List<Step> steps = new ArrayList<>();
    int length = 200;

    Script(String scenario) {
        this.scenario = scenario;
    }

    /** Runs {@code r} on this client at {@code tick}. */
    public Script at(int tick, Runnable r) {
        steps.add(new Step(tick, steps.size(), r));
        return this;
    }

    /** At {@code tick}, logs "SYNC scenario.key=value" (both clients must log the same value). */
    public Script sync(int tick, String key, Supplier<?> value) {
        return at(tick, () -> TwoClient.sync(scenario + "." + key, String.valueOf(value.get())));
    }

    /** Declares the value a SYNC key must have (check.py fails if both clients agree on something else). */
    public Script expect(String key, Object value) {
        return at(0, () -> TwoClient.expect(scenario + "." + key, String.valueOf(value)));
    }

    /** The scenario's length in ticks (default 200). */
    public Script end(int tick) {
        length = tick;
        return this;
    }

    public String scenario() {
        return scenario;
    }

    List<Step> sorted() {
        List<Step> out = new ArrayList<>(steps);
        out.sort(Comparator.comparingInt(Step::tick).thenComparingInt(Step::order));
        return out;
    }
}
