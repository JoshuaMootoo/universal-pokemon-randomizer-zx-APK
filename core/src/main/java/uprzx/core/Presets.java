/*
 * Premade seeds: .rndp preset files, and seed + settings string pairs. Same formats, checks and messages as desktop
 * PresetMakeDialog, PresetLoadDialog, NewRandomizerGUI.getValidRequiredROMName and loadGetSettingsMenuItemActionPerformed.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX" by Dabomstew,
 * Ajarmar and contributors.
 */
package uprzx.core;

import com.dabomstew.pkrandom.CustomNamesSet;
import com.dabomstew.pkrandom.FileFunctions;
import com.dabomstew.pkrandom.Settings;
import com.dabomstew.pkrandom.SettingsUpdater;
import com.dabomstew.pkrandom.SysConstants;
import com.dabomstew.pkrandom.Utils;
import com.dabomstew.pkrandom.Version;
import com.dabomstew.pkrandom.exceptions.InvalidSupplementFilesException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Base64;

public final class Presets {

    private Presets() {
    }

    /** A message ready for the screen (the desktop text). */
    public static final class PresetException extends Exception {
        PresetException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static final class Preset {
        public final long seed;
        /** Settings string without the version number in front. */
        public final String config;
        /** The game it was made for; only a ROM with this name may be used. */
        public final String romName;
        /** From a .rndp file; null for a typed seed and settings string, which use your own custom names. */
        public final CustomNamesSet customNames;
        /** Not null if the result can differ because your custom names differ from the maker's. */
        public final String warning;

        Preset(long seed, String config, String romName, CustomNamesSet customNames, String warning) {
            this.seed = seed;
            this.config = config;
            this.romName = romName;
            this.customNames = customNames;
            this.warning = warning;
        }

        /** The settings of this preset with the maker's custom names, if it has them. Not yet adjusted to a ROM. */
        public Settings settings() throws IOException {
            return Settings.fromString(config);
        }
    }

    private static String text(String key) {
        return Engine.bundle().getString(key);
    }

    private static PresetException wrongVersion(int version) {
        if (version > Version.VERSION) {
            return new PresetException(text("PresetLoadDialog.newerVersionRequired"), null);
        }
        return new PresetException(String.format(text("PresetLoadDialog.olderVersionRequired"),
                Version.oldVersions.getOrDefault(version, "Unknown")), null);
    }

    /** A .rndp file (PresetLoadDialog.presetFileButtonActionPerformed). */
    public static Preset read(byte[] file) throws PresetException {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(file))) {
            int version = in.readInt();
            if (version != Version.VERSION) {
                throw wrongVersion(version);
            }
            long seed = in.readLong();
            String config = in.readUTF();
            byte[] namesFile = new byte[in.available()];
            in.readFully(namesFile);
            CustomNames.check(namesFile); // desktop accepts a cut-off file
            CustomNamesSet names = new CustomNamesSet(new ByteArrayInputStream(namesFile));
            return check(seed, config, names, "PresetLoadDialog.invalidSeedFile");
        } catch (IOException | RuntimeException e) {
            throw new PresetException(text("PresetLoadDialog.loadingSeedFileFailed"), e);
        }
    }

    /** A typed seed and settings string, the string with its version number in front (PresetLoadDialog.checkValues). */
    public static Preset parse(String seedText, String configText) throws PresetException {
        long seed;
        try {
            seed = Long.parseLong(seedText.trim());
        } catch (NumberFormatException e) {
            throw new PresetException("The random seed must be a whole number.", e);
        }
        String config = configText.trim();
        int version;
        try {
            version = Integer.parseInt(config.substring(0, 3));
        } catch (RuntimeException e) {
            throw new PresetException(text("GUI.invalidSettingsString"), e);
        }
        if (version != Version.VERSION) {
            throw wrongVersion(version);
        }
        return check(seed, config.substring(3), null, "GUI.invalidSettingsString");
    }

    private static Preset check(long seed, String config, CustomNamesSet names, String invalidKey) throws PresetException {
        try {
            try {
                Utils.validatePresetSupplementFiles(config, names);
            } catch (InvalidSupplementFilesException e) {
                if (e.getType() != InvalidSupplementFilesException.Type.CUSTOM_NAMES) {
                    throw new PresetException(text(invalidKey), e);
                }
                // Not used: this check looks at a wild Pokemon option (its byte number is from an older settings
                // layout), so it warns in the wrong cases. See below.
            }
            byte[] data = Base64.getDecoder().decode(config);
            int nameLength = data[Settings.LENGTH_OF_SETTINGS_DATA] & 0xFF;
            if (data.length != Settings.LENGTH_OF_SETTINGS_DATA + 9 + nameLength) {
                throw new PresetException(text(invalidKey), null);
            }
            String romName = new String(data, Settings.LENGTH_OF_SETTINGS_DATA + 1, nameLength, "US-ASCII");
            Settings s = Settings.fromString(config); // desktop finds bad content only after the ROM is chosen
            String warning = null;
            int theirs = java.nio.ByteBuffer.wrap(data, data.length - 4, 4).getInt();
            if (names == null && usesNames(s) && theirs != FileFunctions.getFileChecksum(SysConstants.customNamesFile)) {
                warning = text("GUI.presetDifferentCustomNames");
            }
            return new Preset(seed, config, romName, names, warning);
        } catch (IOException | RuntimeException e) {
            throw new PresetException(text(invalidKey), e);
        }
    }

    private static boolean usesNames(Settings s) {
        return s.isRandomizeTrainerNames() || s.isRandomizeTrainerClassNames() || s.isRandomizeInGameTradesNicknames()
                || s.isRandomizeInGameTradesOTs();
    }

    /** The bytes of a .rndp file (PresetMakeDialog.produceFileButtonActionPerformed). */
    public static byte[] write(long seed, String config, byte[] customNamesFile) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(Version.VERSION);
        out.writeLong(seed);
        out.writeUTF(config);
        out.write(customNamesFile);
        out.flush();
        return bytes.toByteArray();
    }

    /** As desktop shows it: the version number, then the settings string. */
    public static String shareable(String settingsString) {
        return Version.VERSION + settingsString;
    }

    public static final class LoadedSettings {
        public final Settings settings;
        /** Not null if the string came from an older version. */
        public final String warning;

        LoadedSettings(Settings settings, String warning) {
            this.settings = settings;
            this.warning = warning;
        }
    }

    /** "Load Settings String": also accepts strings of older versions. Not yet adjusted to a ROM. */
    public static LoadedSettings settingsFromString(String input) throws PresetException {
        String s = input.trim();
        try {
            int version = Integer.parseInt(s.substring(0, 3));
            if (version > Version.VERSION) {
                throw new PresetException(text("GUI.settingsStringTooNew"), null);
            }
            if (version < Version.VERSION) {
                return new LoadedSettings(Settings.fromString(new SettingsUpdater().update(version, s.substring(3))),
                        text("GUI.settingsStringOlder"));
            }
            return new LoadedSettings(Settings.fromString(s.substring(3)), null);
        } catch (IOException | RuntimeException e) {
            throw new PresetException(text("GUI.invalidSettingsString"), e);
        }
    }
}
