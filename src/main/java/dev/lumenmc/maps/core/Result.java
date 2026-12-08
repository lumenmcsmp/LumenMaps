package dev.lumenmc.maps.core;

/** Outcome of a request, shared by the server rules and the answer packet. The code is what travels over the network. */
public enum Result {
    OK, DISABLED, NO_PERMISSION, BAD_SIZE, TOO_MANY, QUOTA, NO_ITEMS, TOO_FAST, INVALID, TIMEOUT, NO_UPLOAD, READY;

    public String langKey() {
        return "lumenmaps.denied." + name().toLowerCase(java.util.Locale.ROOT);
    }

    public static Result fromCode(int code) {
        Result[] all = values();
        return code >= 0 && code < all.length ? all[code] : INVALID;
    }
}
