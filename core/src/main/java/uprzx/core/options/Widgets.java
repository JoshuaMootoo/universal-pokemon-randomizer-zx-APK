/*
 * Stand-ins for the Swing widgets used by the desktop option rules (see DesktopOptions). Same names and the same
 * behaviour for the calls those rules make: selection, button groups, clamping, change events. No drawing.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package uprzx.core.options;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

final class Widgets {

    private Widgets() {
    }

    static class Widget {
        private boolean visible = true;
        private boolean enabled = true;
        private final List<Runnable> actions = new ArrayList<>();

        boolean isVisible() {
            return visible;
        }

        void setVisible(boolean v) {
            visible = v;
        }

        boolean isEnabled() {
            return enabled;
        }

        void setEnabled(boolean e) {
            enabled = e;
        }

        void setText(String text) {
        }

        void setToolTipText(String text) {
        }

        void addActionListener(Runnable r) {
            actions.add(r);
        }

        /** The user operated the control (setSelected from code does not fire these, as in Swing). */
        void fireAction() {
            for (Runnable r : actions) {
                r.run();
            }
        }
    }

    static class JToggle extends Widget {
        private boolean selected;
        List<JRadioButton> group;

        boolean isSelected() {
            return selected;
        }

        void setSelected(boolean s) {
            // Swing ButtonGroup: selecting clears the others; the selected member cannot be unselected directly.
            if (group != null) {
                if (!s) {
                    return;
                }
                for (JRadioButton other : group) {
                    ((JToggle) other).selected = false;
                }
            }
            selected = s;
        }
    }

    static class JCheckBox extends JToggle {
    }

    static class JRadioButton extends JToggle {
    }

    static class JButton extends JToggle {
    }

    static class JLabel extends Widget {
    }

    static class JPanel extends Widget {
    }

    static class JMenuItem extends Widget {
    }

    static void group(JRadioButton... members) {
        List<JRadioButton> g = new ArrayList<>(Arrays.asList(members));
        for (JRadioButton m : members) {
            m.group = g;
        }
    }

    static class JSlider extends Widget {
        private int min = 0, max = 100, value = 50;
        int step = 1;

        void range(int min, int max, int value, int step) {
            this.min = min;
            this.max = max;
            this.value = value;
            this.step = step;
        }

        int getMinimum() {
            return min;
        }

        int getMaximum() {
            return max;
        }

        int getValue() {
            return value;
        }

        void setValue(int v) {
            value = Math.max(min, Math.min(max, v)); // DefaultBoundedRangeModel clamps
        }
    }

    static class JSpinner extends Widget {
        int min, max;
        private Integer value = 0;

        void range(int min, int max, int value) {
            this.min = min;
            this.max = max;
            this.value = value;
        }

        Object getValue() {
            return value;
        }

        void setValue(Object v) {
            value = (Integer) v; // SpinnerNumberModel.setValue does not clamp
        }
    }

    static final class DefaultComboBoxModel<T> {
        final T[] items;

        DefaultComboBoxModel(T[] items) {
            this.items = items;
        }
    }

    static class JComboBox<T> extends Widget {
        private T[] items;
        private T selected;
        private final List<Runnable> itemListeners = new ArrayList<>();

        void setModel(DefaultComboBoxModel<T> m) {
            items = m.items;
            selected = items.length > 0 ? items[0] : null; // no item event, as in Swing
        }

        void addItemListener(Runnable r) {
            itemListeners.add(r);
        }

        int getItemCount() {
            return items == null ? 0 : items.length;
        }

        T getItemAt(int i) {
            return items[i];
        }

        T getSelectedItem() {
            return selected;
        }

        int getSelectedIndex() {
            for (int i = 0; i < getItemCount(); i++) {
                if (Objects.equals(items[i], selected)) {
                    return i;
                }
            }
            return -1;
        }

        void setSelectedItem(T item) {
            for (int i = 0; i < getItemCount(); i++) {
                if (Objects.equals(items[i], item)) {
                    select(items[i]);
                    return;
                }
            }
        }

        void setSelectedIndex(int i) {
            if (i == -1) {
                select(null);
            } else if (i < 0 || i >= getItemCount()) {
                // Desktop calls setSelectedIndex(0) on combos before they have a model; ours start empty.
                if (items != null || i != 0) {
                    throw new IllegalArgumentException("setSelectedIndex: " + i + " out of bounds");
                }
            } else {
                select(items[i]);
            }
        }

        private void select(T item) {
            if (Objects.equals(item, selected)) {
                return;
            }
            selected = item;
            if (item != null) {
                for (Runnable r : itemListeners) {
                    r.run();
                }
            }
        }
    }
}
