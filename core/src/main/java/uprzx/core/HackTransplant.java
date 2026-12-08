/*
 * Randomizing a ROM hack the engine cannot read, the way the hack's own guide does it by hand with CrystalTile2:
 * randomize the original game, then copy only the randomized files into the patched game (1.2.0).
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package uprzx.core;

import com.dabomstew.pkrandom.newnds.NDSRom;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

    /** The files a base game's hacks can take, from the hack's guide, and what cannot be carried over. */
    public static final class Profile {
        public final String method;
        public final List<Part> parts;
        public final String notCarried;
        /**
         * The option headings (Bundle.properties keys of the desktop panels) whose results end up in the parts, so the
         * options screen shows only these (1.3.0). Everything else would be randomized in the original game and thrown away.
         */
        public final List<String> optionHeadings;

        Profile(String method, List<Part> parts, String notCarried, List<String> optionHeadings) {
            this.method = method;
            this.parts = Collections.unmodifiableList(parts);
            this.notCarried = notCarried;
            this.optionHeadings = Collections.unmodifiableList(optionHeadings);
        }
    }

    /**
     * Platinum (US): Renegade Platinum's RandomiseInstructions.txt. Checked on 2026-12-08 with Renegade Platinum 1.3.0:
     * every file has the same number of entries in both games, overlay 78 is identical, and the result plays.
     */
    public static final Profile PLATINUM = new Profile("Renegade Platinum's method", Arrays.asList(
            new Part("Base stats, types and abilities", "poketool/personal/pl_personal.narc", -1),
            new Part("Evolutions", "poketool/personal/evo.narc", -1),
            new Part("Starters", null, 78),
            new Part("In-game trades", "fielddata/pokemon_trade/fld_trade.narc", -1),
            new Part("Moves", "poketool/waza/pl_waza_tbl.narc", -1),
            new Part("Movesets", "poketool/personal/wotbl.narc", -1),
            new Part("Wild Pokemon", "fielddata/encountdata/pl_enc_data.narc", -1)),
            "trainers, gift and static Pokemon, TMs, field items and any text",
            Arrays.asList("GUI.generalOptionsPanel.title", // Limit Pokemon and the like shape everything else
                    "GUI.pbsPanel.title", "GUI.ptPanel.title", "GUI.paPanel.title", "GUI.pePanel.title",
                    "GUI.spPanel.title", "GUI.igtPanel.title", "GUI.mdPanel.title", "GUI.pmsPanel.title",
                    "GUI.wpPanel.title", "GUI.wpARPanel.title"));

    private HackTransplant() {
    }

    /** The profile for a base game, by its 4-letter code, or null. */
    public static Profile forCode(String code) {
        return "CPUE".equals(code) ? PLATINUM : null;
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
