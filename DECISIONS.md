# Decisions

One line per choice the Build spec left open (Build spec section 0), newest at the bottom.

- M0: Repo is public, not private. Tyler created it public and said "idc it can be public" (Dec 17, 2026).
- M0: SorcererData is a mutable class implementing INBTSerializable, not a Java record; fields match section 3. Tick fields are `long` level game time, so cooldowns and burnout survive restarts.
- M0: Pinned the latest stable releases on Dec 17, 2026: NeoForge 21.1.268, GeckoLib 4.9.6, Epic Fight 21.17.3.1-mc1.21.1-neoforge (Modrinth). Epic Fight is on the classpath from M0 but stays optional in neoforge.mods.toml until the M1 EpicFightBridge.
- M0: Awakening trigger before curses exist (M4): killing any entity in the tag jjkcraft:awakening_triggers. At M0 that tag lists vanilla hostiles; at M4 it becomes the Grade 4 curses. Cursed Spectacles add the second trigger at M5.
- M0: A Vessel roll when Shrine is already held (unique_techniques=true) awakens as a plain Sorcerer and rolls a normal technique. If every rollable technique is taken, uniqueness is ignored for that roll.
- M0: Origin and technique draws always consume two random numbers in the same order, so the technique roll never shifts when origin weights change.
- M0: technique_assignment = "admin": the origin is still rolled; Sorcerers get no technique until an admin runs /jjk technique.
- M0: Technique slots use keys z x c v b plus <key>_hold for hold variants (Ten Shadows: v_hold Rabbit Escape, b_hold Mahoraga).
- M0: Palettes for techniques the Design tab gives no colors for (my picks): Cursed Speech teal and seal-gold, Straw Doll straw and nail steel, Ratio gold line and red, Boogie Woogie clap blue and gold, Deadly Sentencing brass and indigo, Cursed Spirit Manipulation violet and curse green. Shrine accent #FF2A3D, Ten Shadows light #D9D4F0.
- M0: CE bar always uses the base cursed-energy palette (blue-black), as the Design tab's HUD section says; technique palettes are for technique VFX. Colorblind option swaps to yellow-black.
- M0: CE bar sits on the row above hunger using NeoForge's right-side HUD stack, so the air bubbles move up above it underwater. A small grade seal sits left of the bar (the Design tab's grade badge, kept by the bar until the XP-bar badge lands with the Profile screen).
- M0: Heavenly Restriction body stats (+60% damage, +40% speed, +8 armor) apply from Awakening, numbers in origins.json.
- M0: GameTests live in com.tylermessick.jjkcraft.test (spec layout) and use the 5x3x5 template jjkcraft:empty.
- M0: neoforge.mods.toml accepts GeckoLib 4.7+ (compiled against 4.9.6) so the jar loads in existing 1.21.1 packs; raise the floor only when an API from a newer GeckoLib is used.
