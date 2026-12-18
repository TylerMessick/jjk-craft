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
