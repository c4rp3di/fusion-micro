package com.example.escucha

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

val ACCENTS = listOf(Color(0xFF3D6DF2), Color(0xFF12A594), Color(0xFFE5484D), Color(0xFFF76B15), Color(0xFF8E4EC6), Color(0xFF30A46C))
val VOICE_COLORS = listOf(Color(0xFF3D6DF2), Color(0xFFE5484D), Color(0xFF30A46C), Color(0xFFF76B15), Color(0xFF8E4EC6), Color(0xFF12A594), Color(0xFFAB6400), Color(0xFF6E56CF))

class MainActivity : ComponentActivity() {
    private val vm: MainVM by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App(vm) }
    }
    fun keepOn(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

@Composable
fun App(vm: MainVM) {
    val s = vm.settings
    val dark = when (s.theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val acc = ACCENTS[s.accent.coerceIn(0, ACCENTS.lastIndex)]
    val scheme = if (dark) darkColorScheme(primary = acc) else lightColorScheme(primary = acc)
    val ctx = LocalContext.current
    val busy = vm.listening || vm.refining
    LaunchedEffect(busy, s.keepScreenOn) { (ctx as? MainActivity)?.keepOn(busy && s.keepScreenOn) }
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, s.fontScale)) {
        MaterialTheme(colorScheme = scheme) {
            Surface(Modifier.fillMaxSize()) { if (!vm.ready) Setup(vm) else Main(vm) }
        }
    }
}

@Composable
fun Setup(vm: MainVM) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.GraphicEq, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Escucha Inteligente", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Primera vez: modelo en vivo (~150 MB), huella de voz y separador de voces. Despues todo es local.")
        Spacer(Modifier.height(16.dp))
        if (vm.progress > 0f && vm.progress < 1f) LinearProgressIndicator(progress = { vm.progress }, modifier = Modifier.fillMaxWidth())
        Text(vm.status, Modifier.padding(8.dp))
        Button(onClick = { vm.download() }) { Text("Descargar modelos") }
    }
}

@Composable
fun Main(vm: MainVM) {
    var tab by remember { mutableIntStateOf(0) }
    val items = listOf("En vivo" to Icons.Default.Mic, "Estadisticas" to Icons.Default.BarChart,
        "Historial" to Icons.Default.History, "Ajustes" to Icons.Default.Settings)
    Scaffold(bottomBar = {
        NavigationBar {
            items.forEachIndexed { i, pair ->
                NavigationBarItem(selected = tab == i, onClick = { tab = i },
                    icon = { Icon(pair.second, pair.first) }, label = { Text(pair.first, maxLines = 1) })
            }
        }
    }) { p ->
        Box(Modifier.padding(p).fillMaxSize()) {
            when (tab) { 0 -> Listen(vm); 1 -> Stats(vm); 2 -> HistoryScreen(vm); else -> SettingsScreen(vm) }
        }
    }
}

@Composable
fun Listen(vm: MainVM) {
    val ctx = LocalContext.current
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) vm.start() }
    val state = rememberLazyListState()
    LaunchedEffect(vm.utterances.size) { if (vm.utterances.isNotEmpty()) state.animateScrollToItem(vm.utterances.size - 1) }
    val pad = if (vm.settings.compact) 4.dp else 8.dp
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(mmss(vm.elapsed), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (vm.listening) {
                Box(Modifier.width(10.dp).height(10.dp).clip(RoundedCornerShape(50)).background(Color(0xFFE5484D)))
                Spacer(Modifier.width(6.dp)); Text("EN VIVO")
            }
        }
        if (vm.refining) {
            LinearProgressIndicator(progress = { vm.progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            Text("Separando voces en segundo plano...", style = MaterialTheme.typography.labelMedium)
        } else if (vm.status.isNotEmpty()) {
            Text(vm.status, style = MaterialTheme.typography.labelMedium)
        }
        LazyColumn(Modifier.weight(1f).padding(vertical = 8.dp), state = state, verticalArrangement = Arrangement.spacedBy(pad)) {
            items(vm.utterances) { u ->
                val c = VOICE_COLORS[u.speaker % VOICE_COLORS.size]
                Row(Modifier.fillMaxWidth()) {
                    Box(Modifier.width(4.dp).height(34.dp).clip(RoundedCornerShape(2.dp)).background(c))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text((vm.names[u.speaker] ?: "Voz ${u.speaker + 1}") + "  " + mmss(u.start), color = c, style = MaterialTheme.typography.labelLarge)
                        Text(u.text)
                    }
                }
            }
            if (vm.partial.isNotBlank()) item { Text(vm.partial, color = MaterialTheme.colorScheme.outline) }
        }
        if (vm.listening) LinearProgressIndicator(progress = { vm.level.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { vm.clear() }, enabled = !vm.listening && !vm.refining) { Text("Limpiar") }
            LargeFloatingActionButton(onClick = {
                if (vm.listening) vm.stop()
                else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == 0) vm.start()
                else perm.launch(Manifest.permission.RECORD_AUDIO)
            }, containerColor = if (vm.listening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) {
                Icon(if (vm.listening) Icons.Default.Stop else Icons.Default.Mic, null)
            }
            OutlinedButton(onClick = {
                val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, vm.transcript()) }
                ctx.startActivity(Intent.createChooser(i, "Compartir"))
            }) { Text("Exportar") }
        }
    }
}

@Composable
fun Stats(vm: MainVM) {
    val stats = vm.stats()
    var editing by remember { mutableStateOf<SpeakerStat?>(null) }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Estadisticas de la sesion", style = MaterialTheme.typography.titleLarge) }
        if (stats.isEmpty()) item { Text("Aun no hay datos. Pulsa el microfono para empezar.") }
        else {
            item { Text("${stats.size} voces - ${vm.utterances.size} intervenciones - ${stats.sumOf { it.words }} palabras") }
            items(stats) { s ->
                val c = VOICE_COLORS[s.id % VOICE_COLORS.size]
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s.name, color = c, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { editing = s }) { Icon(Icons.Default.Edit, "Renombrar") }
                        }
                        LinearProgressIndicator(progress = { s.share.toFloat() }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), color = c)
                        Text("%.0f".format(s.share * 100) + "% del tiempo hablado (" + "%.0f".format(s.seconds) + " s)")
                        Text("${s.words} palabras - ${s.turns} turnos - " + "%.0f".format(s.wpm) + " palabras/min")
                    }
                }
            }
        }
    }
    editing?.let { e ->
        var t by remember { mutableStateOf(e.name) }
        AlertDialog(onDismissRequest = { editing = null },
            title = { Text("Nombre de la voz") },
            text = { OutlinedTextField(value = t, onValueChange = { t = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.rename(e.id, t); editing = null }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancelar") } })
    }
}

@Composable
fun HistoryScreen(vm: MainVM) {
    var open by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { vm.refreshHistory() }
    val cur = open
    if (cur != null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row {
                TextButton(onClick = { open = null }) { Text("Volver") }
                TextButton(onClick = { vm.deleteSession(cur); open = null }) { Text("Borrar") }
            }
            LazyColumn { items(vm.utterances) { u ->
                val c = VOICE_COLORS[u.speaker % VOICE_COLORS.size]
                ListItem(headlineContent = { Text((vm.names[u.speaker] ?: "Voz ${u.speaker + 1}") + "  " + mmss(u.start), color = c) },
                    supportingContent = { Text(u.text) })
            } }
        }
    } else LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Sesiones guardadas", style = MaterialTheme.typography.titleLarge) }
        item { Button(onClick = { vm.saveSession() }, enabled = vm.utterances.isNotEmpty()) { Text("Guardar sesion actual") } }
        items(vm.history) { n -> Card(onClick = { vm.open(n); open = n }, modifier = Modifier.fillMaxWidth()) { Text(n.removeSuffix(".json"), Modifier.padding(16.dp)) } }
    }
}

@Composable
fun SettingsScreen(vm: MainVM) {
    val s = vm.settings
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("En vivo (texto al instante)", style = MaterialTheme.typography.titleLarge) }
        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Catalog.live.keys.forEach { k ->
                FilterChip(selected = s.modelKey == k, onClick = {
                    s.modelKey = k; s.modelUrl = Catalog.live[k]!!; s.save(); vm.refreshReady()
                }, label = { Text(k) }) } } }
        item { OutlinedTextField(value = s.modelUrl, onValueChange = { s.modelUrl = it; s.save(); vm.refreshReady() },
            label = { Text("URL del modelo en vivo (.tar.bz2)") }, modifier = Modifier.fillMaxWidth()) }
        item { Text("Hilos de CPU: ${s.threads}"); Slider(value = s.threads.toFloat(), onValueChange = { s.threads = it.toInt(); s.save() }, valueRange = 1f..6f, steps = 5) }
        item { Text("Pausa para cerrar frase: " + "%.1f".format(s.rule2) + " s")
            Slider(value = s.rule2, onValueChange = { s.rule2 = it; s.save() }, valueRange = 0.5f..2.5f) }
        item { Text("Segundo plano (voces)", style = MaterialTheme.typography.titleLarge) }
        item { SwitchRow("Separar voces al parar la grabacion", s.backgroundDiarization) { s.backgroundDiarization = it; s.save(); vm.refreshReady() } }
        item { Text(if (s.numSpeakers == 0) "Numero de voces: automatico" else "Numero de voces: ${s.numSpeakers}")
            Slider(value = s.numSpeakers.toFloat(), onValueChange = { s.numSpeakers = it.toInt(); s.save() }, valueRange = 0f..8f, steps = 7) }
        item { Text("Umbral de agrupacion: " + "%.2f".format(s.threshold) + " (mayor = menos voces)")
            Slider(value = s.threshold, onValueChange = { s.threshold = it; s.save() }, valueRange = 0.3f..0.9f) }
        item { Text("Apariencia", style = MaterialTheme.typography.titleLarge) }
        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("system" to "Sistema", "light" to "Claro", "dark" to "Oscuro").forEach { p ->
                FilterChip(selected = s.theme == p.first, onClick = { s.theme = p.first; s.save() }, label = { Text(p.second) }) } } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            ACCENTS.forEachIndexed { i, c ->
                Button(onClick = { s.accent = i; s.save() }, colors = ButtonDefaults.buttonColors(containerColor = c),
                    modifier = Modifier.size(if (s.accent == i) 44.dp else 34.dp), contentPadding = PaddingValues(0.dp)) {}
            } } }
        item { Text("Tamano de texto: " + "%.2f".format(s.fontScale) + "x"); Slider(value = s.fontScale, onValueChange = { s.fontScale = it; s.save() }, valueRange = 0.8f..1.6f) }
        item { SwitchRow("Vista compacta", s.compact) { s.compact = it; s.save() } }
        item { SwitchRow("Texto parcial en directo", s.showPartial) { s.showPartial = it; s.save() } }
        item { SwitchRow("Guardar sesion al parar", s.autoSave) { s.autoSave = it; s.save() } }
        item { OutlinedButton(onClick = { vm.resetModels() }) { Text("Borrar modelos y volver a descargar") } }
    }
}

@Composable
fun SwitchRow(label: String, v: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f)); Switch(checked = v, onCheckedChange = onChange)
    }
}
