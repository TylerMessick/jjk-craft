"""M5-b cast clips (Cursed Speech, Ratio, Boogie Woogie, Cursed Spirit Manipulation). Same units as clips.py.
Merged into CLIPS at the end of clips.py. Timing classes from the Design tab: quick 3/1/4, heavy 5/2/7."""
from ef_anim import K, S, R, A, L

REST_R = (0.40, -0.02, -0.285)
REST_L = (-0.40, -0.02, -0.285)
POLE_R = (0.25, -1.0, 0.0)
POLE_L = (-0.25, -1.0, 0.0)
REST = dict(arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0), chest=S(0, 0, 0), head=S(0, 0, 0))
REST_FULL = dict(REST, torso=S(0, 0, 0), root=R(off=(0, 0, 0)), leg_r=L((0.125, 0, 0)), leg_l=L((-0.125, 0, 0)))

CLIPS_M5B = {
    # ------------------------------------------------------------------ Cursed Speech
    # Quick: fingertips gathered at the mouth seal (antic 3), the hand drops away as the word comes out (contact 4),
    # chest and head thrown forward with the voice, recovery to 10.
    'cs_command': dict(layer='upper', length=10, phases={'antic': 3, 'contact': 4, 'recovery_end': 10}, keys=[
        K(0),
        K(3, 'inout', arm_r=A((0.05, 0.24, 0.40), pole=(1.0, -0.3, -0.8), roll=-60), chest=S(lean=-3), head=S(lean=4)),
        K(4, 'snap', arm_r=A((0.30, 0.22, 0.08), pole=(0.9, -0.6, -0.6), roll=-20), chest=S(lean=7), head=S(lean=6)),
        K(6, 'back', arm_r=A((0.32, 0.18, 0.02)), chest=S(lean=6), head=S(lean=5)),
        K(10, 'inout', **REST),
    ]),
    # Explode (heavy, cutscene): a deeper breath behind the seal, then the whole body throws the word.
    'cs_explode': dict(layer='full', length=18, phases={'antic': 6, 'contact': 9, 'recovery_end': 18}, keys=[
        K(0),
        K(6, 'inout', arm_r=A((0.05, 0.24, 0.40), pole=(1.0, -0.3, -0.8), roll=-60),
          arm_l=A((-0.30, 0.10, -0.20), pole=(-0.8, -0.6, -0.6)), chest=S(lean=-8), torso=S(lean=-3), head=S(lean=-4),
          root=R(off=(0, 0, 0.02))),
        K(9, 'snap', arm_r=A((0.48, 0.04, -0.06), pole=(0.6, -1.0, -0.3), roll=0),
          arm_l=A((-0.48, 0.04, -0.06), pole=(-0.6, -1.0, -0.3), roll=0),
          chest=S(lean=14), torso=S(lean=5), head=S(lean=8), root=R(off=(0, 0, -0.08)),
          leg_r=L((0.20, -0.08, 0)), leg_l=L((-0.20, 0.10, 0)), shake={'amp': 0.8}),
        K(13, 'inout', chest=S(lean=12), head=S(lean=7), shake={'amp': 0.0}),
        K(18, 'inout', **REST_FULL),
    ]),
    # ------------------------------------------------------------------ Ratio
    # Quick: the left hand raised, two fingers out, framing the target to measure it (contact 4).
    'ra_mark': dict(layer='upper', length=9, frames={'l': 'body'}, phases={'antic': 3, 'contact': 4, 'recovery_end': 9}, keys=[
        K(0),
        K(3, 'inout', arm_l=A((-0.20, 0.34, 0.20), pole=(-0.9, -0.3, -0.8), roll=-30), chest=S(yaw=-8), head=S(lean=-3)),
        K(4, 'snap', arm_l=A((0.02, 0.55, 0.06), pole=(-0.8, -0.2, -1.0), roll=-80, frame='reach'), chest=S(yaw=-12), head=S(yaw=6, lean=-4)),
        K(6, 'back', arm_l=A((0.02, 0.545, 0.05), frame='reach')),
        K(9, 'inout', **REST),
    ]),
    # Overtime: the right hand hooks the collar (antic 4), yanks the tie out and away (contact 7), head rolls.
    'ra_overtime': dict(layer='upper', length=14, phases={'antic': 4, 'contact': 7, 'recovery_end': 14}, keys=[
        K(0),
        K(4, 'inout', arm_r=A((0.03, 0.22, 0.30), pole=(1.0, -0.3, -0.7), roll=-70), head=S(lean=6, side=-6)),
        K(7, 'snap', arm_r=A((0.54, 0.18, 0.10), pole=(0.7, -0.9, -0.4), roll=-10), chest=S(yaw=10), head=S(lean=-4, side=8)),
        K(9, 'back', arm_r=A((0.52, 0.14, 0.04)), chest=S(yaw=8)),
        K(14, 'inout', **REST),
    ]),
    # Collapse (heavy, cutscene): the cleaver drawn high behind (antic 6), driven into the wall's 7:3 point (contact 8).
    'ra_collapse': dict(layer='full', length=16, frames={'r': 'body'}, phases={'antic': 6, 'contact': 8, 'recovery_end': 16}, keys=[
        K(0),
        K(6, 'inout', arm_r=A((0.22, -0.12, 0.64), pole=(0.6, 0.6, 0.4), roll=-20), arm_l=A((-0.24, 0.26, 0.02), pole=(-0.8, -0.4, -1.0)),
          chest=S(yaw=18, lean=-8), torso=S(yaw=6), head=S(yaw=-16, lean=-4), root=R(off=(0, 0, 0.02)),
          leg_r=L((0.18, -0.10, 0)), leg_l=L((-0.16, 0.12, 0))),
        K(8, 'snap', arm_r=A((-0.04, 0.56, -0.04), pole=(0.6, -0.2, -1.0), roll=-60, stretch=1.12, frame='reach'),
          arm_l=A((-0.42, -0.10, -0.14), pole=(-0.3, -1.0, -0.4)),
          chest=S(yaw=-12, lean=14), torso=S(yaw=-4, lean=5), head=S(yaw=8, lean=-6), root=R(off=(0, 0, -0.08))),
        K(10, 'back', arm_r=A((-0.04, 0.55, -0.06), stretch=1.0, frame='reach'), chest=S(yaw=-10, lean=13)),
        K(16, 'inout', **REST_FULL),
    ]),
    # Cleaver Rush: four strokes on ticks 6, 12, 18 and 26 (down-right, up-left, flat sweep, then the line).
    'ra_cleaver_rush': dict(layer='full', length=30, frames={'r': 'body'}, phases={'antic': 4, 'contact': 26, 'recovery_end': 30}, keys=[
        K(0),
        K(4, 'inout', arm_r=A((-0.06, 0.24, 0.46), pole=(0.8, 0.2, -0.6), roll=-30), arm_l=A((-0.26, 0.22, -0.04), pole=(-0.8, -0.4, -1.0)),
          chest=S(yaw=-18, lean=-4), head=S(yaw=12), root=R(off=(0, 0, -0.04)), leg_r=L((0.18, -0.06, 0)), leg_l=L((-0.18, 0.08, 0))),
        K(6, 'snap', arm_r=A((0.44, 0.40, -0.22), pole=(0.6, -0.6, -0.8), roll=-40), chest=S(yaw=20, lean=8), head=S(yaw=-10)),
        K(10, 'out', arm_r=A((0.42, 0.14, -0.30)), chest=S(yaw=16, lean=6)),
        K(12, 'snap', arm_r=A((-0.10, 0.44, 0.40), pole=(0.9, -0.2, -0.5), roll=-50), chest=S(yaw=-16, lean=2), head=S(yaw=10)),
        K(16, 'inout', arm_r=A((0.48, 0.08, 0.12), pole=(0.4, -1.0, -0.3), roll=-10), chest=S(yaw=26, lean=4), head=S(yaw=-14)),
        K(18, 'snap', arm_r=A((-0.36, 0.44, 0.06), pole=(0.8, -0.3, -0.8), roll=-70), chest=S(yaw=-26, lean=8), head=S(yaw=14)),
        K(23, 'inout', arm_r=A((0.52, -0.06, 0.10), pole=(0.5, -1.0, -0.3), roll=0), chest=S(yaw=30, lean=6), torso=S(yaw=8),
          head=S(yaw=-20), root=R(off=(0, 0, -0.10))),
        K(26, 'snap', arm_r=A((-0.24, 0.55, 0.04), pole=(0.7, -0.2, -1.0), roll=-80, stretch=1.12, frame='reach'),
          chest=S(yaw=-30, lean=10), torso=S(yaw=-8, lean=4), head=S(yaw=16, lean=-4), root=R(off=(0, 0, -0.06))),
        K(28, 'back', arm_r=A((-0.24, 0.54, 0.02), stretch=1.0, frame='reach'), chest=S(yaw=-28, lean=9)),
        K(30, 'inout', **REST_FULL),
    ]),
    # ------------------------------------------------------------------ Boogie Woogie
    # The clap (quick): hands spread (antic), palms slam together in front of the chest on tick 3, a little rebound.
    'bw_clap': dict(layer='upper', length=7, phases={'antic': 2, 'contact': 3, 'recovery_end': 7}, keys=[
        K(0),
        K(2, 'out', arm_r=A((0.36, 0.30, 0.06), pole=(1.0, -0.5, -0.6), roll=-70), arm_l=A((-0.36, 0.30, 0.06), pole=(-1.0, -0.5, -0.6), roll=-70),
          chest=S(lean=-3)),
        K(3, 'snap', arm_r=A((0.03, 0.33, 0.07), pole=(1.0, -0.1, -0.9), roll=-80), arm_l=A((-0.03, 0.33, 0.07), pole=(-1.0, -0.1, -0.9), roll=-80),
          chest=S(lean=5), head=S(lean=3)),
        K(4, 'back', arm_r=A((0.04, 0.32, 0.07)), arm_l=A((-0.04, 0.32, 0.07))),
        K(7, 'inout', **REST),
    ]),
    # Brother Rush: flick a pebble, then clap / punch three times (claps 2, 11, 20; punches 6, 15, 25).
    'bw_brother_rush': dict(layer='full', length=30, frames={'r': 'body', 'l': 'body'}, phases={'antic': 1, 'contact': 25, 'recovery_end': 30}, keys=[
        K(0),
        K(1, 'out', arm_r=A((0.30, 0.46, -0.12), pole=(0.8, -0.4, -0.8), roll=-40), chest=S(yaw=-6)),
        K(2, 'snap', arm_r=A((0.03, 0.33, 0.07), pole=(1.0, -0.1, -0.9), roll=-80), arm_l=A((-0.03, 0.33, 0.07), pole=(-1.0, -0.1, -0.9), roll=-80)),
        K(4, 'inout', arm_r=A((0.36, -0.12, -0.04), pole=(0.6, -1.0, -0.2), roll=0), arm_l=A((-0.22, 0.24, 0.06), pole=(-0.8, -0.4, -1.0)),
          chest=S(yaw=20), root=R(off=(0, 0, -0.04)), leg_r=L((0.18, -0.08, 0)), leg_l=L((-0.18, 0.10, 0))),
        K(6, 'snap', arm_r=A((-0.06, 0.57, 0.0), pole=(0.6, -0.2, -1.0), roll=-90, stretch=1.1, frame='reach'), chest=S(yaw=-14, lean=6)),
        K(9, 'out', arm_r=A((0.34, 0.30, 0.06), pole=(1.0, -0.5, -0.6), roll=-70), arm_l=A((-0.34, 0.30, 0.06), pole=(-1.0, -0.5, -0.6), roll=-70),
          chest=S(yaw=0, lean=0)),
        K(11, 'snap', arm_r=A((0.03, 0.33, 0.07), roll=-80), arm_l=A((-0.03, 0.33, 0.07), roll=-80)),
        K(13, 'inout', arm_l=A((-0.36, -0.12, -0.04), pole=(-0.6, -1.0, -0.2), roll=0), arm_r=A((0.22, 0.24, 0.06), pole=(0.8, -0.4, -1.0)),
          chest=S(yaw=-20)),
        K(15, 'snap', arm_l=A((0.06, 0.57, 0.0), pole=(-0.6, -0.2, -1.0), roll=-90, stretch=1.1, frame='reach'), chest=S(yaw=14, lean=6)),
        K(18, 'out', arm_r=A((0.34, 0.30, 0.06), pole=(1.0, -0.5, -0.6), roll=-70), arm_l=A((-0.34, 0.30, 0.06), pole=(-1.0, -0.5, -0.6), roll=-70),
          chest=S(yaw=0, lean=0)),
        K(20, 'snap', arm_r=A((0.03, 0.33, 0.07), roll=-80), arm_l=A((-0.03, 0.33, 0.07), roll=-80)),
        K(23, 'inout', arm_r=A((0.40, -0.18, -0.10), pole=(0.6, -1.0, -0.2), roll=0), arm_l=A((-0.24, 0.24, 0.04), pole=(-0.8, -0.4, -1.0)),
          chest=S(yaw=28, lean=4), torso=S(yaw=8), root=R(off=(0, 0, -0.10))),
        K(25, 'snap', arm_r=A((-0.08, 0.57, 0.04), pole=(0.6, -0.2, -1.0), roll=-90, stretch=1.15, frame='reach'),
          chest=S(yaw=-22, lean=10), torso=S(yaw=-6, lean=4), root=R(off=(0, 0, -0.05))),
        K(27, 'back', arm_r=A((-0.08, 0.56, 0.03), stretch=1.0, frame='reach'), chest=S(yaw=-20, lean=9)),
        K(30, 'inout', **REST_FULL),
    ]),
    # ------------------------------------------------------------------ Cursed Spirit Manipulation
    # Absorb: palm out to the curse (antic 4), fingers close and draw it in (contact 6), fist to the mouth to swallow.
    'sm_absorb': dict(layer='upper', length=14, frames={'r': 'body'}, phases={'antic': 4, 'contact': 6, 'recovery_end': 14}, keys=[
        K(0),
        K(4, 'inout', arm_r=A((-0.02, 0.55, 0.02), pole=(0.7, -0.2, -1.0), roll=-90, frame='reach'), chest=S(yaw=-6, lean=3), head=S(lean=-2)),
        K(6, 'snap', arm_r=A((0.02, 0.46, 0.06), roll=-60, frame='reach'), chest=S(yaw=-4, lean=-2)),
        K(10, 'inout', arm_r=A((0.06, 0.24, 0.38), pole=(1.0, -0.3, -0.8), roll=-60, frame='chest'), head=S(lean=-6)),
        K(12, 'inout', arm_r=A((0.06, 0.25, 0.39), frame='chest'), head=S(lean=-8)),
        K(14, 'inout', **REST),
    ]),
    # Release: palm up at the chest (antic 3), turned and thrust down-forward to open the rift (contact 4).
    'sm_release': dict(layer='upper', length=10, frames={'r': 'body'}, phases={'antic': 3, 'contact': 4, 'recovery_end': 10}, keys=[
        K(0),
        K(3, 'inout', arm_r=A((0.12, 0.30, 0.0), pole=(1.0, -0.3, -0.6), roll=80), chest=S(lean=-2)),
        K(4, 'snap', arm_r=A((0.04, 0.52, -0.18), pole=(0.8, -0.2, -1.0), roll=-80, frame='reach'), chest=S(lean=8), head=S(lean=6)),
        K(6, 'back', arm_r=A((0.04, 0.51, -0.17), frame='reach')),
        K(10, 'inout', **REST),
    ]),
    # Roster swap: the palm turns up, the ball rolls over in it (contact 3).
    'sm_cycle': dict(layer='upper', length=8, phases={'antic': 2, 'contact': 3, 'recovery_end': 8}, keys=[
        K(0),
        K(2, 'inout', arm_r=A((0.12, 0.34, 0.02), pole=(1.0, -0.3, -0.6), roll=80), head=S(lean=6)),
        K(3, 'snap', arm_r=A((0.12, 0.35, 0.04), roll=-40)),
        K(5, 'inout', arm_r=A((0.12, 0.34, 0.03), roll=60)),
        K(8, 'inout', **REST),
    ]),
    # Prism Serpent: crouch and spring as the serpent surges up underneath (contact 6).
    'sm_mount': dict(layer='full', length=12, phases={'antic': 4, 'contact': 6, 'recovery_end': 12}, keys=[
        K(0),
        K(4, 'inout', root=R(off=(0, 0, -0.16), lean=6), chest=S(lean=12), head=S(lean=-10),
          arm_r=A((0.30, 0.20, -0.30)), arm_l=A((-0.30, 0.20, -0.30)),
          leg_r=L((0.18, 0.04, 0), pole=(0.3, 1, 0)), leg_l=L((-0.18, -0.04, 0), pole=(-0.3, 1, 0))),
        K(6, 'snap', root=R(off=(0, 0, 0.06)), chest=S(lean=-6), head=S(lean=-4),
          arm_r=A((0.50, 0.10, 0.10), pole=(0.6, -1.0, -0.3)), arm_l=A((-0.50, 0.10, 0.10), pole=(-0.6, -1.0, -0.3))),
        K(12, 'inout', **REST_FULL),
    ]),
    # Uzumaki (cutscene): the right palm raised before the face as the curses pour out (to 28), drawn back, then
    # driven straight out on tick 32.
    'sm_uzumaki': dict(layer='full', length=44, frames={'r': 'body'}, phases={'antic': 6, 'gather': 28, 'contact': 32, 'recovery_end': 44}, keys=[
        K(0),
        K(6, 'out', arm_r=A((0.10, 0.36, 0.40), pole=(1.0, -0.3, -0.4), roll=90), arm_l=A((-0.30, 0.10, -0.18), pole=(-0.8, -0.6, -0.6)),
          chest=S(lean=-4), head=S(lean=-6), leg_r=L((0.18, -0.06, 0)), leg_l=L((-0.18, 0.08, 0))),
        K(18, 'inout', arm_r=A((0.10, 0.38, 0.42)), chest=S(lean=-5), shake={'amp': 0.5}),
        K(28, 'inout', arm_r=A((0.10, 0.37, 0.41)), chest=S(lean=-6), shake={'amp': 0.9}),
        K(30, 'in', arm_r=A((0.22, 0.10, 0.16), pole=(0.8, -0.6, -0.6), roll=-40), chest=S(yaw=14, lean=-2), root=R(off=(0, 0, -0.06)),
          shake={'amp': 0.0}),
        K(32, 'snap', arm_r=A((-0.06, 0.57, 0.04), pole=(0.6, -0.2, -1.0), roll=-90, stretch=1.12, frame='reach'),
          arm_l=A((-0.44, -0.16, -0.12), pole=(-0.3, -1.0, -0.4)), chest=S(yaw=-12, lean=10), torso=S(yaw=-4, lean=4),
          head=S(yaw=6, lean=-4), root=R(off=(0, 0, -0.08))),
        K(36, 'back', arm_r=A((-0.06, 0.56, 0.03), stretch=1.0, frame='reach'), chest=S(yaw=-10, lean=9)),
        K(44, 'inout', **REST_FULL),
    ]),
}
