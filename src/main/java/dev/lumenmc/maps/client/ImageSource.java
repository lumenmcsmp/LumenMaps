package dev.lumenmc.maps.client;

import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;

/**
 * Reads a picture the player chose: a file on disk (read only, never written) or an http(s) link. Decoding uses the game's own STB
 * library (png, jpg, gif first frame, bmp, tga...). Blocking: call it from a worker thread.
 */
public final class ImageSource {
    public static final long MAX_BYTES = 32L * 1024 * 1024;
    public static final long MAX_PIXELS = 16L * 1024 * 1024;
    /** A download that is still running after this long is cut, however slowly the server drips bytes. */
    static final long DOWNLOAD_DEADLINE_SECONDS = 45;
    private static final java.util.concurrent.ScheduledExecutorService WATCHDOG = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "LumenMaps download watchdog");
        t.setDaemon(true);
        return t;
    });

    public record Loaded(int[] argb, int w, int h) {}

    /** Failure with the lang key (without prefix) of the reason, e.g. "type" for lumenmaps.error.type. */
    public static final class LoadException extends Exception {
        public final String reason;

        public LoadException(String reason) {
            super(reason);
            this.reason = reason;
        }
    }

    private ImageSource() {}

    public static Loaded load(String text) throws LoadException {
        String s = text == null ? "" : text.trim();
        if (s.length() >= 2 && (s.startsWith("\"") && s.endsWith("\"") || s.startsWith("'") && s.endsWith("'"))) s = s.substring(1, s.length() - 1).trim();
        if (s.isEmpty()) throw new LoadException("not_found");
        String low = s.toLowerCase(Locale.ROOT);
        byte[] data;
        if (low.startsWith("https://")) data = download(s);
        else if (low.contains("://") && !low.startsWith("file:")) throw new LoadException("url");
        else data = read(s);
        return decode(data);
    }

    private static byte[] read(String s) throws LoadException {
        try {
            Path p;
            if (s.toLowerCase(Locale.ROOT).startsWith("file:")) p = Path.of(URI.create(s));
            else if (s.startsWith("~/")) p = Path.of(System.getProperty("user.home"), s.substring(2));
            else p = Path.of(s);
            if (!Files.isRegularFile(p)) throw new LoadException("not_found");
            if (Files.size(p) > MAX_BYTES) throw new LoadException("too_big");
            return Files.readAllBytes(p);
        } catch (LoadException e) {
            throw e;
        } catch (Exception e) {
            throw new LoadException("not_found");
        }
    }

    private static byte[] download(String url) throws LoadException {
        try {
            HttpClient c = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(10)).build();
            HttpResponse<InputStream> r = c.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).GET().build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            if (r.statusCode() / 100 != 2) {
                r.body().close();
                throw new LoadException("network");
            }
            if (r.headers().firstValueAsLong("content-length").orElse(0) > MAX_BYTES) {
                r.body().close();
                throw new LoadException("too_big");
            }
            // the request timeout only covers the headers: close the stream ourselves when the whole body takes too long
            var cut = WATCHDOG.schedule(() -> {
                try {
                    r.body().close();
                } catch (IOException ignored) {
                    // already closed
                }
            }, DOWNLOAD_DEADLINE_SECONDS, java.util.concurrent.TimeUnit.SECONDS);
            try (InputStream in = r.body()) {
                byte[] data = in.readNBytes((int) MAX_BYTES + 1);
                if (data.length > MAX_BYTES) throw new LoadException("too_big");
                if (cut.isDone()) throw new LoadException("network");
                return data;
            } finally {
                cut.cancel(false);
            }
        } catch (LoadException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            throw new LoadException("url");
        } catch (IOException | InterruptedException e) {
            throw new LoadException("network");
        }
    }

    static Loaded decode(byte[] data) throws LoadException {
        ByteBuffer buf = MemoryUtil.memAlloc(data.length);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            buf.put(data).flip();
            IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1), n = stack.mallocInt(1);
            if (!STBImage.stbi_info_from_memory(buf, w, h, n)) throw new LoadException("type");
            if ((long) w.get(0) * h.get(0) > MAX_PIXELS || w.get(0) <= 0 || h.get(0) <= 0) throw new LoadException("too_big");
            ByteBuffer px = STBImage.stbi_load_from_memory(buf, w, h, n, 4);
            if (px == null) throw new LoadException("type");
            try {
                int[] out = new int[w.get(0) * h.get(0)];
                for (int i = 0; i < out.length; i++) {
                    int r = px.get(i * 4) & 255, g = px.get(i * 4 + 1) & 255, b = px.get(i * 4 + 2) & 255, a = px.get(i * 4 + 3) & 255;
                    out[i] = a << 24 | r << 16 | g << 8 | b;
                }
                return new Loaded(out, w.get(0), h.get(0));
            } finally {
                STBImage.stbi_image_free(px);
            }
        } finally {
            MemoryUtil.memFree(buf);
        }
    }
}
