/*
 * ROM patching. Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package uprzx.core.patch;

import java.nio.ByteBuffer;

/** UPS and BPS (both by byuu): sizes as variable-length numbers, CRC32s of ROM, result and patch at the end. */
final class Beat {
    private Beat() {
    }

    /** A cursor over the patch, up to the 12-byte footer. */
    private static final class Reader {
        final byte[] p;
        final int end;
        int pos;

        Reader(byte[] p, int pos) {
            this.p = p;
            this.end = p.length - 12;
            this.pos = pos;
        }

        long number() throws PatchException {
            long data = 0, shift = 1;
            while (true) {
                if (pos >= end || shift > (1L << 56)) throw RomPatcher.damaged();
                int x = p[pos++] & 0xFF;
                data += (x & 0x7F) * shift;
                if ((x & 0x80) != 0) return data;
                shift <<= 7;
                data += shift;
            }
        }

        int size() throws PatchException {
            long n = number();
            if (n > RomPatcher.MAX_SIZE) throw RomPatcher.tooBig();
            return (int) n;
        }
    }

    /** Patch checksum, then which ROM it is for. Returns the reader just after the header. */
    private static Reader header(byte[] p, ByteBuffer src, long[] sizes, boolean checkRom) throws PatchException {
        if (p.length < 4 + 3 + 12) throw RomPatcher.damaged();
        if (RomPatcher.crc32(p, 0, p.length - 4) != RomPatcher.le32(p, p.length - 4)) throw RomPatcher.damaged();
        Reader r = new Reader(p, 4);
        sizes[0] = r.number();
        sizes[1] = r.number();
        if (sizes[1] > RomPatcher.MAX_SIZE) throw RomPatcher.tooBig();
        if (!checkRom) return r;
        long wantCrc = RomPatcher.le32(p, p.length - 12), resultCrc = RomPatcher.le32(p, p.length - 8);
        long size = src.capacity();
        if (size == sizes[0]) {
            long crc = RomPatcher.crc32(src);
            if (crc == wantCrc) return r;
            if (size == sizes[1] && crc == resultCrc) throw RomPatcher.alreadyPatched();
            throw RomPatcher.wrongRom("it needs a ROM with CRC32 " + RomPatcher.hex(wantCrc) + ", yours is " + RomPatcher.hex(crc));
        }
        if (size == sizes[1] && RomPatcher.crc32(src) == resultCrc) throw RomPatcher.alreadyPatched();
        throw RomPatcher.wrongRom("it needs a ROM of " + sizes[0] + " bytes, yours is " + size);
    }

    private static void checkResult(byte[] p, ByteBuffer dst, boolean checkRom) throws PatchException {
        if (checkRom && RomPatcher.crc32(dst) != RomPatcher.le32(p, p.length - 8)) throw RomPatcher.damaged();
    }

    // --- UPS ---

    static long checkUps(byte[] p, ByteBuffer src, boolean checkRom) throws PatchException {
        long[] sizes = new long[2];
        header(p, src, sizes, checkRom);
        return sizes[1];
    }

    static void applyUps(byte[] p, ByteBuffer src, ByteBuffer dst, boolean checkRom) throws PatchException {
        Reader r = new Reader(p, 4);
        r.number();
        r.number();
        int srcSize = src.capacity(), size = dst.capacity();
        RomPatcher.copy(src, 0, dst, 0, Math.min(srcSize, size));
        long out = 0;
        while (r.pos < r.end) {
            out += r.number(); // unchanged bytes, already copied
            while (true) {
                if (r.pos >= r.end) throw RomPatcher.damaged();
                int x = p[r.pos++] & 0xFF;
                if (out < size) {
                    int s = out < srcSize ? src.get((int) out) & 0xFF : 0;
                    dst.put((int) out, (byte) (s ^ x));
                }
                out++;
                if (x == 0) break;
            }
        }
        checkResult(p, dst, checkRom);
    }

    // --- BPS ---

    static long checkBps(byte[] p, ByteBuffer src, boolean checkRom) throws PatchException {
        long[] sizes = new long[2];
        Reader r = header(p, src, sizes, checkRom);
        long meta = r.number();
        if (meta > r.end - r.pos) throw RomPatcher.damaged();
        return sizes[1];
    }

    static void applyBps(byte[] p, ByteBuffer src, ByteBuffer dst, boolean checkRom) throws PatchException {
        Reader r = new Reader(p, 4);
        r.number();
        r.number();
        int meta = (int) r.number(); // metadata (XML), not needed; checked by checkBps
        r.pos += meta;
        int srcSize = src.capacity(), size = dst.capacity();
        int out = 0;
        long srcRel = 0, dstRel = 0;
        while (r.pos < r.end) {
            long data = r.number();
            int command = (int) (data & 3);
            long length = (data >> 2) + 1;
            if (length > size - out) throw RomPatcher.damaged();
            int n = (int) length;
            switch (command) {
                case 0: // SourceRead: the same bytes as the ROM at this offset
                    if (out + length > srcSize) throw RomPatcher.damaged();
                    RomPatcher.copy(src, out, dst, out, n);
                    break;
                case 1: // TargetRead: bytes from the patch
                    if (length > r.end - r.pos) throw RomPatcher.damaged();
                    RomPatcher.copy(p, r.pos, dst, out, n);
                    r.pos += n;
                    break;
                case 2: { // SourceCopy: bytes from elsewhere in the ROM
                    long d = r.number();
                    srcRel += ((d & 1) != 0 ? -1 : 1) * (d >> 1);
                    if (srcRel < 0 || srcRel + length > srcSize) throw RomPatcher.damaged();
                    RomPatcher.copy(src, (int) srcRel, dst, out, n);
                    srcRel += length;
                    break;
                }
                default: { // TargetCopy: bytes already written, may overlap (repeats)
                    long d = r.number();
                    dstRel += ((d & 1) != 0 ? -1 : 1) * (d >> 1);
                    if (dstRel < 0 || dstRel >= out) throw RomPatcher.damaged();
                    int from = (int) dstRel;
                    for (int i = 0; i < n; i++) dst.put(out + i, dst.get(from + i));
                    dstRel += length;
                    break;
                }
            }
            out += n;
        }
        if (out != size) throw RomPatcher.damaged();
        checkResult(p, dst, checkRom);
    }
}
