package com.tylermessick.jjkcraft.client.twoclient;

/**
 * One scripted two-player scenario for the CI two-client harness (tools/twoclient/README.md). Both clients build the
 * same scenario; {@link TwoClient#role()} says which side this client plays. Every step is scheduled on the server's
 * game clock relative to the scenario's start tick, so the two clients act in step without talking to each other.
 * What both must agree on is logged with {@link TwoClient#sync}; check.py fails CI if the two logs differ.
 */
public interface TwoClientScenario {
    /** Short id, letters, digits and underscores; prefixes every SYNC key the scenario logs. */
    String name();

    /** Adds this scenario's steps to {@code s}. Called once per client, after both players are in the world. */
    void script(Script s, TwoClient.Role role);
}
