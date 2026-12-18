package com.tylermessick.jjkcraft.client.hud;

import net.minecraft.client.gui.GuiGraphics;

import java.util.HashMap;
import java.util.Map;

/** A 3x5 pixel font for the technique bar's key letters, costs and countdowns: crisp at every GUI scale. */
public final class MiniFont {
    private MiniFont() {}

    private static final Map<Character, String[]> G = new HashMap<>();

    static {
        put('0', "###", "#.#", "#.#", "#.#", "###");
        put('1', ".#.", "##.", ".#.", ".#.", "###");
        put('2', "##.", "..#", ".#.", "#..", "###");
        put('3', "##.", "..#", ".#.", "..#", "##.");
        put('4', "#.#", "#.#", "###", "..#", "..#");
        put('5', "###", "#..", "##.", "..#", "##.");
        put('6', ".##", "#..", "###", "#.#", "###");
        put('7', "###", "..#", ".#.", ".#.", ".#.");
        put('8', "###", "#.#", "###", "#.#", "###");
        put('9', "###", "#.#", "###", "..#", "##.");
        put('/', "..#", "..#", ".#.", "#..", "#..");
        put('.', "...", "...", "...", "...", ".#.");
        put('s', "...", ".##", "#..", "..#", "##.");
        put('B', "##.", "#.#", "##.", "#.#", "##.");
        put('C', ".##", "#..", "#..", "#..", ".##");
        put('G', ".##", "#..", "#.#", "#.#", ".##");
        put('P', "##.", "#.#", "##.", "#..", "#..");
        put('S', ".##", "#..", ".#.", "..#", "##.");
        put('V', "#.#", "#.#", "#.#", ".#.", ".#.");
        put('X', "#.#", "#.#", ".#.", "#.#", "#.#");
        put('Z', "###", "..#", ".#.", "#..", "###");
        put('H', "#.#", "#.#", "###", "#.#", "#.#");
        put('-', "...", "...", "###", "...", "...");
        put('A', ".#.", "#.#", "###", "#.#", "#.#");
        put('D', "##.", "#.#", "#.#", "#.#", "##.");
        put('E', "###", "#..", "##.", "#..", "###");
        put('F', "###", "#..", "##.", "#..", "#..");
        put('K', "#.#", "#.#", "##.", "#.#", "#.#");
        put('L', "#..", "#..", "#..", "#..", "###");
        put('N', "##.", "#.#", "#.#", "#.#", "#.#");
        put('O', ".#.", "#.#", "#.#", "#.#", ".#.");
        put('R', "##.", "#.#", "##.", "#.#", "#.#");
        put('T', "###", ".#.", ".#.", ".#.", ".#.");
        put('U', "#.#", "#.#", "#.#", "#.#", "###");
        put(' ', "...", "...", "...", "...", "...");
    }

    private static void put(char c, String... rows) {
        G.put(c, rows);
    }

    /** Width in GUI pixels of {@code s} (3 per glyph plus 1 spacing, no trailing space). */
    public static int width(String s) {
        return s.isEmpty() ? 0 : s.length() * 4 - 1;
    }

    /** Draws {@code s} with its top-left at (x, y); {@code shadow} is drawn 1 px down-right first (0 = none). */
    public static void draw(GuiGraphics g, String s, int x, int y, int argb, int shadow) {
        if (shadow != 0) draw(g, s, x + 1, y + 1, shadow, 0);
        for (int i = 0; i < s.length(); i++) {
            String[] rows = G.get(s.charAt(i));
            if (rows == null) rows = G.get(Character.toUpperCase(s.charAt(i)));
            if (rows != null) {
                for (int r = 0; r < 5; r++) {
                    String row = rows[r];
                    for (int c = 0; c < 3; c++) if (row.charAt(c) == '#') g.fill(x + c, y + r, x + c + 1, y + r + 1, argb);
                }
            }
            x += 4;
        }
    }
}
