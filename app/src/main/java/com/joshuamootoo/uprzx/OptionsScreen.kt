/*
 * Draws the options of one section, or search results. It only shows what OptionModel says and reports taps;
 * every rule about what is hidden, disabled or switched off lives in the model.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import uprzx.core.options.OptionModel
import uprzx.core.options.OptionModel.Kind
import uprzx.core.options.OptionModel.Option
import kotlin.math.roundToInt

const val SEARCH = "Search"

/** The search page. The categories themselves are tabs on the main screen (OptionCategories). */
@Composable
internal fun OptionsPage(page: String, s: UiState, c: Controller, idle: Boolean, modifier: Modifier, go: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val groups = if (page == SEARCH) OptionSearch.find(s.options, query)
        else s.options.firstOrNull { it.title == page }?.groups.orEmpty().map { it.title to it }
    Column(modifier) {
        PageTitle(page) { go("") }
        if (page == SEARCH) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            singleLine = true, label = { Text("Type part of an option's name") })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (page == SEARCH && query.isNotBlank() && groups.isEmpty()) Text("No option found for this game.")
            OptionGroups(groups, s, c, idle)
        }
    }
}

/** Options tab of the main screen: the categories as drop-downs (Joshua), one open at a time; -1 = none. */
@Composable
internal fun OptionCategories(s: UiState, c: Controller, idle: Boolean, category: Int, choose: (Int) -> Unit,
                               scrollTo: (LayoutCoordinates) -> Unit, search: () -> Unit) {
    val headers = remember { mutableMapOf<Int, LayoutCoordinates>() }
    var opened by remember { mutableStateOf(false) } // only after a tap, not when coming back to the screen
    LaunchedEffect(category) {
        if (opened && category >= 0) {
            // Two frames: the category that closed has been laid out again, so the position is the final one.
            withFrameNanos { }
            withFrameNanos { }
            headers[category]?.let(scrollTo)
        }
    }
    PickButton("Search options", search, Modifier.fillMaxWidth())
    s.options.forEachIndexed { n, o ->
        val open = n == category
        PickButton(o.title, { opened = true; choose(if (open) -1 else n) },
            Modifier.fillMaxWidth().onGloballyPositioned { headers[n] = it }.semantics { stateDescription = if (open) "Open" else "Closed" }, arrow = if (open) "▲" else "▼")
        if (open) OptionGroups(o.groups.map { it.title to it }, s, c, idle)
    }
}

/** Groups of options as cards, with the help, list and Limit Pokemon dialogs they open. */
@Composable
private fun OptionGroups(groups: List<Pair<String, OptionModel.Group>>, s: UiState, c: Controller, idle: Boolean) {
    var tip by remember { mutableStateOf<Option?>(null) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var limiting by rememberSaveable { mutableStateOf(false) }
    groups.forEach { (title, g) ->
        key(title + g.options.first().id) {
            Section(title) {
                g.options.forEach { o ->
                    OptionRow(o, idle, c, { tip = o }, { picking = o.id })
                    if (o.id == "limitPokemonCheckBox") PickButton("Choose generations", { limiting = true }, Modifier.fillMaxWidth(), idle && s.limit?.on == true)
                }
            }
        }
    }

    tip?.let { o ->
        AlertDialog({ tip = null }, title = { Text(o.label) }, confirmButton = { TextButton({ tip = null }) { Text("OK") } },
            text = { Text(Names.plain(o.tooltip), Modifier.verticalScroll(rememberScrollState())) })
    }
    val picked = picking?.let { id -> s.options.asSequence().flatMap { it.groups }.flatMap { it.options }.firstOrNull { it.id == id } }
    if (picked != null) ChoiceDialog(picked, { picking = null }) { c.setOption(picked.id, it); picking = null }
    val limit = s.limit
    if (limiting && limit != null) LimitDialog(limit, { limiting = false }) { c.setLimit(it); limiting = false }
}

@Composable
private fun OptionRow(o: Option, idle: Boolean, c: Controller, showTip: () -> Unit, pick: () -> Unit) {
    val on = idle && o.enabled
    Row(Modifier.fillMaxWidth().padding(start = if (o.indented) 24.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
        when (o.kind) {
            Kind.CHECK -> Row(Modifier.weight(1f).heightIn(min = 48.dp)
                .toggleable(o.selected, enabled = on, role = Role.Checkbox) { c.tapOption(o.id) }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(o.selected, null, enabled = on)
                Label(o.label, on)
            }
            Kind.RADIO -> Row(Modifier.weight(1f).heightIn(min = 48.dp)
                .selectable(o.selected, enabled = on, role = Role.RadioButton) { c.tapOption(o.id) }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(o.selected, null, enabled = on)
                Label(o.label, on)
            }
            Kind.SLIDER -> OptionSlider(o, on, c)
            // Joshua: sliders for the three "Additional Pokemon" counters only; other counters keep - and +.
            Kind.SPINNER -> if (o.id in SLIDER_COUNTERS) OptionSlider(o, on, c) else {
                OutlinedButton({ c.setOption(o.id, o.value - 1) }, Modifier.semantics { contentDescription = "Less, ${o.label}" }, enabled = on && o.value > o.min) { Text("-") }
                Text(o.value.toString(), Modifier.padding(horizontal = 16.dp))
                OutlinedButton({ c.setOption(o.id, o.value + 1) }, Modifier.semantics { contentDescription = "More, ${o.label}" }, enabled = on && o.value < o.max) { Text("+") }
                Spacer(Modifier.weight(1f))
            }
            Kind.CHOICE -> PickButton(o.choices.getOrElse(o.value) { "-" }, pick, Modifier.weight(1f), on, o.label, "▼")
        }
        if (o.tooltip.isNotBlank()) TextButton(showTip, Modifier.semantics { contentDescription = "About ${o.label}" }) { Text("?") }
    }
}

private val SLIDER_COUNTERS = setOf("tpBossTrainersSpinner", "tpImportantTrainersSpinner", "tpRegularTrainersSpinner")

@Composable
private fun RowScope.OptionSlider(o: Option, on: Boolean, c: Controller) {
    var dragging by remember(o.value) { mutableFloatStateOf(o.value.toFloat()) }
    Text(dragging.roundToInt().toString(), Modifier.width(40.dp))
    Slider(dragging, { dragging = it }, Modifier.weight(1f).semantics { contentDescription = o.label }, on,
        o.min.toFloat()..o.max.toFloat(), ((o.max - o.min) / o.step - 1).coerceAtLeast(0),
        onValueChangeFinished = { c.setOption(o.id, dragging.roundToInt()) })
}

/** A filled button that clearly reads as tappable. An outlined one is too faint, above all in dark mode. */
@Composable
internal fun PickButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
                        heading: String? = null, arrow: String = "›") =
    Button(onClick, modifier.heightIn(min = 56.dp), enabled, shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) {
        Column(Modifier.weight(1f)) {
            if (heading != null) Text(heading, style = MaterialTheme.typography.labelMedium)
            Text(text, style = MaterialTheme.typography.titleMedium)
        }
        Text(arrow, style = MaterialTheme.typography.titleMedium)
    }

@Composable
private fun Label(text: String, enabled: Boolean) = Text(text, Modifier.padding(start = 12.dp),
    color = LocalContentColor.current.copy(alpha = if (enabled) 1f else 0.38f))

@Composable
private fun ChoiceDialog(o: Option, close: () -> Unit, choose: (Int) -> Unit) {
    val list = rememberLazyListState((o.value - 2).coerceAtLeast(0))
    AlertDialog(close, title = { Text(o.label) }, confirmButton = { TextButton(close) { Text("Cancel") } }, text = {
        LazyColumn(state = list) {
            itemsIndexed(o.choices) { i, name ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { choose(i) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(i == o.value, null)
                    Label(name, true)
                }
            }
        }
    })
}

@Composable
private fun LimitDialog(limit: LimitUi, close: () -> Unit, ok: (Int) -> Unit) {
    var bits by rememberSaveable { mutableIntStateOf(limit.bits) }
    val any = bits and 127 != 0
    AlertDialog(close, title = { Text("Choose Pokemon to allow") },
        confirmButton = {
            TextButton({ ok(bits) }, enabled = OptionModel.limitAcceptable(bits, limit.needsEarly)) { Text("OK") }
        },
        dismissButton = { TextButton(close) { Text("Cancel") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (limit.needsEarly) Text("To prevent X/Y from softlocking, select at least one of generations 1, 2, 3 or 4.")
                for (g in 1..limit.generation) Tick("Generation $g", bits and (1 shl (g - 1)) != 0, true) {
                    bits = bits xor (1 shl (g - 1))
                    if (bits and 127 == 0) bits = 0
                }
                Tick("Allow Evolutionary Relatives", bits and 128 != 0, any) { bits = bits xor 128 }
                Warning("This does not work correctly with ROM hacks that change the available Pokemon or add new ones.")
            }
        })
}

@Composable
private fun Tick(label: String, on: Boolean, enabled: Boolean, toggle: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, enabled = enabled, role = Role.Checkbox) { toggle() },
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(on, null, enabled = enabled)
        Label(label, enabled)
    }

object OptionSearch {
    /** Options whose name, group or section contains the text. A slider or list comes with the option it belongs to. */
    fun find(sections: List<OptionModel.Section>, query: String): List<Pair<String, OptionModel.Group>> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return sections.flatMap { s ->
            s.groups.mapNotNull { g ->
                val wholeGroup = g.title.contains(q, true)
                var previousHit = false
                val hits = g.options.filter { o ->
                    val hit = wholeGroup || (if (o.indented) previousHit else o.label.contains(q, true))
                    if (!o.indented) previousHit = hit
                    hit
                }
                if (hits.isEmpty()) null
                else (if (s.title == g.title) g.title else "${s.title}: ${g.title}") to OptionModel.group(g.title, hits)
            }
        }
    }
}
