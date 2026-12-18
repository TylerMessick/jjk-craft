package com.tylermessick.jjkcraft.client.twoclient;

import java.util.List;

/**
 * Every scenario the two-client harness plays, in order. Add a scenario here (tools/twoclient/README.md); the
 * system property jjkcraft.twoclient.only=name1,name2 runs just those.
 */
public final class TwoClientScenarios {
    private TwoClientScenarios() {}

    public static final List<TwoClientScenario> ALL = List.of(
            new BasicsScenario(),
            new DomainClashScenario()
    );
}
