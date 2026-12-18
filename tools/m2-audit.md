# M2 audit: definition of done and release gate

Checked against Build spec sections 10 and 11 (tools/spec/buildspec.txt), the Design tab (tools/spec/design.txt: timing classes, hand sign library, cinematic list) and DECISIONS.md, on main at 4308846 (everything from m2-limitless-polish, m2-ten-shadows and m2-straw-doll is merged). Screenshot ids refer to the main smoke-log run for 4308846 (`smoke_<id>.png`, 141 shots; same shot set as smoke-log-m2-limitless-polish). GameTests: main jar run "All 24 required tests passed"; m2-rel2 run 50229686631 (743b39b): "All 28 required tests passed" (24 + 4 new M2ReleaseTests), smoke identical to main apart from the two known Straw Doll lines.

## Gaps to route (technique code)

**Limitless**
- L1. Maximum Blue and Hollow Purple are only cast axis-aligned on flat ground (yaw 90 and yaw 180); Blue hold only at yaw 90 on flat ground. The smoke needs an angled cast (and a slope cast where it reads the ground) for each. (46c is a camera angle, not an angled cast.)
- L2. blue_tap antic is 2 t; the Design tab's quick-technique class is 3/1/4 (2 t is the global minimum, so borderline).
- L3. No dedicated hand sign shot for Hollow Purple's crossed fingers in the current scene (the old bootstrap run had 46/47 sign shots; they were dropped).

**Ten Shadows**
- T1. Divine Dogs, Nue, Toad and Rabbit Escape are only cast at yaw -90 on flat ground; Shadow Travel only on flat ground. Toad's tongue is aimed in world space and Nue dives along a direction, so an angled cast matters for both. Only Max Elephant has angled (57a-h) and slope (58a-d) casts.
- T2. No current screenshot shows any Ten Shadows hand sign (dog, bird, toad, palms_thumb, prayer): every summon shot is from behind the caster. Add one front or first-person shot per sign during sign_summon ticks 3 to 10.
- T3. Minor: 55c-55e carry the vanilla "Press Left Shift to Dismount" overlay.

**Straw Doll**
- S1. The two known smoke failures: "the Remnant was not spent by Resonance" and "expected a NEEDS refusal" (64h still shows the Resonance cinematic). StrawDollTests.resonanceNeedsRemnant passes in GameTests, so this is the scene or the client path.
- S2. Nail Volley nails are not readable: invisible in flight in 61b and 61c (angled), pixel dots in the side shots 61e-g. Fails "readable at 20 blocks".
- S3. 64g "resonance_title" shows the third-person camera against the wall with no title card; the shot is taken after the cinematic ended.
- S4. Resonance SHORT never runs in the smoke scene (FULL only). The SHORT range is now covered by M2ReleaseTests.cinematicsShortInPvp.
- S5. nail_throw antic is 2 t vs the quick class 3 t (fits light melee 2/1/4); Hammer Slam has no slope cast.

## Shared gaps fixed on m2-rel2

- CastPipeline: a cleanup (death, logout, technique change) before a cinematic's impact mark stopped the cast, but the lock's impact callback still started the executor; on logout the lock fires the impact as soon as the caster is removed. Hollow Purple or Resonance could fire for a caster who was gone. The callback now returns when the cast is DONE or the caster removed. Test: M2ReleaseTests.cleanupBeforeImpactCancelsMove.
- Per-move PvP cinematic check was only generic (CinematicTests.pvpForcesShort on a test cinematic). M2ReleaseTests.cinematicsShortInPvp now checks hollow_purple and resonance: SHORT under the 50 t cap with the impact inside the cut against a player, FULL against a mob.
- Death/logout cleanup had no test (technique change had TenShadowsTests). M2ReleaseTests.limitlessCleansUpOnDeath (Infinity off, Maximum Blue gone) and .shikigamiGoOnDeath run the shared death/logout path.
- CI: per-section montages (montage-<section>.jpg) and a per-section summary in smoke-check.txt; files over GitHub's limit are re-encoded or dropped with a note.

## Not checkable in CI (release gate, for Tyler)

- Sounds play at the right beats: the CI client runs with sound off; the files and events exist for every move.
- "Screenshot checked by eye before release": done for this run from the section montages; findings above.
- Design release rule: a 10-minute play session on a dedicated server with no desync.
- Republish the codex artifact and send the jar (main session).

## M2 acceptance tests

| Test | Status | Evidence |
|---|---|---|
| CastTests.rejectsOnCooldown | met | main jar gametest.log: all 24 required tests passed; m2-rel2: all 28 |
| CastTests.rejectsLowCe | met | same |
| CastTests.refundOnInterrupt | met | same |
| LimitlessTests.infinityStopsArrow | met | same; smoke 41_infinity_arrows_hang |
| LimitlessTests.blackFlashBypassesInfinity | met | same |
| TenShadowsTests.dogsDespawnOnTechniqueChange | met | same |
| StrawDollTests.resonanceNeedsRemnant | met | same (the smoke scene's own NEEDS check fails, S1) |
| Smoke covers all 15 moves | met | smoke.log "moves registered=16 cast=16 missing=0" (15 M2 moves + CE Reinforcement) |
| Smoke covers angled casts | partial | angled: Blue tap, Red, Max Elephant, Nail Volley, Hairpin, Hammer Slam; not: Maximum Blue, Hollow Purple, Blue hold, Divine Dogs, Nue, Toad, Rabbit Escape (L1, T1) |
| Smoke scene green | **not met** | 2 SMOKE FAIL lines, both Straw Doll Resonance (S1) |

## Per move

| Move | Requirement | Status | Evidence |
|---|---|---|---|
| Infinity | Data JSON | met | move/infinity.json; validate.py OK; numbers match tools/spec/moves.csv |
| Infinity | Lang name + desc | met | en_us.json move.jjkcraft.infinity + .desc |
| Infinity | Animation (antic/contact/recovery) | met | cast_infinity 3/1/7 t (quick class 3/1/4; longer settle on a toggle) |
| Infinity | Hand sign | n/a | none listed |
| Infinity | VFX in palette, readable, no white-out | met | outline shimmer + hanging projectiles: 41a, 41, 41b, 41c; shimmer is subtle at distance |
| Infinity | Sounds cast/travel/impact + voice slot | met | sounds/infinity/cast,travel,impact.ogg in sounds.json; voice.infinity present with an empty list |
| Infinity | Cinematic FULL/SHORT, SP + PvP | n/a | none listed |
| Infinity | Yaw 0 / angle / slope | n/a | direction-free field around the holder |
| Infinity | Smoke cast + screenshot | met | cast ok x1 (main smoke-log 4308846); 41a/41/41b/41c, 50_infinity_off |
| Infinity | Cleanup: technique change / death / logout | met | InfinityField ctx.onCleanup → InfinitySystem.disable; technique change: CastPipeline.checkTechnique/onTechniqueChanged → cleanup → Owned.clear; death/logout: CastPipeline.onDeath/onLogout → cleanup; M2ReleaseTests.limitlessCleansUpOnDeath (passed in CI run 50229686631, 28/28 GameTests) |
| Blue (tap / hold) | Data JSON | met | move/blue.json; validate.py OK; numbers match tools/spec/moves.csv |
| Blue (tap / hold) | Lang name + desc | met | en_us.json move.jjkcraft.blue + .desc |
| Blue (tap / hold) | Animation (antic/contact/recovery) | partial | blue_tap 2/1/5 t: antic 2 t vs the quick class 3 t (2 t is the global minimum); blue_hold 30 t loop |
| Blue (tap / hold) | Hand sign | n/a | none listed |
| Blue (tap / hold) | VFX in palette, readable, no white-out | met | 42, 42b, 43, 43b, 43c |
| Blue (tap / hold) | Sounds cast/travel/impact + voice slot | met | sounds/blue/cast,travel,impact.ogg in sounds.json; voice.blue present with an empty list |
| Blue (tap / hold) | Cinematic FULL/SHORT, SP + PvP | n/a | none listed |
| Blue (tap / hold) | Yaw 0 / angle / slope | partial | tap: yaw -60 onto the slope (42, 42b); hold: only yaw 90 on flat ground |
| Blue (tap / hold) | Smoke cast + screenshot | met | cast ok x2 (main smoke-log 4308846); 42, 42b, 43, 43b, 43c |
| Blue (tap / hold) | Cleanup: technique change / death / logout | met | field runs on the caster Scheduler (cancelled by Owned.clear), debris Owned; technique change: CastPipeline.checkTechnique/onTechniqueChanged → cleanup → Owned.clear; death/logout: CastPipeline.onDeath/onLogout → cleanup |
| Red | Data JSON | met | move/red.json; validate.py OK; numbers match tools/spec/moves.csv |
| Red | Lang name + desc | met | en_us.json move.jjkcraft.red + .desc |
| Red | Animation (antic/contact/recovery) | met | red_charge 16/2/10 t = charged class 8-16/2/10 |
| Red | Hand sign | n/a | none listed |
| Red | VFX in palette, readable, no white-out | met | 44a-e, 45, 45b; impact invert is a single frame, Reduced Flashing drops it |
| Red | Sounds cast/travel/impact + voice slot | met | sounds/red/cast,travel,impact.ogg in sounds.json; voice.red present with an empty list |
| Red | Cinematic FULL/SHORT, SP + PvP | n/a | none listed |
| Red | Yaw 0 / angle / slope | met | yaw -90 at the dummy (44*), yaw -60 into the slope (45, 45b) |
| Red | Smoke cast + screenshot | met | cast ok x2 (main smoke-log 4308846); 44a-e, 45, 45b |
| Red | Cleanup: technique change / death / logout | met | scheduled on the caster, debris Owned; technique change: CastPipeline.checkTechnique/onTechniqueChanged → cleanup → Owned.clear; death/logout: CastPipeline.onDeath/onLogout → cleanup |
| Maximum Blue | Data JSON | met | move/maximum_blue.json; validate.py OK; numbers match tools/spec/moves.csv |
| Maximum Blue | Lang name + desc | met | en_us.json move.jjkcraft.maximum_blue + .desc |
| Maximum Blue | Animation (antic/contact/recovery) | met | maximum_blue 4/3/7 t (no class listed; between quick and charged) |
| Maximum Blue | Hand sign | n/a | none listed |
| Maximum Blue | VFX in palette, readable, no white-out | met | 46b, 46c, 46d, 46e |
| Maximum Blue | Sounds cast/travel/impact + voice slot | met | sounds/maximum_blue/cast,travel,impact.ogg in sounds.json; voice.maximum_blue present with an empty list |
| Maximum Blue | Cinematic FULL/SHORT, SP + PvP | n/a | none listed |
| Maximum Blue | Yaw 0 / angle / slope | **not met** | cast only at yaw 90 on flat ground; 46c is a camera angle, not an angled cast; no slope cast |
| Maximum Blue | Smoke cast + screenshot | met | cast ok x1 (main smoke-log 4308846); 46b-e |
| Maximum Blue | Cleanup: technique change / death / logout | met | scheduler + Owned debris; technique change: CastPipeline.checkTechnique/onTechniqueChanged → cleanup → Owned.clear; death/logout: CastPipeline.onDeath/onLogout → cleanup; M2ReleaseTests.limitlessCleansUpOnDeath (passed in CI run 50229686631, 28/28 GameTests) |
| Hollow Purple | Data JSON | met | move/hollow_purple.json; validate.py OK; numbers match tools/spec/moves.csv |
| Hollow Purple | Lang name + desc | met | en_us.json move.jjkcraft.hollow_purple + .desc |
| Hollow Purple | Animation (antic/contact/recovery) | met | hollow_purple 42 t: antic 6, arms out 14, together 28, contact 34, recovery to 42 |
| Hollow Purple | Hand sign | partial | cross_fingers from LimitlessClient at hand_sign_t 25 (params.hand_sign, DECISIONS); hands shown in 47a-47d but the current run has no dedicated sign shot (first-person or front) |
| Hollow Purple | VFX in palette, readable, no white-out | met | 47a-47n; 47e is the intended one-frame inverted impact |
| Hollow Purple | Sounds cast/travel/impact + voice slot | met | sounds/hollow_purple/cast,travel,impact.ogg in sounds.json; voice.hollow_purple present with an empty list |
| Hollow Purple | Cinematic FULL/SHORT, SP + PvP | met | cinematics/hollow_purple.json 3.4 s, SHORT 0-2.2 s (44 t < 50 t cap); smoke FULL 47a-k and SHORT 47l-n (anti-spam path); PvP: M2ReleaseTests.cinematicsShortInPvp (passed in CI run 50229686631, 28/28 GameTests) |
| Hollow Purple | Yaw 0 / angle / slope | **not met** | cast only at yaw 180 on flat ground; no angled or slope cast |
| Hollow Purple | Smoke cast + screenshot | met | cast ok x2 (main smoke-log 4308846); 47a-47n |
| Hollow Purple | Cleanup: technique change / death / logout | met | fixed here: a cleanup before the impact mark no longer starts the beam (CastPipeline); M2ReleaseTests.cleanupBeforeImpactCancelsMove (passed in CI run 50229686631, 28/28 GameTests) |
| Divine Dogs (tap / hold Totality) | Data JSON | met | move/divine_dogs.json; validate.py OK; numbers match tools/spec/moves.csv |
| Divine Dogs (tap / hold Totality) | Lang name + desc | met | en_us.json move.jjkcraft.divine_dogs + .desc |
| Divine Dogs (tap / hold Totality) | Animation (antic/contact/recovery) | met | sign_summon 10/-/6 t = summon-with-sign class 10/n/a/6 |
| Divine Dogs (tap / hold Totality) | Hand sign | partial | dog sign in the move data and Hand Sign Layer; no current screenshot shows it (camera behind the caster in 52a-c) |
| Divine Dogs (tap / hold Totality) | VFX in palette, readable, no white-out | met | ts_pool + rise: 52a-f, 53a-c |
| Divine Dogs (tap / hold Totality) | Sounds cast/travel/impact + voice slot | met | sounds/divine_dogs/cast,travel,impact.ogg in sounds.json; voice.divine_dogs present with an empty list |
| Divine Dogs (tap / hold Totality) | Cinematic FULL/SHORT, SP + PvP | n/a | none listed |
| Divine Dogs (tap / hold Totality) | Yaw 0 / angle / slope | **not met** | cast only at yaw -90 on flat ground |
| Divine Dogs (tap / hold Totality) | Smoke cast + screenshot | met | cast ok x2 (main smoke-log 4308846); 52a-f, 53a-c |
| Divine Dogs (tap / hold Totality) | Cleanup: technique change / death / logout | met | Owned; TenShadowsTests.dogsDespawnOnTechniqueChange (passes); M2ReleaseTests.shikigamiGoOnDeath (passed in CI run 50229686631, 28/28 GameTests) |
| Nue (tap dive / hold carry) | Data JSON | met | move/nue.json; validate.py OK; numbers match tools/spec/moves.csv |
| Nue (tap dive / hold carry) | Lang name + desc | met | en_us.json move.jjkcraft.nue + .desc |
| Nue (tap dive / hold carry) | Animation (antic/contact/recovery) | met | sign_summon 10/-/6 t = summon-with-sign class 10/n/a/6 |
| Nue (tap dive / hold carry) | Hand sign | partial | bird sign in data; no current screenshot shows it |
| Nue (tap dive / hold carry) | VFX in palette, readable, no white-out | met | 54a-f, 55a-e (55c-e carry the vanilla "Press Left Shift to Dismount" overlay) |
| Nue (tap dive / hold carry) | Sounds cast/travel/impact + voice slot | met | sounds/nue/cast,travel,impact.ogg in sounds.json; voice.nue present with an empty list |
| Nue (tap dive / hold carry) | Cinematic FULL/SHORT, SP + PvP | n/a | none listed |
| Nue (tap dive / hold carry) | Yaw 0 / angle / slope | **not met** | cast only at yaw -90 on flat ground |
| Nue (tap dive / hold carry) | Smoke cast + screenshot | met | cast ok x2 (main smoke-log 4308846); 54a-f, 55a-e |
| Nue (tap dive / hold carry) | Cleanup: technique change / death / logout | met | Owned; discard ejects the rider → Nue.removePassenger → endCarry (slow falling); technique change: CastPipeline.checkTechnique/onTechniqueChanged → cleanup → Owned.clear; death/logout: CastPipeline.onDeath/onLogout → cleanup |
| Toad | Data JSON | met | move/toad.json; validate.py OK; numbers match tools/spec/moves.csv |
| Toad | Lang name + desc | met | en_us.json move.jjkcraft.toad + .desc |
| Toad | Animation (antic/contact/recovery) | met | sign_summon 10/-/6 t = summon-with-sign class 10/n/a/6 |
| Toad | Hand sign | partial | toad sign in data; no current screenshot shows it |
| Toad | VFX in palette, readable, no white-out | met | 56a-f |
| Toad | Sounds cast/travel/impact + voice slot | met | sounds/toad/cast,travel,impact.ogg in sounds.json; voice.toad present with an empty list |
| Toad | Cinematic FULL/SHORT, SP + PvP | n/a | none listed |
| Toad | Yaw 0 / angle / slope | **not met** | cast only at yaw -90 on flat ground (the tongue is aimed in world space, so an angled cast is the useful check) |
| Toad | Smoke cast + screenshot | met | cast ok x1 (main smoke-log 4308846); 56a-f |
| Toad | Cleanup: technique change / death / logout | met | Owned; a bound target keeps Fx.root until bind_t (2 s) runs out; technique change: CastPipeline.checkTechnique/onTechniqueChanged → cleanup → Owned.clear; death/logout: CastPipeline.onDeath/onLogout → cleanup |
| Max Elephant | Data JSON | met | move/max_elephant.json; validate.py OK; numbers match tools/spec/moves.csv |
| Max Elephant | Lang name + desc | met | en_us.json move.jjkcraft.max_elephant + .desc |
| Max Elephant | Animation (antic/contact/recovery) | met | sign_summon 10/-/6 t = summon-with-sign class 10/n/a/6 |
| Max Elephant | Hand sign | partial | palms_thumb (DECISIONS); no current screenshot shows it |
| Max Elephant | VFX in palette, readable, no white-out | met | 57a-h, 58a-d; flood drawn, plain water colours by design |
| Max Elephant | Sounds cast/travel/impact + voice slot | met | sounds/max_elephant/cast,travel,impact.ogg in sounds.json; voice.max_elephant present with an empty list |
| Max Elephant | Cinematic FULL/SHORT, SP + PvP | n/a | none listed |
| Max Elephant | Yaw 0 / angle / slope | met | 30 degrees off the axis (57a-h), up the slope (58a-d), wave on Fx.groundPath |
| Max Elephant | Smoke cast + screenshot | met | cast ok x2 (main smoke-log 4308846); 57a-h, 58a-d |
| Max Elephant | Cleanup: technique change / death / logout | met | Owned; flood is never placed as blocks; technique change: CastPipeline.checkTechnique/onTechniqueChanged → cleanup → Owned.clear; death/logout: CastPipeline.onDeath/onLogout → cleanup |
| Rabbit Escape (V hold) | Data JSON | met | move/rabbit_escape.json; validate.py OK; numbers match tools/spec/moves.csv |
| Rabbit Escape (V hold) | Lang name + desc | met | en_us.json move.jjkcraft.rabbit_escape + .desc |
| Rabbit Escape (V hold) | Animation (antic/contact/recovery) | met | sign_summon 10/-/6 t = summon-with-sign class 10/n/a/6 |
| Rabbit Escape (V hold) | Hand sign | partial | prayer (DECISIONS); no current screenshot shows it |
| Rabbit Escape (V hold) | VFX in palette, readable, no white-out | met | 59a-e |
| Rabbit Escape (V hold) | Sounds cast/travel/impact + voice slot | met | sounds/rabbit_escape/cast,travel,impact.ogg in sounds.json; voice.rabbit_escape present with an empty list |
| Rabbit Escape (V hold) | Cinematic FULL/SHORT, SP + PvP | n/a | none listed |
| Rabbit Escape (V hold) | Yaw 0 / angle / slope | partial | swirl around the caster is direction-free; only flat ground tested |
| Rabbit Escape (V hold) | Smoke cast + screenshot | met | cast ok x1 (main smoke-log 4308846); 59a-e |
| Rabbit Escape (V hold) | Cleanup: technique change / death / logout | met | Owned; technique change: CastPipeline.checkTechnique/onTechniqueChanged → cleanup → Owned.clear; death/logout: CastPipeline.onDeath/onLogout → cleanup |
| Shadow Travel | Data JSON | met | move/shadow_travel.json; validate.py OK; numbers match tools/spec/moves.csv |
| Shadow Travel | Lang name + desc | met | en_us.json move.jjkcraft.shadow_travel + .desc |
| Shadow Travel | Animation (antic/contact/recovery) | met | shadow_sink 2/6/12 t, toggle; st_rise drawn on surfacing |
| Shadow Travel | Hand sign | n/a | none listed |
| Shadow Travel | VFX in palette, readable, no white-out | met | 5a-5h; first-person vignette 5f |
| Shadow Travel | Sounds cast/travel/impact + voice slot | met | sounds/shadow_travel/cast,travel,impact.ogg in sounds.json; voice.shadow_travel present with an empty list |
| Shadow Travel | Cinematic FULL/SHORT, SP + PvP | n/a | none listed |
| Shadow Travel | Yaw 0 / angle / slope | partial | travel and pool only tested on flat ground |
| Shadow Travel | Smoke cast + screenshot | met | cast ok x1 (main smoke-log 4308846); 5a refused in daylight, 5b-5h |
| Shadow Travel | Cleanup: technique change / death / logout | met | ShadowTravelExec ctx.onCleanup → surface; technique change: CastPipeline.checkTechnique/onTechniqueChanged → cleanup → Owned.clear; death/logout: CastPipeline.onDeath/onLogout → cleanup |
| Nail Volley | Data JSON | met | move/nail_volley.json; validate.py OK; numbers match tools/spec/moves.csv |
| Nail Volley | Lang name + desc | met | en_us.json move.jjkcraft.nail_volley + .desc |
| Nail Volley | Animation (antic/contact/recovery) | partial | nail_throw 2/1/5 t: antic 2 t vs the quick class 3 t (fits light melee 2/1/4) |
| Nail Volley | Hand sign | n/a | none listed |
| Nail Volley | VFX in palette, readable, no white-out | **not met** | nails are not visible in flight in 61b and 61c (angled) and are pixel dots in the side shots 61e-g, so not readable at 20 blocks; launch spark 61a is fine |
| Nail Volley | Sounds cast/travel/impact + voice slot | met | sounds/nail_volley/cast,travel,impact.ogg in sounds.json; voice.nail_volley present with an empty list |
| Nail Volley | Cinematic FULL/SHORT, SP + PvP | n/a | none listed |
| Nail Volley | Yaw 0 / angle / slope | met | yaw -55 onto the slope (61a-d), side view at yaw 90 |
| Nail Volley | Smoke cast + screenshot | met | cast ok x2 (main smoke-log 4308846); 61a-g, 62a-b |
| Nail Volley | Cleanup: technique change / death / logout | met | nails, marks and props are ctx.fx SpellFx (Owned, cleared with the rest); not covered by a GameTest (nails launch from the pipeline tick, which test fake players do not get); technique change: CastPipeline.checkTechnique/onTechniqueChanged → cleanup → Owned.clear; death/logout: CastPipeline.onDeath/onLogout → cleanup |
| Hairpin | Data JSON | met | move/hairpin.json; validate.py OK; numbers match tools/spec/moves.csv |
| Hairpin | Lang name + desc | met | en_us.json move.jjkcraft.hairpin + .desc |
| Hairpin | Animation (antic/contact/recovery) | met | hairpin_snap 3/1/5 t = quick class |
| Hairpin | Hand sign | n/a | none listed |
| Hairpin | VFX in palette, readable, no white-out | met | 63b-e |
| Hairpin | Sounds cast/travel/impact + voice slot | met | sounds/hairpin/cast,travel,impact.ogg in sounds.json; voice.hairpin present with an empty list |
| Hairpin | Cinematic FULL/SHORT, SP + PvP | n/a | none listed |
| Hairpin | Yaw 0 / angle / slope | met | yaw -25, nails embedded in the slope (63a-e) |
| Hairpin | Smoke cast + screenshot | met | cast ok x1 (main smoke-log 4308846); 63a-e |
| Hairpin | Cleanup: technique change / death / logout | met | bursts scheduled on the caster (Scheduler.cancel), marks Owned; technique change: CastPipeline.checkTechnique/onTechniqueChanged → cleanup → Owned.clear; death/logout: CastPipeline.onDeath/onLogout → cleanup |
| Resonance | Data JSON | met | move/resonance.json; validate.py OK; numbers match tools/spec/moves.csv |
| Resonance | Lang name + desc | met | en_us.json move.jjkcraft.resonance + .desc |
| Resonance | Animation (antic/contact/recovery) | met | resonance_strike 5/2/7 t = heavy class |
| Resonance | Hand sign | n/a | none listed |
| Resonance | VFX in palette, readable, no white-out | partial | 64a-f fine (64d is the intended one-frame invert); 64g "resonance_title" shows the third-person camera against a wall with no title |
| Resonance | Sounds cast/travel/impact + voice slot | met | sounds/resonance/cast,travel,impact.ogg in sounds.json; voice.resonance present with an empty list |
| Resonance | Cinematic FULL/SHORT, SP + PvP | partial | cinematics/resonance.json 1.8 s, SHORT 0.25-1.35 s; smoke plays FULL only, SHORT never runs in the scene; PvP: M2ReleaseTests.cinematicsShortInPvp (passed in CI run 50229686631, 28/28 GameTests) |
| Resonance | Yaw 0 / angle / slope | n/a | no direction: hits the Remnant owner through walls |
| Resonance | Smoke cast + screenshot | **not met** | cast ok x1 (64a-f), but SMOKE FAIL "the Remnant was not spent by Resonance" and "expected a NEEDS refusal" (64h still shows the cinematic); StrawDollTests.resonanceNeedsRemnant passes in GameTests |
| Resonance | Cleanup: technique change / death / logout | met | fixed here: a cleanup before the impact mark no longer starts the strike; Remnant items stay by design; technique change: CastPipeline.checkTechnique/onTechniqueChanged → cleanup → Owned.clear; death/logout: CastPipeline.onDeath/onLogout → cleanup |
| Hammer Slam | Data JSON | met | move/hammer_slam.json; validate.py OK; numbers match tools/spec/moves.csv |
| Hammer Slam | Lang name + desc | met | en_us.json move.jjkcraft.hammer_slam + .desc |
| Hammer Slam | Animation (antic/contact/recovery) | met | hammer_slam 5/2/7 t = heavy class, hitstop 4 t |
| Hammer Slam | Hand sign | n/a | none listed |
| Hammer Slam | VFX in palette, readable, no white-out | met | 65a-g |
| Hammer Slam | Sounds cast/travel/impact + voice slot | met | sounds/hammer_slam/cast,travel,impact.ogg in sounds.json; voice.hammer_slam present with an empty list |
| Hammer Slam | Cinematic FULL/SHORT, SP + PvP | n/a | none listed |
| Hammer Slam | Yaw 0 / angle / slope | partial | angled (65a-e) and front (65f-g) on flat ground; no slope cast |
| Hammer Slam | Smoke cast + screenshot | met | cast ok x2 (main smoke-log 4308846); 65a-g |
| Hammer Slam | Cleanup: technique change / death / logout | met | Owned trail/props; technique change: CastPipeline.checkTechnique/onTechniqueChanged → cleanup → Owned.clear; death/logout: CastPipeline.onDeath/onLogout → cleanup |
