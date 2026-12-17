# Jujutsu Craft

NeoForge 1.21.1 mod: cursed energy, innate techniques rolled at Awakening, domains, curses and cinematic finishers.
Built milestone by milestone from the design doc's Build spec (snapshots in `tools/spec/`).

- CI (`.github/workflows/build.yml`): validate data, build + unit tests, GameTests, client smoke scene under Xvfb.
  Jar on the `jar` branch, smoke log + screenshots on `smoke-log`, failures on `build-log`.
- `python3 tools/validate.py` checks every data file against section 4.
- `bash tools/jc.sh` type-checks locally against the classpath CI publishes on the `classpath` branch.

## Testing M0 in game
- `/jjk awaken` rolls your origin and technique (or kill a zombie, skeleton, spider or creeper as a non-sorcerer).
- `/jjk info` shows origin, technique, grade and CE. `/jjk reset` makes you a non-sorcerer again.
- `/jjk debug grade <0-5>`, `/jjk debug ce <percent>`, `/jjk debug combat` for testing the CE bar.
