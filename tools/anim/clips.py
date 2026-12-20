"""Cast clips for Jujutsu Craft (Epic Fight biped). Edit here, then run: python3 tools/anim/ef_anim.py

Units and frames
  ticks: 20 per second. K(tick, ease, ...) sets the pose reached AT that tick; ease shapes the segment into it
         (lin, in, in3, out, out3, snap = anime contact, back = overshoot then settle, inout).
  spine: S(yaw, lean, side) degrees; yaw + turns right, lean + bends forward, side + bends right.
  root:  R(off=(x, y, z), ...) metres + degrees; only the vertical offset reaches the game in full-body clips.
  arms:  A(hand, pole, roll, stretch). hand = IK target of the fist in the arm's frame:
         'chest' frame (default) rides the chest; 'body' frame ignores spine twist (use it for aiming).
         Origin = chest joint (1.11 m above the feet); shoulders at (+-0.375, 0, 0.28), neck at (0, 0, 0.40),
         face front at y = 0.25, rest fists at (+-0.40, -0.02, -0.285). Reach from the shoulder: 0.57 m.
         pole = direction the elbow points. X = character's right, Y = forward, Z = up.
  legs:  L(foot, pole) sole target on the ground plane (rest feet at x = +-0.125).
Timing comes from the Design tab's timing table (antic / contact / recovery in ticks).
layer: 'upper' = upper body only over the current walk/idle (composite layer, upper_joints mask),
       'full'  = whole body (base layer).
"""
from ef_anim import K, S, R, A, L

REST_R = (0.40, -0.02, -0.285)
REST_L = (-0.40, -0.02, -0.285)
POLE_R = (0.25, -1.0, 0.0)
POLE_L = (-0.25, -1.0, 0.0)

CLIPS = {
    # ------------------------------------------------------------------ Gojo
    # Quick technique: antic 3, contact 1, hold, recovery 4. Right hand rises to the chest, index+middle up.
    'cast_infinity': dict(layer='upper', length=11, phases={'antic': 3, 'contact': 4, 'recovery_end': 11}, keys=[
        K(0),
        K(3, 'inout', arm_r=A((0.43, -0.09, -0.33), pole=(0.35, -1.0, -0.2)), chest=S(yaw=8, lean=-3),
          head=S(lean=-2), arm_l=A((-0.41, 0.02, -0.29))),
        K(4, 'snap', arm_r=A((0.07, 0.27, 0.22), pole=(0.5, 0.5, -1.0), roll=-30), chest=S(yaw=-9, lean=5),
          head=S(lean=7, yaw=-4), arm_l=A((-0.42, -0.06, -0.29))),
        K(5.5, 'back', arm_r=A((0.08, 0.28, 0.24)), chest=S(yaw=-7, lean=4)),
        K(7, 'inout', arm_r=A((0.08, 0.27, 0.23))),
        K(11, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L), chest=S(0, 0, 0), head=S(0, 0, 0)),
    ]),
    # Quick technique (Design tab quick class): antic 3, contact 1, recovery 4. Two-finger point forward.
    'blue_tap': dict(layer='upper', length=8, frames={'r': 'body'},
                     phases={'antic': 3, 'contact': 4, 'recovery_end': 8}, keys=[
        K(0),
        K(3, 'inout', arm_r=A((0.36, 0.06, 0.22), pole=(0.4, -0.2, -1.0), roll=-30), chest=S(yaw=12, lean=-2),
          arm_l=A((-0.34, 0.12, -0.24), pole=(-0.6, -0.4, -1.0))),
        K(4, 'snap', arm_r=A((-0.07, 0.56, -0.03), pole=(0.6, -0.2, -1.0), roll=-80, frame='reach'),
          chest=S(yaw=-10, lean=5),
          head=S(lean=-2), arm_l=A((-0.40, -0.10, -0.28), pole=POLE_L)),
        K(5, 'back', arm_r=A((-0.07, 0.555, -0.04), frame='reach')),
        K(8, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L), chest=S(0, 0, 0), head=S(0, 0, 0)),
    ]),
    # Looping hold: right arm pointing, left hand steadying the right wrist. 30-tick breath cycle.
    'blue_hold': dict(layer='upper', length=30, loop=True, frames={'r': 'body'},
                      phases={'loop': 30}, keys=[
        K(0, arm_r=A((-0.14, 0.53, -0.06), pole=(0.7, -0.1, -1.0), roll=-80, frame='reach'),
          arm_l=A(('on_r', 0.62, (-0.015, 0.0, -0.035)), pole=(-0.8, -0.3, -1.0), roll=40),
          chest=S(yaw=12, lean=8), torso=S(yaw=4, lean=2), head=S(yaw=-14, lean=-6)),
        K(15, 'inout', arm_r=A((-0.14, 0.53, -0.03), frame='reach'), chest=S(yaw=13, lean=5),
          torso=S(yaw=4, lean=1), head=S(yaw=-14, lean=-3.5)),
        K(30, 'inout', arm_r=A((-0.14, 0.53, -0.06), frame='reach'), chest=S(yaw=12, lean=8),
          torso=S(yaw=4, lean=2), head=S(yaw=-14, lean=-6)),
    ]),
    # Charged technique: 16-tick charge (hand drawn back, fingers crossed), 2-tick thrust, 10-tick recovery.
    'red_charge': dict(layer='full', length=28, frames={'r': 'body', 'l': 'body'},
                       phases={'charge_end': 16, 'contact': 18, 'recovery_end': 28}, keys=[
        K(0),
        K(5, 'out', arm_r=A((0.38, -0.22, -0.02), pole=(0.3, -1.0, -0.4), roll=-30),
          arm_l=A((-0.12, 0.42, 0.04), pole=(-0.6, -0.2, -1.0), roll=20),
          chest=S(yaw=26, lean=-3), torso=S(yaw=10), head=S(yaw=-30, lean=-2),
          root=R(off=(0, 0, -0.06)), leg_r=L((0.17, -0.06, 0)), leg_l=L((-0.17, 0.06, 0))),
        K(16, 'inout', arm_r=A((0.39, -0.27, 0.03)), chest=S(yaw=32, lean=-5), torso=S(yaw=12),
          head=S(yaw=-38, lean=-3), root=R(off=(0, 0, -0.09)), shake={'amp': 1.0}),
        K(18, 'snap', arm_r=A((-0.10, 0.56, -0.03), pole=(0.5, -0.3, -1.0), roll=-80, stretch=1.12, frame='reach'),
          arm_l=A((-0.40, -0.18, -0.10), pole=(-0.3, -1.0, -0.4), roll=0),
          chest=S(yaw=-20, lean=10), torso=S(yaw=-8, lean=4), head=S(yaw=12, lean=-6),
          root=R(off=(0, 0, -0.06)), shake={'amp': 0.0}),
        K(20, 'back', arm_r=A((-0.10, 0.555, -0.02), stretch=1.0, frame='reach'), chest=S(yaw=-18, lean=9)),
        K(23, 'inout', arm_r=A((0.24, 0.42, 0.0), pole=(0.6, -0.4, -1.0), roll=-40),
          arm_l=A((-0.40, -0.06, -0.22)), chest=S(yaw=-8, lean=4), torso=S(yaw=-3, lean=1),
          head=S(yaw=4, lean=-2), root=R(off=(0, 0, -0.03))),
        K(28, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0),
          chest=S(0, 0, 0), torso=S(0, 0, 0), head=S(0, 0, 0), root=R(off=(0, 0, 0)),
          leg_r=L((0.125, 0, 0)), leg_l=L((-0.125, 0, 0))),
    ]),
    # Both arms sweep up and out: antic 4 (arms cross low, crouch), sweep 3, hold, recovery.
    'maximum_blue': dict(layer='full', length=14, frames={'r': 'body', 'l': 'body'},
                         phases={'antic': 4, 'contact': 7, 'recovery_end': 14}, keys=[
        K(0),
        K(4, 'inout', arm_r=A((-0.10, 0.26, -0.22), pole=(0.8, -0.1, -1.0), roll=20),
          arm_l=A((0.10, 0.22, -0.26), pole=(-0.8, -0.1, -1.0), roll=20),
          chest=S(lean=12), torso=S(lean=4), head=S(lean=10), root=R(off=(0, 0, -0.08)),
          leg_r=L((0.17, 0.0, 0)), leg_l=L((-0.17, 0.0, 0))),
        K(7, 'snap', arm_r=A((0.34, 0.12, 0.43), pole=(1.0, -0.6, -0.8), roll=-40, frame='reach'),
          arm_l=A((-0.34, 0.12, 0.43), pole=(-1.0, -0.6, -0.8), roll=-40, frame='reach'),
          chest=S(lean=-12), torso=S(lean=-3), head=S(lean=-14), root=R(off=(0, 0, 0.0))),
        K(9, 'back', arm_r=A((0.35, 0.13, 0.42), frame='reach'), arm_l=A((-0.35, 0.13, 0.42), frame='reach'),
          chest=S(lean=-10)),
        K(11, 'inout', arm_r=A((0.40, 0.10, -0.05), frame='reach'), arm_l=A((-0.40, 0.10, -0.05), frame='reach'),
          chest=S(lean=-4),
          head=S(lean=-4)),
        K(14, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0),
          chest=S(0, 0, 0), torso=S(0, 0, 0), head=S(0, 0, 0), leg_r=L((0.125, 0, 0)), leg_l=L((-0.125, 0, 0))),
    ]),
    # ~40 ticks: gather (antic), left hand out to the side (Blue), right hand out to the other side (Red),
    # charge, bring both together in front, small wind-back, flick forward with the right hand, recover.
    'hollow_purple': dict(layer='full', length=42, frames={'r': 'body', 'l': 'body'},
                          phases={'antic': 6, 'arms_out': 14, 'together': 28, 'contact': 34, 'recovery_end': 42},
                          keys=[
        K(0),
        K(6, 'inout', arm_r=A((0.16, 0.22, -0.06), pole=(0.8, -0.3, -1.0), roll=-20),
          arm_l=A((-0.16, 0.22, -0.06), pole=(-0.8, -0.3, -1.0), roll=-20),
          chest=S(lean=10), torso=S(lean=3), head=S(lean=12), root=R(off=(0, 0, -0.05)),
          leg_r=L((0.18, -0.02, 0)), leg_l=L((-0.18, 0.02, 0))),
        K(14, 'out3', arm_r=A((0.54, 0.14, 0.04), pole=(0.3, -1.0, -0.5), roll=-60, frame='reach'),
          arm_l=A((-0.54, 0.14, 0.04), pole=(-0.3, -1.0, -0.5), roll=-60, frame='reach'),
          chest=S(lean=-4), torso=S(lean=0), head=S(lean=-2), root=R(off=(0, 0, -0.03))),
        K(22, 'inout', arm_r=A((0.53, 0.17, 0.07), frame='reach'), arm_l=A((-0.53, 0.17, 0.07), frame='reach'),
          chest=S(lean=-6),
          shake={'amp': 0.8}),
        K(28, 'out', arm_r=A((0.05, 0.43, 0.14), pole=(0.9, -0.2, -1.0), roll=-60),
          arm_l=A((-0.05, 0.42, 0.12), pole=(-0.9, -0.2, -1.0), roll=-60),
          chest=S(lean=6), torso=S(lean=2), head=S(lean=4), shake={'amp': 0.6}),
        K(32, 'inout', arm_r=A((0.10, 0.30, 0.18), pole=(0.7, -0.5, -1.0)), chest=S(yaw=8, lean=2),
          head=S(yaw=-6), root=R(off=(0, 0, -0.06)), shake={'amp': 1.0}),
        K(34, 'snap', arm_r=A((-0.10, 0.56, -0.02), pole=(0.6, -0.2, -1.0), roll=-80, stretch=1.1, frame='reach'),
          arm_l=A((-0.24, 0.30, -0.02), pole=(-0.8, -0.4, -1.0)),
          chest=S(yaw=-12, lean=9), torso=S(yaw=-4, lean=3), head=S(yaw=8, lean=-4),
          root=R(off=(0, 0, -0.04)), shake={'amp': 0.0}),
        K(36, 'back', arm_r=A((-0.10, 0.555, 0.0), stretch=1.0, frame='reach'), chest=S(yaw=-10, lean=8)),
        K(42, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0),
          chest=S(0, 0, 0), torso=S(0, 0, 0), head=S(0, 0, 0), root=R(off=(0, 0, 0)),
          leg_r=L((0.125, 0, 0)), leg_l=L((-0.125, 0, 0))),
    ]),
    # ------------------------------------------------------------------ Megumi
    # Summon with hand sign: hands meet in front of the chest and hold (10t), release (6t).
    'sign_summon': dict(layer='upper', length=16, phases={'sign': 3, 'release': 10, 'recovery_end': 16}, keys=[
        K(0),
        K(3, 'back', arm_r=A((0.035, 0.30, 0.08), pole=(1.0, -0.1, -0.9), roll=-70),
          arm_l=A((-0.035, 0.30, 0.08), pole=(-1.0, -0.1, -0.9), roll=-70),
          chest=S(lean=4), head=S(lean=8)),
        K(10, 'inout', arm_r=A((0.035, 0.32, 0.09)), arm_l=A((-0.035, 0.32, 0.09)), chest=S(lean=5),
          head=S(lean=9)),
        K(13, 'out', arm_r=A((0.30, 0.24, -0.10), pole=(0.8, -0.5, -1.0), roll=-20),
          arm_l=A((-0.30, 0.24, -0.10), pole=(-0.8, -0.5, -1.0), roll=-20), chest=S(lean=1), head=S(lean=2)),
        K(16, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0),
          chest=S(0, 0, 0), head=S(0, 0, 0)),
    ]),
    # Crouch and sink into the shadow (12t). Ends sunk; the gameplay hides the player.
    'shadow_sink': dict(layer='full', length=12, phases={'antic': 2, 'crouch': 6, 'sunk': 12}, keys=[
        K(0),
        K(2, 'out', root=R(off=(0, 0, 0.02)), chest=S(lean=-3), arm_r=A((0.44, -0.04, -0.24)),
          arm_l=A((-0.44, -0.04, -0.24))),
        K(6, 'out3', root=R(off=(0, 0, -0.34), lean=8), torso=S(lean=10), chest=S(lean=14), head=S(lean=-16),
          arm_r=A((-0.08, 0.30, -0.46), pole=(0.6, -0.4, -1.0), frame='reach'),
          arm_l=A((0.06, 0.28, -0.47), pole=(-0.6, -0.4, -1.0), frame='reach'),
          leg_r=L((0.18, 0.04, 0), pole=(0.3, 1, 0)), leg_l=L((-0.18, -0.04, 0), pole=(-0.3, 1, 0))),
        K(12, 'in', root=R(off=(0, 0, -1.02), lean=4), chest=S(lean=8), head=S(lean=-8),
          arm_r=A((0.10, 0.30, 0.30), pole=(0.8, -0.2, -1.0), frame='reach'),
          arm_l=A((-0.10, 0.30, 0.30), pole=(-0.8, -0.2, -1.0), frame='reach'),
          leg_r=L((0.18, 0.04, -0.68)), leg_l=L((-0.18, -0.04, -0.68))),
    ]),
    # ------------------------------------------------------------------ Nobara
    # Quick technique timing: antic 3 (left hand fans 3 nails, right hand winds up), contact 1 (snap), recovery 4.
    'nail_throw': dict(layer='upper', length=8, frames={'r': 'body'},
                       phases={'antic': 3, 'contact': 4, 'recovery_end': 8}, keys=[
        K(0),
        K(3, 'inout', arm_l=A((-0.08, 0.32, 0.12), pole=(-1.0, -0.2, -0.8), roll=-50),
          arm_r=A((0.36, -0.10, 0.26), pole=(0.5, -0.6, -1.0), roll=-20), chest=S(yaw=14, lean=-2),
          head=S(yaw=-10)),
        K(4, 'snap', arm_r=A((-0.22, 0.52, -0.06), pole=(0.6, -0.1, -1.0), roll=-60, stretch=1.1, frame='reach'),
          arm_l=A((-0.30, 0.16, -0.06), pole=(-0.8, -0.6, -1.0)), chest=S(yaw=-14, lean=6), head=S(yaw=8, lean=-2)),
        K(5, 'out', arm_r=A((-0.27, 0.46, -0.16), stretch=1.0, frame='reach'), chest=S(yaw=-16, lean=7)),
        K(8, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0),
          chest=S(0, 0, 0), head=S(0, 0, 0)),
    ]),
    # Quick technique: fingers snap up beside the face. antic 3, contact 1, recovery 4.
    'hairpin_snap': dict(layer='upper', length=9, phases={'antic': 3, 'contact': 4, 'recovery_end': 9}, keys=[
        K(0),
        K(3, 'inout', arm_r=A((0.30, 0.10, 0.42), pole=(1.0, -0.2, -0.9), roll=-30), chest=S(yaw=-6),
          head=S(yaw=10, side=-4)),
        K(4, 'snap', arm_r=A((0.27, 0.13, 0.58), pole=(1.0, 0.0, -0.8), roll=-60), head=S(yaw=12, side=-6)),
        K(5.5, 'back', arm_r=A((0.27, 0.14, 0.56))),
        K(9, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), chest=S(0, 0, 0), head=S(0, 0, 0)),
    ]),
    # Heavy timing: antic 5 (doll up, hammer high), contact 2 (hammer down onto the doll), recovery 7.
    'resonance_strike': dict(layer='full', length=14, phases={'antic': 5, 'contact': 7, 'recovery_end': 14}, keys=[
        K(0),
        K(3, 'out', arm_l=A((-0.06, 0.32, 0.0), pole=(-1.0, -0.2, -0.8), roll=-40),
          arm_r=A((0.42, -0.06, 0.10), pole=(0.6, -0.4, -1.0)), chest=S(lean=2), head=S(lean=8)),
        K(5, 'inout', arm_r=A((0.26, -0.04, 0.68), pole=(0.6, 1.0, 0.2), roll=-20),
          chest=S(yaw=8, lean=-9), torso=S(lean=-3), head=S(lean=6), root=R(off=(0, 0, 0.02))),
        K(7, 'snap', arm_r=A((0.02, 0.36, 0.11), pole=(0.8, -0.2, -1.0), roll=-40, stretch=1.15),
          chest=S(yaw=-6, lean=14), torso=S(lean=4), head=S(lean=14), root=R(off=(0, 0, -0.08)),
          leg_r=L((0.16, -0.03, 0)), leg_l=L((-0.16, 0.03, 0))),
        K(9, 'out', arm_r=A((0.02, 0.36, 0.10), stretch=1.0), chest=S(yaw=-5, lean=13)),
        K(14, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0),
          chest=S(0, 0, 0), torso=S(0, 0, 0), head=S(0, 0, 0), root=R(off=(0, 0, 0)),
          leg_r=L((0.125, 0, 0)), leg_l=L((-0.125, 0, 0))),
    ]),
    # Heavy reinforced melee: wind back low (antic 5), rising upward swing that launches (contact 2), recovery 7.
    'hammer_slam': dict(layer='full', length=14, frames={'r': 'body', 'l': 'body'},
                        phases={'antic': 5, 'contact': 7, 'recovery_end': 14}, keys=[
        K(0),
        K(5, 'inout', arm_r=A((0.08, -0.30, -0.47), pole=(0.2, 0.4, 1.0), roll=10, frame='reach'),
          arm_l=A((-0.22, 0.34, -0.06), pole=(-0.8, -0.3, -1.0)),
          chest=S(yaw=28, lean=14), torso=S(yaw=8, lean=6), head=S(yaw=-30, lean=-14),
          root=R(off=(0, 0, -0.10)), leg_r=L((0.19, -0.08, 0)), leg_l=L((-0.17, 0.08, 0))),
        K(6, 'in', arm_r=A((0.04, 0.20, -0.53), pole=(0.6, -0.3, -1.0), roll=0, stretch=1.1, frame='reach'),
          chest=S(yaw=8, lean=8), torso=S(yaw=2, lean=3), head=S(yaw=-10, lean=-8), root=R(off=(0, 0, -0.08))),
        K(7, 'out', arm_r=A((-0.06, 0.44, 0.35), pole=(0.6, -0.4, -1.0), roll=-20, stretch=1.15, frame='reach'),
          arm_l=A((-0.40, -0.20, -0.16), pole=(-0.3, -1.0, -0.4)),
          chest=S(yaw=-18, lean=-8), torso=S(yaw=-6, lean=-2), head=S(yaw=10, lean=-12), root=R(off=(0, 0, 0.02))),
        K(9, 'out', arm_r=A((-0.04, 0.26, 0.50), pole=(0.6, 0.2, -1.0), stretch=1.0, frame='reach'),
          chest=S(yaw=-20, lean=-10),
          head=S(yaw=12, lean=-14)),
        K(14, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0),
          chest=S(0, 0, 0), torso=S(0, 0, 0), head=S(0, 0, 0), root=R(off=(0, 0, 0)),
          leg_r=L((0.125, 0, 0)), leg_l=L((-0.125, 0, 0))),
    ]),
    # ------------------------------------------------------------------ Higuruma (Deadly Sentencing, m5-e)
    # Heavy melee: the gavel goes up behind the head (antic 5) and comes straight down (contact 7), recovery 7.
    'gavel_strike': dict(layer='full', length=14, phases={'antic': 5, 'contact': 7, 'recovery_end': 14}, keys=[
        K(0),
        K(3, 'out', arm_r=A((0.40, -0.06, 0.30), pole=(0.8, -0.6, -0.4), roll=-10), arm_l=A((-0.36, 0.14, -0.20), pole=(-0.6, -0.6, -1.0)),
          chest=S(yaw=10, lean=-4), head=S(lean=4)),
        K(5, 'inout', arm_r=A((0.24, -0.14, 0.78), pole=(0.7, 1.0, 0.3), roll=-25),
          chest=S(yaw=14, lean=-12), torso=S(lean=-4), head=S(lean=8), root=R(off=(0, 0, 0.03)),
          arm_l=A((-0.32, 0.24, -0.10), pole=(-0.8, -0.4, -1.0))),
        K(7, 'snap', arm_r=A((0.08, 0.46, 0.02), pole=(0.8, -0.2, -1.0), roll=-40, stretch=1.12),
          chest=S(yaw=-8, lean=18), torso=S(lean=6), head=S(lean=12), root=R(off=(0, 0, -0.10)),
          arm_l=A((-0.40, -0.06, -0.22), pole=(-0.4, -1.0, -0.4)), leg_r=L((0.16, -0.06, 0)), leg_l=L((-0.17, 0.08, 0))),
        K(9, 'out', arm_r=A((0.08, 0.44, -0.02), stretch=1.0), chest=S(yaw=-7, lean=16), root=R(off=(0, 0, -0.09))),
        K(14, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0),
          chest=S(0, 0, 0), torso=S(0, 0, 0), head=S(0, 0, 0), root=R(off=(0, 0, 0)),
          leg_r=L((0.125, 0, 0)), leg_l=L((-0.125, 0, 0))),
    ]),
    # Heavy sweep: the gavel is drawn far back to the right as it grows (antic 7), one flat sweep across the front to
    # the left (contact 9), a long follow-through (recovery to 18).
    'gavel_grow': dict(layer='full', length=18, frames={'r': 'body', 'l': 'body'}, phases={'antic': 7, 'contact': 9, 'recovery_end': 18}, keys=[
        K(0),
        K(4, 'out', arm_r=A((0.50, -0.18, 0.08), pole=(0.6, -0.2, -1.0), roll=-20), arm_l=A((0.10, 0.26, -0.02), pole=(-0.8, -0.2, -1.0)),
          chest=S(yaw=26, lean=-2), torso=S(yaw=10), head=S(yaw=-22), root=R(off=(0, 0, -0.04))),
        K(7, 'inout', arm_r=A((0.52, -0.30, 0.12), pole=(0.4, 0.2, -1.0), roll=-30), arm_l=A((0.16, 0.14, -0.04), pole=(-0.6, -0.4, -1.0)),
          chest=S(yaw=40, lean=4), torso=S(yaw=16, lean=2), head=S(yaw=-34, lean=-4), root=R(off=(0, 0, -0.12)),
          leg_r=L((0.24, -0.10, 0)), leg_l=L((-0.20, 0.14, 0))),
        K(9, 'snap', arm_r=A((-0.14, 0.52, 0.06), pole=(0.6, -0.6, -1.0), roll=-70, stretch=1.15),
          arm_l=A((-0.44, 0.18, -0.10), pole=(-0.6, -0.8, -0.6)),
          chest=S(yaw=-26, lean=10), torso=S(yaw=-10, lean=4), head=S(yaw=18, lean=-6), root=R(off=(0, 0, -0.14))),
        K(11, 'out', arm_r=A((-0.42, 0.30, 0.04), pole=(0.2, -1.0, -0.6), roll=-80, stretch=1.05),
          chest=S(yaw=-40, lean=8), torso=S(yaw=-14), head=S(yaw=26, lean=-4)),
        K(18, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0),
          chest=S(0, 0, 0), torso=S(0, 0, 0), head=S(0, 0, 0), root=R(off=(0, 0, 0)),
          leg_r=L((0.125, 0, 0)), leg_l=L((-0.125, 0, 0))),
    ]),
    # Summon with sign (antic 10): the gavel is raised high and held while the open left hand turns palm up (the
    # gavel grip sign), then struck down into the ground in front (12); recovery 6.
    'judgeman_call': dict(layer='upper', length=20, phases={'antic': 10, 'contact': 12, 'recovery_end': 20}, keys=[
        K(0),
        K(4, 'out', arm_r=A((0.30, 0.06, 0.62), pole=(0.8, 0.6, -0.2), roll=-20), arm_l=A((-0.20, 0.32, -0.06), pole=(-1.0, -0.2, -0.6), roll=60),
          chest=S(lean=-6), head=S(lean=-6)),
        K(10, 'inout', arm_r=A((0.26, 0.10, 0.74), pole=(0.8, 0.8, 0.0), roll=-25), arm_l=A((-0.18, 0.36, -0.02), pole=(-1.0, -0.2, -0.6), roll=80),
          chest=S(lean=-10, yaw=4), head=S(lean=-10)),
        K(12, 'snap', arm_r=A((0.14, 0.44, -0.22), pole=(0.8, -0.2, -1.0), roll=-40, stretch=1.1), arm_l=A((-0.36, 0.20, -0.20), pole=(-0.8, -0.6, -1.0)),
          chest=S(lean=20, yaw=-4), head=S(lean=18)),
        K(14, 'out', arm_r=A((0.14, 0.42, -0.24), stretch=1.0), chest=S(lean=18)),
        K(20, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0), chest=S(0, 0, 0), head=S(0, 0, 0)),
    ]),
    # The execution: the sword raised two-handed high over the head (antic 6), one vertical cut down through the
    # convicted (contact 9), held low, recovery to 18.
    'execution': dict(layer='full', length=18, phases={'antic': 6, 'contact': 9, 'recovery_end': 18}, keys=[
        K(0),
        K(6, 'inout', arm_r=A((0.12, -0.04, 0.80), pole=(0.9, 0.6, 0.2), roll=-10), arm_l=A((0.02, -0.02, 0.78), pole=(-0.9, 0.6, 0.2), roll=10),
          chest=S(lean=-14), torso=S(lean=-5), head=S(lean=10), root=R(off=(0, 0, 0.04)),
          leg_r=L((0.14, -0.18, 0)), leg_l=L((-0.14, 0.20, 0))),
        K(9, 'snap', arm_r=A((0.06, 0.48, -0.10), pole=(0.8, -0.4, -1.0), roll=-20, stretch=1.12),
          arm_l=A((-0.04, 0.46, -0.08), pole=(-0.8, -0.4, -1.0), roll=20, stretch=1.12),
          chest=S(lean=24), torso=S(lean=8), head=S(lean=6), root=R(off=(0, 0, -0.16)),
          leg_r=L((0.16, -0.24, 0)), leg_l=L((-0.15, 0.30, 0))),
        K(11, 'out', arm_r=A((0.06, 0.44, -0.18), stretch=1.0), arm_l=A((-0.04, 0.42, -0.16), stretch=1.0), chest=S(lean=26)),
        K(18, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0),
          chest=S(0, 0, 0), torso=S(0, 0, 0), head=S(0, 0, 0), root=R(off=(0, 0, 0)),
          leg_r=L((0.125, 0, 0)), leg_l=L((-0.125, 0, 0))),
    ]),
    # ------------------------------------------------------------------ M3 counters (any technique)
    # Simple Domain stance (loop, 40t breath): Miwa's draw-ready stance over the slow walk. Chest low and turned,
    # right hand across the body at the left hip (where the grip would be), left hand on the "scabbard" at the hip,
    # head level and looking out over the field.
    'simple_domain_stance': dict(layer='upper', length=40, loop=True, phases={'loop': 40}, keys=[
        K(0, arm_r=A((0.04, 0.24, -0.15), pole=(0.9, -0.2, -0.7), roll=-40),
          arm_l=A((-0.33, 0.10, -0.27), pole=(-0.6, -0.6, -1.0), roll=30),
          chest=S(yaw=-26, lean=14), torso=S(yaw=-8, lean=6), head=S(yaw=24, lean=-16)),
        K(20, 'inout', arm_r=A((0.05, 0.25, -0.13)), arm_l=A((-0.33, 0.11, -0.26)),
          chest=S(yaw=-25, lean=12), torso=S(yaw=-8, lean=5), head=S(yaw=23, lean=-14)),
        K(40, 'inout', arm_r=A((0.04, 0.24, -0.15)), arm_l=A((-0.33, 0.10, -0.27)),
          chest=S(yaw=-26, lean=14), torso=S(yaw=-8, lean=6), head=S(yaw=24, lean=-16)),
    ]),
    # Domain Amplification stance (loop, 40t): squared up, fists low and a hand off the hips, elbows out a little;
    # the chest lifts and settles with the breath.
    'amplification_stance': dict(layer='upper', length=40, loop=True, phases={'loop': 40}, keys=[
        K(0, arm_r=A((0.47, 0.10, -0.24), pole=(1.0, -0.6, -0.4), roll=-15),
          arm_l=A((-0.47, 0.10, -0.24), pole=(-1.0, -0.6, -0.4), roll=-15),
          chest=S(lean=3), torso=S(lean=1), head=S(lean=-4)),
        K(20, 'inout', arm_r=A((0.48, 0.11, -0.22)), arm_l=A((-0.48, 0.11, -0.22)), chest=S(lean=1), head=S(lean=-3)),
        K(40, 'inout', arm_r=A((0.47, 0.10, -0.24)), arm_l=A((-0.47, 0.10, -0.24)), chest=S(lean=3), head=S(lean=-4)),
    ]),
    # RCT self heal (loop, 36t): left palm flat over the heart, right hand pressed to the ribs, head bowed,
    # slow deep breaths.
    'rct_heal': dict(layer='upper', length=36, loop=True, phases={'loop': 36}, keys=[
        K(0, arm_l=A((-0.06, 0.24, 0.02), pole=(-1.0, -0.3, -0.6), roll=60),
          arm_r=A((0.18, 0.22, -0.18), pole=(1.0, -0.3, -0.7), roll=-50),
          chest=S(lean=7), torso=S(lean=3), head=S(lean=14)),
        K(18, 'inout', arm_l=A((-0.06, 0.25, 0.04)), arm_r=A((0.18, 0.23, -0.16)),
          chest=S(lean=4), torso=S(lean=2), head=S(lean=10)),
        K(36, 'inout', arm_l=A((-0.06, 0.24, 0.02)), arm_r=A((0.18, 0.22, -0.18)),
          chest=S(lean=7), torso=S(lean=3), head=S(lean=14)),
    ]),
    # Output RCT (loop, 30t): right arm reaching out, palm open toward the ally; left hand over the heart.
    'rct_output': dict(layer='upper', length=30, loop=True, frames={'r': 'body'}, phases={'loop': 30}, keys=[
        K(0, arm_r=A((0.06, 0.53, -0.08), pole=(0.8, -0.2, -1.0), roll=-90, frame='reach'),
          arm_l=A((-0.06, 0.24, 0.02), pole=(-1.0, -0.3, -0.6), roll=60),
          chest=S(yaw=-6, lean=4), head=S(yaw=4, lean=-2)),
        K(15, 'inout', arm_r=A((0.06, 0.55, -0.06), frame='reach'), chest=S(yaw=-6, lean=3)),
        K(30, 'inout', arm_r=A((0.06, 0.53, -0.08), frame='reach'), chest=S(yaw=-6, lean=4)),
    ]),
    # Cleanse (12t): both hands rise up the front of the body to the chest, then flick out and down (contact 7).
    'rct_cleanse': dict(layer='upper', length=14, phases={'antic': 5, 'contact': 7, 'recovery_end': 14}, keys=[
        K(0),
        K(5, 'inout', arm_r=A((0.10, 0.24, 0.04), pole=(1.0, -0.4, -0.6), roll=40),
          arm_l=A((-0.10, 0.24, 0.04), pole=(-1.0, -0.4, -0.6), roll=40), chest=S(lean=-4), head=S(lean=-6)),
        K(7, 'snap', arm_r=A((0.56, 0.16, -0.24), pole=(0.6, -1.0, -0.4), roll=-30),
          arm_l=A((-0.56, 0.16, -0.24), pole=(-0.6, -1.0, -0.4), roll=-30), chest=S(lean=6), head=S(lean=4)),
        K(9, 'back', arm_r=A((0.54, 0.14, -0.26)), arm_l=A((-0.54, 0.14, -0.26))),
        K(14, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0),
          chest=S(0, 0, 0), head=S(0, 0, 0)),
    ]),
    # Burnout reset (16t): two fingers to the temple, head tips back as the technique comes back (contact 8).
    'rct_reset': dict(layer='upper', length=16, phases={'antic': 5, 'contact': 8, 'recovery_end': 16}, keys=[
        K(0),
        K(5, 'inout', arm_r=A((0.16, 0.16, 0.50), pole=(1.0, -0.2, -0.6), roll=-40), chest=S(lean=4), head=S(lean=8, side=6)),
        K(8, 'snap', arm_r=A((0.18, 0.14, 0.53)), chest=S(lean=-5), head=S(lean=-12, side=4)),
        K(11, 'out', chest=S(lean=-3), head=S(lean=-8, side=2)),
        K(16, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), chest=S(0, 0, 0), head=S(0, 0, 0)),
    ]),
    # ------------------------------------------------------------------ Shrine (M5)
    # Dismantle, quick technique (3/1/4): the right hand rises to the left shoulder, then flicks out and down across the
    # body to the right; the cut leaves the fingertips on the contact frame.
    'shrine_dismantle': dict(layer='upper', length=8, phases={'antic': 3, 'contact': 4, 'recovery_end': 8}, keys=[
        K(0),
        K(3, 'inout', arm_r=A((-0.12, 0.22, 0.16), pole=(0.7, -0.5, -1.0), roll=-50), chest=S(yaw=16, lean=-3),
          head=S(yaw=-10), arm_l=A((-0.40, 0.02, -0.27))),
        K(4, 'snap', arm_r=A((0.26, 0.47, -0.17), pole=(0.7, -0.2, -1.0), roll=-80, stretch=1.08, frame='reach'),
          chest=S(yaw=-14, lean=5), head=S(yaw=6, lean=-2), arm_l=A((-0.42, -0.06, -0.29))),
        K(5, 'back', arm_r=A((0.27, 0.46, -0.18), stretch=1.0, frame='reach'), chest=S(yaw=-12, lean=4)),
        K(8, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L), chest=S(0, 0, 0), head=S(0, 0, 0)),
    ]),
    # Cleave, heavy touch (antic 4, contact 6): palm drawn back by the hip as the body coils, then thrust flat into the
    # target at chest height with a step; follow-through settles over 6 ticks.
    'shrine_cleave': dict(layer='full', length=12, frames={'r': 'body'},
                          phases={'antic': 4, 'contact': 6, 'recovery_end': 12}, keys=[
        K(0),
        K(4, 'inout', arm_r=A((0.38, -0.20, -0.10), pole=(0.4, -1.0, -0.3), roll=40),
          arm_l=A((-0.20, 0.30, 0.02), pole=(-0.7, -0.3, -1.0), roll=10),
          chest=S(yaw=24, lean=-2), torso=S(yaw=8), head=S(yaw=-24), root=R(off=(0, 0, -0.06)),
          leg_r=L((0.17, -0.10, 0)), leg_l=L((-0.15, 0.08, 0))),
        K(6, 'snap', arm_r=A((-0.06, 0.56, 0.02), pole=(0.6, -0.4, -1.0), roll=-10, stretch=1.1, frame='reach'),
          arm_l=A((-0.40, -0.14, -0.18), pole=(-0.3, -1.0, -0.4)),
          chest=S(yaw=-16, lean=9), torso=S(yaw=-6, lean=3), head=S(yaw=10, lean=-4), root=R(off=(0, 0, -0.08)),
          leg_r=L((0.15, -0.16, 0)), leg_l=L((-0.14, 0.18, 0))),
        K(8, 'back', arm_r=A((-0.06, 0.555, 0.0), stretch=1.0, frame='reach'), chest=S(yaw=-14, lean=8)),
        K(12, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0),
          chest=S(0, 0, 0), torso=S(0, 0, 0), head=S(0, 0, 0), root=R(off=(0, 0, 0)),
          leg_r=L((0.125, 0, 0)), leg_l=L((-0.125, 0, 0))),
    ]),
    # Dismantle Web (antic 4, contact 6): hands cross in front of the chest, then sweep apart and out, opening the net.
    'shrine_web': dict(layer='upper', length=14, phases={'antic': 4, 'contact': 6, 'recovery_end': 14}, keys=[
        K(0),
        K(4, 'inout', arm_r=A((-0.10, 0.26, 0.06), pole=(0.9, -0.3, -1.0), roll=-30),
          arm_l=A((0.10, 0.24, 0.02), pole=(-0.9, -0.3, -1.0), roll=-30), chest=S(lean=6), head=S(lean=4)),
        K(6, 'snap', arm_r=A((0.40, 0.38, 0.06), pole=(0.6, -0.6, -1.0), roll=-70, frame='reach'),
          arm_l=A((-0.40, 0.38, 0.06), pole=(-0.6, -0.6, -1.0), roll=-70, frame='reach'), chest=S(lean=-6), head=S(lean=-4)),
        K(8, 'back', arm_r=A((0.41, 0.37, 0.05), frame='reach'), arm_l=A((-0.41, 0.37, 0.05), frame='reach')),
        K(14, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0),
          chest=S(0, 0, 0), head=S(0, 0, 0)),
    ]),
    # Fuga (contact 28 = release): fire kindles in the right palm, the left arm reaches out with the bow, the right
    # hand draws the arrow back to the cheek as the body turns side-on, then lets go; the arrow strikes at 36.
    'shrine_fuga': dict(layer='full', length=44, frames={'l': 'body'},
                        phases={'kindle': 6, 'bow': 12, 'drawn': 26, 'contact': 28, 'recovery_end': 44}, keys=[
        K(0),
        K(6, 'out', arm_r=A((0.14, 0.32, -0.04), pole=(0.8, -0.4, -1.0), roll=70), chest=S(lean=4), head=S(lean=8)),
        K(12, 'inout', arm_l=A((-0.10, 0.56, 0.08), pole=(-0.8, 0.0, -1.0), roll=-80, frame='reach'),
          arm_r=A((-0.02, 0.44, 0.06), pole=(0.8, -0.4, -1.0), roll=20),
          chest=S(yaw=18, lean=0), torso=S(yaw=8), head=S(yaw=-20), leg_r=L((0.18, -0.10, 0)), leg_l=L((-0.14, 0.12, 0))),
        K(24, 'inout', arm_r=A((0.10, 0.06, 0.40), pole=(1.0, -0.6, 0.2), roll=0), chest=S(yaw=34, lean=-3), torso=S(yaw=12),
          head=S(yaw=-34, lean=-2), root=R(off=(0, 0, -0.03))),
        K(26, 'inout', arm_r=A((0.13, 0.03, 0.40)), chest=S(yaw=35, lean=-3), shake={'amp': 0.6}),
        K(28, 'snap', arm_r=A((0.34, -0.16, 0.32), pole=(1.0, -0.8, 0.0), roll=20), chest=S(yaw=30, lean=-5),
          head=S(yaw=-32, lean=-3), shake={'amp': 0.0}),
        K(32, 'back', arm_r=A((0.36, -0.16, 0.26)), arm_l=A((-0.10, 0.555, 0.06), frame='reach')),
        K(44, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0),
          chest=S(0, 0, 0), torso=S(0, 0, 0), head=S(0, 0, 0), root=R(off=(0, 0, 0)),
          leg_r=L((0.125, 0, 0)), leg_l=L((-0.125, 0, 0))),
    ]),
    # World-Cutting Slash (contact 40): the hand sign held at the chest through the chant, the right hand drawn to the
    # left hip, then one flat sweep out to the right and down: the cut.
    'shrine_world_cut': dict(layer='full', length=52, phases={'sign': 4, 'chant': 30, 'wind': 38, 'contact': 40, 'recovery_end': 52},
                             keys=[
        K(0),
        K(4, 'inout', arm_r=A((0.04, 0.26, 0.12), pole=(1.0, -0.4, -0.7), roll=30),
          arm_l=A((-0.04, 0.26, 0.12), pole=(-1.0, -0.4, -0.7), roll=30), chest=S(lean=4), head=S(lean=6)),
        K(30, 'inout', arm_r=A((0.04, 0.27, 0.14)), arm_l=A((-0.04, 0.27, 0.14)), chest=S(lean=3), head=S(lean=5),
          root=R(off=(0, 0, -0.04)), shake={'amp': 0.5}),
        K(38, 'in', arm_r=A((0.02, 0.22, -0.14), pole=(0.6, -1.0, -0.4), roll=-30),
          arm_l=A((-0.38, 0.0, -0.25), pole=POLE_L, roll=0), chest=S(yaw=30, lean=2), torso=S(yaw=10),
          head=S(yaw=-26), root=R(off=(0, 0, -0.08)), leg_r=L((0.18, -0.10, 0)), leg_l=L((-0.16, 0.10, 0)), shake={'amp': 0.0}),
        K(40, 'snap', arm_r=A((0.46, 0.30, -0.12), pole=(0.6, -0.4, -1.0), roll=-80, stretch=1.12, frame='reach'),
          chest=S(yaw=-26, lean=8), torso=S(yaw=-8, lean=3), head=S(yaw=8, lean=-3)),
        K(43, 'back', arm_r=A((0.47, 0.28, -0.14), stretch=1.0, frame='reach'), chest=S(yaw=-24, lean=7)),
        K(52, 'inout', arm_r=A(REST_R, pole=POLE_R, roll=0), arm_l=A(REST_L, pole=POLE_L, roll=0),
          chest=S(0, 0, 0), torso=S(0, 0, 0), head=S(0, 0, 0), root=R(off=(0, 0, 0)),
          leg_r=L((0.125, 0, 0)), leg_l=L((-0.125, 0, 0))),
    ]),
}

# M5-b clips (Cursed Speech, Ratio, Boogie Woogie, Cursed Spirit Manipulation) live in clips_m5b.py
from clips_m5b import CLIPS_M5B
CLIPS.update(CLIPS_M5B)
# M5 (m5-c): Blood Manipulation, Disaster Flames, Idle Transfiguration (tools/anim/clips_m5c.py)
from clips_m5c import CLIPS_M5C  # noqa: E402
CLIPS.update(CLIPS_M5C)
