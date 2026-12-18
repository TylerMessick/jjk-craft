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
- M1: Melee contact is read from the damage event (LivingIncomingDamageEvent), which Epic Fight attacks also raise on their contact phase, so Black Flash works with and without an Epic Fight moveset. Epic Fight is now a required dependency; EpicFightBridge plays its LONG stun on stagger.
- M1: The client stamps attacks with its level time plus half its round-trip latency (its estimate of server time at the key press). Inputs at or before the contact tick belong to the contact hit and are ignored; a press after the window closes uses up that window ("late by N t" on the training dummy).
- M1: Black Flash damage = the contact hit's incoming damage x 2.5, applied at the cinematic's impact mark. Knockback and the 30t stagger start at release, so the target flies after the freeze.
- M1: "Any participant is a player" in the Cinematic Lock is read as any participant other than the caster; a caster alone is always a player.
- M1: Stagger freezes AI only (no position hold) so knockback still carries the target; with Epic Fight the target also plays its long stun animation.
- M1: Hitstop is part of the Black Flash cinematic lock (8t at the hit); the hit target flashes white for 2 frames through a LivingEntityRenderer mixin.
- M1: The post pass runs right after the level renders, and world FX draw after it, so the black lightning stays black on the inverted impact frame.
- M1: Title cards are generated bitmaps (tools/art/gen_textures.py): glyph outlines from IPA Gothic (IPA Font License), restyled as dry brush with a red rim and swipe.
- M1: Training dummy glowmask uses GeckoLib's _glowmask suffix instead of _e, so AutoGlowingGeoLayer picks it up.
- M1: CE aura: 3 layers x 7 camera-facing flame billboards from an 8-frame 16x32 flipbook (procedural), scaled by Output; hidden for your own first-person view.
- M1: Test-only cinematics live in assets/jjkcraft/cinematics/test/.
