/*
 * The Android option model, driven by the same actions as the real desktop window (see TraceDriver).
 * Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package uprzx.core.options;

import com.dabomstew.pkrandom.*;
import com.dabomstew.pkrandom.pokemon.GenRestrictions;
import uprzx.core.Engine;
import uprzx.core.LoadedRom;
import uprzx.core.options.Widgets.*;
import uprzx.trace.TraceDriver;

import java.io.File;
import java.nio.file.*;
import java.util.*;

public final class ModelTrace implements TraceDriver.Window {
    private final DesktopOptions d;
    private final List<String> inputs = new ArrayList<>(), all = new ArrayList<>();
    private final Map<String, Widget> comps = new HashMap<>();

    ModelTrace(DesktopOptions d) {
        this.d = d;
        for (Map.Entry<String, Widget> e : d.byName.entrySet()) {
            String n = e.getKey();
            Widget c = e.getValue();
            comps.put(n, c);
            all.add(n);
            // JButton is not a JToggleButton in Swing
            if (c instanceof JCheckBox || c instanceof JRadioButton || c instanceof JSlider || c instanceof JSpinner
                    || c instanceof JComboBox) inputs.add(n);
        }
        for (int i = 0; i < d.tweakCheckBoxes.size(); i++) {
            comps.put("tweak" + i, d.tweakCheckBoxes.get(i));
            all.add("tweak" + i);
            inputs.add("tweak" + i);
        }
    }

    public List<String> inputs() {
        return inputs;
    }

    public List<String> all() {
        return all;
    }

    public boolean usable(String n) {
        return comps.get(n).isVisible() && comps.get(n).isEnabled();
    }

    public String state(String n) {
        Widget c = comps.get(n);
        if (n.equals("liveTweaksPanel")) return "";
        String s = (c.isVisible() ? "v" : "-") + (c.isEnabled() ? "e" : "-");
        if (c instanceof JCheckBox || c instanceof JRadioButton) return s + (((JToggle) c).isSelected() ? 1 : 0);
        if (c instanceof JSlider) return s + ((JSlider) c).getValue();
        if (c instanceof JSpinner) return s + ((JSpinner) c).getValue();
        if (c instanceof JComboBox) return s + ((JComboBox<?>) c).getSelectedIndex() + "/" + ((JComboBox<?>) c).getItemCount();
        return s;
    }

    public void operate(String n, int r) {
        Widget c = comps.get(n);
        if (c instanceof JToggle) {
            JToggle b = (JToggle) c;
            b.setSelected(b instanceof JRadioButton || !b.isSelected());
            b.fireAction();
        } else if (c instanceof JSlider) {
            JSlider s = (JSlider) c;
            s.setValue(s.getMinimum() + r % (s.getMaximum() - s.getMinimum() + 1));
        } else if (c instanceof JSpinner) {
            JSpinner s = (JSpinner) c;
            s.setValue(s.min + r % (s.max - s.min + 1));
        } else {
            JComboBox<?> b = (JComboBox<?>) c;
            if (b.getItemCount() > 0) b.setSelectedIndex(r % b.getItemCount());
        }
    }

    public String settings() throws Exception {
        return d.createSettingsFromState(FileFunctions.getCustomNames()).toString();
    }

    public void fresh() {
        d.initialState();
        d.romLoaded();
    }

    public void restore(String s) throws Exception {
        Settings x = Settings.fromString(s);
        x.tweakForRom(d.romHandler);
        d.restoreStateFromSettings(x);
    }

    public void limit(int bits) {
        GenRestrictions g = new GenRestrictions(bits);
        g.limitToGen(d.romHandler.generationOfPokemon());
        d.currentRestrictions = g;
        d.enableOrDisableSubControls();
    }

    /** With --names FILE only: writes the control names for GuiTrace. */
    public static void main(String[] a) throws Exception {
        Engine.initialize(new File(a[5]));
        final LoadedRom[] current = new LoadedRom[1];
        TraceDriver.run(a, rom -> {
            if (current[0] != null) current[0].close();
            current[0] = Engine.load(new File(rom));
            DesktopOptions d = new DesktopOptions(current[0].handler(), Engine.bundle());
            Files.write(Paths.get(a[6]), d.byName.keySet());
            return new ModelTrace(d);
        });
        current[0].close();
        System.exit(0);
    }
}
