# Two-client harness

The M3 exit test is "a two-player clash resolves the same on both clients". This harness runs a real dedicated
NeoForge server and two real clients against it in CI, and fails the build when the two clients disagree.

## What runs

`tools/twoclient/run.sh` (CI job `twoclient` in `.github/workflows/build.yml`, on main and every branch):

1. Writes `run-twoclient/server/` with `eula.txt`, `server.properties` (offline mode, flat world, seed 20261217,
   peaceful, no mobs, port 25565, `max-tick-time=-1`) and `ops.json` opping `smokeA` and `smokeB` (offline UUIDs), so
   scenarios can use `/jjk debug ...`, `/tp`, `/summon` and so on.
2. `./gradlew twoClientScripts` writes `build/twoclient/{twoServer,twoClientA,twoClientB}.sh`: exactly what the
   Gradle runs `runTwoServer`, `runTwoClientA` and `runTwoClientB` (in `build.gradle`) would launch, so all three can
   run at once outside Gradle.
3. Starts the server, waits for `Done (`, then starts client A (`--username smokeA`, `-Djjkcraft.twoclient=A`) and,
   15 s later, client B (`smokeB`, `=B`), each under its own Xvfb display.
4. Each client joins `127.0.0.1:25565` from the title screen (retrying while the server is busy) and plays every
   scenario in `TwoClientScenarios.ALL`, then quits. The server is stopped after both clients end.
5. `tools/twoclient/check.py run-twoclient` compares the clients' logs and writes `twoclient-check.txt`.

Outputs are published to the branch `twoclient-log-<branch>` (`twoclient-log` for main):
`twoclient-check.txt`, `twoclient-A.log`, `twoclient-B.log`, `client-A-latest.log`, `client-B-latest.log`,
`server-latest.log`, `harness.log`, `*-console.log`, `screenshots-A/`, `screenshots-B/`, and `montage.jpg` (A's and
B's screenshot of each moment side by side). Read them with
`git fetch -q origin twoclient-log-<branch> && git archive origin/twoclient-log-<branch> | tar -x -C /tmp/<dir>`.

## How the clients stay in step

Client A leads. Once B is in the world, A announces each scenario in chat with a start tick on the server's game clock
(`TWOCLIENT start <i> <name> <tick>`, 40 ticks ahead). Both clients then run every step of the scenario at
`start + step tick` of the game time they both get from the server, so "at 110" means the same server tick on both
sides. When a scenario's `end` tick passes, A announces the next one; after the last, both quit.

## The log lines

Each client writes `twoclient.log` in its game directory:

- `TWOCLIENT ...` progress (`begin`, `joined as`, `scenario X starts at`, `shot`, `scenario X done`, `done`).
- `TWOCLIENT FAIL <why>`: a failure the client itself saw (could not join, no start, a step threw...).
- `SYNC <key>=<value>`: a value both clients must agree on. Keys are prefixed with the scenario name.
- `EXPECT <key>=<value>`: the value a SYNC key must have.

`check.py` fails CI if: a client never joined, logged `TWOCLIENT FAIL`, or never reached `TWOCLIENT done` (stopped or
hung; called out when its game log ends at "Loaded ... advancements"); there are no SYNC lines; a SYNC key appears on
one client and not the other; the two clients logged different values (the full list of values per key is compared,
in order); or an EXPECT value is not what both logged.

## Adding a scenario (for example the Domain Clash on branch m3-core)

1. Create a class in `src/main/java/com/tylermessick/jjkcraft/client/twoclient/` implementing `TwoClientScenario`:

```java
final class DomainClashScenario implements TwoClientScenario {
    @Override public String name() { return "clash"; }

    @Override public void script(Script s, TwoClient.Role role) {
        boolean a = role == TwoClient.Role.A;
        // setup on both clients (each command runs as this client's own player, who is opped)
        s.at(0, () -> {
            TwoClient.cmd("jjk reset");
            TwoClient.cmd("jjk technique jjkcraft:limitless");
            TwoClient.cmd("jjk debug grade 5");
            TwoClient.cmd("jjk debug ce 100");
            TwoClient.cmd(a ? "tp @s 0 -60 0 -90 0" : "tp @s 8 -60 0 90 0");
        });
        // both expand on the same server tick
        s.at(40, () -> { /* hold the domain key, e.g. a force flag in your DomainInput */ });
        s.at(52, () -> { /* let go */ });
        // values both clients must agree on, logged at a fixed tick
        s.sync(200, "phase", () -> ClientDomainState.phase);   // client.domain.ClientDomainState
        s.expect("winner", "smokeA");   // only if the outcome is deterministic
        s.at(200, () -> TwoClient.shot("resolved"));
        s.end(260);
    }
}
```

2. Add it to `TwoClientScenarios.ALL` (order = play order).
3. Log what must match. Two ways:
   - At a fixed tick: `s.sync(tick, "key", () -> value)` logs `SYNC clash.key=value`.
   - When something arrives (a packet, a state change): call `TwoClient.sync("clash.winner", name)` from your client
     handler, guarded by `if (TwoClient.active())`. For example, where the client receives the clash result:
     `if (TwoClient.active()) TwoClient.sync("clash.clash_winner", winnerName);` gives `SYNC clash.clash_winner=smokeA`
     on both clients. Log each event once per client (both clients must log the same number of lines per key).
   - For `S2CFxSpawn` packets there is a hook already: `TwoClient.onFx(p -> ...)` inside `script` (see
     `BasicsScenario`), cleared when the scenario ends.
4. Useful helpers: `TwoClient.role()`, `TwoClient.other()` (the other player's name), `TwoClient.player(name)`,
   `TwoClient.flags(name)` (TrackedState flags this client holds for a player), `TwoClient.cmd`, `TwoClient.shot`,
   `TwoClient.log`, `TwoClient.tick()` (ticks since the scenario started). Key input: `CastKeys.force(slot, down)`,
   `Keys.forceReinforce`, `Keys.stampAttack()`, or a force flag in your own input class (like `CastKeys.force`).
5. Rules that keep it deterministic:
   - Sample values at least ~20 ticks after the change that sets them; both clients get the packet at about the
     same time, but not within a tick of each other.
   - Never log anything that is local to one client (camera, FPS, client-only animation time, entity ids that
     differ). Use player names (`smokeA`, `smokeB`) and registry ids.
   - Both players stand within a few blocks so each tracks the other (view distance 6).
   - Keep a scenario under ~600 ticks; the clients are capped at 1200 s in all, server start and loading included.
6. Run only some scenarios: `TWOCLIENT_ONLY=clash tools/twoclient/run.sh` (sets `-Djjkcraft.twoclient.only`).

The single-client smoke job (`smoke`, `SmokeDriver`) is separate and unchanged; a scenario here does not run there.

## Files

- `run.sh` harness, `check.py` checker (this folder).
- `build.gradle`: runs `twoServer`, `twoClientA`, `twoClientB` and the task `twoClientScripts`.
- `client/twoclient/TwoClient` (driver and helpers), `Script` (scheduled steps), `TwoClientScenario`,
  `TwoClientScenarios` (the list), `BasicsScenario` (the proof: Infinity, reinforcement, Black Flash and the Zone,
  seen the same from both sides).
- `client/ClientNet.onFx` passes every `S2CFxSpawn` to `TwoClient.onFx`.
