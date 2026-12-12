package dev.lumenmc.maps.client.gui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.lumenmc.maps.LumenMaps;
import dev.lumenmc.maps.client.ClientUploader;
import dev.lumenmc.maps.client.ImageSource;
import dev.lumenmc.maps.core.ImageFit;
import dev.lumenmc.maps.core.Quantizer;
import dev.lumenmc.maps.core.Result;
import dev.lumenmc.maps.core.Tiler;
import dev.lumenmc.ui.screen.LumenScreen;
import dev.lumenmc.ui.widget.Widgets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Pick a picture, choose size / fit / dithering, see it in map colors, and send it to the server. */
public final class ImageScreen extends LumenScreen {
    private static final Identifier PREVIEW_ID = Identifier.fromNamespaceAndPath(LumenMaps.MODID, "preview");
    private static final List<Integer> SIZES = List.of(1, 2, 3, 4, 5);
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "LumenMaps worker");
        t.setDaemon(true);
        return t;
    });

    // remembered between openings
    private static String lastSource = "";
    private static int gridW = 2, gridH = 2;
    private static ImageFit.Mode mode = ImageFit.Mode.FIT;
    private static boolean dither = true;

    private ImageSource.Loaded image;
    private String status = "";
    private boolean busyLoading;
    private final AtomicInteger generation = new AtomicInteger();
    private byte[] canvas; // quantized preview, gridW*128 x gridH*128 of the settings it was built with
    private int canvasW, canvasH;
    private DynamicTexture texture;
    private boolean building;
    private EditBox source;
    private Button create;

    public ImageScreen(Screen parent) {
        super(Component.translatable("lumenmaps.screen.title"), parent);
        if (!ClientUploader.busy()) ClientUploader.reset(); // forget "created" / "refused" from the last time
        ClientUploader.askCost();
    }

    @Override
    protected void init() {
        int bw = Math.min(this.width - 20, 360);
        int left = (this.width - bw) / 2;
        int y = 30;
        closed = false;
        source = new EditBox(this.font, left, y, Math.max(40, bw - 150), 20, Component.translatable("lumenmaps.screen.source"));
        source.setMaxLength(1024);
        source.setHint(Component.translatable("lumenmaps.screen.source_hint"));
        source.setValue(lastSource);
        addRenderableWidget(source);
        addRenderableWidget(Widgets.plain(left + bw - 146, y, 74, Component.translatable("lumenmaps.screen.browse"), null, b -> browse()));
        addRenderableWidget(Widgets.plain(left + bw - 70, y, 70, Component.translatable("lumenmaps.screen.load"), null, b -> loadFromBox()));

        y += 24;
        int cw = (bw - 6) / 2;
        addRenderableWidget(Widgets.cycle(left, y, cw, Component.translatable("lumenmaps.screen.width"), null, SIZES, () -> gridW,
                v -> { gridW = v; rebuild(); }, v -> Component.literal(String.valueOf(v))));
        addRenderableWidget(Widgets.cycle(left + cw + 6, y, cw, Component.translatable("lumenmaps.screen.height"), null, SIZES, () -> gridH,
                v -> { gridH = v; rebuild(); }, v -> Component.literal(String.valueOf(v))));
        y += 24;
        addRenderableWidget(Widgets.cycle(left, y, cw, Component.translatable("lumenmaps.screen.mode"), null, List.of(ImageFit.Mode.values()), () -> mode,
                v -> { mode = v; rebuild(); }, v -> Component.translatable("lumenmaps.screen.mode." + v.name().toLowerCase(java.util.Locale.ROOT))));
        addRenderableWidget(Widgets.toggle(left + cw + 6, y, cw, Component.translatable("lumenmaps.screen.dither"), null, () -> dither,
                v -> { dither = v; rebuild(); }));

        int fy = this.height - 28;
        create = addRenderableWidget(Widgets.plain(left, fy, cw, Component.translatable("lumenmaps.screen.create"), null, b -> send()));
        addRenderableWidget(Widgets.plain(left + cw + 6, fy, cw, Component.translatable("lumenmaps.screen.cancel"), null, b -> onClose()));
        create.active = false;
        if (image != null) rebuild();
    }

    @Override
    protected boolean drawsTitle() {
        return true;
    }

    private boolean closed;

    private void loadFromBox() {
        String text = source.getValue();
        lastSource = text;
        if (text.isBlank() || busyLoading) return;
        busyLoading = true;
        status = Component.translatable("lumenmaps.screen.loading").getString();
        WORKER.execute(() -> {
            String err = null;
            ImageSource.Loaded loaded = null;
            try {
                loaded = ImageSource.load(text);
            } catch (ImageSource.LoadException e) {
                err = Component.translatable("lumenmaps.error." + e.reason).getString();
            } catch (Throwable t) {
                err = Component.translatable("lumenmaps.error.type").getString();
            }
            ImageSource.Loaded l = loaded;
            String e = err;
            Minecraft.getInstance().execute(() -> {
                busyLoading = false;
                if (closed) return; // the player left meanwhile: a preview now would register a texture nobody releases
                if (l == null) {
                    status = Component.translatable("lumenmaps.screen.error", e).getString();
                    return;
                }
                image = l;
                status = "";
                rebuild();
            });
        });
    }

    private void browse() {
        String title = Component.translatable("lumenmaps.screen.title").getString();
        // its own thread: the system dialog blocks until the player closes it, and the worker must stay free for the preview
        Thread t = new Thread(() -> {
            var pick = dev.lumenmc.maps.client.FilePicker.choose(title);
            Minecraft.getInstance().execute(() -> {
                if (pick.outcome() == dev.lumenmc.maps.client.FilePicker.Outcome.UNAVAILABLE) {
                    status = Component.translatable("lumenmaps.error.no_picker").getString();
                } else if (pick.path() != null) {
                    source.setValue(pick.path());
                    loadFromBox();
                }
            });
        }, "LumenMaps file picker");
        t.setDaemon(true);
        t.start();
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (paths.isEmpty()) return;
        source.setValue(paths.get(0).toString());
        loadFromBox();
    }

    /** Recomputes the preview in the background; only the newest request is applied. */
    private void rebuild() {
        if (image == null) return;
        int gen = generation.incrementAndGet();
        ImageSource.Loaded img = image;
        int gw = gridW, gh = gridH;
        ImageFit.Mode m = mode;
        boolean d = dither;
        building = true;
        if (create != null) create.active = false;
        WORKER.execute(() -> {
            if (gen != generation.get()) return;
            int cw = gw * Tiler.MAP_SIZE, ch = gh * Tiler.MAP_SIZE;
            byte[] q = Quantizer.quantize(ImageFit.fit(img.argb(), img.w(), img.h(), cw, ch, m), cw, ch, d);
            int[] argb = Quantizer.toArgb(q);
            Minecraft.getInstance().execute(() -> {
                if (gen != generation.get()) return;
                showPreview(q, argb, cw, ch);
                building = false;
                if (create != null) create.active = true;
            });
        });
    }

    private void showPreview(byte[] q, int[] argb, int cw, int ch) {
        canvas = q;
        canvasW = cw;
        canvasH = ch;
        closeTexture();
        texture = new DynamicTexture(() -> "lumenui maps preview", cw, ch, false);
        NativeImage px = texture.getPixels();
        for (int y = 0; y < ch; y++) for (int x = 0; x < cw; x++) px.setPixel(x, y, argb[y * cw + x]);
        texture.upload();
        Minecraft.getInstance().getTextureManager().register(PREVIEW_ID, texture);
    }

    private void closeTexture() {
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(PREVIEW_ID);
            texture = null;
        }
    }

    private void send() {
        if (canvas == null || building || ClientUploader.busy()) return;
        int gw = canvasW / Tiler.MAP_SIZE, gh = canvasH / Tiler.MAP_SIZE;
        ClientUploader.start(Tiler.split(canvas, gw, gh), gw, gh);
    }

    private static Component refusedLine() {
        if (ClientUploader.refusal() != Result.NO_ITEMS) return Component.translatable("lumenmaps.screen.refused");
        int n = ClientUploader.refusalArg();
        return n > 0 ? Component.translatable("lumenmaps.screen.no_empty_maps", n)
                : Component.translatable("lumenmaps.screen.no_cost_items", -n);
    }

    /** The idle line: how many maps this size makes and what they cost this player. */
    private Component countLine() {
        int maps = gridW * gridH;
        var cost = ClientUploader.cost();
        if (cost == null) {
            return image == null ? Component.translatable("lumenmaps.screen.no_image")
                    : Component.translatable("lumenmaps.screen.maps_count", maps, gridW, gridH);
        }
        if (cost.perMap() <= 0) return Component.translatable("lumenmaps.screen.cost_free", maps, gridW, gridH);
        long total = (long) maps * cost.perMap();
        return cost.inEmptyMaps() ? Component.translatable("lumenmaps.screen.cost_empty_maps", maps, gridW, gridH, total)
                : Component.translatable("lumenmaps.screen.cost_items", maps, gridW, gridH, total, cost.item());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        super.extractRenderState(g, mx, my, dt);
        ClientUploader.State st = ClientUploader.state();
        if (create != null) create.active = canvas != null && !building && !ClientUploader.busy();

        int top = 30 + 24 * 3 + 4, bottom = this.height - 54;
        int areaW = this.width - 20, areaH = bottom - top;
        Component line;
        if (st == ClientUploader.State.SENDING || st == ClientUploader.State.WAITING) {
            line = Component.translatable("lumenmaps.screen.sending", ClientUploader.percent());
        } else if (st == ClientUploader.State.DONE) line = Component.translatable("lumenmaps.screen.created");
        else if (st == ClientUploader.State.REFUSED) line = refusedLine();
        else if (!status.isEmpty()) line = Component.literal(status);
        else if (building) line = Component.translatable("lumenmaps.screen.rendering");
        else line = countLine();
        g.centeredText(this.font, line, this.width / 2, bottom + 6, st == ClientUploader.State.REFUSED ? 0xFFFF6B6B : 0xFFFFFFFF);
        g.centeredText(this.font, Component.translatable("lumenmaps.screen.drop_hint"), this.width / 2, bottom + 18, 0xFF9A9A9A);

        if (areaH < 20) return;
        // preview, as large as fits, keeping the grid's proportions
        int gw = gridW, gh = gridH;
        double scale = Math.min((double) areaW / gw, (double) areaH / gh);
        int pw = (int) (gw * scale), ph = (int) (gh * scale);
        int px = (this.width - pw) / 2, py = top + (areaH - ph) / 2;
        g.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, 0xFF000000);
        g.fill(px, py, px + pw, py + ph, 0xFF2B2B2B);
        if (texture != null && canvasW == gw * Tiler.MAP_SIZE && canvasH == gh * Tiler.MAP_SIZE) {
            g.blit(RenderPipelines.GUI_TEXTURED, PREVIEW_ID, px, py, 0f, 0f, pw, ph, canvasW, canvasH, canvasW, canvasH);
        }
        for (int c = 0; c < gw; c++) {
            for (int r = 0; r < gh; r++) {
                int x0 = px + c * pw / gw, x1 = px + (c + 1) * pw / gw, y0 = py + r * ph / gh, y1 = py + (r + 1) * ph / gh;
                g.outline(x0, y0, x1 - x0, y1 - y0, 0x66FFFFFF);
            }
        }
    }

    @Override
    protected void onLeave() {
        lastSource = source.getValue();
        generation.incrementAndGet();
        if (ClientUploader.busy()) ClientUploader.cancel();
        else ClientUploader.reset();
        closeTexture();
    }

    @Override
    public void removed() {
        closed = true;
        generation.incrementAndGet();
        closeTexture();
        super.removed();
    }
}
