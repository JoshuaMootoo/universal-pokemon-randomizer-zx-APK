/*
 * Presets and custom names (no ROM). Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package uprzx.core;

import com.dabomstew.pkrandom.CustomNamesSet;
import com.dabomstew.pkrandom.FileFunctions;
import com.dabomstew.pkrandom.Settings;
import com.dabomstew.pkrandom.SysConstants;
import com.dabomstew.pkrandom.pokemon.ExpCurve;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PresetsTest {

    @BeforeAll
    static void init() throws Exception {
        Engine.initialize(new File(System.getProperty(SysConstants.ROOT_PATH_PROPERTY)));
    }

    @AfterEach
    void clean() throws Exception {
        CustomNames.reset();
    }

    private static String config(boolean randomNames) {
        Settings s = new Settings();
        s.setSelectedEXPCurve(ExpCurve.MEDIUM_FAST);
        s.setRomName("Emerald (U)");
        s.setRandomizeTrainerNames(randomNames);
        return s.toString();
    }

    private static byte[] rndp(long seed, String config) throws Exception {
        return Presets.write(seed, config, CustomNames.bytes());
    }

    @Test
    void fileRoundTrip() throws Exception {
        for (long seed : new long[]{0, 1, -987654321012345L, Long.MIN_VALUE, Long.MAX_VALUE}) {
            Presets.Preset p = Presets.read(rndp(seed, config(true)));
            assertEquals(seed, p.seed);
            assertEquals(config(true), p.config);
            assertEquals("Emerald (U)", p.romName);
            assertEquals(config(true), p.settings().toString());
            assertArrayEquals(FileFunctions.getCustomNames().getBytes(), p.customNames.getBytes());
            assertNull(p.warning);
        }
    }

    /** The layout of PresetMakeDialog: int version, long seed, UTF string, names file. */
    @Test
    void fileLayout() throws Exception {
        byte[] f = rndp(0x0102030405060708L, "ab");
        assertArrayEquals(new byte[]{0, 0, 1, 66, 1, 2, 3, 4, 5, 6, 7, 8, 0, 2, 'a', 'b'}, Arrays.copyOf(f, 16));
        assertArrayEquals(CustomNames.bytes(), Arrays.copyOfRange(f, 16, f.length));
    }

    @Test
    void typedSeedAndString() throws Exception {
        Presets.Preset p = Presets.parse(" 42 ", " 322" + config(false) + "\n");
        assertEquals(42, p.seed);
        assertEquals("Emerald (U)", p.romName);
        assertNull(p.customNames);
        assertNull(p.warning);
    }

    @Test
    void badInputIsRefused() throws Exception {
        String c = config(false);
        String[][] bad = {{"x", "322" + c}, {"", "322" + c}, {"9223372036854775808", "322" + c}, {"1", ""}, {"1", "32"},
                {"1", "322"}, {"1", "322" + c.substring(4)}, {"1", "322" + c.replace(c.charAt(9), '!')}, {"1", "abc" + c},
                {"1", "321" + c}, {"1", "323" + c}, {"1", "322AAAA"}};
        for (String[] b : bad) {
            assertThrows(Presets.PresetException.class, () -> Presets.parse(b[0], b[1]), b[0] + " " + b[1]);
        }
        byte[] good = rndp(1, c);
        for (int n = 0; n < good.length; n++) {
            byte[] cut = Arrays.copyOf(good, n);
            assertThrows(Presets.PresetException.class, () -> Presets.read(cut), "cut at " + n);
        }
        for (int i = 14; i < 14 + c.length(); i++) { // any damage to the settings is caught by their checksum
            byte[] damaged = good.clone();
            damaged[i] ^= 1;
            final int at = i;
            try {
                assertEquals(c.length(), Presets.read(damaged).config.length(), "damage at " + at);
                // Only the custom names checksum at the end (6 characters of base64) is not covered, as on desktop.
                assertTrue(i >= 14 + c.length() - 8, "damage at " + at + " accepted");
            } catch (Presets.PresetException expected) {
                assertFalse(expected.getMessage().isEmpty());
            }
        }
    }

    @Test
    void olderAndNewerVersionsSaySo() {
        String c = config(false);
        assertTrue(assertThrows(Presets.PresetException.class, () -> Presets.parse("1", "321" + c)).getMessage().contains("4.6.0"));
        assertTrue(assertThrows(Presets.PresetException.class, () -> Presets.parse("1", "400" + c)).getMessage().contains("newer"));
    }

    @Test
    void differentNamesGiveAWarningOnlyWhenNamesAreRandomized() throws Exception {
        String with = config(true);
        String without = config(false);
        List<String> texts = new ArrayList<>(CustomNames.texts());
        texts.set(0, "SOMEONE\nELSE");
        CustomNames.save(texts);
        assertNotNull(Presets.parse("1", "322" + with).warning);
        assertNull(Presets.parse("1", "322" + without).warning);
        assertNull(Presets.read(Presets.write(1, with, CustomNames.bytes())).warning);
    }

    @Test
    void settingsStrings() throws Exception {
        String c = config(false);
        assertEquals(c, Presets.settingsFromString("  " + Presets.shareable(c) + " ").settings.toString());
        assertNull(Presets.settingsFromString("322" + c).warning);
        for (String bad : new String[]{"", "3", "322", "322xyz", "xyz" + c, "999" + c, "100AAAA", "321AAAA", "-12" + c}) {
            assertThrows(Presets.PresetException.class, () -> Presets.settingsFromString(bad), bad);
        }
    }

    @Test
    void namesSaveLoadResetAndExport() throws Exception {
        byte[] bundled = CustomNames.bytes();
        assertFalse(CustomNames.isCustomised());
        List<String> before = CustomNames.texts();
        CustomNames.save(before);
        assertTrue(CustomNames.isCustomised());
        assertArrayEquals(bundled, CustomNames.bytes(), "saving the bundled names unchanged gives the bundled file");
        CustomNames.save(Arrays.asList(" Ann \r\n\r\nBob\r", "", "A & B", "Zoë", "ポケ"));
        assertEquals(Arrays.asList("Ann\nBob", "", "A & B", "Zoë", "ポケ"), CustomNames.texts());
        CustomNamesSet engine = FileFunctions.getCustomNames();
        assertEquals(Arrays.asList("Ann", "Bob"), engine.getTrainerNames());
        assertEquals(Arrays.asList("ポケ"), engine.getPokemonNicknames());
        byte[] exported = CustomNames.bytes();
        CustomNames.reset();
        assertArrayEquals(bundled, CustomNames.bytes());
        CustomNames.importFile(exported);
        assertArrayEquals(exported, CustomNames.bytes());
    }

    /** CustomNames.encode is CustomNamesSet.getBytes with Windows line endings. */
    @Test
    void namesFileMatchesTheEngineWriter() throws Exception {
        List<String> texts = Arrays.asList("a\nb", "c", "", "d\ne\nf", "g");
        byte[] ours = CustomNames.encode(texts);
        CustomNamesSet read = new CustomNamesSet(new ByteArrayInputStream(ours));
        byte[] theirs = read.getBytes();
        if (System.lineSeparator().equals("\r\n")) {
            assertArrayEquals(theirs, ours);
        } else {
            assertEquals(Arrays.asList("d", "e", "f"), read.getDoublesTrainerClasses());
        }
    }

    @Test
    void badNamesFilesAreRefusedAndTheOldOnesKept() throws Exception {
        CustomNames.save(Arrays.asList("A", "B", "C", "D", "E"));
        byte[] good = CustomNames.bytes();
        for (int n = 0; n < good.length; n++) {
            byte[] cut = Arrays.copyOf(good, n);
            assertThrows(java.io.IOException.class, () -> CustomNames.importFile(cut), "cut at " + n);
        }
        assertThrows(java.io.IOException.class, () -> CustomNames.importFile(new byte[]{1, -1, -1, -1, -1, 0, 0, 0, 0}));
        assertThrows(java.io.IOException.class, () -> CustomNames.importFile(new byte[]{1, 127, -1, -1, -1, 0, 0, 0, 0}));
        assertArrayEquals(good, CustomNames.bytes());
    }
}
