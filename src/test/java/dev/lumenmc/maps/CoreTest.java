package dev.lumenmc.maps;

import static org.junit.jupiter.api.Assertions.*;

import dev.lumenmc.maps.core.*;
import java.util.Random;
import java.util.UUID;
import net.minecraft.world.level.material.MapColor;
import org.junit.jupiter.api.Test;

class CoreTest {
    @Test
    void paletteMatchesTheGame() {
        for (int id = 0; id < MapPalette.BASE_COUNT; id++) {
            assertEquals(MapColor.byId(id).col & 0xFFFFFF, MapPalette.BASE[id], "base color " + id);
            for (MapColor.Brightness b : MapColor.Brightness.values()) {
                int argb = MapColor.byId(id).calculateARGBColor(b);
                int expected = argb & 0xFFFFFF;
                byte packed = MapColor.byId(id).getPackedId(b);
                if (id == 0) continue;
                assertEquals(expected, MapPalette.rgb(packed), "color " + id + " " + b);
            }
        }
    }

    @Test
    void validityOfBytes() {
        assertTrue(MapPalette.isValid((byte) 0));
        assertTrue(MapPalette.isValid((byte) (61 * 4 + 3)));
        assertFalse(MapPalette.isValid((byte) (62 * 4)));
        assertFalse(MapPalette.isValid((byte) 255));
    }

    @Test
    void exactPaletteColorsQuantizeToThemselves() {
        for (int packed = 4; packed < 62 * 4; packed++) {
            int rgb = MapPalette.rgb((byte) packed);
            byte q = MapPalette.nearest(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255);
            assertEquals(rgb, MapPalette.rgb(q), "packed " + packed); // duplicates of one color may pick another index
        }
    }

    @Test
    void quantizeKeepsTransparencyAndStaysValid() {
        int[] px = {0x00FFFFFF, 0xFFFF0000, 0xFF00FF00, 0xFF123456};
        for (boolean dither : new boolean[]{false, true}) {
            byte[] q = Quantizer.quantize(px, 2, 2, dither);
            assertEquals(0, q[0]);
            for (int i = 1; i < 4; i++) {
                assertTrue(MapPalette.isValid(q[i]));
                assertNotEquals(0, (q[i] & 255) >> 2, "opaque pixel must not turn transparent");
            }
        }
    }

    @Test
    void ditheringMixesTwoColorsOnAFlatArea() {
        int[] px = new int[64 * 64];
        java.util.Arrays.fill(px, 0xFF808080); // between two palette greys
        byte[] plain = Quantizer.quantize(px, 64, 64, false);
        byte[] dith = Quantizer.quantize(px, 64, 64, true);
        assertEquals(1, java.util.stream.IntStream.range(0, plain.length).map(i -> plain[i] & 255).distinct().count());
        assertTrue(java.util.stream.IntStream.range(0, dith.length).map(i -> dith[i] & 255).distinct().count() > 1);
        // deterministic
        assertArrayEquals(dith, Quantizer.quantize(px, 64, 64, true));
    }

    @Test
    void fitModesPlaceThePicture() {
        int[] red = new int[40 * 20];
        java.util.Arrays.fill(red, 0xFFFF0000);
        int[] fit = ImageFit.fit(red, 40, 20, 128, 128, ImageFit.Mode.FIT); // 2:1 into a square: bars top and bottom
        assertEquals(0, fit[0]);
        assertEquals(0xFFFF0000, fit[64 * 128 + 64]);
        assertEquals(0, fit[127 * 128 + 5]);
        int[] crop = ImageFit.fit(red, 40, 20, 128, 128, ImageFit.Mode.CROP);
        for (int p : crop) assertEquals(0xFFFF0000, p);
        int[] st = ImageFit.fit(red, 40, 20, 256, 128, ImageFit.Mode.STRETCH);
        assertEquals(256 * 128, st.length);
        for (int p : st) assertEquals(0xFFFF0000, p);
    }

    @Test
    void downscaleAveragesColors() {
        int[] px = new int[4 * 4];
        for (int i = 0; i < 16; i++) px[i] = (i % 2 == 0) ? 0xFF000000 : 0xFFFFFFFF;
        int[] out = ImageFit.fit(px, 4, 4, 1, 1, ImageFit.Mode.STRETCH);
        int v = out[0] & 255;
        assertTrue(v > 120 && v < 136, "got " + v);
    }

    @Test
    void tilerSplitsRowMajorAndRoundTrips() {
        int gw = 3, gh = 2, cw = gw * 128, ch = gh * 128;
        byte[] canvas = new byte[cw * ch];
        new Random(1).nextBytes(canvas);
        byte[][] maps = Tiler.split(canvas, gw, gh);
        assertEquals(6, maps.length);
        assertEquals(canvas[0], maps[0][0]);
        assertEquals(canvas[128], maps[1][0]); // second map of the first row starts 128 px to the right
        assertEquals(canvas[128 * cw], maps[3][0]); // first map of the second row
        assertEquals(canvas[(128 + 5) * cw + 2 * 128 + 7], maps[5][5 * 128 + 7]);
        assertArrayEquals(canvas, Tiler.join(maps, gw, gh));
        assertThrows(IllegalArgumentException.class, () -> Tiler.split(new byte[10], 1, 1));
    }

    private static byte[][] sampleMaps(int n) {
        byte[][] maps = new byte[n][Tiler.MAP_BYTES];
        for (int m = 0; m < n; m++) for (int i = 0; i < Tiler.MAP_BYTES; i++) maps[m][i] = (byte) (4 + (i + m) % 240);
        return maps;
    }

    @Test
    void chunkingRoundTripsThroughASession() {
        int gw = 2, gh = 2;
        byte[][] maps = sampleMaps(4);
        UploadSession s = new UploadSession(gw, gh, 0);
        assertEquals(16, Limits.totalChunks(gw, gh));
        for (int i = 15; i >= 0; i--) { // any order
            assertFalse(s.isComplete());
            assertEquals(Result.OK, s.accept(i, Limits.chunkOf(maps[i / 4], i % 4), 5));
        }
        assertTrue(s.isComplete());
        assertArrayEquals(maps[3], s.maps()[3]);
        assertArrayEquals(maps[0], s.maps()[0]);
    }

    @Test
    void sessionRefusesBadChunks() {
        UploadSession s = new UploadSession(1, 1, 0);
        byte[] ok = new byte[Limits.CHUNK_SIZE];
        assertEquals(Result.INVALID, s.accept(-1, ok, 0));
        assertEquals(Result.INVALID, s.accept(4, ok, 0));
        assertEquals(Result.INVALID, s.accept(0, new byte[10], 0));
        assertEquals(Result.INVALID, s.accept(0, null, 0));
        byte[] bad = new byte[Limits.CHUNK_SIZE];
        bad[100] = (byte) 255; // color 63 does not exist
        assertEquals(Result.INVALID, s.accept(0, bad, 0));
        assertEquals(Result.OK, s.accept(0, ok, 0));
        assertEquals(Result.INVALID, s.accept(0, ok, 0), "same chunk twice");
        assertFalse(s.isComplete());
        assertTrue(s.expired(70_000, 60_000));
        assertFalse(s.expired(30_000, 60_000));
    }

    @Test
    void gridLimitsFollowTheConfig() {
        Config c = new Config();
        assertEquals(Result.OK, Limits.checkGrid(c, 5, 5));
        assertEquals(Result.TOO_MANY, Limits.checkGrid(c, 6, 5));
        assertEquals(Result.BAD_SIZE, Limits.checkGrid(c, 0, 1));
        assertEquals(Result.BAD_SIZE, Limits.checkGrid(c, 1, 9));
        assertEquals(Result.BAD_SIZE, Limits.checkGrid(c, -3, 2));
        c.maxMapsPerImage = 4;
        assertEquals(Result.TOO_MANY, Limits.checkGrid(c, 3, 2));
        assertEquals(Result.OK, Limits.checkGrid(c, 2, 2));
        c.enabled = false;
        assertEquals(Result.DISABLED, Limits.checkGrid(c, 1, 1));
        c = new Config();
        c.maxMapsPerImage = 1000;
        c.fix();
        assertEquals(Config.HARD_MAX_MAPS, c.maxMapsPerImage);
    }

    @Test
    void costMath() {
        Config c = new Config();
        assertEquals(6, Limits.totalCost(c, 6));
        c.costPerMap = 3;
        assertEquals(18, Limits.totalCost(c, 6));
        c.costPerMap = 0;
        assertEquals(0, Limits.totalCost(c, 6));
        assertTrue(c.isFree());
        c.costPerMap = 1;
        c.costItem = "";
        assertTrue(c.isFree());
    }

    @Test
    void hourlyQuotaRolls() {
        HourlyQuota q = new HourlyQuota();
        UUID u = UUID.randomUUID();
        assertEquals(10, q.remaining(u, 10, 0));
        q.record(u, 4, 1000);
        q.record(u, 5, 2000);
        assertEquals(1, q.remaining(u, 10, 3000));
        assertEquals(Limits.HOUR_MS - 2000, q.msUntilFree(u, 3000));
        assertEquals(5, q.remaining(u, 10, 1000 + Limits.HOUR_MS)); // first entry expired
        assertEquals(10, q.remaining(u, 10, 2000 + Limits.HOUR_MS));
        assertEquals(Integer.MAX_VALUE, q.remaining(u, 0, 0));
    }

    @Test
    void resultCodesRoundTrip() {
        for (Result r : Result.values()) assertEquals(r, Result.fromCode(r.ordinal()));
        assertEquals(Result.INVALID, Result.fromCode(99));
    }

    @Test
    void ditherErrorDoesNotPileUpOnColorsOutsideThePalette() {
        // saturated colors the palette cannot reach used to accumulate error without bound and tint the next region
        int w = 128, h = 8;
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = x < 64 ? 0xFF0000FF : 0xFF808080;
        byte[] q = Quantizer.quantize(px, w, h, true);
        long r = 0, g = 0, b = 0;
        int n = 0;
        for (int y = 0; y < h; y++) for (int x = 64; x < 72; x++) {
            int c = MapPalette.rgb(q[y * w + x]);
            r += c >> 16 & 255;
            g += c >> 8 & 255;
            b += c & 255;
            n++;
        }
        assertTrue(Math.abs(r / n - 128) < 10 && Math.abs(g / n - 128) < 10 && Math.abs(b / n - 128) < 10,
                "grey right after blue must stay grey, got " + r / n + "," + g / n + "," + b / n);
    }

    @Test
    void quotaDoesNotGrowWhenTheLimitIsOff() {
        HourlyQuota q = new HourlyQuota();
        UUID u = UUID.randomUUID();
        for (int i = 0; i < 100; i++) q.record(u, 1, i * Limits.HOUR_MS / 2);
        assertTrue(q.entries(u) <= 3, "old entries must be pruned, have " + q.entries(u));
    }

    @Test
    void brokenConfigIsNeverOverwritten(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        java.nio.file.Path f = dir.resolve("lumenmaps.json");
        String mine = "{ \"maxMapsPerImage\": 9, oops this is not json";
        java.nio.file.Files.writeString(f, mine);
        Config c = Config.load(f);
        assertEquals(25, c.maxMapsPerImage, "defaults while broken");
        assertEquals(mine, java.nio.file.Files.readString(f), "the user's file must stay as it was");
        assertEquals(mine, java.nio.file.Files.readString(dir.resolve("lumenmaps.json.broken")));
        // a good file is read, repaired in memory and a missing one is created with defaults
        java.nio.file.Files.writeString(f, "{\"maxMapsPerImage\": 9, \"costItem\": null}");
        c = Config.load(f);
        assertEquals(9, c.maxMapsPerImage);
        assertEquals("", c.costItem);
        java.nio.file.Path fresh = dir.resolve("sub").resolve("lumenmaps.json");
        Config.load(fresh);
        assertTrue(java.nio.file.Files.exists(fresh));
    }
}
