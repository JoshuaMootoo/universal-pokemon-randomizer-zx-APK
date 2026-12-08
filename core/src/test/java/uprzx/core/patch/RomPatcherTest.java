/*
 * ROM patching (made-up data, no ROMs). The patch files are made by tools/patch-fixtures/make.py with
 * xdelta3, python-bps and ips_util, so they come from other people's encoders.
 * Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package uprzx.core.patch;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class RomPatcherTest {

    /** On Windows the mapped files stay locked until the buffers are collected, so @TempDir could not delete them. */
    @AfterEach
    void releaseMappedFiles() throws InterruptedException {
        System.gc();
        Thread.sleep(200);
    }

    static byte[] res(String name) throws IOException {
        try (InputStream in = RomPatcherTest.class.getResourceAsStream("/uprzx/patch/" + name)) {
            assertNotNull(in, name);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    static PatchException.Kind failure(byte[] rom, byte[] patch) {
        PatchException e = assertThrows(PatchException.class, () -> RomPatcher.apply(rom, patch));
        assertNotNull(e.getMessage());
        return e.kind;
    }

    @Test
    void appliesEveryFormat() throws Exception {
        byte[] source = res("source.dat"), target = res("target.dat"), shorter = res("short.dat");
        String[][] cases = {
                {"target.ips", "IPS"}, {"target.ups", "UPS"}, {"target.bps", "BPS"}, {"target.xdelta", "XDELTA"},
                {"target-default.xdelta", "XDELTA"}, {"target-default-smallwindows.xdelta", "XDELTA"}, {"target-smallwindows.xdelta", "XDELTA"}, {"target-nochecksum.xdelta", "XDELTA"},
        };
        for (String[] c : cases) {
            byte[] patch = res(c[0]);
            assertEquals(PatchFormat.valueOf(c[1]), RomPatcher.format(patch), c[0]);
            assertArrayEquals(target, RomPatcher.apply(source, patch), c[0]);
        }
        for (String name : new String[]{"short.ips", "short.ups", "short.bps", "short.xdelta"}) {
            assertArrayEquals(shorter, RomPatcher.apply(source, res(name)), name);
        }
    }

    @Test
    void defaultXdeltaUsesLzmaSecondaryCompression() throws Exception {
        byte[] p = res("target-default.xdelta");
        assertEquals(1, p[4] & 1, "made with secondary compression");
        assertEquals(2, p[5], "LZMA");
    }

    @Test
    void filesGiveTheSameResult(@TempDir File dir) throws Exception {
        File rom = new File(dir, "rom.nds");
        Files.write(rom.toPath(), res("source.dat"));
        for (String name : new String[]{"target.ips", "target.ups", "target.bps", "target-default.xdelta", "short.ips", "short.xdelta"}) {
            File out = new File(dir, name + ".out");
            Files.write(out.toPath(), new byte[100_000]); // replaced, not overwritten in place
            RomPatcher.apply(rom, res(name), out);
            byte[] want = res(name.startsWith("short") ? "short.dat" : "target.dat");
            assertArrayEquals(want, Files.readAllBytes(out.toPath()), name);
        }
    }

    @Test
    void failureDeletesTheOutput(@TempDir File dir) throws Exception {
        File rom = new File(dir, "rom.nds");
        Files.write(rom.toPath(), res("target.dat"));
        File out = new File(dir, "out.nds");
        assertThrows(PatchException.class, () -> RomPatcher.apply(rom, res("target.xdelta"), out));
        assertFalse(out.exists());
    }

    @Test
    void refusesTheWrongRom() throws Exception {
        byte[] other = res("source.dat");
        other[3000] ^= 1;
        for (String name : new String[]{"target.ups", "target.bps", "target.xdelta", "target-default.xdelta"}) {
            assertEquals(PatchException.Kind.WRONG_ROM, failure(other, res(name)), name);
        }
        byte[] cut = Arrays.copyOf(res("source.dat"), 30000);
        assertEquals(PatchException.Kind.WRONG_ROM, failure(cut, res("target.bps")));
        assertEquals(PatchException.Kind.WRONG_ROM, failure(cut, res("target.xdelta")));
    }

    @Test
    void stackedPatchesCanSkipTheRomChecks() throws Exception {
        // An add-on made for the same base as another add-on: the ROM differs in a few bytes from what it expects.
        byte[] other = res("source.dat");
        other[3000] ^= 1; // a byte both patches keep from the ROM (the first changes are at 100 and 5000, see make.py)
        byte[] want = res("target.dat");
        want[3000] ^= 1;
        for (String name : new String[]{"target.ups", "target.bps", "target.xdelta", "target-default.xdelta", "target.ips"}) {
            assertArrayEquals(want, RomPatcher.apply(other, res(name), false), name);
        }
        byte[] cut = res("target.bps");
        cut[cut.length / 2] ^= 0x10;
        assertEquals(PatchException.Kind.DAMAGED,
                assertThrows(PatchException.class, () -> RomPatcher.apply(res("source.dat"), cut, false)).kind, "the patch itself is still checked");
    }

    @Test
    void recognisesAnAlreadyPatchedRom() throws Exception {
        byte[] target = res("target.dat");
        assertEquals(PatchException.Kind.ALREADY_PATCHED, failure(target, res("target.bps")));
        assertEquals(PatchException.Kind.ALREADY_PATCHED, failure(target, res("target.ups")));
    }

    @Test
    void refusesDjwCompression() throws Exception {
        assertEquals(PatchException.Kind.UNSUPPORTED, failure(res("source.dat"), res("target-djw.xdelta")));
    }

    @Test
    void refusesDamagedPatches() throws Exception {
        byte[] source = res("source.dat");
        for (String name : new String[]{"target.ips", "target.ups", "target.bps", "target.xdelta", "target-default.xdelta"}) {
            byte[] p = res(name);
            assertEquals(PatchException.Kind.DAMAGED, failure(source, Arrays.copyOf(p, p.length / 2)), name + " cut short");
        }
        byte[] bps = res("target.bps");
        bps[bps.length / 2] ^= 0x10;
        assertEquals(PatchException.Kind.DAMAGED, failure(source, bps), "patch checksum");
        byte[] x = res("target.xdelta");
        x[x.length - 1] ^= 0x10;
        assertEquals(PatchException.Kind.WRONG_ROM, failure(source, x), "Adler-32 (the patch reads the ROM, so it may be either)");
    }

    @Test
    void refusesFilesThatAreNotPatches() throws Exception {
        assertEquals(PatchException.Kind.NOT_A_PATCH, failure(res("source.dat"), res("source.dat")));
        assertEquals(PatchException.Kind.NOT_A_PATCH, failure(res("source.dat"), new byte[0]));
        assertNull(PatchFormat.detect("PATC".getBytes()));
    }
}
