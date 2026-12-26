/*
 * Recognising a hack, on tiny made-up DS ROMs. Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package uprzx.core;

import com.dabomstew.pkrandom.SysConstants;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class HackTransplantTest {

    private static final HackTransplant.Profile P = HackTransplant.RENEGADE_PLATINUM;

    @BeforeAll
    static void init() throws Exception {
        Engine.initialize(new File(System.getProperty(SysConstants.ROOT_PATH_PROPERTY)));
    }

    @TempDir
    Path tmp;

    /** A file with the start of a NARC archive holding [count] files. */
    private static byte[] narc(int count) {
        byte[] b = new byte[0x20];
        System.arraycopy("NARC".getBytes(StandardCharsets.US_ASCII), 0, b, 0, 4);
        b[0x18] = (byte) count;
        b[0x19] = (byte) (count >> 8);
        return b;
    }

    /** The profile's files, with [count] entries each, and a title screen. */
    private static Map<String, byte[]> files(int count, String title) {
        Map<String, byte[]> f = new LinkedHashMap<>();
        for (HackTransplant.Part p : P.parts) if (p.path != null) f.put(p.path, narc(count));
        f.put(P.markPath, title.getBytes(StandardCharsets.US_ASCII));
        return f;
    }

    /** A DS ROM with just a header, a file system and 79 overlays. */
    private File rom(String name, String code, Map<String, byte[]> files) throws Exception {
        int overlays = 79;
        // Folders as a tree: path -> id, in the order they are met.
        Map<String, Integer> dirs = new LinkedHashMap<>();
        dirs.put("", 0);
        for (String path : files.keySet())
            for (int i = path.indexOf('/'); i >= 0; i = path.indexOf('/', i + 1)) dirs.putIfAbsent(path.substring(0, i), dirs.size());
        ByteBuffer main = ByteBuffer.allocate(dirs.size() * 8).order(ByteOrder.LITTLE_ENDIAN);
        ByteArrayOutputStream sub = new ByteArrayOutputStream();
        Map<Integer, byte[]> contents = new LinkedHashMap<>();
        for (int i = 0; i < overlays; i++) contents.put(i, new byte[16]);
        for (Map.Entry<String, Integer> d : dirs.entrySet()) {
            main.putInt(dirs.size() * 8 + sub.size()).putShort((short) contents.size());
            String parent = d.getKey().contains("/") ? d.getKey().substring(0, d.getKey().lastIndexOf('/')) : "";
            main.putShort((short) (d.getKey().isEmpty() ? dirs.size() : 0xF000 + dirs.get(parent)));
            for (Map.Entry<String, byte[]> f : files.entrySet()) {
                if (!parentOf(f.getKey()).equals(d.getKey())) continue;
                byte[] n = f.getKey().substring(f.getKey().lastIndexOf('/') + 1).getBytes(StandardCharsets.US_ASCII);
                sub.write(n.length);
                sub.write(n);
                contents.put(contents.size(), f.getValue());
            }
            for (Map.Entry<String, Integer> c : dirs.entrySet()) {
                if (c.getKey().isEmpty() || !parentOf(c.getKey()).equals(d.getKey())) continue;
                byte[] n = c.getKey().substring(c.getKey().lastIndexOf('/') + 1).getBytes(StandardCharsets.US_ASCII);
                sub.write(0x80 | n.length);
                sub.write(n);
                sub.write(c.getValue() & 0xFF);
                sub.write(0xF0);
            }
            sub.write(0);
        }
        int fnt = 0x200, fntSize = main.capacity() + sub.size();
        int fat = fnt + fntSize, y9 = fat + contents.size() * 8, at = y9 + overlays * 32;
        int size = at;
        for (byte[] c : contents.values()) size += c.length;
        ByteBuffer b = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        b.position(0x0C);
        b.put(code.getBytes(StandardCharsets.US_ASCII));
        b.putInt(0x40, fnt).putInt(0x44, fntSize).putInt(0x48, fat).putInt(0x4C, contents.size() * 8);
        b.putInt(0x50, y9).putInt(0x54, overlays * 32);
        b.position(fnt);
        b.put(main.array()).put(sub.toByteArray());
        for (Map.Entry<Integer, byte[]> c : contents.entrySet()) {
            b.putInt(fat + c.getKey() * 8, at).putInt(fat + c.getKey() * 8 + 4, at + c.getValue().length);
            if (c.getKey() < overlays) b.putInt(y9 + c.getKey() * 32 + 24, c.getKey());
            b.position(at);
            b.put(c.getValue());
            at += c.getValue().length;
        }
        File out = tmp.resolve(name).toFile();
        Files.write(out.toPath(), b.array());
        return out;
    }

    private static String parentOf(String path) {
        return path.contains("/") ? path.substring(0, path.lastIndexOf('/')) : "";
    }

    /** RENEGADE_PLATINUM with a title screen this test can make: the real one is the hack's own data. */
    private static HackTransplant.Profile withTitle(String sha256) {
        return new HackTransplant.Profile(P.name, P.gameCode, P.markPath, sha256, P.parts, P.notCarried, P.optionHeadings);
    }

    private static final String HACK_TITLE = "hack title";
    /** sha256sum of HACK_TITLE. */
    private static final HackTransplant.Profile HACK = withTitle("d1275ab832008d8079891acf3d3a7d6a855fda3ee8d2482cc9db6b4996514b40");

    @Test
    void theHackIsRecognisedByItsTitleScreen() throws Exception {
        File original = rom("original.nds", "CPUE", files(5, "platinum"));
        assertTrue(HackTransplant.is(HACK, original, rom("hack.nds", "CPUE", files(5, HACK_TITLE))));
    }

    @Test
    void anotherHackOfTheSameGameIsNot() throws Exception {
        File original = rom("original.nds", "CPUE", files(5, "platinum"));
        assertFalse(HackTransplant.is(HACK, original, rom("other.nds", "CPUE", files(5, "other title"))));
        assertFalse(HackTransplant.is(HACK, original, original));
        assertNull(HackTransplant.recognise(original, rom("other.nds", "CPUE", files(5, "other title"))));
    }

    @Test
    void theHackMustHaveTheShapeTheMethodWasCheckedWith() throws Exception {
        File original = rom("original.nds", "CPUE", files(5, "platinum"));
        assertFalse(HackTransplant.is(HACK, original, rom("longer.nds", "CPUE", files(6, HACK_TITLE))), "more entries");
        Map<String, byte[]> missing = files(5, HACK_TITLE);
        missing.remove("poketool/personal/evo.narc");
        assertFalse(HackTransplant.is(HACK, original, rom("missing.nds", "CPUE", missing)), "a file is missing");
    }

    @Test
    void otherGamesAndDamagedFilesAreNotRecognised() throws Exception {
        File original = rom("original.nds", "CPUE", files(5, "platinum"));
        File diamond = rom("diamond.nds", "ADAE", files(5, HACK_TITLE));
        assertFalse(HackTransplant.is(HACK, diamond, diamond));
        byte[] whole = Files.readAllBytes(rom("hack.nds", "CPUE", files(5, HACK_TITLE)).toPath());
        File cut = tmp.resolve("cut.nds").toFile();
        Files.write(cut.toPath(), java.util.Arrays.copyOf(whole, 0x210));
        assertFalse(HackTransplant.is(HACK, original, cut));
        File tiny = tmp.resolve("tiny.gb").toFile();
        Files.write(tiny.toPath(), new byte[4]);
        assertFalse(HackTransplant.is(HACK, tiny, tiny));
    }
}
