/*
 * ROM patching. Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package uprzx.core.patch;

/** A patch that cannot be applied. The message is ready to show to the user. */
public class PatchException extends Exception {

    public enum Kind {
        /** Not a patch file this app reads. */
        NOT_A_PATCH,
        /** A patch this app cannot apply (a feature of the format it does not support). */
        UNSUPPORTED,
        /** The patch file is cut short or damaged. */
        DAMAGED,
        /** The patch is for a different ROM, or a different version of it. */
        WRONG_ROM,
        /** The ROM already has this patch. */
        ALREADY_PATCHED,
        /** The ROM or the patched ROM is over 2 GB. */
        TOO_BIG,
    }

    public final Kind kind;

    public PatchException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }
}
