package dev.lumenmc.maps.client;

import java.util.Locale;

/**
 * The system's own "open file" window (AWT FileDialog). It only ever READS the file the player picks. Blocking, so call it off the
 * game thread. Returns null when cancelled or when this Java has no desktop module / no display (then paste a path or drop a file).
 */
public final class FilePicker {
    private FilePicker() {}

    public static String pick(String title) {
        try {
            System.setProperty("java.awt.headless", "false");
            java.awt.FileDialog d = new java.awt.FileDialog((java.awt.Frame) null, title, java.awt.FileDialog.LOAD);
            d.setFilenameFilter((dir, name) -> {
                String n = name.toLowerCase(Locale.ROOT);
                return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".gif") || n.endsWith(".bmp") || n.endsWith(".tga");
            });
            d.setVisible(true);
            String file = d.getFile();
            String dir = d.getDirectory();
            d.dispose();
            return file == null ? null : java.nio.file.Path.of(dir == null ? "" : dir, file).toString();
        } catch (Throwable t) {
            return null;
        }
    }
}
