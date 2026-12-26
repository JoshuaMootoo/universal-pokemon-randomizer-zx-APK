/*
 * Randomizing a ROM hack the engine cannot read, the way the hack's own guide does it by hand with CrystalTile2:
 * randomize the original game, then copy only the randomized files into the patched game (1.2.0).
 * 1.4.0: the hack itself is recognised, not just the game it is made from.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package uprzx.core;

import com.dabomstew.pkrandom.newnds.NDSRom;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static java.nio.charset.StandardCharsets.US_ASCII;

public final class HackTransplant {

    /** One file the guide says can be carried over, and what it holds. */
    public static final class Part {
        public final String label;
        /** A file-system path, or null for an ARM9 overlay. */
        public final String path;
        public final int overlay;

        Part(String label, String path, int overlay) {
            this.label = label;
            this.path = path;
            this.overlay = overlay;
        }

        String key() {
            return path != null ? path : "overlay " + overlay;
        }
    }

    /** One hack: how to recognise it, the files it can take according to its guide, and what cannot be carried over. */
    public static final class Profile {
        /** The hack's name. */
        public final String name;
        /** The 4-letter code of the game it is made from. */
        final String gameCode;
        /** A file only this hack has like this, whichever of its add-on patches are used, and that file's SHA-256. */
        final String markPath;
        final String markSha256;
        public final List<Part> parts;
        public final List<String> notCarried;
        /**
         * The option headings (Bundle.properties keys of the desktop panels) whose results end up in the parts, so the
         * options screen shows only these (1.3.0). Everything else would be randomized in the original game and thrown away.
         */
        public final List<String> optionHeadings;

        Profile(String name, String gameCode, String markPath, String markSha256, List<Part> parts, List<String> notCarried,
                List<String> optionHeadings) {
            this.name = name;
            this.gameCode = gameCode;
            this.markPath = markPath;
            this.markSha256 = markSha256;
            this.parts = Collections.unmodifiableList(parts);
            this.notCarried = Collections.unmodifiableList(notCarried);
            this.optionHeadings = Collections.unmodifiableList(optionHeadings);
        }
    }

    /**
     * Renegade Platinum's RandomiseInstructions.txt, on US Platinum. Checked on 2026-12-08 with Renegade Platinum 1.3.0:
     * every file has the same number of entries in both games, overlay 78 is identical, and the result plays.
     * Recognised by its title screen, which none of its add-on patches changes (checked on 2026-12-26).
     */
    public static final Profile RENEGADE_PLATINUM = new Profile("Renegade Platinum", "CPUE", "demo/title/titledemo.narc",
            "e01b1ad077bf6ff79619c2fdff0fcdc014a4d82e11f7ac39d006623cd8c5b57b", Arrays.asList(
            new Part("Base stats, types and abilities", "poketool/personal/pl_personal.narc", -1),
            new Part("Evolutions", "poketool/personal/evo.narc", -1),
            new Part("Starters", null, 78),
            new Part("In-game trades", "fielddata/pokemon_trade/fld_trade.narc", -1),
            new Part("Moves", "poketool/waza/pl_waza_tbl.narc", -1),
            new Part("Movesets", "poketool/personal/wotbl.narc", -1),
            new Part("Wild Pokemon", "fielddata/encountdata/pl_enc_data.narc", -1)),
            Arrays.asList("Trainers", "Gift and static Pokemon", "TMs", "Field items", "Text"),
            Arrays.asList("GUI.generalOptionsPanel.title", // Limit Pokemon and the like shape everything else
                    "GUI.pbsPanel.title", "GUI.ptPanel.title", "GUI.paPanel.title", "GUI.pePanel.title",
                    "GUI.spPanel.title", "GUI.igtPanel.title", "GUI.mdPanel.title", "GUI.pmsPanel.title",
                    "GUI.wpPanel.title", "GUI.wpARPanel.title"));

    private HackTransplant() {
    }

    private static final List<Profile> PROFILES = Collections.singletonList(RENEGADE_PLATINUM);

    /**
     * The profile of the hack [patched] is, made from [original]; null if it is not one this app knows. Another hack of
     * the same game is not recognised: its files may mean something else, so copying into them could break it.
     * Call with no ROM loaded in the engine.
     */
    public static Profile recognise(File original, File patched) {
        for (Profile p : PROFILES) if (is(p, original, patched)) return p;
        return null;
    }

    static boolean is(Profile p, File original, File patched) {
        try {
            return p.gameCode.equals(gameCode(original)) && p.gameCode.equals(gameCode(patched)) && complete(original) && complete(patched)
                    && matches(p, original, patched);
        } catch (IOException | RuntimeException e) {
            return false; // its file system cannot be read, so it is not a hack the method was checked with
        }
    }

    private static String gameCode(File rom) throws IOException {
        try (RandomAccessFile f = new RandomAccessFile(rom, "r")) {
            byte[] code = new byte[4];
            f.seek(0x0C);
            f.readFully(code);
            return new String(code, US_ASCII);
        }
    }

    /** The tables NDSRom starts with are inside the file. Asked first, because its constructor leaves a file it cannot read open. */
    private static boolean complete(File rom) throws IOException {
        try (RandomAccessFile f = new RandomAccessFile(rom, "r")) {
            for (int at : new int[] {0x40, 0x48, 0x50}) { // file names, file positions, overlays: offset, then size
                f.seek(at);
                long offset = Integer.reverseBytes(f.readInt()) & 0xFFFFFFFFL;
                long size = Integer.reverseBytes(f.readInt()) & 0xFFFFFFFFL;
                if (offset + size > f.length()) return false;
            }
            return true;
        }
    }

    /** The hack's own file is there, and every part has the same shape in both games, so one can take the other's place. */
    private static boolean matches(Profile p, File original, File patched) throws IOException {
        Map<String, byte[]> base = read(p, original);
        NDSRom nds = null;
        try {
            nds = new NDSRom(patched.getPath());
            byte[] mark = nds.getFile(p.markPath);
            if (mark == null || !p.markSha256.equals(sha256(mark))) return false;
            for (Part part : p.parts) {
                byte[] a = base.get(part.key());
                byte[] b = part.path != null ? nds.getFile(part.path) : nds.getOverlay(part.overlay);
                if (a == null || b == null || entries(a) != entries(b)) return false;
            }
            return true;
        } finally {
            if (nds != null) nds.closeROM();
            deleteTemp(patched);
        }
    }

    /** The number of files in a NARC archive; for anything else its length, negative so the two never match. */
    private static int entries(byte[] file) {
        boolean narc = file.length >= 0x1A && file[0] == 'N' && file[1] == 'A' && file[2] == 'R' && file[3] == 'C';
        return narc ? (file[0x18] & 0xFF) | (file[0x19] & 0xFF) << 8 : -file.length;
    }

    private static String sha256(byte[] data) {
        try {
            StringBuilder hex = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(data)) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java has it
        }
    }

    /** The profile's files as they are in the original game. Call with no ROM loaded in the engine. */
    public static Map<String, byte[]> read(Profile p, File rom) throws IOException {
        Map<String, byte[]> out = new LinkedHashMap<>();
        NDSRom nds = new NDSRom(rom.getPath());
        try {
            for (Part part : p.parts) out.put(part.key(), part.path != null ? nds.getFile(part.path) : nds.getOverlay(part.overlay));
        } finally {
            nds.closeROM();
            deleteTemp(rom);
        }
        return out;
    }

    /**
     * Writes [hack] with every part that differs between [randomized] and the original game's [base] files to [out].
     * Parts the randomizer left alone keep the hack's version. Returns the labels of the parts carried over.
     * The engine may have the original game loaded, but not a file named like [randomized] or [hack].
     */
    public static List<String> apply(Profile p, Map<String, byte[]> base, File randomized, File hack, File out) throws IOException {
        List<String> carried = new ArrayList<>();
        NDSRom from = new NDSRom(randomized.getPath());
        NDSRom to = null;
        try {
            to = new NDSRom(hack.getPath());
            for (Part part : p.parts) {
                byte[] now = part.path != null ? from.getFile(part.path) : from.getOverlay(part.overlay);
                if (Arrays.equals(now, base.get(part.key()))) continue;
                if (part.path != null) to.writeFile(part.path, now);
                else to.writeOverlay(part.overlay, now);
                carried.add(part.label);
            }
            to.saveTo(out.getPath());
        } finally {
            from.closeROM();
            if (to != null) to.closeROM();
            deleteTemp(randomized);
            deleteTemp(hack);
        }
        return carried;
    }

    /** NDSRom's temporary folder for this file (same naming as its constructor). */
    private static void deleteTemp(File rom) throws IOException {
        String name = rom.getName();
        int dot = name.lastIndexOf('.');
        String folder = ("tmp_" + (dot >= 0 ? name.substring(0, dot) : name)).replaceAll("[^A-Za-z0-9_]+", "");
        Engine.deleteTree(new File(Engine.workRoot(), folder).toPath());
    }
}
