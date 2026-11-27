package dev.minimap;

import net.kyori.adventure.key.Key;

/** Characters defined in assets/minimap/font/hud.json of the resource pack. */
final class Glyphs {
    static final Key FONT = Key.key("minimap", "hud");
    static final int ROW0 = 0xE000;   // 64 one-pixel glyphs, glyph k draws its pixel k rows below the top
    static final int FRAME = 0xE100;  // the ornate frame
    static final int POS0 = 0xE200;   // +1, +2, +4 ... +512 horizontal advances
    static final int NEG0 = 0xE300;   // -1, -2, -4 ... -512

    private Glyphs() {}

    /** A string of space characters that moves the text cursor by n pixels (n may be negative). */
    static String adv(int n) {
        StringBuilder sb = new StringBuilder();
        int base = n >= 0 ? POS0 : NEG0;
        int v = Math.abs(n);
        for (int i = 9; i >= 0; i--) {
            int p = 1 << i;
            while (v >= p) { sb.appendCodePoint(base + i); v -= p; }
        }
        return sb.toString();
    }
}
