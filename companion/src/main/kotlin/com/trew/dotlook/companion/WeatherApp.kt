package com.trew.dotlook.companion

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.*
import com.trew.dotlook.design.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import com.trew.dotlook.core.R as Core

@Composable
fun WeatherApp(onBack: () -> Unit) {
    val context = LocalContext.current; val scope = rememberCoroutineScope(); val store = rememberSettings()
    val source = remember { context.data.weather() }
    val on by Feature.WEATHER.switch.asState()
    val place by WeatherSource.PLACE.asState(); val fahrenheit by WeatherSource.FAHRENHEIT.asState()
    val w by source.current.collectAsState(remember { source.now() })
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    fun load(maxAge: Int) { scope.launch { busy = true; error = source.refresh(maxAge); busy = false } }
    LaunchedEffect(on, place, fahrenheit) { if (on) load(if (w?.fahrenheit == fahrenheit) 20 else 0) }

    DotScreen(stringResource(Core.string.wi_weather), onBack, actions = {
        if (on) { DotIconButton("search", stringResource(Core.string.wi_search_city)) { searching = true }; Spacer(Modifier.width(8.dp)); DotIconButton("refresh", stringResource(Core.string.refresh)) { if (!busy) load(0) } }
    }) {
        if (!on) { item { DotText(stringResource(Core.string.wx_privacy), color = Dot.look.dim) }; item { FeatureRow(Feature.WEATHER) }; return@DotScreen }
        error?.let { item { DotText(it, color = Dot.look.accent) } }
        val now = w
        if (now == null) item { DotEmpty("cloud", stringResource(if (busy) Core.string.loading else Core.string.wx_no_place), stringResource(Core.string.wi_search_city)) { searching = true } }
        else {
            item { DotCard {
                DotText(now.place, style = Type.strong)
                Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    MatrixText("${now.temp}°", 92.dp); GlyphIcon(now.glyph, size = 96.dp, dots = true)
                }
                DotText(stringResource(Weather.label(now.code)), style = Type.title)
                Spacer(Modifier.height(6.dp))
                DotText(stringResource(Core.string.wx_details, now.feels, now.wind, now.humidity), color = Dot.look.dim)
                DotText(stringResource(Core.string.wx_updated, Instant.ofEpochMilli(now.fetched).atZone(ZoneId.systemDefault()).format(context.timeFormat())), style = Type.small, color = Dot.look.dim)
            } }
            item { DotCard {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(22.dp)) {
                    val start = LocalDateTime.now().minusHours(1)
                    now.hours.filter { it.time.isAfter(start) }.take(24).forEach { h ->
                        Column(Modifier.semantics(true) { }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DotText(h.time.format(context.timeFormat()), style = Type.small, color = Dot.look.dim)
                            GlyphIcon(Weather.glyph(h.code, h.time.hour in 7..20), size = 26.dp); DotText("${h.temp}°", style = Type.strong)
                        }
                    }
                }
            } }
            item { DotCard {
                val low = now.days.minOfOrNull { it.min } ?: 0; val high = now.days.maxOfOrNull { it.max } ?: 1
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { now.days.forEach { d ->
                    Row(Modifier.fillMaxWidth().semantics(true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DotText(d.date.format(day("EEE")).cap(), Modifier.width(44.dp), Type.strong)
                        GlyphIcon(Weather.glyph(d.code), size = 24.dp)
                        DotText("${d.rain} %", Modifier.width(44.dp), Type.small, Dot.look.dim)
                        DotText("${d.min}°", Modifier.width(34.dp), color = Dot.look.dim)
                        RangeDots(d.min, d.max, low, high, Modifier.weight(1f))
                        DotText("${d.max}°", Modifier.width(34.dp), Type.strong)
                    }
                } }
            } }
        }
        item { DotCard { DotText(stringResource(Core.string.wx_unit), style = Type.strong); Spacer(Modifier.height(10.dp)); DotSegmented(listOf(false to "°C", true to "°F"), fahrenheit) { store.put(WeatherSource.FAHRENHEIT, it) } } }
        item { DotText("Open-Meteo.com, CC BY 4.0", style = Type.small, color = Dot.look.dim) }
    }
    if (searching) CitySearch({ searching = false }) { p -> scope.launch { source.setPlace(p) }; searching = false }
}

/** Ten dots between the coldest and the warmest value of the week. */
@Composable
private fun RangeDots(min: Int, max: Int, low: Int, high: Int, modifier: Modifier) {
    val look = Dot.look; val span = (high - low).coerceAtLeast(1)
    androidx.compose.foundation.Canvas(modifier.height(8.dp)) {
        val gap = size.width / 10
        for (i in 0 until 10) { val t = low + span * (i + 0.5f) / 10; drawCircle(if (t >= min && t <= max) look.text else look.line, minOf(gap, size.height) / 2 * look.dot, androidx.compose.ui.geometry.Offset(gap * (i + 0.5f), size.height / 2)) }
    }
}

@Composable
private fun CitySearch(onDismiss: () -> Unit, onPick: (Place?) -> Unit) = DotDialog(onDismiss, stringResource(Core.string.wi_search_city)) {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Place>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    // Searching only when asked sends one request per city instead of one per letter.
    fun search() { if (query.isNotBlank()) scope.launch { runCatching { context.data.weather().search(query.trim()) }.onSuccess { found = it; failed = false }.onFailure { failed = true } } }
    DotField(query, { query = it }, stringResource(Core.string.wi_search_city), glyph = "search", keyboard = KeyboardOptions(imeAction = ImeAction.Search), actions = KeyboardActions(onSearch = { search() }))
    DotButton(stringResource(Core.string.search), Modifier.fillMaxWidth(), "search", enabled = query.isNotBlank()) { search() }
    if (failed) DotText(stringResource(Core.string.no_internet), color = Dot.look.accent)
    found?.let { list -> if (list.isEmpty()) DotText(stringResource(Core.string.nothing_found), color = Dot.look.dim); list.forEach { p -> NavRow(p.name) { onPick(p) } } }
    NavRow(stringResource(Core.string.wx_here), stringResource(Core.string.wx_here_sum), "pin") { if (Permission.LOCATION.granted(context)) onPick(null) else asking = true }
    if (asking) PermissionDialog(Permission.LOCATION) { asking = false; if (Permission.LOCATION.granted(context)) onPick(null) }
}
