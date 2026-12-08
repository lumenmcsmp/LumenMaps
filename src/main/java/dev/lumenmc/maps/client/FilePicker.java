package dev.lumenmc.maps.client;

import java.util.Locale;

/**
 * The system's own "open file" window (AWT FileDialog). It only ever READS the file the player picks. Blocking, so call it off the
 * game thread. UNAVAILABLE when this Java has no desktop module / no display (then paste a path or drop a file).
 */
public final class FilePicker {
    private FilePicker() {}

    /** Why no file came back. */
    public enum Outcome { PICKED, CANCELLED, UNAVAILABLE }

    public record Pick(Outcome outcome, String path) {}

    public static Pick choose(String title) {
        try {
            Class.forName("java.awt.FileDialog"); // a JRE without the java.desktop module has no such class
        } catch (Throwable t) {
            return new Pick(Outcome.UNAVAILABLE, null);
        }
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
            return file == null ? new Pick(Outcome.CANCELLED, null) : new Pick(Outcome.PICKED, java.nio.file.Path.of(dir == null ? "" : dir, file).toString());
        } catch (Throwable t) {
            // HeadlessException (no display), missing toolkit, native errors: tell the player instead of crashing
            return new Pick(Outcome.UNAVAILABLE, null);
        }
    }
}
