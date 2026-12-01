#!/usr/bin/env python3
"""Generates core/src/main/java/uprzx/core/options/DesktopOptions.java and docs/PARITY-controls.md.

The option rules (which options exist for a game, what disables what, how options map to Settings) exist only
inside the desktop window, NewRandomizerGUI.java. Instead of retyping them, this copies those methods unchanged
and compiles them against small stand-ins for the Swing widgets (uprzx.core.options.Widgets). The layout, texts,
slider ranges and button groups come from NewRandomizerGUI.form.
Run from the repository root:  python tools/options/generate.py   (--check: fail if the output is out of date)
Part of "UPR ZX for Android (unofficial)", GPLv3.
"""
import re
import sys
import xml.etree.ElementTree as ET

GUI = 'src/com/dabomstew/pkrandom/newgui/NewRandomizerGUI'
OUT = 'core/src/main/java/uprzx/core/options/DesktopOptions.java'
PARITY = 'docs/PARITY-controls.md'
NS = '{http://www.intellij.com/uidesigner/form/}'
src = open(GUI + '.java', encoding='utf-8').read().replace('\r\n', '\n')


def method(name):
    m = re.search(r'^    (?:private|public) [^\n]*\b%s\([^\n]*\{\n.*?^    \}\n' % name, src, re.M | re.S)
    assert m, name
    return m.group(0)


def cut(text, start, end, new=''):
    """Replaces from the first 'start' up to (not including) the next 'end'."""
    i = text.index(start)
    j = text.index(end, i)
    return text[:i] + new + text[j:]


initial = method('initialState')
for drop in ('romNameLabel.setText(bundle.getString("GUI.noRomLoaded"));', 'romCodeLabel.setText("");',
             'romSupportLabel.setText("");', 'gameMascotLabel.setIcon(emptyIcon);'):
    assert drop in initial, drop
    initial = initial.replace('        ' + drop + '\n', '')

loaded = method('romLoaded')
loaded = cut(loaded, '            setRomNameLabel();', '            limitPokemonCheckBox.setVisible(true);')
loaded = cut(loaded, '            gameMascotLabel.setIcon', '        } catch (Exception e) {')
loaded = cut(loaded, '        } catch (Exception e) {', '\n    }\n',
             '        } catch (java.io.IOException e) {\n            throw new IllegalStateException(e);\n        }')
if 'IOException' not in loaded.split('catch')[0]:
    loaded = loaded.replace('        try {\n', '        {\n', 1)
    loaded = cut(loaded, '        } catch (java.io.IOException e) {', '\n    }\n', '        }')
tweaks = ('    private void setTweaksPanel(List<JCheckBox> usableCheckBoxes) {\n        mtNoneAvailableLabel.setVisible(false);\n'
          '        miscTweaksPanel.setVisible(false);\n        liveTweaksPanel.setVisible(true);\n    }\n')
drop = method('populateDropdowns')
drop = cut(drop, '        tpComboBox.setRenderer', '    }\n' if False else '\n    }\n') + ''

bodies = [initial, loaded, method('restoreStateFromSettings'), method('createSettingsFromState'),
          method('enableOrDisableSubControls'), tweaks, method('initTweaksPanel'), drop,
          method('getEXPCurvesForGeneration'), method('getTrainerSettingsForGeneration'), method('isTrainerSetting')]

listeners = re.findall(r'(\w+)\.addActionListener\(e ?-> ?enableOrDisableSubControls\(\)\);', src)
fields = re.findall(r'^    private (JCheckBox|JRadioButton|JSlider|JSpinner|JComboBox(?:<String>)?|JButton|JLabel|JPanel|JMenuItem) (\w+)\b', src, re.M)
used = [(t.replace('JComboBox<String>', 'JComboBox').replace('JComboBox', 'JComboBox<String>'), n) for t, n in fields if re.search(r'\b%s\b' % n, ''.join(bodies))]

root = ET.parse(GUI + '.form').getroot()
byid = {e.get('id'): e.get('binding') for e in root.iter() if e.get('id') and e.get('binding')}
groups = [(g.get('name'), [byid[m.get('id')] for m in g if byid.get(m.get('id'))])
          for g in root.find(NS + 'buttonGroups')]
groups = [(n, m) for n, m in groups if m]


def prop(e, name):
    p = e.find(NS + 'properties')
    v = p.find(NS + name) if p is not None else None
    if v is None:
        return None
    return v.get('key') or v.get('value')


sliders, selected, items = [], [], []
for c in root.iter(NS + 'component'):
    if c.get('class') == 'javax.swing.JSlider':
        sliders.append((c.get('binding'), prop(c, 'minimum') or '0', prop(c, 'maximum') or '100', prop(c, 'value') or '50',
                        prop(c, 'minorTickSpacing') or prop(c, 'majorTickSpacing') or '1'))
    if prop(c, 'selected') == 'true':
        selected.append(c.get('binding'))

live = {n for _, n in used}


def pos(e):
    g = e.find(NS + 'constraints/' + NS + 'grid')
    return (int(g.get('row')), int(g.get('column'))) if g is not None else (0, 0)


def title(e):
    b = e.find(NS + 'border')
    return (b.get('title-key') or b.get('title')) if b is not None else None


def walk(e, section, panels, heading):
    for c in sorted((e.find(NS + 'children') if e.find(NS + 'children') is not None else []), key=pos):
        tag = c.tag.replace(NS, '')
        if tag == 'tabbedpane':
            for t in c.find(NS + 'children'):
                tab = t.find(NS + 'constraints/' + NS + 'tabbedpane')
                walk(t, tab.get('title-key') or tab.get('title'), [], '')
        elif tag in ('grid', 'scrollpane'):
            p = panels + ([c.get('binding')] if c.get('binding') in live else [])
            h = title(c)
            walk(c, section or (h if h == 'GUI.generalOptionsPanel.title' else ''), p, h or heading)
        elif tag == 'component':
            kind = c.get('class').split('.')[-1]
            name = c.get('binding') or ''
            if kind in ('JCheckBox', 'JRadioButton', 'JSlider', 'JSpinner', 'JComboBox', 'JButton', 'JLabel'):
                items.append((section, heading, kind, name, prop(c, 'text') or '', prop(c, 'toolTipText') or '', panels))


walk(root.find(NS + 'grid'), '', [], '')

HEADER_BUTTONS = ('JButton',)
shown = [i for i in items if i[0] and i[3] in live and i[2] not in ('JButton', 'JLabel') and not i[3].startswith('misc')]


def q(s):
    return '"' + s.replace('\\', '\\\\').replace('"', '\\"') + '"'


o = []
o.append('''/*----------------------------------------------------------------------------*/
/*--  GENERATED by tools/options/generate.py. Do not edit.                  --*/
/*--  Copied from NewRandomizerGUI.java, part of "Universal Pokemon         --*/
/*--  Randomizer ZX" by the UPR-ZX team, originally part of "Universal      --*/
/*--  Pokemon Randomizer" by Dabomstew. Pokemon and any associated names    --*/
/*--  and the like are trademark and (C) Nintendo 1996-2020.                --*/
/*--  Modified 2026-12-01: option rules only, compiled against stand-ins    --*/
/*--  for Swing widgets, for "UPR ZX for Android (unofficial)".             --*/
/*--                                                                        --*/
/*--  This program is free software: you can redistribute it and/or modify  --*/
/*--  it under the terms of the GNU General Public License as published by  --*/
/*--  the Free Software Foundation, either version 3 of the License, or     --*/
/*--  (at your option) any later version. It comes with ABSOLUTELY NO       --*/
/*--  WARRANTY. See LICENSE.txt and <http://www.gnu.org/licenses/>.         --*/
/*----------------------------------------------------------------------------*/
package uprzx.core.options;

import com.dabomstew.pkrandom.*;
import com.dabomstew.pkrandom.constants.*;
import com.dabomstew.pkrandom.pokemon.*;
import com.dabomstew.pkrandom.romhandlers.*;
import uprzx.core.options.Widgets.*;

import java.util.*;
import java.util.stream.Collectors;

@SuppressWarnings({"unused", "FieldCanBeLocal"})
class DesktopOptions {
''')
for t, n in used:
    o.append('    final %s %s = new %s();\n' % (t, n, t.replace('<String>', '<>')))
o.append('''
    final RomHandler romHandler;
    final ResourceBundle bundle;
    GenRestrictions currentRestrictions;
    List<JCheckBox> tweakCheckBoxes;
    final List<String> trainerSettings = new ArrayList<>();
    final List<String> trainerSettingToolTips = new ArrayList<>();
    private final int TRAINER_UNCHANGED = 0, TRAINER_RANDOM = 1, TRAINER_RANDOM_EVEN = 2, TRAINER_RANDOM_EVEN_MAIN = 3,
                        TRAINER_TYPE_THEMED = 4, TRAINER_TYPE_THEMED_ELITE4_GYMS = 5;

    /** Layout and texts from NewRandomizerGUI.form, in reading order. */
    static final class Item {
        final String section, heading, kind, name, text, tip;
        final String[] panels;

        Item(String section, String heading, String kind, String name, String text, String tip, String... panels) {
            this.section = section;
            this.heading = heading;
            this.kind = kind;
            this.name = name;
            this.text = text;
            this.tip = tip;
            this.panels = panels;
        }
    }

    static final Item[] LAYOUT = {
''')
for s, h, k, n, t, tip, p in shown:
    o.append('            new Item(%s),\n' % ', '.join(q(x) for x in [s, h, k, n, t, tip] + p))
o.append('    };\n\n    final Map<String, Widget> byName = new LinkedHashMap<>();\n\n')
o.append('''    DesktopOptions(RomHandler romHandler, ResourceBundle bundle) {
        this.romHandler = romHandler;
        this.bundle = bundle;
        register();
        formDefaults();
        initTweaksPanel();
        List<String> keys = new ArrayList<>(bundle.keySet());
        Collections.sort(keys);
        for (String k : keys) {
            if (k.matches("^GUI\\\\.tpMain.*\\\\.text$")) {
                trainerSettings.add(bundle.getString(k));
                trainerSettingToolTips.add(k.replace("text", "toolTipText"));
            }
        }
''')
for n, m in re.findall(r'(tp\w+Spinner)\.setModel\((\w+)\)', method('initExplicit')):
    lo_hi = re.search(r'%s = new SpinnerNumberModel\(\s*(\d+),\s*(\d+),\s*(\d+)' % m, src)
    o.append('        %s.range(%s, %s, %s);\n' % (n, lo_hi.group(2), lo_hi.group(3), lo_hi.group(1)))
o.append('''        listen();
    }

    private void register() {
''')
for t, n in used:
    o.append('        byName.put("%s", %s);\n' % (n, n))
o.append('    }\n\n    private void formDefaults() {\n')
for n, lo, hi, v, step in sliders:
    o.append('        %s.range(%s, %s, %s, %s);\n' % (n, lo, hi, v, step))
for n, members in groups:
    o.append('        Widgets.group(%s);\n' % ', '.join(members))
for n in selected:
    if n in live:
        o.append('        %s.setSelected(true);\n' % n)
o.append('    }\n\n    private void listen() {\n')
for n in listeners:
    o.append('        %s.addActionListener(this::enableOrDisableSubControls);\n' % n)
o.append('        tpComboBox.addItemListener(this::enableOrDisableSubControls);\n    }\n\n')
o.append('    // ---- Below: copied from NewRandomizerGUI.java ----\n\n')
o.append('\n'.join(b.replace('    private void ', '    void ', 1).replace('    private Settings ', '    Settings ', 1) for b in bodies))
o.append('}\n')
text = ''.join(o)

# Parity list: every form control, plus where it went.
done = {i[3] for i in shown}
NA = {
    'JLabel': 'not applicable (a label: the app writes its own text)',
}
BUTTONS = {
    'openROMButton': 'done (Choose ROM)', 'randomizeSaveButton': 'done (Randomize and save)',
    'premadeSeedButton': 'todo (Phase 8)', 'settingsButton': 'todo (Phase 8, its menu entries)',
    'loadSettingsButton': 'done (Import a settings file)', 'saveSettingsButton': 'done (Save, then Export)',
    'limitPokemonButton': 'done (Limit Pokemon dialog)',
}
p = ['# Desktop controls (generated by `tools/options/generate.py`)\n\n',
     'Every control in `NewRandomizerGUI.form`. "done" means it is in the Android option model and screen, with the desktop rules.\n\n',
     '| Control | Type | Where | Status |\n|---|---|---|---|\n']
for s, h, k, n, t, tip, _ in items:
    if n in done:
        st = 'done'
    elif k == 'JButton':
        st = BUTTONS[n]
    elif k == 'JLabel':
        st = NA['JLabel']
    elif n.startswith('misc'):
        st = 'not applicable (unused on desktop: hidden and replaced by the MiscTweak check boxes)'
    else:
        st = 'todo'
    p.append('| `%s` | %s | %s | %s |\n' % (n or '(unnamed)', k, s or 'window', st))
p.append('\nMisc tweaks (`MiscTweak.java`): all shown from `MiscTweak.allTweaks`, done.\n')
ptext = ''.join(p)

if '--check' in sys.argv:
    bad = [f for f, t in ((OUT, text), (PARITY, ptext)) if open(f, encoding='utf-8').read().replace('\r\n', '\n') != t]
    sys.exit('Out of date, run tools/options/generate.py: %s' % bad if bad else 0)
open(OUT, 'w', encoding='utf-8', newline='\n').write(text)
open(PARITY, 'w', encoding='utf-8', newline='\n').write(ptext)
kinds = {}
for i in items:
    kinds[i[2]] = kinds.get(i[2], 0) + 1
print(len(used), 'widgets,', len(shown), 'shown,', len(listeners), 'listeners,', len(groups), 'groups', kinds)
print('todo:', [l.split('|')[1].strip() for l in p if l.rstrip().endswith('| todo |')])
