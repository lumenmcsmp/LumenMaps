package dev.lumenmc.maps.core;

/** Splits a big canvas of map bytes into the individual 128x128 maps, numbered row by row. */
public final class Tiler {
    public static final int MAP_SIZE = 128;
    public static final int MAP_BYTES = MAP_SIZE * MAP_SIZE;

    private Tiler() {}

    /** @return gridW*gridH arrays of 16384 bytes; index = row * gridW + column */
    public static byte[][] split(byte[] canvas, int gridW, int gridH) {
        int cw = gridW * MAP_SIZE, ch = gridH * MAP_SIZE;
        if (canvas.length != cw * ch) throw new IllegalArgumentException("canvas must be " + cw + "x" + ch);
        byte[][] maps = new byte[gridW * gridH][MAP_BYTES];
        for (int row = 0; row < gridH; row++) {
            for (int col = 0; col < gridW; col++) {
                byte[] m = maps[row * gridW + col];
                for (int y = 0; y < MAP_SIZE; y++) {
                    System.arraycopy(canvas, (row * MAP_SIZE + y) * cw + col * MAP_SIZE, m, y * MAP_SIZE, MAP_SIZE);
                }
            }
        }
        return maps;
    }

    /** Inverse of {@link #split}, used by tests and by the preview. */
    public static byte[] join(byte[][] maps, int gridW, int gridH) {
        int cw = gridW * MAP_SIZE;
        byte[] canvas = new byte[cw * gridH * MAP_SIZE];
        for (int row = 0; row < gridH; row++) {
            for (int col = 0; col < gridW; col++) {
                byte[] m = maps[row * gridW + col];
                for (int y = 0; y < MAP_SIZE; y++) {
                    System.arraycopy(m, y * MAP_SIZE, canvas, (row * MAP_SIZE + y) * cw + col * MAP_SIZE, MAP_SIZE);
                }
            }
        }
        return canvas;
    }
}
