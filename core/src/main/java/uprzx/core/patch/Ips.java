/*
 * ROM patching. Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package uprzx.core.patch;

import java.nio.ByteBuffer;

/** IPS, with the Lunar IPS truncation extension (3 bytes after "EOF" give the new size). No checksums. */
final class Ips {
    private static final int EOF = 0x454F46;

    private Ips() {
    }

    static long targetSize(byte[] p, long sourceSize) throws PatchException {
        long size = sourceSize;
        int pos = 5;
        while (true) {
            if (pos + 3 > p.length) throw RomPatcher.damaged();
            int offset = be(p, pos, 3);
            pos += 3;
            if (offset == EOF) {
                if (p.length - pos == 3) return be(p, pos, 3);
                return size;
            }
            if (pos + 2 > p.length) throw RomPatcher.damaged();
            int len = be(p, pos, 2);
            pos += 2;
            long end;
            if (len == 0) {
                if (pos + 3 > p.length) throw RomPatcher.damaged();
                end = offset + (long) be(p, pos, 2);
                pos += 3;
            } else {
                if (pos + len > p.length) throw RomPatcher.damaged();
                end = offset + (long) len;
                pos += len;
            }
            size = Math.max(size, end);
        }
    }

    static void apply(byte[] p, ByteBuffer src, ByteBuffer dst) {
        int size = dst.capacity();
        RomPatcher.copy(src, 0, dst, 0, Math.min(src.capacity(), size));
        int pos = 5;
        while (true) {
            int offset = be(p, pos, 3);
            pos += 3;
            if (offset == EOF) return;
            int len = be(p, pos, 2);
            pos += 2;
            if (len == 0) {
                int count = be(p, pos, 2);
                byte value = p[pos + 2];
                pos += 3;
                for (int i = 0; i < count && offset + i < size; i++) dst.put(offset + i, value); // a truncation can cut a record
            } else {
                int n = Math.max(0, Math.min(len, size - offset));
                if (n > 0) RomPatcher.copy(p, pos, dst, offset, n);
                pos += len;
            }
        }
    }

    private static int be(byte[] b, int at, int n) {
        int v = 0;
        for (int i = 0; i < n; i++) v = v << 8 | (b[at + i] & 0xFF);
        return v;
    }
}
