# M3 Domains: work split and contracts

Spec: tools/spec/buildspec.txt (sections 3, 5, 10, 11), tools/spec/codeblocks.txt (formulas lines 40-80, lifecycle 200-230,
domain JSON 113-126), tools/spec/design.txt (Domains 395-460, interiors 765-775, cinematic 840-860, HUD 975-1005).

## Contract already on main (commit "M3 contract")
- C2SToggleState states: SIMPLE_DOMAIN 1, AMPLIFICATION 2, RCT 3, RCT_CLEANSE 4, BURNOUT_CLEAR 5 -> domain.CounterInput;
  DOMAIN 6 -> domain.DomainInput. Keys.DOMAIN (G), Keys.SIMPLE_DOMAIN (N; with Alt = Amplification), Keys.RCT (H).
  Each owner sends its own toggles from its own @EventBusSubscriber client tick class.
- net.S2CDomainState (phases NONE CASTING CLASH BUILDING ACTIVE COLLAPSE) -> client.domain.ClientDomainState.
  net.DomainNet.register(r) is where more domain payloads go.
- domain.Counters.blocksSureHit(occupant, owner): HR origin, amplificationOn, simpleDomainOn, allied.
- domain.SureHit / SureHits (register by executor name in SureHits.init()) / DomainView (implemented by the core).
- Domain data: unlimited_void (closed, freeze_info), chimera_shadow_garden (incomplete, free_summons).
- /jjk debug domainfx <id|off>: sends a fake ACTIVE S2CDomainState centered on the player (visual checks only).

## Owners (one worktree + branch each; do not edit another owner's files without saying so in the report)
- m3-core: domain/DomainManager, DomainInstance (implements DomainView), BarrierEntity (+ type registration, hitbox,
  hp, damage from inside/outside), dimension jjkcraft:domain (dimension_type, dimension, biome), instance cells,
  terrain copy, occupant teleport + return, burnout, collapse, stun, domain_expansion move (hold G 12t),
  domain mastery, clash state machine + C2S_ClashPress + S2C_ClashState + ClashBar HUD + DomainGem HUD,
  DomainTests, ClashTests, smoke section SmokeDomains, two-client clash smoke script.
- m3-counters: Simple Domain, Domain Amplification, RCT (heal, fatigue, cleanse, burnout clear, ally heal), their
  moves/data/lang/icons/anims/sounds/visuals, TrackedState flags for them, CounterTests, RctTests, SmokeCounters.
- m3-content: Unlimited Void and Chimera Shadow Garden: interiors (void starfield sky + mirror floor; ink floor),
  barrier look (client renderer for the core's BarrierEntity), sure-hit executors freeze_info and free_summons,
  expansion cinematics + title cards, hand signs, sounds, preview page tools/preview/m3.html.
- m3-red-2c: Red impact redo; two-client CI harness (dedicated server + 2 clients) that the core plugs its clash into.
- entity.domain.BarrierEntity + ModRegistries.DOMAIN_BARRIER (jjkcraft:domain_barrier): core owns behaviour, content owns
  client.domain.BarrierRenderer (already registered in ClientSetup). Synced getters: domainId, radius, hpFraction,
  phase (S2CDomainState constants), ownerId, inner, phaseTick.

# M4 Curses and world: contract on main (commit "M4 contract")
- entity/curse: CurseEntities (30 types, one line each: id, width, height), CurseEntity (generic Monster + GeoEntity:
  curseId(), def() from data curse/<id>.json, grade(), state() scratch tag, playAction(clip); controllers base
  spawn/idle/walk/run/death, action one-shots, face), CurseBehavior (goals/tick/hurt/died), CurseBehaviors (by "ai"),
  CursesLow.register() (owner m4-curses-low), CursesHigh.register() (owner m4-curses-high).
- client/curse/CurseRenderer: geo/entity/curse/<id>.geo.json, animations/entity/curse/<id>.animation.json,
  textures/entity/curse/<id>.png + _glowmask; falls back to curse/placeholder until a curse's model exists.
- Owners: m4-world (CurseEntity internals, Negative Energy, spawning, awakening/visibility, cores, XP, tests NE/Spawn),
  m4-curses-low (G4+G3: 12 curses, data+lang+art+behaviours), m4-curses-high (G2, G1, Special except finger_bearer:
  11 curses), m4-hub (Tokyo Jujutsu High, missions, exams + ExamTests, Detention Center, Finger Bearer boss, Cursed
  Finger item).

# M5 Remaining techniques: contract (branch m5, commit "M5 contract")

Integration branch: m5 (the lead merges each owner's branch into it; main moves when m5 is green and checked).
Already in the code: SorcererData.fingers / takeover / vows (VowInstance), technique JSONs for all 12 techniques with
their domain ids, Moves/Executors/CastPipeline, TechniqueBootstrap (add one init + register line per technique package),
SureHits.register (domain sure-hits, see domain/content/DomainContent), Interiors (client domain interiors),
DomainCinematics, BarrierRenderer, the M4 Cursed Finger items (hub) and Finger Bearer. Awakening only rolls techniques
that have moves in the data, so a technique becomes rollable the moment its move JSONs land.
Smoke: one stub class per owner, wired in SmokeDriver after SmokeDomainContent. Shot prefixes (tools/smoke_sections.py
PREFIX): sr shrine, fg fingers/takeover, cs cursed speech, ra ratio, bw boogie woogie, sm cursed spirit manipulation,
bm blood, df disaster flames, it idle transfiguration, ds deadly sentencing, vt vows/tools/forge. Name shots
<prefix>_NN_<what>. check_smoke counts "moves n/n" per technique section from SMOKE cast ok lines.

## Owners
- m5-shrine: Shrine (5 moves: dismantle, cleave, dismantle_web, fuga, world_cutting_slash per moves.csv), Malevolent
  Shrine domain (open domain, no barrier; sure-hit slashes), Cursed Fingers for the Vessel (eat: unlock order 1,3,6,10,15,20;
  non-Vessel takes 20 HP and the item is consumed), Takeover (fingers >= 15 rolls; 400t AI control; cannot die during it).
  King's Vessel form waits for M7. PvP nerf from the Build spec section 9. Tests: FingerTests.nonVesselTakesDamage,
  .unlockOrder; TakeoverTests.cannotDieDuringTakeover. Smoke: SmokeShrine (sr_, fg_).
- m5-b: Cursed Speech (5), Ratio (4), Boogie Woogie (4), Cursed Spirit Manipulation (5; absorb, release, uzumaki,
  prism_serpent mount and the roster use the M4 curse entities). No domains. Tests: SpeechTests.strainOverflowSilences,
  BoogieTests.swapPreservesVelocity. Smoke: SmokeTechB (cs_, ra_, bw_, sm_).
- m5-c: Blood Manipulation (4), Disaster Flames (4) + Coffin of the Iron Mountain, Idle Transfiguration (5) + Self-Embodiment
  of Perfection (soul_touch sure-hit). Smoke: SmokeTechC (bm_, df_, it_).
- m5-e: Deadly Sentencing (4) + its domain (trial sure-hit; the verdict reads the action logs), binding vows (vow
  registry, time_vow, life_vow, break locks technique moves 24000t), the 13 cursed tools (Design tab's Cursed tools table)
  and the Cursed Forge. Tests: VowTests.breakLocksTechniques, SentencingTests.verdictUsesLogs. Smoke: SmokeTechE (ds_, vt_).
Every owner: a three.js preview page tools/preview/m5-<branch>.html for its moves (lead assembles the M5 page and codex),
GameTests added to tools/required_tests.txt, all moves in the smoke scene with shots checked by eye.
