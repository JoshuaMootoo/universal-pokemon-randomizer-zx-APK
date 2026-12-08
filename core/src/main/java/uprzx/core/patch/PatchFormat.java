/*
 * ROM patching. Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package uprzx.core.patch;

/** The patch formats the app applies, recognised by their first bytes (never by the file name). */
public enum PatchFormat {
    IPS("IPS"), UPS("UPS"), BPS("BPS"), XDELTA("xdelta");

    public final String label;

    PatchFormat(String label) {
        this.label = label;
    }

    /** At least this many bytes are needed to recognise a format. */
    public static final int HEAD_LENGTH = 5;

    /** The format of a patch that starts with [head], or null if it is none of them. */
    public static PatchFormat detect(byte[] head) {
        if (starts(head, "PATCH")) return IPS;
        if (starts(head, "UPS1")) return UPS;
        if (starts(head, "BPS1")) return BPS;
        if (head.length >= 4 && (head[0] & 0xFF) == 0xD6 && (head[1] & 0xFF) == 0xC3 && (head[2] & 0xFF) == 0xC4 && head[3] == 0) {
            return XDELTA; // VCDIFF (RFC 3284), what xdelta3 writes
        }
        return null;
    }

    private static boolean starts(byte[] b, String magic) {
        if (b.length < magic.length()) return false;
        for (int i = 0; i < magic.length(); i++) {
            if (b[i] != (byte) magic.charAt(i)) return false;
        }
        return true;
    }
}
