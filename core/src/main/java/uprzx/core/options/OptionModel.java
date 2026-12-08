/*
 * The options of one loaded ROM, as the app shows and changes them. All rules are the desktop window's own
 * (DesktopOptions, generated from NewRandomizerGUI); this class only presents them. Not thread safe: use it on the
 * engine thread and hand the immutable snapshots to the screen.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package uprzx.core.options;

import com.dabomstew.pkrandom.FileFunctions;
import com.dabomstew.pkrandom.MiscTweak;
import com.dabomstew.pkrandom.Settings;
import com.dabomstew.pkrandom.pokemon.GenRestrictions;
import uprzx.core.Engine;
import com.dabomstew.pkrandom.romhandlers.RomHandler;
import uprzx.core.options.Widgets.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

public final class OptionModel {

    public enum Kind { CHECK, RADIO, SLIDER, SPINNER, CHOICE }

    /** One control at one moment. Immutable. */
    public static final class Option {
        public final String id, label, tooltip;
        public final Kind kind;
        public final boolean enabled, selected;
        public final int value, min, max, step;
        /** CHOICE only; value is the index. */
        public final List<String> choices;
        /** Belongs under the option before it (the slider of a check box). */
        public final boolean indented;

        Option(String id, String label, String tooltip, Kind kind, boolean enabled, boolean selected, int value, int min,
               int max, int step, List<String> choices, boolean indented) {
            this.id = id;
            this.label = label;
            this.tooltip = tooltip;
            this.kind = kind;
            this.enabled = enabled;
            this.selected = selected;
            this.value = value;
            this.min = min;
            this.max = max;
            this.step = step;
            this.choices = choices;
            this.indented = indented;
        }
    }

    public static final class Group {
        public final String title;
        public final List<Option> options;

        Group(String title, List<Option> options) {
            this.title = title;
            this.options = options;
        }
    }

    public static final class Section {
        public final String title;
        public final List<Group> groups;

        Section(String title, List<Group> groups) {
            this.title = title;
            this.groups = groups;
        }
    }

    /** A group with some of its options, for search results. */
    public static Group group(String title, List<Option> options) {
        return new Group(title, options);
    }

    private static final String TWEAK = "miscTweak";

    private final DesktopOptions d;
    private final ResourceBundle bundle;
    private final List<DesktopOptions.Item> order;

    public OptionModel(RomHandler handler) {
        bundle = Engine.bundle();
        d = new DesktopOptions(handler, bundle);
        order = phoneOrder();
        reset();
    }

    public boolean isFor(RomHandler handler) {
        return d.romHandler == handler;
    }

    /** Everything unchanged, as right after opening a ROM. */
    public void reset() {
        d.initialState();
        d.romLoaded();
    }

    /** Loads settings already adjusted with tweakForRom, as desktop loadQS. */
    public void load(Settings settings) {
        d.initialState();
        d.romLoaded();
        if (d.romHandler.isYellow()) {
            // Yellow has one starter choice fewer; desktop fails half-way on a settings file that sets it.
            int[] starters = settings.getCustomStarters().clone();
            starters[2] = 1;
            settings.setCustomStarters(starters);
        }
        try {
            d.restoreStateFromSettings(settings);
        } catch (RuntimeException e) {
            reset(); // never leave a half-loaded state, unlike desktop
            throw e;
        }
    }

    public Settings settings() throws IOException {
        return d.createSettingsFromState(FileFunctions.getCustomNames());
    }

    private Widget find(String id) {
        if (id.startsWith(TWEAK)) {
            return d.tweakCheckBoxes.get(Integer.parseInt(id.substring(TWEAK.length())));
        }
        Widget w = d.byName.get(id);
        if (w == null) {
            throw new IllegalArgumentException("No option " + id);
        }
        return w;
    }

    private Widget usable(String id) {
        Widget w = find(id);
        return w.isVisible() && w.isEnabled() ? w : null;
    }

    /** The user tapped a check box or radio button. Ignored if it is hidden or disabled. */
    public void tap(String id) {
        Widget w = usable(id);
        if (w instanceof JToggle) {
            JToggle t = (JToggle) w;
            t.setSelected(t instanceof JRadioButton || !t.isSelected());
            t.fireAction();
        }
    }

    /** The user moved a slider, changed a number or picked from a list (value = index). */
    public void set(String id, int value) {
        Widget w = usable(id);
        if (w instanceof JSlider) {
            ((JSlider) w).setValue(value);
        } else if (w instanceof JSpinner) {
            JSpinner s = (JSpinner) w;
            s.setValue(Math.max(s.min, Math.min(s.max, value)));
        } else if (w instanceof JComboBox && value >= 0 && value < ((JComboBox<?>) w).getItemCount()) {
            ((JComboBox<?>) w).setSelectedIndex(value);
        }
    }

    // ---- Limit Pokemon (NewGenerationLimitDialog) ----

    public int generation() {
        return d.romHandler.generationOfPokemon();
    }

    public boolean limitOn() {
        return d.limitPokemonCheckBox.isSelected();
    }

    /** X and Y need one of generations 1 to 4, or the game softlocks. */
    public boolean limitNeedsEarlyGeneration() {
        return d.romHandler.forceSwapStaticMegaEvos();
    }

    /** Bit 0 = generation 1 ... bit 6 = generation 7, bit 7 = also evolutionary relatives; 0 if never chosen. */
    public int limitBits() {
        return d.currentRestrictions == null ? 0 : d.currentRestrictions.toInt();
    }

    public static boolean limitAcceptable(int bits, boolean needsEarlyGeneration) {
        return !needsEarlyGeneration || (bits & 15) != 0;
    }

    /** The dialog's OK button. */
    public void setLimit(int bits) {
        if (!limitAcceptable(bits, limitNeedsEarlyGeneration())) {
            return;
        }
        if ((bits & 127) == 0) {
            bits = 0; // the dialog clears "evolutionary relatives" when no generation is ticked
        }
        GenRestrictions g = new GenRestrictions(bits);
        g.limitToGen(generation());
        d.currentRestrictions = g;
        int trainer = d.trainerSettings.indexOf(d.tpComboBox.getSelectedItem());
        if (!g.allowTrainerSwapMegaEvolvables(d.romHandler.forceSwapStaticMegaEvos(), trainer == 4 || trainer == 5)) {
            d.tpSwapMegaEvosCheckBox.setEnabled(false);
            d.tpSwapMegaEvosCheckBox.setSelected(false);
        }
    }

    // ---- What the screen shows ----

    private String text(String key) {
        if (key.isEmpty()) {
            return "";
        }
        String s;
        try {
            s = bundle.getString(key);
        } catch (MissingResourceException e) {
            s = key;
        }
        return s.replace("&&", "&");
    }

    private static String stem(String name) {
        return name.replaceAll("(CheckBox|Checkbox|Slider|Spinner|ComboBox|RadioButton)$", "");
    }

    private static boolean isPart(DesktopOptions.Item i) {
        return !i.kind.equals("JCheckBox") && !i.kind.equals("JRadioButton");
    }

    private static boolean partOf(DesktopOptions.Item part, DesktopOptions.Item owner) {
        if (owner.kind.equals("JCheckBox") && stem(part.name).equals(stem(owner.name))) {
            return true;
        }
        return (part.name.equals("pbsUpdateComboBox") && owner.name.equals("pbsUpdateBaseStatsCheckBox"))
                || (part.name.equals("mdUpdateComboBox") && owner.name.equals("mdUpdateMovesCheckBox"));
    }

    /**
     * The form is a wide grid; on a phone there is one column. Keep the desktop reading order, but keep the members
     * of a radio group together and put sliders, numbers and lists under the option they belong to.
     */
    private List<DesktopOptions.Item> phoneOrder() {
        List<DesktopOptions.Item> rest = new ArrayList<>(java.util.Arrays.asList(DesktopOptions.LAYOUT));
        List<DesktopOptions.Item> out = new ArrayList<>();
        while (!rest.isEmpty()) {
            DesktopOptions.Item i = rest.remove(0);
            out.add(i);
            List<JRadioButton> g = i.kind.equals("JRadioButton") ? ((JToggle) find(i.name)).group : null;
            for (int k = 0; k < rest.size(); ) {
                DesktopOptions.Item o = rest.get(k);
                boolean follows = (g != null && o.kind.equals("JRadioButton") && g.contains((JRadioButton) (Object) find(o.name)))
                        || (isPart(o) && partOf(o, i))
                        || (i.name.equals("spUnchangedRadioButton") && o.name.startsWith("spComboBox"));
                if (follows) {
                    out.add(rest.remove(k));
                } else {
                    k++;
                }
            }
            if (i.name.equals("spUnchangedRadioButton")) { // radio buttons first, then the three lists
                List<DesktopOptions.Item> lists = new ArrayList<>();
                for (DesktopOptions.Item x : out) if (x.name.startsWith("spComboBox")) lists.add(x);
                out.removeAll(lists);
                out.addAll(lists);
            }
        }
        return out;
    }

    private String label(DesktopOptions.Item i) {
        switch (i.name) {
            case "limitPokemonCheckBox": return text("GUI.limitPokemonCheckBox.text");
            case "spComboBox1": return "First starter";
            case "spComboBox2": return "Second starter";
            case "spComboBox3": return "Third starter";
            case "pbsEXPCurveComboBox": return "EXP curve";
            case "pbsUpdateComboBox":
            case "mdUpdateComboBox": return "Generation";
            case "tpComboBox": return "Trainer Pokemon";
            case "paTrappingAbilitiesCheckBox":
            case "paNegativeAbilitiesCheckBox":
            case "paBadAbilitiesCheckBox": return "Ban " + text(i.text);
            case "tpBossTrainersCheckBox":
            case "tpImportantTrainersCheckBox":
            case "tpRegularTrainersCheckBox": return "Additional Pokemon for " + text(i.text);
            case "tpBossTrainersItemsCheckBox":
            case "tpImportantTrainersItemsCheckBox":
            case "tpRegularTrainersItemsCheckBox": return "Held Items for " + text(i.text);
            case "tpConsumableItemsOnlyCheckBox":
            case "tpSensibleItemsCheckBox":
            case "tpHighestLevelGetsItemCheckBox": return "Held Items: " + text(i.text);
            default: return text(i.text).replaceAll(":$", "");
        }
    }

    private String tip(DesktopOptions.Item i) {
        if (i.name.equals("tpComboBox")) {
            int t = d.trainerSettings.indexOf(d.tpComboBox.getSelectedItem());
            return t < 0 ? "" : text(d.trainerSettingToolTips.get(t));
        }
        return text(i.tip);
    }

    private boolean visible(DesktopOptions.Item i) {
        for (String p : i.panels) {
            if (!find(p).isVisible()) {
                return false;
            }
        }
        return find(i.name).isVisible();
    }

    private Option option(String id, String label, String tip, Widget w, boolean indented) {
        if (w instanceof JSlider) {
            JSlider s = (JSlider) w;
            return new Option(id, label, tip, Kind.SLIDER, w.isEnabled(), false, s.getValue(), s.getMinimum(), s.getMaximum(),
                    s.step, Collections.<String>emptyList(), indented);
        } else if (w instanceof JSpinner) {
            JSpinner s = (JSpinner) w;
            return new Option(id, label, tip, Kind.SPINNER, w.isEnabled(), false, (Integer) s.getValue(), s.min, s.max, 1,
                    Collections.<String>emptyList(), indented);
        } else if (w instanceof JComboBox) {
            JComboBox<?> c = (JComboBox<?>) w;
            List<String> choices = new ArrayList<>();
            for (int i = 0; i < c.getItemCount(); i++) {
                choices.add(String.valueOf(c.getItemAt(i)));
            }
            return new Option(id, label, tip, Kind.CHOICE, w.isEnabled(), false, c.getSelectedIndex(), 0, choices.size() - 1, 1,
                    Collections.unmodifiableList(choices), indented);
        }
        return new Option(id, label, tip, w instanceof JRadioButton ? Kind.RADIO : Kind.CHECK, w.isEnabled(),
                ((JToggle) w).isSelected(), 0, 0, 0, 0, Collections.<String>emptyList(), indented);
    }

    /** Everything that exists for this game. Options desktop hides are not in it. */
    public List<Section> snapshot() {
        return snapshot(null);
    }

    /**
     * Like {@link #snapshot()}, but only the groups whose heading key (Bundle.properties, such as "GUI.pbsPanel.title")
     * is in {@code only}, and no Misc. Tweaks unless "GUI.miscTweaksPanel.title" is. Null means everything (1.3.0, for hacks).
     */
    public List<Section> snapshot(Collection<String> only) {
        List<String> sectionKeys = new ArrayList<>();
        for (DesktopOptions.Item i : order) {
            if (!sectionKeys.contains(i.section)) {
                sectionKeys.add(i.section);
            }
        }
        List<Section> sections = new ArrayList<>();
        for (String sk : sectionKeys) {
            List<String> headings = new ArrayList<>();
            for (DesktopOptions.Item i : order) {
                if (i.section.equals(sk) && !headings.contains(i.heading)) {
                    headings.add(i.heading);
                }
            }
            List<Group> groups = new ArrayList<>();
            for (String h : headings) {
                if (only != null && !only.contains(h)) {
                    continue;
                }
                List<Option> options = new ArrayList<>();
                DesktopOptions.Item owner = null;
                for (DesktopOptions.Item i : order) {
                    if (!i.section.equals(sk) || !i.heading.equals(h)) {
                        continue;
                    }
                    boolean part = owner != null && isPart(i) && partOf(i, owner);
                    if (!isPart(i)) {
                        owner = i;
                    }
                    if (visible(i)) {
                        options.add(option(i.name, part && label(i).isEmpty() ? label(owner) : label(i), tip(i), find(i.name), part));
                    }
                }
                if (!options.isEmpty()) {
                    groups.add(new Group(text(h), Collections.unmodifiableList(options)));
                }
            }
            if (!groups.isEmpty()) {
                sections.add(new Section(text(sk), Collections.unmodifiableList(groups)));
            }
        }
        List<Option> tweaks = new ArrayList<>();
        int tweakCount = only == null || only.contains("GUI.miscTweaksPanel.title") ? d.tweakCheckBoxes.size() : 0;
        for (int i = 0; i < tweakCount; i++) {
            JCheckBox box = d.tweakCheckBoxes.get(i);
            if (box.isVisible()) {
                MiscTweak mt = MiscTweak.allTweaks.get(i);
                tweaks.add(option(TWEAK + i, mt.getTweakName(), mt.getTooltipText(), box, false));
            }
        }
        if (!tweaks.isEmpty()) {
            String t = text("GUI.miscTweaksPanel.title");
            sections.add(new Section(t, Collections.singletonList(new Group(t, Collections.unmodifiableList(tweaks)))));
        }
        return Collections.unmodifiableList(sections);
    }
}
