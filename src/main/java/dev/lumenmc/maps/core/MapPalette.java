package dev.lumenmc.maps.core;

/**
 * The Minecraft map palette, kept here as plain data so the maths can be tested without the game. A map byte is
 * {@code baseColor * 4 + brightness}; the four brightness steps multiply the base color by 180, 220, 255 and 135 (over 255).
 * A unit test checks this table against the game's own MapColor values.
 */
public final class MapPalette {
    /** Base colors 0..63 as 0xRRGGBB. Id 0 is transparent; 62 and 63 do not exist in the game. */
    public static final int[] BASE = {
            0x000000, 0x7FB238, 0xF7E9A3, 0xC7C7C7, 0xFF0000, 0xA0A0FF, 0xA7A7A7, 0x007C00,
            0xFFFFFF, 0xA4A8B8, 0x976D4D, 0x707070, 0x4040FF, 0x8F7748, 0xFFFCF5, 0xD87F33,
            0xB24CD8, 0x6699D8, 0xE5E533, 0x7FCC19, 0xF27FA5, 0x4C4C4C, 0x999999, 0x4C7F99,
            0x7F3FB2, 0x334CB2, 0x664C33, 0x667F33, 0x993333, 0x191919, 0xFAEE4D, 0x5CDBD5,
            0x4A80FF, 0x00D93A, 0x815631, 0x700200, 0xD1B1A1, 0x9F5224, 0x95576C, 0x706C8A,
            0xBA8524, 0x677535, 0xA04D4E, 0x392923, 0x876B62, 0x575C5C, 0x7A4958, 0x4C3E5C,
            0x4C3223, 0x4C522A, 0x8E3C2E, 0x251610, 0xBD3031, 0x943F61, 0x5C191D, 0x167E86,
            0x3A8E8C, 0x562C3E, 0x14B485, 0x646464, 0xD8AF93, 0x7FA796, 0x000000, 0x000000};
    /** Number of base colors that exist (ids 0..61). */
    public static final int BASE_COUNT = 62;
    /** Brightness multipliers indexed by the low two bits of a map byte. */
    public static final int[] MULTIPLIER = {180, 220, 255, 135};

    private static final int[] RGB = new int[256];
    /** Packed indexes of every real, opaque color (4..247). */
    private static final int[] OPAQUE;

    static {
        int n = 0;
        int[] list = new int[(BASE_COUNT - 1) * 4];
        for (int packed = 0; packed < 256; packed++) {
            int base = packed >> 2;
            int c = BASE[base];
            int m = MULTIPLIER[packed & 3];
            int r = (c >> 16 & 255) * m / 255, g = (c >> 8 & 255) * m / 255, b = (c & 255) * m / 255;
            RGB[packed] = r << 16 | g << 8 | b;
            if (base >= 1 && base < BASE_COUNT) list[n++] = packed;
        }
        OPAQUE = list;
    }

    private MapPalette() {}

    /** Whether the byte is something a real map can hold (transparent or one of the 61 colors at any brightness). */
    public static boolean isValid(byte b) {
        return ((b & 255) >> 2) < BASE_COUNT;
    }

    /** Color of a map byte as 0xRRGGBB. */
    public static int rgb(byte b) {
        return RGB[b & 255];
    }

    /** The opaque map byte whose color is closest to the given one (0..255 each channel). Never returns transparent. */
    public static byte nearest(int r, int g, int b) {
        int best = OPAQUE[0];
        long bestD = Long.MAX_VALUE;
        for (int packed : OPAQUE) {
            int c = RGB[packed];
            int dr = r - (c >> 16 & 255), dg = g - (c >> 8 & 255), db = b - (c & 255);
            int rm = (r + (c >> 16 & 255)) / 2; // "redmean" weights: closer to what the eye sees than plain RGB distance
            long d = (long) ((512 + rm) * dr * dr) + 1024L * dg * dg + (long) ((767 - rm) * db * db);
            if (d < bestD) {
                bestD = d;
                best = packed;
            }
        }
        return (byte) best;
    }
}
