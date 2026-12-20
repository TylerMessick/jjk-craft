"""M5 (m5-c) cast clips: Blood Manipulation, Disaster Flames, Idle Transfiguration. Same units as clips.py
(chest frame: X right, Y forward, Z up; ticks at 20/s). Merged into clips.CLIPS at the end of clips.py."""
from ef_anim import K, S, R, A, L

REST_R = (0.40, -0.02, -0.285)
REST_L = (-0.40, -0.02, -0.285)
POLE_R = (0.25, -1.0, 0.0)
POLE_L = (-0.25, -1.0, 0.0)
REST = dict(arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0), chest=S(0, 0, 0), head=S(0, 0, 0))
REST_FULL = dict(REST, torso=S(0, 0, 0), root=R(off=(0, 0, 0)), leg_r=L((0.125, 0, 0)), leg_l=L((-0.125, 0, 0)))

CLIPS_M5C = {
    # ------------------------------------------------------------------ Blood Manipulation
    # Piercing Blood charge (loop, 24t): palms facing a hand's width apart in front of the chest, elbows out, the
    # shoulders hunched over the compressing ball; a slow squeeze in and out.
    'piercing_blood_charge': dict(layer='upper', length=24, loop=True, phases={'loop': 24}, keys=[
        K(0, arm_r=A((0.075, 0.30, 0.04), pole=(1.0, -0.1, -0.7), roll=-75), arm_l=A((-0.075, 0.30, 0.04), pole=(-1.0, -0.1, -0.7), roll=-75),
          chest=S(lean=7), head=S(lean=6)),
        K(12, 'inout', arm_r=A((0.06, 0.31, 0.045)), arm_l=A((-0.06, 0.31, 0.045)), chest=S(lean=8), head=S(lean=7)),
        K(24, 'inout', arm_r=A((0.075, 0.30, 0.04)), arm_l=A((-0.075, 0.30, 0.04)), chest=S(lean=7), head=S(lean=6)),
    ]),
    # Fire (12t): both palms thrust straight out together (contact 2), the chest snaps forward, then a recoil.
    'piercing_blood_fire': dict(layer='upper', length=12, frames={'r': 'body', 'l': 'body'},
                                phases={'antic': 1, 'contact': 2, 'recovery_end': 12}, keys=[
        K(0, arm_r=A((0.075, 0.30, 0.04), pole=(1.0, -0.1, -0.7), roll=-75), arm_l=A((-0.075, 0.30, 0.04), pole=(-1.0, -0.1, -0.7), roll=-75),
          chest=S(lean=7), head=S(lean=6)),
        K(1, 'in', arm_r=A((0.07, 0.24, 0.05)), arm_l=A((-0.07, 0.24, 0.05)), chest=S(lean=4)),
        K(2, 'snap', arm_r=A((0.06, 0.62, 0.10), pole=(0.9, -0.2, -0.8), roll=-80, stretch=1.08),
          arm_l=A((-0.06, 0.62, 0.10), pole=(-0.9, -0.2, -0.8), roll=-80, stretch=1.08), chest=S(lean=10), head=S(lean=2)),
        K(4, 'back', arm_r=A((0.06, 0.55, 0.12), stretch=1.0), arm_l=A((-0.06, 0.55, 0.12), stretch=1.0), chest=S(lean=-2)),
        K(12, 'inout', **REST),
    ]),
    # Slicing Exorcism (12t): arms cross at the chest (antic 3), then both hands fling outward and forward (contact 4).
    'slicing_exorcism': dict(layer='upper', length=12, phases={'antic': 3, 'contact': 4, 'recovery_end': 12}, keys=[
        K(0),
        K(3, 'inout', arm_r=A((-0.12, 0.26, 0.06), pole=(1.0, -0.3, -0.5), roll=-40), arm_l=A((0.12, 0.24, 0.02), pole=(-1.0, -0.3, -0.5), roll=-40),
          chest=S(lean=8), head=S(lean=4)),
        K(4, 'snap', arm_r=A((0.48, 0.36, 0.06), pole=(0.6, -0.4, -1.0), roll=10), arm_l=A((-0.48, 0.36, 0.04), pole=(-0.6, -0.4, -1.0), roll=10),
          chest=S(lean=-4), head=S(lean=-2)),
        K(6, 'back', arm_r=A((0.50, 0.32, 0.02)), arm_l=A((-0.50, 0.32, 0.0))),
        K(12, 'inout', **REST),
    ]),
    # Flowing Red Scale (16t): fists draw in to the chest, shoulders tense, chin down (contact 7), then a slow release.
    'flowing_red_scale': dict(layer='upper', length=16, phases={'antic': 5, 'contact': 7, 'recovery_end': 16}, keys=[
        K(0),
        K(5, 'inout', arm_r=A((0.24, 0.16, -0.06), pole=(1.0, -0.6, -0.4), roll=-30), arm_l=A((-0.24, 0.16, -0.06), pole=(-1.0, -0.6, -0.4), roll=-30),
          chest=S(lean=9), head=S(lean=12)),
        K(7, 'snap', arm_r=A((0.26, 0.10, -0.12)), arm_l=A((-0.26, 0.10, -0.12)), chest=S(lean=-6), head=S(lean=-4), shake={'amp': 0.6}),
        K(10, 'out', chest=S(lean=-3), head=S(lean=-2), shake={'amp': 0.0}),
        K(16, 'inout', **REST),
    ]),
    # Supernova (34t, full): arms swing wide and low (antic), the hands open upward as the orbs form (contact 8), held
    # through the orbit, then the fists clench and pull in (26) as the orbs burst.
    'supernova': dict(layer='full', length=34, frames={'r': 'body', 'l': 'body'}, phases={'antic': 6, 'contact': 8, 'burst': 26, 'recovery_end': 34}, keys=[
        K(0),
        K(6, 'inout', arm_r=A((0.52, 0.10, -0.25), pole=(0.6, -0.8, -0.6), roll=20), arm_l=A((-0.52, 0.10, -0.25), pole=(-0.6, -0.8, -0.6), roll=20),
          chest=S(lean=6), root=R(off=(0, 0, -0.05)), leg_r=L((0.2, 0, 0)), leg_l=L((-0.2, 0, 0))),
        K(8, 'snap', arm_r=A((0.56, 0.18, 0.02), pole=(0.6, -0.6, -1.0), roll=-60), arm_l=A((-0.56, 0.18, 0.02), pole=(-0.6, -0.6, -1.0), roll=-60),
          chest=S(lean=-4), head=S(lean=-6), root=R(off=(0, 0, -0.03))),
        K(24, 'inout', arm_r=A((0.55, 0.20, 0.06)), arm_l=A((-0.55, 0.20, 0.06)), chest=S(lean=-5)),
        K(26, 'snap', arm_r=A((0.30, 0.18, -0.12), pole=(1.0, -0.5, -0.5), roll=-20), arm_l=A((-0.30, 0.18, -0.12), pole=(-1.0, -0.5, -0.5), roll=-20),
          chest=S(lean=10), head=S(lean=8), root=R(off=(0, 0, -0.08)), shake={'amp': 0.8}),
        K(28, 'out', chest=S(lean=6), shake={'amp': 0.0}),
        K(34, 'inout', **REST_FULL),
    ]),
    # ------------------------------------------------------------------ Disaster Flames
    # Ember Insects (12t): right hand rises palm up to the shoulder (antic 3), fingers flick open (contact 4).
    'ember_insects': dict(layer='upper', length=12, phases={'antic': 3, 'contact': 4, 'recovery_end': 12}, keys=[
        K(0),
        K(3, 'inout', arm_r=A((0.30, 0.18, 0.10), pole=(0.7, -0.6, -0.8), roll=-120), chest=S(yaw=10, lean=-2), head=S(yaw=-8)),
        K(4, 'snap', arm_r=A((0.32, 0.30, 0.22), pole=(0.7, -0.4, -1.0), roll=-150), chest=S(yaw=6, lean=-4), head=S(yaw=-4, lean=-3)),
        K(6, 'back', arm_r=A((0.32, 0.32, 0.20))),
        K(12, 'inout', **REST),
    ]),
    # Volcano (18t, full): a crouch with the right palm raised (antic 5), then the palm slams the ground (contact 7).
    'volcano': dict(layer='full', length=18, frames={'r': 'body'}, phases={'antic': 5, 'contact': 7, 'recovery_end': 18}, keys=[
        K(0),
        K(5, 'inout', arm_r=A((0.30, 0.10, 0.25), pole=(0.6, -0.8, -0.4), roll=-60), chest=S(lean=6), root=R(off=(0, 0, -0.10)),
          leg_r=L((0.2, -0.05, 0)), leg_l=L((-0.18, 0.08, 0))),
        K(7, 'snap', arm_r=A((0.18, 0.40, -0.55), pole=(0.6, -0.4, -1.0), roll=-90, stretch=1.1, frame='reach'), chest=S(lean=30), torso=S(lean=10),
          head=S(lean=-20), root=R(off=(0, 0, -0.38)), leg_r=L((0.22, -0.1, 0), pole=(0.3, 1, 0)), leg_l=L((-0.2, 0.12, 0), pole=(-0.3, 1, 0)), shake={'amp': 1.0}),
        K(10, 'out', chest=S(lean=26), root=R(off=(0, 0, -0.34)), shake={'amp': 0.0}),
        K(18, 'inout', **REST_FULL),
    ]),
    # Flame Breath (loop, 20t): chest and head pushed forward, mouth to the target, hands down and back.
    'flame_breath': dict(layer='upper', length=20, loop=True, phases={'loop': 20}, keys=[
        K(0, arm_r=A((0.42, -0.14, -0.26), pole=(0.3, -1, 0)), arm_l=A((-0.42, -0.14, -0.26), pole=(-0.3, -1, 0)), chest=S(lean=12), head=S(lean=-8)),
        K(10, 'inout', chest=S(lean=13), head=S(lean=-9), shake={'amp': 0.3}),
        K(20, 'inout', chest=S(lean=12), head=S(lean=-8), shake={'amp': 0.0}),
    ]),
    # Maximum: Meteor (40t, full): the right hand rises slowly overhead, open palm to the sky (contact 10, the meteor
    # forms), held, then swept down toward the target (30).
    'maximum_meteor': dict(layer='full', length=40, frames={'r': 'body'}, phases={'antic': 8, 'contact': 10, 'drop': 30, 'recovery_end': 40}, keys=[
        K(0),
        K(8, 'inout', arm_r=A((0.30, 0.10, 0.60), pole=(0.8, -0.2, -0.6), roll=-140), chest=S(lean=-8), head=S(lean=-20)),
        K(10, 'out', arm_r=A((0.28, 0.12, 0.66), roll=-150), chest=S(lean=-10), head=S(lean=-26)),
        K(28, 'inout', arm_r=A((0.28, 0.14, 0.66)), chest=S(lean=-10), head=S(lean=-24)),
        K(30, 'snap', arm_r=A((0.10, 0.55, 0.10), pole=(0.7, -0.3, -1.0), roll=-90, frame='reach'), chest=S(lean=8), head=S(lean=0), shake={'amp': 0.6}),
        K(33, 'out', shake={'amp': 0.0}),
        K(40, 'inout', **REST_FULL),
    ]),
    # ------------------------------------------------------------------ Idle Transfiguration
    # Soul Touch (14t, full): heavy-melee class: right palm draws back to the hip (antic 5), drives forward open (contact
    # 6), the body following through over the front foot.
    'soul_touch': dict(layer='full', length=14, frames={'r': 'body'}, phases={'antic': 5, 'contact': 6, 'recovery_end': 14}, keys=[
        K(0),
        K(5, 'inout', arm_r=A((0.34, -0.20, -0.10), pole=(0.4, -1.0, -0.3), roll=-90), arm_l=A((-0.20, 0.30, 0.02), pole=(-0.7, -0.3, -1.0)),
          chest=S(yaw=24, lean=4), torso=S(yaw=10), root=R(off=(0, 0, -0.06)), leg_r=L((0.17, -0.12, 0)), leg_l=L((-0.17, 0.12, 0))),
        K(6, 'snap', arm_r=A((-0.02, 0.57, 0.04), pole=(0.6, -0.3, -1.0), roll=-90, stretch=1.12, frame='reach'), arm_l=A((-0.40, -0.10, -0.20)),
          chest=S(yaw=-16, lean=10), torso=S(yaw=-6, lean=4), head=S(lean=-4), root=R(off=(0, 0, -0.08))),
        K(8, 'back', arm_r=A((-0.02, 0.56, 0.05), stretch=1.0, frame='reach'), chest=S(yaw=-14, lean=8)),
        K(14, 'inout', **REST_FULL),
    ]),
    # Transfigure (14t): the right hand reaches out and grips (antic 4, contact 5: the fingers close on the head).
    'transfigure': dict(layer='upper', length=14, frames={'r': 'body'}, phases={'antic': 4, 'contact': 5, 'recovery_end': 14}, keys=[
        K(0),
        K(4, 'inout', arm_r=A((0.10, 0.50, 0.18), pole=(0.6, -0.3, -1.0), roll=-30, frame='reach'), chest=S(lean=6)),
        K(5, 'snap', arm_r=A((0.08, 0.53, 0.20), roll=-10, frame='reach'), chest=S(lean=8), head=S(lean=6)),
        K(10, 'inout', arm_r=A((0.08, 0.52, 0.22), frame='reach'), chest=S(lean=7)),
        K(14, 'inout', **REST),
    ]),
    # Isomer launch (14t): the right arm sweeps from the left hip out toward the target (contact 5).
    'isomer_launch': dict(layer='upper', length=14, frames={'r': 'body'}, phases={'antic': 4, 'contact': 5, 'recovery_end': 14}, keys=[
        K(0),
        K(4, 'inout', arm_r=A((-0.20, 0.20, -0.15), pole=(0.6, -0.6, -0.8), roll=-20), chest=S(yaw=30, lean=4)),
        K(5, 'snap', arm_r=A((0.20, 0.56, 0.10), pole=(0.6, -0.3, -1.0), roll=-60, frame='reach'), chest=S(yaw=-18, lean=6)),
        K(7, 'back', arm_r=A((0.22, 0.54, 0.08), frame='reach')),
        K(14, 'inout', **REST),
    ]),
    # Body Repel (12t): a twitch through the shoulders, arms flexing out as the flesh reshapes (contact 5).
    'body_repel': dict(layer='upper', length=12, phases={'antic': 3, 'contact': 5, 'recovery_end': 12}, keys=[
        K(0),
        K(3, 'inout', arm_r=A((0.30, 0.14, -0.10), pole=(1.0, -0.4, -0.4)), arm_l=A((-0.30, 0.14, -0.10), pole=(-1.0, -0.4, -0.4)),
          chest=S(lean=10, side=6), head=S(lean=10, side=-8)),
        K(5, 'snap', arm_r=A((0.52, 0.06, -0.16)), arm_l=A((-0.52, 0.06, -0.16)), chest=S(lean=-6, side=-4), head=S(lean=-8, side=6), shake={'amp': 0.7}),
        K(7, 'out', chest=S(lean=-3), shake={'amp': 0.0}),
        K(12, 'inout', **REST),
    ]),
    # Spirit Body (30t, full): the body folds inward (arms wrap the torso, knees bend, head down) to 8, then unfolds
    # wide and tall (12), settling into a heavy stance.
    'spirit_body': dict(layer='full', length=30, phases={'antic': 6, 'contact': 8, 'recovery_end': 30}, keys=[
        K(0),
        K(8, 'in', arm_r=A((-0.16, 0.18, -0.02), pole=(1.0, 0.2, -0.4), roll=-40), arm_l=A((0.16, 0.16, -0.04), pole=(-1.0, 0.2, -0.4), roll=-40),
          chest=S(lean=26), torso=S(lean=14), head=S(lean=24), root=R(off=(0, 0, -0.30)),
          leg_r=L((0.16, 0.02, 0), pole=(0.3, 1, 0)), leg_l=L((-0.16, 0.02, 0), pole=(-0.3, 1, 0)), shake={'amp': 0.8}),
        K(12, 'out3', arm_r=A((0.56, 0.10, 0.10), pole=(0.6, -0.6, -1.0), roll=-30), arm_l=A((-0.56, 0.10, 0.10), pole=(-0.6, -0.6, -1.0), roll=-30),
          chest=S(lean=-14), torso=S(lean=-4), head=S(lean=-18), root=R(off=(0, 0, 0.02)), leg_r=L((0.24, 0, 0)), leg_l=L((-0.24, 0, 0)), shake={'amp': 0.0}),
        K(18, 'inout', arm_r=A((0.46, 0.10, -0.18)), arm_l=A((-0.46, 0.10, -0.18)), chest=S(lean=4), head=S(lean=2), root=R(off=(0, 0, -0.06))),
        K(30, 'inout', **REST_FULL),
    ]),
}
