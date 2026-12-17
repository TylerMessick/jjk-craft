package com.tylermessick.jjkcraft.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Unit checks of the section 3 formulas against hand-worked values. */
class CeMathTest {
    @Test
    void regen() {
        assertEquals(0.1f, CeMath.regenPerTick(2, false, false, false), 1e-6);
        assertEquals(0.05f, CeMath.regenPerTick(2, true, false, false), 1e-6);
        assertEquals(0.1f, CeMath.regenPerTick(2, true, true, false), 1e-6);
        assertEquals(0.025f, CeMath.regenPerTick(2, false, false, true), 1e-6);
    }

    @Test
    void blackFlashWindow() {
        assertEquals(2, CeMath.blackFlashWindow(0f, false));
        assertEquals(4, CeMath.blackFlashWindow(0.45f, false));
        assertEquals(5, CeMath.blackFlashWindow(0.45f, true));
    }

    @Test
    void domainNumbers() {
        assertEquals(400, CeMath.domainDuration(49));
        assertEquals(420, CeMath.domainDuration(50));
        assertEquals(16, CeMath.domainRadius(4, 1));
        assertEquals(28, CeMath.domainRadius(5, 9));
        assertEquals(12 + 6 + 3, CeMath.refinement(12, 5, 3));
        assertEquals(400, CeMath.burnoutTicks(5));
        assertEquals(900, CeMath.burnoutTicks(4));
    }

    @Test
    void zoneCapsAt1800() {
        assertEquals(600, CeMath.zoneDuration(0));
        assertEquals(1800, CeMath.zoneDuration(1500));
    }

    @Test
    void moveCost() {
        assertEquals(165f, CeMath.moveCost(300, 0.45f, 1f), 1e-3);
    }
}
