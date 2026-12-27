/*
 * ROM patching. Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package uprzx.core.patch;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.zip.CRC32;

/**
 * Applies an IPS, UPS, BPS or xdelta (VCDIFF) patch to a ROM.
 * The ROM and the patched ROM are memory-mapped files, so a 512 MB DS game does not need 512 MB of Java heap;
 * only the patch itself is held in memory. The checks (patch checksum, which ROM it is for) all run before
 * anything is written.
 */
public final class RomPatcher {

    /** Larger files cannot be mapped as one buffer. Only 3DS games are this big. */
    public static final long MAX_SIZE = Integer.MAX_VALUE;

    private RomPatcher() {
    }

    /** The patch's format, or NOT_A_PATCH. */
    public static PatchFormat format(byte[] patch) throws PatchException {
        PatchFormat f = PatchFormat.detect(patch);
        if (f == null) {
            throw new PatchException(PatchException.Kind.NOT_A_PATCH,
                    "This is not a patch file the app can use. It reads IPS, UPS, BPS and xdelta patches.");
        }
        return f;
    }

    /** Patches a ROM held in memory. For tests and small ROMs. */
    public static byte[] apply(byte[] rom, byte[] patch) throws PatchException {
        return apply(rom, patch, true);
    }

    /** See {@link #apply(File, byte[], File, boolean)} for [checkRom]. */
    public static byte[] apply(byte[] rom, byte[] patch, boolean checkRom) throws PatchException {
        PatchFormat f = format(patch);
        ByteBuffer src = ByteBuffer.wrap(rom);
        long size = check(f, patch, src, checkRom);
        ByteBuffer dst = ByteBuffer.allocate((int) size);
        applyChecked(f, patch, src, dst, checkRom);
        return dst.array();
    }

    public static PatchFormat apply(File rom, byte[] patch, File out) throws PatchException, IOException {
        return apply(rom, patch, out, true);
    }

    /**
     * Writes [rom] with [patch] applied to [out] (replaced if it exists). On failure [out] is deleted.
     * Returns the patch's format.
     * [checkRom] false skips the checksums of the ROM and of the result (UPS, BPS, xdelta), as Delta Patcher's
     * "checksum validation" off does: for add-on patches made for the same base, stacked on top of each other
     * (Renegade Platinum's readme asks for it). The patch's own checksum and structure are still checked.
     */
    public static PatchFormat apply(File rom, byte[] patch, File out, boolean checkRom) throws PatchException, IOException {
        PatchFormat f = format(patch);
        boolean ok = false;
        try (RandomAccessFile in = new RandomAccessFile(rom, "r"); FileChannel ic = in.getChannel()) {
            long size = ic.size();
            if (size > MAX_SIZE) throw tooBig();
            ByteBuffer src = size == 0 ? ByteBuffer.allocate(0) : ic.map(FileChannel.MapMode.READ_ONLY, 0, size);
            try {
                long targetSize = check(f, patch, src, checkRom);
                try (RandomAccessFile o = new RandomAccessFile(out, "rw"); FileChannel oc = o.getChannel()) {
                    o.setLength(0); // the unwritten parts of the new size read as zero, as the formats expect
                    o.setLength(targetSize);
                    ByteBuffer dst = targetSize == 0 ? ByteBuffer.allocate(0) : oc.map(FileChannel.MapMode.READ_WRITE, 0, targetSize);
                    try {
                        applyChecked(f, patch, src, dst, checkRom);
                        if (dst instanceof MappedByteBuffer) ((MappedByteBuffer) dst).force();
                    } finally {
                        unmap(dst);
                    }
                }
            } finally {
                unmap(src);
            }
            ok = true;
            return f;
        } finally {
            if (!ok) deleteUnmapped(out);
        }
    }

    /**
     * Lets go of a mapped file straight away. Windows keeps a mapped file from being deleted or written again, so without
     * this the same game could not be patched twice. On a PC's Java only; Android has no such method and no such problem.
     * The buffer must not be used afterwards.
     */
    private static void unmap(ByteBuffer b) {
        if (!(b instanceof MappedByteBuffer)) return;
        try {
            Class<?> unsafe = Class.forName("sun.misc.Unsafe");
            java.lang.reflect.Field one = unsafe.getDeclaredField("theUnsafe");
            one.setAccessible(true);
            unsafe.getMethod("invokeCleaner", ByteBuffer.class).invoke(one.get(null), b);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // unmapped when the buffer is garbage collected
        }
    }

    /**
     * Windows (not Android) refuses to delete a file while a mapping of it is alive, and Java only unmaps a
     * buffer once it is garbage collected. So if the first delete fails, collect and try again a few times.
     */
    private static void deleteUnmapped(File f) {
        for (int i = 0; i < 10 && !f.delete() && f.exists(); i++) {
            System.gc();
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** Checks the patch and that it fits the ROM; returns the patched ROM's size. Writes nothing. */
    static long check(PatchFormat f, byte[] patch, ByteBuffer src, boolean checkRom) throws PatchException {
        long size;
        switch (f) {
            case IPS: size = Ips.targetSize(patch, src.capacity()); break;
            case UPS: size = Beat.checkUps(patch, src, checkRom); break;
            case BPS: size = Beat.checkBps(patch, src, checkRom); break;
            default: size = new Vcdiff(patch).targetSize(); break;
        }
        if (size > MAX_SIZE) throw tooBig();
        return size;
    }

    /** [dst] is zero-filled and has the size check() returned. */
    static void applyChecked(PatchFormat f, byte[] patch, ByteBuffer src, ByteBuffer dst, boolean checkRom) throws PatchException {
        switch (f) {
            case IPS: Ips.apply(patch, src, dst); break;
            case UPS: Beat.applyUps(patch, src, dst, checkRom); break;
            case BPS: Beat.applyBps(patch, src, dst, checkRom); break;
            default: new Vcdiff(patch).apply(src, dst, checkRom); break;
        }
    }

    // --- shared helpers ---

    static PatchException damaged() {
        return new PatchException(PatchException.Kind.DAMAGED, "The patch file is damaged or incomplete. Download it again.");
    }

    static PatchException wrongRom(String detail) {
        return new PatchException(PatchException.Kind.WRONG_ROM, "This patch is for a different ROM or a different version of this game"
                + (detail == null ? "." : " (" + detail + ").") + " Most patches need a clean, unmodified dump; the patch's readme says which.");
    }

    static PatchException alreadyPatched() {
        return new PatchException(PatchException.Kind.ALREADY_PATCHED, "This ROM already has this patch applied.");
    }

    static PatchException tooBig() {
        return new PatchException(PatchException.Kind.TOO_BIG, "Patching files over 2 GB is not supported.");
    }

    static long crc32(ByteBuffer b) {
        CRC32 c = new CRC32();
        c.update(b.duplicate());
        return c.getValue();
    }

    static long crc32(byte[] b, int off, int len) {
        CRC32 c = new CRC32();
        c.update(b, off, len);
        return c.getValue();
    }

    static long le32(byte[] b, int at) {
        return (b[at] & 0xFFL) | (b[at + 1] & 0xFFL) << 8 | (b[at + 2] & 0xFFL) << 16 | (b[at + 3] & 0xFFL) << 24;
    }

    static String hex(long crc) {
        return String.format("%08X", crc);
    }

    /** Bulk copy between absolute positions; the ranges must not overlap within one buffer. */
    static void copy(ByteBuffer src, int srcPos, ByteBuffer dst, int dstPos, int len) {
        if (len == 0) return;
        ByteBuffer s = src.duplicate();
        s.limit(srcPos + len);
        s.position(srcPos);
        ByteBuffer d = dst.duplicate();
        d.position(dstPos);
        d.put(s);
    }

    static void copy(byte[] src, int srcPos, ByteBuffer dst, int dstPos, int len) {
        ByteBuffer d = dst.duplicate();
        d.position(dstPos);
        d.put(src, srcPos, len);
    }
}
