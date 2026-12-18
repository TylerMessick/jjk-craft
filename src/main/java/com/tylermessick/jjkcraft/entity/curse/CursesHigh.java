package com.tylermessick.jjkcraft.entity.curse;

/** Behaviours for Grades 2, 1 and Special (12 curses, not the Finger Bearer). Owned by the m4-curses-high agent. */
public final class CursesHigh {
    private CursesHigh() {}

    static void register() {
        com.tylermessick.jjkcraft.entity.curse.high.HighCurses.register();
    }
}
