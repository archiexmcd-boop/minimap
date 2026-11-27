package dev.minimap;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Frame size and the circular map area, read from mask.txt (generated from the frame image). */
final class Layout {
    final int width, height, frameAdvance;
    final boolean[][] mask;
    final int centerX, centerY;

    Layout(InputStream in) throws IOException {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String[] head = r.readLine().trim().split(" ");
            width = Integer.parseInt(head[0]);
            height = Integer.parseInt(head[1]);
            frameAdvance = Integer.parseInt(head[2]);
            mask = new boolean[height][width];
            int minX = width, maxX = 0, minY = height, maxY = 0;
            for (int y = 0; y < height; y++) {
                String line = r.readLine();
                for (int x = 0; x < width; x++) {
                    if (line.charAt(x) == '1') {
                        mask[y][x] = true;
                        minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                        minY = Math.min(minY, y); maxY = Math.max(maxY, y);
                    }
                }
            }
            centerX = (minX + maxX) / 2;
            centerY = (minY + maxY) / 2;
        }
    }
}
