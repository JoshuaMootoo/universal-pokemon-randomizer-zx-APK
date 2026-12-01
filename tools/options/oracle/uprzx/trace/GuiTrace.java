/*
 * The reference: the unmodified NewRandomizerGUI class from the baseline worktree, with real Swing widgets built
 * from NewRandomizerGUI.form (IntelliJ normally generates that part). The constructor is not run, because it goes
 * online and opens windows; its option-related steps (initExplicit, initTweaksPanel, listeners) are.
 * Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package com.dabomstew.pkrandom.newgui;

import com.dabomstew.pkrandom.*;
import com.dabomstew.pkrandom.pokemon.GenRestrictions;
import com.dabomstew.pkrandom.romhandlers.*;
import org.w3c.dom.*;
import uprzx.trace.TraceDriver;

import javax.swing.*;
import javax.xml.parsers.DocumentBuilderFactory;
import java.awt.event.ActionEvent;
import java.io.File;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;

public final class GuiTrace implements TraceDriver.Window {

    private final NewRandomizerGUI gui;
    private final List<String> inputs = new ArrayList<>(), all = new ArrayList<>();
    private final Map<String, JComponent> comps = new HashMap<>();
    private final RomHandler rh;

    static Object call(Object o, String m, Object... a) throws Exception {
        for (Method x : NewRandomizerGUI.class.getDeclaredMethods()) {
            if (x.getName().equals(m) && x.getParameterCount() == a.length) {
                x.setAccessible(true);
                try {
                    return x.invoke(o, a);
                } catch (InvocationTargetException e) {
                    if (e.getCause() instanceof Exception) throw (Exception) e.getCause();
                    throw e;
                }
            }
        }
        throw new NoSuchMethodException(m);
    }

    private static Field field(String n) throws Exception {
        Field f = NewRandomizerGUI.class.getDeclaredField(n);
        f.setAccessible(true);
        return f;
    }

    GuiTrace(String srcDir, List<String> names, RomHandler rh) throws Exception {
        this.rh = rh;
        Field uf = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        uf.setAccessible(true);
        gui = (NewRandomizerGUI) ((sun.misc.Unsafe) uf.get(null)).allocateInstance(NewRandomizerGUI.class);
        for (Field f : NewRandomizerGUI.class.getDeclaredFields()) {
            f.setAccessible(true);
            if (!Modifier.isStatic(f.getModifiers()) && JComponent.class.isAssignableFrom(f.getType())) {
                JComponent c = (JComponent) f.getType().getDeclaredConstructor().newInstance();
                f.set(gui, c);
                comps.put(f.getName(), c);
            }
        }
        field("bundle").set(gui, ResourceBundle.getBundle("com/dabomstew/pkrandom/newgui/Bundle"));
        field("emptyIcon").set(gui, new ImageIcon());
        field("trainerSettings").set(gui, new ArrayList<String>());
        field("trainerSettingToolTips").set(gui, new ArrayList<String>());
        field("gameUpdates").set(gui, new TreeMap<String, String>());
        Document d = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new File(srcDir, "com/dabomstew/pkrandom/newgui/NewRandomizerGUI.form"));
        Map<String, JComponent> byId = new HashMap<>();
        NodeList cs = d.getElementsByTagName("component");
        for (int i = 0; i < cs.getLength(); i++) {
            Element e = (Element) cs.item(i);
            JComponent c = comps.get(e.getAttribute("binding"));
            if (c == null) continue;
            byId.put(e.getAttribute("id"), c);
            Element p = (Element) e.getElementsByTagName("properties").item(0);
            if (c instanceof JSlider) {
                JSlider s = (JSlider) c;
                s.setMinimum(Integer.parseInt(prop(p, "minimum", "0")));
                s.setMaximum(Integer.parseInt(prop(p, "maximum", "100")));
                s.setMinorTickSpacing(Integer.parseInt(prop(p, "minorTickSpacing", "0")));
                s.setMajorTickSpacing(Integer.parseInt(prop(p, "majorTickSpacing", "1")));
                s.setValue(Integer.parseInt(prop(p, "value", "50")));
            }
            if (c instanceof JToggleButton && prop(p, "selected", "false").equals("true")) ((JToggleButton) c).setSelected(true);
        }
        NodeList gs = d.getElementsByTagName("group");
        for (int i = 0; i < gs.getLength(); i++) {
            ButtonGroup g = new ButtonGroup();
            NodeList ms = ((Element) gs.item(i)).getElementsByTagName("member");
            for (int j = 0; j < ms.getLength(); j++) {
                JComponent c = byId.get(((Element) ms.item(j)).getAttribute("id"));
                if (c != null) g.add((AbstractButton) c);
            }
        }
        // Form combo models (one or more fixed items), as IntelliJ sets them.
        for (int i = 0; i < cs.getLength(); i++) {
            Element e = (Element) cs.item(i);
            JComponent c = comps.get(e.getAttribute("binding"));
            if (!(c instanceof JComboBox)) continue;
            DefaultComboBoxModel<String> m = new DefaultComboBoxModel<>();
            NodeList it = e.getElementsByTagName("item");
            for (int j = 0; j < it.getLength(); j++) m.addElement(((Element) it.item(j)).getAttribute("value"));
            ((JComboBox<String>) c).setModel(m);
        }
        call(gui, "initExplicit");
        for (String n : new ArrayList<>(comps.keySet())) comps.put(n, (JComponent) field(n).get(gui)); // initExplicit made the menu items
        call(gui, "initTweaksPanel");
        String src = new String(Files.readAllBytes(Paths.get(srcDir, "com/dabomstew/pkrandom/newgui/NewRandomizerGUI.java")), "UTF-8");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\w+)\\.addActionListener\\(e ?-> ?enableOrDisableSubControls\\(\\)\\);").matcher(src);
        while (m.find()) {
            ((AbstractButton) comps.get(m.group(1))).addActionListener(e -> sub());
        }
        ((JComboBox<?>) comps.get("tpComboBox")).addItemListener(e -> {
            if (e.getStateChange() == java.awt.event.ItemEvent.SELECTED) sub();
        });
        for (String n : names) {
            all.add(n);
            JComponent c = comps.get(n);
            if (c instanceof JToggleButton || c instanceof JSlider || c instanceof JSpinner || c instanceof JComboBox) inputs.add(n);
        }
        List<JCheckBox> tweaks = (List<JCheckBox>) field("tweakCheckBoxes").get(gui);
        for (int i = 0; i < tweaks.size(); i++) {
            comps.put("tweak" + i, tweaks.get(i));
            all.add("tweak" + i);
            inputs.add("tweak" + i);
        }
        field("romHandler").set(gui, rh);
    }

    private void sub() {
        try {
            call(gui, "enableOrDisableSubControls");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static String prop(Element p, String n, String def) {
        NodeList l = p.getElementsByTagName(n);
        return l.getLength() == 0 ? def : ((Element) l.item(0)).getAttribute("value");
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
        JComponent c = comps.get(n);
        if (n.equals("liveTweaksPanel")) return "";
        String s = (c.isVisible() ? "v" : "-") + (c.isEnabled() ? "e" : "-");
        if (c instanceof JToggleButton) return s + (((JToggleButton) c).isSelected() ? 1 : 0);
        if (c instanceof JSlider) return s + ((JSlider) c).getValue();
        if (c instanceof JSpinner) return s + ((JSpinner) c).getValue();
        if (c instanceof JComboBox) return s + ((JComboBox<?>) c).getSelectedIndex() + "/" + ((JComboBox<?>) c).getItemCount();
        return s;
    }

    public void operate(String n, int r) {
        JComponent c = comps.get(n);
        if (c instanceof JToggleButton) {
            JToggleButton b = (JToggleButton) c;
            b.setSelected(b instanceof JRadioButton || !b.isSelected());
            for (java.awt.event.ActionListener l : b.getActionListeners()) l.actionPerformed(new ActionEvent(b, 1, ""));
        } else if (c instanceof JSlider) {
            JSlider s = (JSlider) c;
            s.setValue(s.getMinimum() + r % (s.getMaximum() - s.getMinimum() + 1));
        } else if (c instanceof JSpinner) {
            SpinnerNumberModel m = (SpinnerNumberModel) ((JSpinner) c).getModel();
            int lo = (Integer) m.getMinimum(), hi = (Integer) m.getMaximum();
            m.setValue(lo + r % (hi - lo + 1));
        } else {
            JComboBox<?> b = (JComboBox<?>) c;
            if (b.getItemCount() > 0) b.setSelectedIndex(r % b.getItemCount());
        }
    }

    public String settings() throws Exception {
        return call(gui, "createSettingsFromState", FileFunctions.getCustomNames()).toString();
    }

    public void fresh() {
        try {
            call(gui, "initialState");
            call(gui, "romLoaded");
            if (field("romHandler").get(gui) == null) throw new IllegalStateException("romLoaded failed");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public void restore(String s) throws Exception {
        Settings x = Settings.fromString(s);
        x.tweakForRom(rh);
        call(gui, "restoreStateFromSettings", x);
    }

    public void limit(int bits) {
        GenRestrictions g = new GenRestrictions(bits);
        g.limitToGen(rh.generationOfPokemon());
        try {
            field("currentRestrictions").set(gui, g);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        sub();
    }

    public static void main(String[] a) throws Exception {
        List<String> names = Files.readAllLines(Paths.get(a[6]));
        TraceDriver.run(a, rom -> {
            for (RomHandler.Factory f : new RomHandler.Factory[]{new Gen1RomHandler.Factory(), new Gen2RomHandler.Factory(),
                    new Gen3RomHandler.Factory(), new Gen4RomHandler.Factory(), new Gen5RomHandler.Factory(),
                    new Gen6RomHandler.Factory(), new Gen7RomHandler.Factory()}) {
                if (f.isLoadable(rom)) {
                    RomHandler h = f.create(RandomSource.instance());
                    h.loadRom(rom);
                    return new GuiTrace(a[5], names, h);
                }
            }
            throw new IllegalStateException(rom);
        });
        System.exit(0);
    }
}
