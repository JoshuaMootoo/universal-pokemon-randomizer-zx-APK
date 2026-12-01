/*
 * The user's custom names file (customnames.rncn in the engine's working folder, where the engine looks for it), as
 * desktop CustomNamesEditorDialog. Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon
 * Randomizer ZX" by Dabomstew, Ajarmar and contributors.
 */
package uprzx.core;

import com.dabomstew.pkrandom.CustomNamesSet;
import com.dabomstew.pkrandom.FileFunctions;
import com.dabomstew.pkrandom.SysConstants;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class CustomNames {

    /** Bundle keys of the five lists, in file order. */
    public static final List<String> TITLE_KEYS = Arrays.asList(
            "CustomNamesEditorDialog.trainerNamesSP.TabConstraints.tabTitle",
            "CustomNamesEditorDialog.trainerClassesSP.TabConstraints.tabTitle",
            "CustomNamesEditorDialog.doublesTrainerNamesSP.TabConstraints.tabTitle",
            "CustomNamesEditorDialog.doublesTrainerClassesSP.TabConstraints.tabTitle",
            "CustomNamesEditorDialog.nicknamesSP.TabConstraints.tabTitle");
    public static final int MAX_BYTES = 4 << 20;

    private CustomNames() {
    }

    private static File file() {
        return new File(Engine.workRoot(), SysConstants.customNamesFile);
    }

    public static boolean isCustomised() {
        return file().isFile();
    }

    /** The file in use, byte for byte: the user's, or the bundled one. */
    public static byte[] bytes() throws IOException {
        Engine.workRoot();
        return FileFunctions.getConfigAsBytes(SysConstants.customNamesFile);
    }

    /** The five lists in use, one name per line. */
    public static List<String> texts() throws IOException {
        CustomNamesSet s = new CustomNamesSet(new ByteArrayInputStream(bytes()));
        List<String> texts = new ArrayList<>();
        for (List<String> names : lists(s)) {
            texts.add(String.join("\n", names));
        }
        return texts;
    }

    private static List<List<String>> lists(CustomNamesSet s) {
        return Arrays.asList(s.getTrainerNames(), s.getTrainerClasses(), s.getDoublesTrainerNames(),
                s.getDoublesTrainerClasses(), s.getPokemonNicknames());
    }

    /** Saves the five lists (blank lines and spaces around names are dropped, as desktop does). */
    public static void save(List<String> texts) throws IOException {
        write(encode(texts));
    }

    /**
     * The file desktop on Windows would write. CustomNamesSet.getBytes uses the system's line ending, and the checksum
     * that presets carry covers it, so the same names would look different from a file made on a PC.
     */
    static byte[] encode(List<String> texts) throws IOException {
        if (texts.size() != TITLE_KEYS.size()) {
            throw new IllegalArgumentException("five lists expected");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(1); // CustomNamesSet.CUSTOM_NAMES_VERSION
        for (String text : texts) {
            List<String> names = new ArrayList<>();
            for (String line : text.replace("\r\n", "\n").replace('\r', '\n').split("\n")) {
                if (!line.trim().isEmpty()) {
                    names.add(line.trim());
                }
            }
            byte[] data = String.join("\r\n", names).getBytes(StandardCharsets.UTF_8);
            byte[] size = new byte[4];
            FileFunctions.writeFullIntBigEndian(size, 0, data.length);
            out.write(size);
            out.write(data);
        }
        return out.toByteArray();
    }

    /** Takes over a customnames.rncn byte for byte, if it is valid. */
    public static void importFile(byte[] data) throws IOException {
        check(data);
        write(data);
    }

    /** CustomNamesSet alone accepts truncated files and pads them, so the length is checked too. */
    static void check(byte[] data) throws IOException {
        try {
            new CustomNamesSet(new ByteArrayInputStream(data));
        } catch (RuntimeException e) {
            throw new IOException("Invalid custom names file provided.", e);
        }
        long pos = 1;
        for (int i = 0; i < TITLE_KEYS.size(); i++) {
            if (pos + 4 > data.length) {
                throw new IOException("Invalid custom names file provided.");
            }
            int size = FileFunctions.readFullIntBigEndian(data, (int) pos);
            pos += 4 + (long) size;
            if (size < 0 || pos > data.length) {
                throw new IOException("Invalid custom names file provided.");
            }
        }
    }

    /** Back to the names that come with the randomizer. */
    public static void reset() throws IOException {
        Files.deleteIfExists(file().toPath());
    }

    /** A failure part-way leaves the old file untouched. */
    private static void write(byte[] data) throws IOException {
        File temp = new File(Engine.workRoot(), "customnames.tmp");
        try {
            Files.write(temp.toPath(), data);
            check(Files.readAllBytes(temp.toPath()));
            Files.move(temp.toPath(), file().toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp.toPath());
        }
    }
}
