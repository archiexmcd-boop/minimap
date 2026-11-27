package dev.minimap;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Samples the world into a pixel raster and turns the raster into one text component for the boss bar. */
final class MapRenderer {
    private final Layout layout;
    private final SkinCache skins;
    private final int blocksPerPixel, pixelAdvance, shift;
    private final boolean heads, selfMarker;

    MapRenderer(Layout layout, SkinCache skins, int blocksPerPixel, int pixelAdvance, int shift, boolean heads, boolean selfMarker) {
        this.layout = layout; this.skins = skins;
        this.blocksPerPixel = Math.max(1, blocksPerPixel);
        this.pixelAdvance = Math.max(1, pixelAdvance);
        this.shift = shift; this.heads = heads; this.selfMarker = selfMarker;
    }

    /** Raster of 0xRRGGBB values; -1 = transparent. */
    int[][] sample(Player p) {
        int W = layout.width, H = layout.height;
        int[][] px = new int[H][W];
        for (int[] row : px) java.util.Arrays.fill(row, -1);
        World w = p.getWorld();
        int bx = p.getLocation().getBlockX(), bz = p.getLocation().getBlockZ(), by = p.getLocation().getBlockY();
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            if (!layout.mask[y][x]) continue;
            int wx = bx + (x - layout.centerX) * blocksPerPixel;
            int wz = bz + (y - layout.centerY) * blocksPerPixel;
            px[y][x] = terrain(w, wx, wz, by);
        }
        if (heads) {
            for (Player o : w.getPlayers()) {
                if (o.equals(p) || !p.canSee(o)) continue;
                int hx = layout.centerX + (int) Math.round((o.getLocation().getX() - p.getLocation().getX()) / blocksPerPixel);
                int hy = layout.centerY + (int) Math.round((o.getLocation().getZ() - p.getLocation().getZ()) / blocksPerPixel);
                if (hx < 0 || hy < 0 || hx >= W || hy >= H || !layout.mask[hy][hx]) continue;
                drawHead(px, hx, hy, skins.face(o));
            }
        }
        if (selfMarker) drawSelf(px);
        return px;
    }

    private int terrain(World w, int x, int z, int playerY) {
        if (!w.isChunkLoaded(x >> 4, z >> 4)) return 0x101010;
        int y = surface(w, x, z, playerY);
        if (y == Integer.MIN_VALUE) return 0x101010;
        Block b = w.getBlockAt(x, y, z);
        org.bukkit.Color mc = b.getBlockData().getMapColor();
        int r = mc.getRed(), g = mc.getGreen(), bl = mc.getBlue();
        boolean water = b.getType() == org.bukkit.Material.WATER;
        if (!water) {
            int zn = z - blocksPerPixel;
            int yn = w.isChunkLoaded(x >> 4, zn >> 4) ? surface(w, x, zn, playerY) : y;
            double f = yn == Integer.MIN_VALUE || y == yn ? 0.86 : (y > yn ? 1.0 : 0.71);
            r = (int) (r * f); g = (int) (g * f); bl = (int) (bl * f);
        }
        // quantise so neighbouring pixels merge into longer runs (smaller packets)
        r = (r >> 4) << 4; g = (g >> 4) << 4; bl = (bl >> 4) << 4;
        return (r << 16) | (g << 8) | bl;
    }

    private int surface(World w, int x, int z, int playerY) {
        if (w.getEnvironment() == World.Environment.NETHER) {
            for (int y = Math.min(w.getMaxHeight() - 1, playerY + 3); y > playerY - 40 && y > w.getMinHeight(); y--) {
                Block b = w.getBlockAt(x, y, z);
                if (!b.getType().isAir() && !b.isPassable()) return y;
                if (b.getType() == org.bukkit.Material.LAVA) return y;
            }
            return Integer.MIN_VALUE;
        }
        return w.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE);
    }

    private void drawHead(int[][] px, int cx, int cy, int[] face) {
        int s = SkinCache.SIZE, x0 = cx - s / 2, y0 = cy - s / 2;
        for (int y = -1; y <= s; y++) for (int x = -1; x <= s; x++) {
            int tx = x0 + x, ty = y0 + y;
            if (tx < 0 || ty < 0 || ty >= px.length || tx >= px[0].length) continue;
            boolean border = x < 0 || y < 0 || x >= s || y >= s;
            px[ty][tx] = border ? 0x000000 : face[y * s + x];
        }
    }

    private void drawSelf(int[][] px) {
        int cx = layout.centerX, cy = layout.centerY;
        for (int d = -2; d <= 2; d++) { set(px, cx + d, cy, 0x000000); set(px, cx, cy + d, 0x000000); }
        set(px, cx, cy - 1, 0xFFD24A); set(px, cx, cy + 1, 0xFFD24A);
        set(px, cx - 1, cy, 0xFFD24A); set(px, cx + 1, cy, 0xFFD24A); set(px, cx, cy, 0xFFFFFF);
    }

    private static void set(int[][] px, int x, int y, int c) {
        if (y >= 0 && y < px.length && x >= 0 && x < px[0].length) px[y][x] = c;
    }

    /** One text component: leading shift, map pixels row by row, then the frame on top. */
    Component build(int[][] px) {
        int W = layout.width, H = layout.height;
        String neg = Glyphs.adv(-(pixelAdvance - 1));
        List<Component> parts = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        int curColor = 0xFFFFFF;
        for (int y = 0; y < H; y++) {
            int cursor = 0, x = 0;
            String rowChar = new String(Character.toChars(Glyphs.ROW0 + y));
            while (x < W) {
                int c = px[y][x];
                if (c < 0) { x++; continue; }
                int e = x;
                while (e < W && px[y][e] == c) e++;
                if (x > cursor) { cur.append(Glyphs.adv(x - cursor)); cursor = x; }
                if (c != curColor) {
                    if (cur.length() > 0) parts.add(Component.text(cur.toString(), TextColor.color(curColor)));
                    cur.setLength(0);
                    curColor = c;
                }
                for (int i = x; i < e; i++) cur.append(rowChar).append(neg);
                cursor = e; x = e;
            }
            if (cursor > 0) cur.append(Glyphs.adv(-cursor));
        }
        if (cur.length() > 0) parts.add(Component.text(cur.toString(), TextColor.color(curColor)));
        // the frame, drawn last so it covers the map edge; white = no tint
        parts.add(Component.text(new String(Character.toChars(Glyphs.FRAME)), TextColor.color(0xFFFFFF)));
        // boss bar titles are centred, so pad the front to land the left edge `shift` pixels right of centre
        int lead = 2 * shift + layout.frameAdvance;
        return Component.text(Glyphs.adv(lead))
                .font(Glyphs.FONT)
                .shadowColor(ShadowColor.none())
                .decoration(TextDecoration.ITALIC, false)
                .append(parts);
    }
}
