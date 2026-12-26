/*
 * Option model tests that need no ROM: the handler is a stand-in that only answers what the option rules ask.
 * The comparison with the real desktop window, on real ROMs, is tools/options/run-oracle.sh.
 * Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package uprzx.core.options;

import com.dabomstew.pkrandom.Settings;
import com.dabomstew.pkrandom.SysConstants;
import com.dabomstew.pkrandom.pokemon.Pokemon;
import com.dabomstew.pkrandom.romhandlers.RomHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import uprzx.core.Engine;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class OptionModelTest {

    @BeforeAll
    static void init() throws Exception {
        Engine.initialize(new File(System.getProperty(SysConstants.ROOT_PATH_PROPERTY)));
    }

    static RomHandler rom(int gen, boolean yellow) {
        List<Pokemon> pokes = new ArrayList<>();
        pokes.add(null);
        for (int i = 1; i <= 30; i++) {
            Pokemon p = new Pokemon();
            p.number = i;
            p.name = "P" + i;
            pokes.add(p);
        }
        return (RomHandler) Proxy.newProxyInstance(OptionModelTest.class.getClassLoader(), new Class[]{RomHandler.class}, (o, m, a) -> {
            switch (m.getName()) {
                case "generationOfPokemon": return gen;
                case "isYellow": return yellow;
                case "getROMName": return "Test";
                case "getPokemon":
                case "getPokemonInclFormes": return pokes;
                case "getStarters": return yellow ? pokes.subList(1, 3) : pokes.subList(1, 4);
                case "abilitiesPerPokemon": return gen >= 3 ? 2 : 0;
                case "canChangeStaticPokemon":
                case "hasShopRandomization":
                case "hasMoveTutors": return gen >= 3;
                case "miscTweaksAvailable": return -1;
                default:
                    Class<?> r = m.getReturnType();
                    if (r == boolean.class) return false;
                    if (r == int.class) return 0;
                    return null;
            }
        });
    }

    static Map<String, OptionModel.Option> options(OptionModel m) {
        Map<String, OptionModel.Option> all = new LinkedHashMap<>();
        for (OptionModel.Section s : m.snapshot())
            for (OptionModel.Group g : s.groups)
                for (OptionModel.Option o : g.options) assertNull(all.put(o.id, o), "shown twice: " + o.id);
        return all;
    }

    @Test
    void everyFormControlIsInTheModelOrListedAsNotApplicable() throws Exception {
        String parity = new String(Files.readAllBytes(Paths.get("../docs/PARITY-controls.md")), StandardCharsets.UTF_8);
        Set<String> inModel = new HashSet<>();
        for (DesktopOptions.Item i : DesktopOptions.LAYOUT) inModel.add(i.name);
        NodeList cs = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new File("../src/com/dabomstew/pkrandom/newgui/NewRandomizerGUI.form")).getElementsByTagName("component");
        assertTrue(cs.getLength() > 200);
        for (int i = 0; i < cs.getLength(); i++) {
            String name = ((Element) cs.item(i)).getAttribute("binding");
            if (name.isEmpty() || inModel.contains(name)) continue;
            String row = Arrays.stream(parity.split("\n")).filter(l -> l.startsWith("| `" + name + "` |")).findFirst().orElse("");
            assertTrue(row.contains("not applicable (") || row.contains("| done (") || row.contains("todo (Phase 8"), name + ": " + row);
        }
    }

    @Test
    void aHackShowsOnlyTheOptionsItsMethodCarriesOver() {
        OptionModel m = new OptionModel(rom(4, false));
        List<String> titles = new ArrayList<>();
        for (OptionModel.Section s : m.snapshot(uprzx.core.HackTransplant.RENEGADE_PLATINUM.optionHeadings))
            for (OptionModel.Group g : s.groups) titles.add(g.title);
        assertTrue(titles.containsAll(Arrays.asList("Pokemon Base Statistics", "Pokemon Evolutions", "Starter Pokemon",
                "In-Game Trades", "Move Data", "Pokemon Movesets", "Wild Pokemon")), titles.toString());
        for (String gone : Arrays.asList("Trainer Pokemon", "Static Pokemon", "TM/HM Moves", "Field Items", "Misc. Tweaks"))
            assertFalse(titles.contains(gone), gone);
        assertEquals(m.snapshot().size(), m.snapshot(null).size());
    }

    @Test
    void optionsDesktopHidesAreNotShown() {
        Map<String, OptionModel.Option> gen1 = options(new OptionModel(rom(1, false)));
        Map<String, OptionModel.Option> gen5 = options(new OptionModel(rom(5, false)));
        assertFalse(gen1.containsKey("paRandomRadioButton"));
        assertFalse(gen1.containsKey("peRandomEveryLevelRadioButton"));
        assertFalse(gen1.containsKey("mtRandomRadioButton"));
        assertTrue(gen5.containsKey("paRandomRadioButton"));
        assertTrue(gen5.containsKey("peRandomEveryLevelRadioButton"));
        assertFalse(gen5.containsKey("totpRandomRadioButton"));
        for (OptionModel.Option o : gen5.values()) {
            if (o.kind == OptionModel.Kind.CHECK || o.kind == OptionModel.Kind.RADIO) assertFalse(o.label.isEmpty(), o.id);
        }
    }

    @Test
    void freshOptionsChangeNothing() throws Exception {
        Settings s = new OptionModel(rom(5, false)).settings();
        assertEquals(Settings.BaseStatisticsMod.UNCHANGED, s.getBaseStatisticsMod());
        assertEquals(Settings.TrainersMod.UNCHANGED, s.getTrainersMod());
        assertEquals(Settings.WildPokemonMod.UNCHANGED, s.getWildPokemonMod());
        assertEquals(0, s.getCurrentMiscTweaks());
    }

    @Test
    void dependenciesFollowDesktop() throws Exception {
        OptionModel m = new OptionModel(rom(5, false));
        assertFalse(options(m).get("pbsFollowEvolutionsCheckBox").enabled);
        m.tap("pbsFollowEvolutionsCheckBox"); // disabled: ignored
        assertFalse(m.settings().isBaseStatsFollowEvolutions());
        m.tap("pbsRandomRadioButton");
        m.tap("pbsFollowEvolutionsCheckBox");
        assertTrue(m.settings().isBaseStatsFollowEvolutions());
        m.tap("peRandomEveryLevelRadioButton");
        assertFalse(m.settings().isBaseStatsFollowEvolutions(), "Every Level switches Follow Evolutions off");
        assertFalse(options(m).get("peMakeEvolutionsEasierCheckBox").enabled);
        m.tap("peUnchangedRadioButton");
        m.tap("pbsUnchangedRadioButton");
        assertFalse(options(m).get("pbsFollowEvolutionsCheckBox").enabled);
    }

    @Test
    void valuesAreClampedAndDisabledOnesIgnored() throws Exception {
        OptionModel m = new OptionModel(rom(5, false));
        m.set("tpPercentageLevelModifierSlider", 30);
        assertEquals(0, m.settings().getTrainersLevelModifier());
        m.tap("tpPercentageLevelModifierCheckBox");
        m.set("tpPercentageLevelModifierSlider", 999);
        assertEquals(50, m.settings().getTrainersLevelModifier());
        m.set("tpComboBox", 1);
        assertEquals(Settings.TrainersMod.RANDOM, m.settings().getTrainersMod());
        m.set("tpComboBox", 99);
        assertEquals(Settings.TrainersMod.RANDOM, m.settings().getTrainersMod());
    }

    @Test
    void settingsRoundTripThroughTheModel() throws Exception {
        OptionModel a = new OptionModel(rom(5, false));
        Random r = new Random(5);
        for (int i = 0; i < 3000; i++) {
            List<OptionModel.Option> all = new ArrayList<>(options(a).values());
            OptionModel.Option o = all.get(r.nextInt(all.size()));
            if (o.kind == OptionModel.Kind.CHECK || o.kind == OptionModel.Kind.RADIO) a.tap(o.id);
            else a.set(o.id, o.min + r.nextInt(o.max - o.min + 1));
            if (i % 50 == 0) {
                a.setLimit(r.nextInt(256));
                OptionModel b = new OptionModel(rom(5, false));
                b.load(Settings.fromString(a.settings().toString()));
                String once = b.settings().toString();
                OptionModel c = new OptionModel(rom(5, false));
                c.load(Settings.fromString(once));
                assertEquals(once, c.settings().toString());
            }
        }
    }

    @Test
    void yellowAcceptsASettingsFileWithThreeStarters() throws Exception {
        OptionModel other = new OptionModel(rom(1, false));
        other.tap("spCustomRadioButton");
        other.set("spComboBox3", 9);
        OptionModel y = new OptionModel(rom(1, true));
        y.load(Settings.fromString(other.settings().toString()));
        assertEquals(Settings.StartersMod.CUSTOM, y.settings().getStartersMod());
    }

    @Test
    void limitPokemon() {
        OptionModel m = new OptionModel(rom(3, false));
        m.setLimit(0b1111111);
        assertEquals(0b111, m.limitBits());
        m.setLimit(0b10000000);
        assertEquals(0, m.limitBits());
        assertFalse(OptionModel.limitAcceptable(0b10000, true));
        assertTrue(OptionModel.limitAcceptable(0b1000, true));
    }
}
