package dev.lumenmc.maps.core;

/** Turns ARGB pixels into map color bytes, optionally with Floyd-Steinberg dithering. */
public final class Quantizer {
    private Quantizer() {}

    /** Pixels with less alpha than this become transparent (byte 0). */
    public static final int ALPHA_CUTOFF = 128;

    /**
     * @param argb   w*h pixels, 0xAARRGGBB, row by row
     * @param dither spread the rounding error to the neighbours (Floyd-Steinberg, left to right)
     * @return w*h map bytes
     */
    public static byte[] quantize(int[] argb, int w, int h, boolean dither) {
        if (argb.length != w * h) throw new IllegalArgumentException("size mismatch");
        byte[] out = new byte[w * h];
        // error rows for the current and the next line, 3 channels per pixel
        float[] cur = new float[(w + 2) * 3], next = new float[(w + 2) * 3];
        for (int y = 0; y < h; y++) {
            java.util.Arrays.fill(next, 0f);
            for (int x = 0; x < w; x++) {
                int p = argb[y * w + x];
                if ((p >>> 24) < ALPHA_CUTOFF) {
                    out[y * w + x] = 0;
                    continue;
                }
                int e = (x + 1) * 3;
                float r = (p >> 16 & 255) + (dither ? cur[e] : 0), g = (p >> 8 & 255) + (dither ? cur[e + 1] : 0), b = (p & 255) + (dither ? cur[e + 2] : 0);
                int ri = clamp(Math.round(r)), gi = clamp(Math.round(g)), bi = clamp(Math.round(b));
                byte m = MapPalette.nearest(ri, gi, bi);
                out[y * w + x] = m;
                if (!dither) continue;
                int c = MapPalette.rgb(m);
                // error from the clamped values: colors outside the palette's reach must not pile up and bleed into later pixels
                float er = ri - (c >> 16 & 255), eg = gi - (c >> 8 & 255), eb = bi - (c & 255);
                spread(cur, e + 3, er, eg, eb, 7f / 16);
                spread(next, e - 3, er, eg, eb, 3f / 16);
                spread(next, e, er, eg, eb, 5f / 16);
                spread(next, e + 3, er, eg, eb, 1f / 16);
            }
            float[] t = cur;
            cur = next;
            next = t;
        }
        return out;
    }

    private static void spread(float[] row, int i, float r, float g, float b, float k) {
        row[i] += r * k;
        row[i + 1] += g * k;
        row[i + 2] += b * k;
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : Math.min(v, 255);
    }

    /** Map bytes back to ARGB, for the preview. Transparent stays transparent. */
    public static int[] toArgb(byte[] colors) {
        int[] out = new int[colors.length];
        for (int i = 0; i < out.length; i++) out[i] = (colors[i] & 255) >> 2 == 0 ? 0 : 0xFF000000 | MapPalette.rgb(colors[i]);
        return out;
    }
}
