/*
 * ROM patching. Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package uprzx.core.patch;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.Adler32;

import org.tukaani.xz.SingleXZInputStream;

/**
 * VCDIFF (RFC 3284) as xdelta3 writes it: the default code table, xdelta3's application header and per-window
 * Adler-32 checksum, and xdelta3's LZMA secondary compression (its default when built with LZMA: each compressed
 * section is the decompressed size, then an .xz stream). The DJW and FGK secondary compressors are refused.
 */
final class Vcdiff {
    private static final int NOOP = 0, ADD = 1, RUN = 2, COPY = 3;
    private static final int VCD_SOURCE = 1, VCD_TARGET = 2, VCD_ADLER32 = 4;

    private static final byte[] TYPE1 = new byte[256], SIZE1 = new byte[256], MODE1 = new byte[256];
    private static final byte[] TYPE2 = new byte[256], SIZE2 = new byte[256], MODE2 = new byte[256];

    static { // RFC 3284 section 5.6, the default code table
        int i = 0;
        set(i++, RUN, 0, 0, NOOP, 0, 0);
        for (int s = 0; s <= 17; s++) set(i++, ADD, s, 0, NOOP, 0, 0);
        for (int m = 0; m <= 8; m++) {
            set(i++, COPY, 0, m, NOOP, 0, 0);
            for (int s = 4; s <= 18; s++) set(i++, COPY, s, m, NOOP, 0, 0);
        }
        for (int m = 0; m <= 5; m++) for (int a = 1; a <= 4; a++) for (int c = 4; c <= 6; c++) set(i++, ADD, a, 0, COPY, c, m);
        for (int m = 6; m <= 8; m++) for (int a = 1; a <= 4; a++) set(i++, ADD, a, 0, COPY, 4, m);
        for (int m = 0; m <= 8; m++) set(i++, COPY, 4, m, ADD, 1, 0);
        if (i != 256) throw new AssertionError(i);
    }

    private static void set(int i, int t1, int s1, int m1, int t2, int s2, int m2) {
        TYPE1[i] = (byte) t1; SIZE1[i] = (byte) s1; MODE1[i] = (byte) m1;
        TYPE2[i] = (byte) t2; SIZE2[i] = (byte) s2; MODE2[i] = (byte) m2;
    }

    private static final int DJW = 1, LZMA = 2, FGK = 16;

    private static final class Window {
        int indicator, deltaIndicator;
        long segLength, segPosition;
        int targetLength;
        int dataPos, instPos, addrPos, end;
        long adler;
    }

    /** A read position in a byte array, with RFC 3284 numbers. */
    private static final class Cursor {
        final byte[] b;
        int pos;
        final int end;

        Cursor(byte[] b, int pos, int end) {
            this.b = b;
            this.pos = pos;
            this.end = end;
        }

        boolean more() {
            return pos < end;
        }

        int next() throws PatchException {
            if (pos >= end) throw RomPatcher.damaged();
            return b[pos++] & 0xFF;
        }

        long number() throws PatchException {
            long v = 0;
            for (int i = 0; i < 9; i++) {
                int x = next();
                v = v << 7 | (x & 0x7F);
                if ((x & 0x80) == 0) return v;
            }
            throw RomPatcher.damaged();
        }

        /** A length of bytes that must still be in this array. */
        int length() throws PatchException {
            long n = number();
            if (n > end - pos) throw RomPatcher.damaged();
            return (int) n;
        }
    }

    private final byte[] p;
    private final List<Window> windows = new ArrayList<>();
    private long targetSize;
    private int secondary;

    Vcdiff(byte[] patch) throws PatchException {
        p = patch;
        parse();
    }

    long targetSize() {
        return targetSize;
    }

    private static PatchException unsupported(String what) {
        return new PatchException(PatchException.Kind.UNSUPPORTED, "This xdelta patch uses " + what
                + ", which the app cannot read. Apply it with xdelta on a computer, or ask for a patch made with xdelta3 -S lzma or -S none.");
    }

    private void parse() throws PatchException {
        Cursor c = new Cursor(p, 4, p.length);
        int indicator = c.next();
        if ((indicator & ~7) != 0) throw RomPatcher.damaged();
        if ((indicator & 1) != 0) {
            secondary = c.next();
            if (secondary == DJW) throw unsupported("DJW compression");
            if (secondary == FGK) throw unsupported("FGK compression");
            if (secondary != LZMA) throw unsupported("an unknown kind of compression");
        }
        if ((indicator & 2) != 0) throw unsupported("its own code table");
        if ((indicator & 4) != 0) { // xdelta3's application header (file names)
            int skip = c.length(); // read first: "c.pos += c.length()" would add to the old position
            c.pos += skip;
        }
        while (c.more()) {
            Window w = new Window();
            w.indicator = c.next();
            if ((w.indicator & ~7) != 0 || (w.indicator & 3) == 3) throw RomPatcher.damaged();
            if ((w.indicator & 3) != 0) {
                w.segLength = c.number();
                w.segPosition = c.number();
                if (w.segLength > RomPatcher.MAX_SIZE || w.segPosition > RomPatcher.MAX_SIZE) throw RomPatcher.tooBig();
            }
            int deltaLength = c.length();
            int start = c.pos;
            long targetLength = c.number();
            if (targetLength > RomPatcher.MAX_SIZE) throw RomPatcher.tooBig();
            w.targetLength = (int) targetLength;
            w.deltaIndicator = c.next();
            if ((w.deltaIndicator & ~7) != 0) throw RomPatcher.damaged();
            if (w.deltaIndicator != 0 && secondary == 0) throw RomPatcher.damaged();
            int dataLength = c.length(), instLength = c.length(), addrLength = c.length();
            if ((w.indicator & VCD_ADLER32) != 0) {
                w.adler = (long) c.next() << 24 | c.next() << 16 | c.next() << 8 | c.next();
            }
            w.dataPos = c.pos;
            w.instPos = w.dataPos + dataLength;
            w.addrPos = w.instPos + instLength;
            w.end = w.addrPos + addrLength;
            if (w.end < 0 || w.end > p.length || w.end != start + deltaLength) throw RomPatcher.damaged();
            c.pos = w.end;
            targetSize += w.targetLength;
            if (targetSize > RomPatcher.MAX_SIZE) throw RomPatcher.tooBig();
            windows.add(w);
        }
    }

    /**
     * xdelta3 keeps one LZMA stream per kind of section (data, instructions, addresses) for the whole patch and
     * flushes it at the end of each window: only the first compressed section starts with the .xz header, and
     * the stream continues in the next window's section. So each kind has one decoder, fed section by section.
     */
    private static final class Feed extends java.io.InputStream {
        byte[] b;
        int pos, end;

        @Override
        public int read() {
            return pos < end ? b[pos++] & 0xFF : -1;
        }

        @Override
        public int read(byte[] to, int off, int len) {
            if (len == 0) return 0;
            if (pos >= end) return -1;
            int n = Math.min(len, end - pos);
            System.arraycopy(b, pos, to, off, n);
            pos += n;
            return n;
        }
    }

    private final Feed[] feeds = {new Feed(), new Feed(), new Feed()};
    private final SingleXZInputStream[] decoders = new SingleXZInputStream[3];

    /** One section of a window, decompressed if its bit is set. [kind] is 0 data, 1 instructions, 2 addresses. */
    private Cursor section(Window w, int kind, int from, int to) throws PatchException {
        if ((w.deltaIndicator & (1 << kind)) == 0) return new Cursor(p, from, to);
        Cursor c = new Cursor(p, from, to);
        long size = c.number();
        if (size > RomPatcher.MAX_SIZE) throw RomPatcher.damaged();
        byte[] out = new byte[(int) size];
        Feed feed = feeds[kind];
        feed.b = p;
        feed.pos = c.pos;
        feed.end = to;
        try {
            if (decoders[kind] == null) decoders[kind] = new SingleXZInputStream(feed);
            int n = 0;
            while (n < out.length) {
                int r = decoders[kind].read(out, n, out.length - n);
                if (r < 0) throw RomPatcher.damaged();
                n += r;
            }
            // The window's Adler-32 checks the result.
        } catch (java.io.IOException | RuntimeException e) {
            throw RomPatcher.damaged();
        }
        return new Cursor(out, 0, out.length);
    }

    void apply(ByteBuffer src, ByteBuffer dst, boolean checkRom) throws PatchException {
        int out = 0;
        boolean usesSource = false;
        long[] near = new long[4];
        long[] same = new long[3 * 256];
        for (Window w : windows) {
            ByteBuffer seg = null;
            int segLength = (int) w.segLength, segPos = (int) w.segPosition;
            if ((w.indicator & VCD_SOURCE) != 0) {
                usesSource = true;
                if ((long) segPos + segLength > src.capacity()) throw RomPatcher.wrongRom("it reads past the end of the ROM");
                seg = src;
            } else if ((w.indicator & VCD_TARGET) != 0) {
                if ((long) segPos + segLength > out) throw RomPatcher.damaged();
                seg = dst;
            } else {
                segLength = 0;
            }
            Cursor data = section(w, 0, w.dataPos, w.instPos);
            Cursor inst = section(w, 1, w.instPos, w.addrPos);
            Cursor addrs = section(w, 2, w.addrPos, w.end);
            java.util.Arrays.fill(near, 0);
            java.util.Arrays.fill(same, 0);
            int nextNear = 0;
            int t = 0; // bytes of this window written
            int limit = w.targetLength;
            while (inst.more()) {
                int code = inst.next();
                for (int half = 0; half < 2; half++) {
                    int type = half == 0 ? TYPE1[code] : TYPE2[code];
                    if (type == NOOP) continue;
                    int size = half == 0 ? SIZE1[code] : SIZE2[code];
                    if (size == 0) {
                        long n = inst.number();
                        if (n > limit - t) throw RomPatcher.damaged();
                        size = (int) n;
                    }
                    if (size > limit - t) throw RomPatcher.damaged();
                    switch (type) {
                        case ADD:
                            if (size > data.end - data.pos) throw RomPatcher.damaged();
                            RomPatcher.copy(data.b, data.pos, dst, out + t, size);
                            data.pos += size;
                            break;
                        case RUN: {
                            byte b = (byte) data.next();
                            for (int i = 0; i < size; i++) dst.put(out + t + i, b);
                            break;
                        }
                        default: { // COPY
                            int mode = half == 0 ? MODE1[code] : MODE2[code];
                            long here = (long) segLength + t;
                            long addr;
                            if (mode == 0) addr = addrs.number();
                            else if (mode == 1) addr = here - addrs.number();
                            else if (mode < 6) addr = near[mode - 2] + addrs.number();
                            else addr = same[(mode - 6) * 256 + addrs.next()];
                            near[nextNear] = addr;
                            nextNear = (nextNear + 1) & 3;
                            same[(int) (addr % (3 * 256))] = addr;
                            if (addr < 0 || addr >= here) throw RomPatcher.damaged();
                            int a = (int) addr;
                            if (a + size <= segLength) {
                                RomPatcher.copy(seg, segPos + a, dst, out + t, size); // before this window: no overlap
                            } else {
                                for (int i = 0; i < size; i++, a++) { // may repeat bytes this copy just wrote
                                    byte b = a < segLength ? seg.get(segPos + a) : dst.get(out + a - segLength);
                                    dst.put(out + t + i, b);
                                }
                            }
                            break;
                        }
                    }
                    t += size;
                }
            }
            if (t != limit || data.more() || addrs.more()) throw RomPatcher.damaged();
            if (checkRom && (w.indicator & VCD_ADLER32) != 0) {
                Adler32 check = new Adler32();
                ByteBuffer part = dst.duplicate();
                part.limit(out + limit);
                part.position(out);
                check.update(part);
                if (check.getValue() != w.adler) {
                    if (usesSource) throw RomPatcher.wrongRom(null);
                    throw RomPatcher.damaged();
                }
            }
            out += limit;
        }
    }
}
