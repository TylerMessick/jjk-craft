package com.tylermessick.jjkcraft.entity.curse;

import com.tylermessick.jjkcraft.entity.curse.low.BusStopMother;
import com.tylermessick.jjkcraft.entity.curse.low.CrawlingMouth;
import com.tylermessick.jjkcraft.entity.curse.low.DrainEye;
import com.tylermessick.jjkcraft.entity.curse.low.FlyHead;
import com.tylermessick.jjkcraft.entity.curse.low.GrassLurker;
import com.tylermessick.jjkcraft.entity.curse.low.HospitalHand;
import com.tylermessick.jjkcraft.entity.curse.low.JarHead;
import com.tylermessick.jjkcraft.entity.curse.low.LampMoth;
import com.tylermessick.jjkcraft.entity.curse.low.MirrorTwin;
import com.tylermessick.jjkcraft.entity.curse.low.RoppongiLump;
import com.tylermessick.jjkcraft.entity.curse.low.SchoolBell;
import com.tylermessick.jjkcraft.entity.curse.low.StairCrawler;

/**
 * Behaviours for Grades 4 and 3 (12 curses, owned by the m4-curses-low agent), by the data's "ai":
 * <ul>
 * <li>swarm_nip: Fly Head flies in a swarm that circles its target and darts in to nip (other curses with this ai keep
 * the world's ground hit-and-run)</li>
 * <li>ambush_grab: Crawling Mouth lies flat and still in the grass, lunges and holds the ankle (root 1 s)</li>
 * <li>snare_rake: Grass Lurker sends roots racing along the ground to snare from range, rakes up close</li>
 * <li>jar_shell: Jar Head's jar takes the blows (armour) until it shatters at half health; then it pours brine</li>
 * <li>lamp_dive: Lamp Moth circles overhead and dives through you in a cloud of blinding scale dust; drawn to lights</li>
 * <li>drain_gaze: Drain Eye never moves: a charged stare from afar, a hair lash up close, sinks into its drain when hit</li>
 * <li>lump_split: Roppongi Lump slams with its huge fist and tears into two smaller lumps at half health</li>
 * <li>wall_reach: Hospital Hand's arms lengthen through up to 2 blocks of wall to grab and drag</li>
 * <li>wall_climber: Stair Crawler runs up walls and drops onto you from above</li>
 * <li>unseen_approach: Bus Stop Mother moves only while you look away; stared at up close, her bundle wails</li>
 * <li>mirror_copy: Mirror Twin mirrors your sidestep, answers with your own last swing and sometimes reflects a blow</li>
 * <li>bell_toll: School Bell's toll stuns everything around it; the clapper head bites</li>
 * </ul>
 * Their art (tools/art/gen_curses_low.py) and sounds (tools/sound/curses_low.py) are generated; contact ticks in the
 * data match the clips.
 */
public final class CursesLow {
    private CursesLow() {}

    static void register() {
        FlyHead.register();
        CrawlingMouth.register();
        GrassLurker.register();
        JarHead.register();
        LampMoth.register();
        DrainEye.register();
        RoppongiLump.register();
        HospitalHand.register();
        StairCrawler.register();
        BusStopMother.register();
        MirrorTwin.register();
        SchoolBell.register();
    }
}
