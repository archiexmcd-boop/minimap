package dev.minimap;

import org.bukkit.entity.Player;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Downloads each player's skin once and keeps a 6x6 pixel copy of the face (RGB ints). */
final class SkinCache {
    static final int SIZE = 6;
    private static final int[] FALLBACK = new int[SIZE * SIZE];
    static { java.util.Arrays.fill(FALLBACK, 0xC69C7A); }

    private final Map<UUID, int[]> faces = new ConcurrentHashMap<>();
    private final Set<UUID> loading = ConcurrentHashMap.newKeySet();
    private final HttpClient http = HttpClient.newHttpClient();

    /** Returns the face right away (a plain skin-coloured square until the real skin has loaded). */
    int[] face(Player p) {
        int[] f = faces.get(p.getUniqueId());
        if (f != null) return f;
        if (loading.add(p.getUniqueId())) {
            URL skin = null;
            try { skin = p.getPlayerProfile().getTextures().getSkin(); } catch (Throwable ignored) {}
            if (skin == null) { faces.put(p.getUniqueId(), FALLBACK); loading.remove(p.getUniqueId()); return FALLBACK; }
            UUID id = p.getUniqueId();
            http.sendAsync(HttpRequest.newBuilder(URI.create(skin.toString())).GET().build(), HttpResponse.BodyHandlers.ofByteArray())
                .thenAccept(resp -> {
                    try {
                        BufferedImage img = ImageIO.read(new ByteArrayInputStream(resp.body()));
                        faces.put(id, extract(img));
                    } catch (Throwable t) { faces.put(id, FALLBACK); }
                    loading.remove(id);
                })
                .exceptionally(t -> { faces.put(id, FALLBACK); loading.remove(id); return null; });
        }
        return FALLBACK;
    }

    void forget(UUID id) { faces.remove(id); }

    private static int[] extract(BufferedImage img) {
        int[] face8 = new int[64];
        for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
            int base = img.getRGB(8 + x, 8 + y);
            int hat = img.getWidth() >= 48 && img.getHeight() >= 16 ? img.getRGB(40 + x, 8 + y) : 0;
            face8[y * 8 + x] = ((hat >>> 24) > 128 ? hat : base) & 0xFFFFFF;
        }
        int[] out = new int[SIZE * SIZE];
        for (int oy = 0; oy < SIZE; oy++) for (int ox = 0; ox < SIZE; ox++) {
            int x0 = ox * 8 / SIZE, x1 = Math.max(x0 + 1, (int) Math.ceil((ox + 1) * 8.0 / SIZE));
            int y0 = oy * 8 / SIZE, y1 = Math.max(y0 + 1, (int) Math.ceil((oy + 1) * 8.0 / SIZE));
            long r = 0, g = 0, b = 0; int n = 0;
            for (int y = y0; y < Math.min(8, y1); y++) for (int x = x0; x < Math.min(8, x1); x++) {
                int c = face8[y * 8 + x]; r += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255; n++;
            }
            out[oy * SIZE + ox] = ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (b / n);
        }
        return out;
    }
}
