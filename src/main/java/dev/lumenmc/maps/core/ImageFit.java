package dev.lumenmc.maps.core;

/** Scales a picture onto the canvas made by the map grid: fit (with empty bars), crop (fill, cut the edges) or stretch. */
public final class ImageFit {
    public enum Mode { FIT, CROP, STRETCH }

    private ImageFit() {}

    /**
     * @param src ARGB pixels, sw*sh
     * @return cw*ch ARGB pixels. FIT leaves the unused bars fully transparent.
     */
    public static int[] fit(int[] src, int sw, int sh, int cw, int ch, Mode mode) {
        if (sw <= 0 || sh <= 0 || cw <= 0 || ch <= 0 || src.length != sw * sh) throw new IllegalArgumentException("bad size");
        switch (mode) {
            case STRETCH:
                return resample(src, sw, sh, 0, 0, sw, sh, cw, ch);
            case CROP: {
                double scale = Math.max((double) cw / sw, (double) ch / sh);
                double vw = cw / scale, vh = ch / scale; // the part of the source that stays visible
                return resample(src, sw, sh, (sw - vw) / 2, (sh - vh) / 2, vw, vh, cw, ch);
            }
            default: {
                double scale = Math.min((double) cw / sw, (double) ch / sh);
                int dw = Math.max(1, Math.min(cw, (int) Math.round(sw * scale)));
                int dh = Math.max(1, Math.min(ch, (int) Math.round(sh * scale)));
                int[] part = resample(src, sw, sh, 0, 0, sw, sh, dw, dh);
                int[] out = new int[cw * ch];
                int ox = (cw - dw) / 2, oy = (ch - dh) / 2;
                for (int y = 0; y < dh; y++) System.arraycopy(part, y * dw, out, (oy + y) * cw + ox, dw);
                return out;
            }
        }
    }

    /** Averages the source rectangle (fractional edges allowed) down or up to dw*dh, weighting by alpha so edges stay clean. */
    static int[] resample(int[] src, int sw, int sh, double sx, double sy, double rw, double rh, int dw, int dh) {
        int[] out = new int[dw * dh];
        double stepX = rw / dw, stepY = rh / dh;
        double halfX = Math.max(stepX, 1) / 2, halfY = Math.max(stepY, 1) / 2;
        for (int y = 0; y < dh; y++) {
            double cy = sy + (y + 0.5) * stepY;
            double y0 = cy - halfY, y1 = cy + halfY;
            int iy0 = Math.max(0, (int) Math.floor(y0)), iy1 = Math.min(sh - 1, (int) Math.ceil(y1) - 1);
            for (int x = 0; x < dw; x++) {
                double cx = sx + (x + 0.5) * stepX;
                double x0 = cx - halfX, x1 = cx + halfX;
                int ix0 = Math.max(0, (int) Math.floor(x0)), ix1 = Math.min(sw - 1, (int) Math.ceil(x1) - 1);
                double wa = 0, wr = 0, wg = 0, wb = 0, wsum = 0;
                for (int iy = iy0; iy <= iy1; iy++) {
                    double wy = Math.min(y1, iy + 1) - Math.max(y0, iy);
                    if (wy <= 0) continue;
                    for (int ix = ix0; ix <= ix1; ix++) {
                        double wx = Math.min(x1, ix + 1) - Math.max(x0, ix);
                        if (wx <= 0) continue;
                        double wgt = wx * wy;
                        int p = src[iy * sw + ix];
                        double a = (p >>> 24) / 255.0;
                        wsum += wgt;
                        wa += wgt * a;
                        wr += wgt * a * (p >> 16 & 255);
                        wg += wgt * a * (p >> 8 & 255);
                        wb += wgt * a * (p & 255);
                    }
                }
                if (wsum <= 0 || wa <= 0) {
                    out[y * dw + x] = 0;
                    continue;
                }
                int a = (int) Math.round(wa / wsum * 255);
                int r = (int) Math.round(wr / wa), g = (int) Math.round(wg / wa), b = (int) Math.round(wb / wa);
                out[y * dw + x] = a << 24 | Math.min(r, 255) << 16 | Math.min(g, 255) << 8 | Math.min(b, 255);
            }
        }
        return out;
    }
}
