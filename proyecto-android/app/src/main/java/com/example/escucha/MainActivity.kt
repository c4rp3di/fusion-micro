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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.*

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
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(vm.listening, s.keepScreenOn) { (ctx as? MainActivity)?.keepOn(vm.listening && s.keepScreenOn) }
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, s.fontScale)) {
        MaterialTheme(colorScheme = scheme) {
            Surface(Modifier.fillMaxSize()) {
                if (!vm.ready) Setup(vm) else Main(vm)
            }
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
        Text("Primera vez: se descargan los modelos (~50 MB). Despues todo funciona sin conexion.")
        Spacer(Modifier.height(24.dp))
        if (vm.progress > 0f && vm.progress < 1f) LinearProgressIndicator(progress = { vm.progress }, Modifier.fillMaxWidth())
        Text(vm.status, Modifier.padding(8.dp))
        Button(onClick = { vm.download() }) { Text("Descargar modelos") }
    }
}

@Composable
fun Main(vm: MainVM) {
    var tab by remember { mutableIntStateOf(0) }
    Scaffold(bottomBar = {
        NavigationBar {
            listOf("Escuchar" to Icons.Default.Mic, "Estadisticas" to Icons.Default.BarChart,
                "Historial" to Icons.Default.History, "Ajustes" to Icons.Default.Settings).forEachIndexed { i, (t, ic) ->
                NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(ic, t) }, label = { Text(t, maxLines = 1) })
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
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) vm.start() }
    val state = rememberLazyListState()
    LaunchedEffect(vm.utterances.size) { if (vm.utterances.isNotEmpty()) state.animateScrollToItem(vm.utterances.size - 1) }
    val f = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val pad = if (vm.settings.compact) 4.dp else 10.dp
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        LazyColumn(Modifier.weight(1f), state = state, verticalArrangement = Arrangement.spacedBy(pad)) {
            items(vm.utterances) { u ->
                val c = VOICE_COLORS[u.speaker % VOICE_COLORS.size]
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).padding(pad)) {
                    Box(Modifier.width(4.dp).height(36.dp).clip(RoundedCornerShape(2.dp)).background(c))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text((vm.names[u.speaker] ?: "Voz ${u.speaker + 1}") +
                            if (vm.settings.showTimestamps) "  ${f.format(Date(u.wallMs))}" else "",
                            color = c, style = MaterialTheme.typography.labelLarge)
                        Text(u.text)
                    }
                }
            }
            if (vm.partial.isNotBlank()) item { Text(vm.partial, color = MaterialTheme.colorScheme.outline) }
        }
        if (vm.listening) LinearProgressIndicator(progress = { vm.level.coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(vertical = 8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { vm.clear() }, enabled = !vm.listening) { Text("Limpiar") }
            LargeFloatingActionButton(onClick = {
                if (vm.listening) vm.stop()
                else if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == 0) vm.start()
                else perm.launch(Manifest.permission.RECORD_AUDIO)
            }) { Icon(if (vm.listening) Icons.Default.Stop else Icons.Default.Mic, null) }
            OutlinedButton(onClick = {
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"; putExtra(Intent.EXTRA_TEXT, vm.transcript()) }, "Compartir"))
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
        if (stats.isEmpty()) item { Text("Aun no hay datos. Empieza a escuchar.") }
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
                        LinearProgressIndicator(progress = { s.share.toFloat() }, Modifier.fillMaxWidth().padding(vertical = 8.dp), color = c)
                        Text("${"%.0f".format(s.share * 100)}% del tiempo hablado (${"%.0f".format(s.seconds)} s)")
                        Text("${s.words} palabras - ${s.turns} turnos - ${"%.0f".format(s.wpm)} palabras/min")
                    }
                }
            }
        }
    }
    editing?.let { e ->
        var t by remember { mutableStateOf(e.name) }
        AlertDialog(onDismissRequest = { editing = null },
            title = { Text("Nombre de la voz") },
            text = { OutlinedTextField(t, { t = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.names[e.id] = t; editing = null }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancelar") } })
    }
}

@Composable
fun HistoryScreen(vm: MainVM) {
    var open by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { vm.refreshHistory() }
    if (open != null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row { TextButton(onClick = { open = null }) { Text("Volver") }
                TextButton(onClick = { vm.deleteSession(open!!); open = null }) { Text("Borrar") } }
            LazyColumn { item { Text(vm.readSession(open!!)) } }
        }
    } else LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Sesiones guardadas", style = MaterialTheme.typography.titleLarge) }
        item { Button(onClick = { vm.saveSession() }, enabled = vm.utterances.isNotEmpty()) { Text("Guardar sesion actual") } }
        items(vm.history) { n -> Card(Modifier.fillMaxWidth(), onClick = { open = n }) { Text(n.removeSuffix(".txt"), Modifier.padding(16.dp)) } }
    }
}

@Composable
fun SettingsScreen(vm: MainVM) {
    val s = vm.settings
    fun <T> upd(block: () -> T) { block(); s.save() }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Apariencia", style = MaterialTheme.typography.titleLarge) }
        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("system" to "Sistema", "light" to "Claro", "dark" to "Oscuro").forEach { (k, l) ->
                FilterChip(selected = s.theme == k, onClick = { upd { s.theme = k } }, label = { Text(l) }) } } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ACCENTS.forEachIndexed { i, c -> Button(onClick = { upd { s.accent = i } }, colors = ButtonDefaults.buttonColors(containerColor = c),
                modifier = Modifier.size(if (s.accent == i) 44.dp else 34.dp), contentPadding = PaddingValues(0.dp)) {} } } }
        item { Text("Tamano de texto: ${"%.2f".format(s.fontScale)}x"); Slider(s.fontScale, { upd { s.fontScale = it } }, valueRange = 0.8f..1.6f) }
        item { SwitchRow("Vista compacta", s.compact) { upd { s.compact = it } } }
        item { SwitchRow("Mostrar hora", s.showTimestamps) { upd { s.showTimestamps = it } } }
        item { SwitchRow("Texto parcial en directo", s.showPartial) { upd { s.showPartial = it } } }
        item { Text("Reconocimiento de voces", style = MaterialTheme.typography.titleLarge) }
        item { Text("Sensibilidad: ${"%.2f".format(s.threshold)} (menor = detecta mas voces distintas)")
            Slider(s.threshold, { upd { s.threshold = it } }, valueRange = 0.2f..0.8f) }
        item { Text("Maximo de voces: ${s.maxSpeakers}")
            Slider(s.maxSpeakers.toFloat(), { upd { s.maxSpeakers = it.toInt() } }, valueRange = 1f..8f, steps = 6) }
        item { Text("Palabras minimas para identificar voz: ${s.minWords}")
            Slider(s.minWords.toFloat(), { upd { s.minWords = it.toInt() } }, valueRange = 1f..10f, steps = 8) }
        item { Text("General", style = MaterialTheme.typography.titleLarge) }
        item { SwitchRow("Mantener pantalla encendida", s.keepScreenOn) { upd { s.keepScreenOn = it } } }
        item { SwitchRow("Guardar sesion al parar", s.autoSave) { upd { s.autoSave = it } } }
        item { Text("Modelos (se descargan una vez)", style = MaterialTheme.typography.titleLarge) }
        item { OutlinedTextField(s.modelUrl, { upd { s.modelUrl = it } }, label = { Text("URL modelo de voz (zip Vosk)") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(s.spkUrl, { upd { s.spkUrl = it } }, label = { Text("URL modelo de hablantes") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedButton(onClick = { vm.resetModels() }) { Text("Borrar modelos y volver a descargar") } }
    }
}

@Composable
fun SwitchRow(label: String, v: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f)); Switch(v, onChange)
    }
}
