/*
 * Drives an options window (the real desktop one, or the Android option model) with the same random actions and
 * prints every control's state after each step. The two outputs must be identical.
 * Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package uprzx.trace;

import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class TraceDriver {

    public interface Window {
        /** Controls to operate, and all controls to report, in a fixed order. */
        List<String> inputs();

        List<String> all();

        boolean usable(String name);

        String state(String name);

        /** Click, or for sliders/spinners/combos set the value numbered r (modulo the range). */
        void operate(String name, int r);

        String settings() throws Exception;

        void fresh();

        void restore(String settings) throws Exception;

        void limit(int bits);
    }

    public interface Loader {
        Window load(String rom) throws Exception;
    }

    /** args: roms dir, profiles.tsv, output file, steps, rom extensions (comma separated) */
    public static void run(String[] args, Loader loader) throws Exception {
        List<Path> roms = new ArrayList<>();
        try (java.util.stream.Stream<Path> s = Files.list(Paths.get(args[0]))) {
            s.filter(p -> args[4].contains(p.toString().toLowerCase().replaceAll(".*\\.", ""))
                    && Files.isRegularFile(p)).sorted().forEach(roms::add);
        }
        int steps = Integer.parseInt(args[3]);
        try (PrintStream out = new PrintStream(args[2], "UTF-8")) {
            for (Path rom : roms) {
                String n = rom.getFileName().toString();
                if (!n.matches(".*\\.(gb|gbc|gba|nds|cci|3ds|cxi)$")) continue;
                Window w = loader.load(rom.toString());
                w.fresh();
                step(out, n + " fresh", w);
                for (String line : Files.readAllLines(Paths.get(args[1]))) {
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    String[] c = line.split("\t");
                    w.fresh();
                    try {
                        w.restore(c[2]);
                    } catch (Throwable t) {
                        out.println("restore threw " + t.getClass().getName());
                    }
                    step(out, n + " profile " + c[0], w);
                }
                Random r = new Random(n.hashCode());
                w.fresh();
                int count = 0;
                for (int i = 0; i < steps; i++) {
                    if (r.nextInt(150) == 0) w.fresh();
                    if (r.nextInt(40) == 0) w.limit(r.nextInt(256));
                    String name = w.inputs().get(r.nextInt(w.inputs().size()));
                    int v = r.nextInt(1 << 20);
                    if (!w.usable(name)) continue;
                    w.operate(name, v);
                    step(out, n + " #" + i + " " + name, w);
                    count++;
                }
                System.out.println(n + ": " + count + " random actions, " + w.all().size() + " controls");
            }
        }
    }

    private static void step(PrintStream out, String title, Window w) {
        out.print(title);
        for (String n : w.all()) out.print("\t" + n + "=" + w.state(n));
        String s;
        try {
            s = w.settings();
        } catch (Throwable t) {
            s = "threw " + t.getClass().getName();
        }
        out.print("\t" + s + "\n");
    }
}
