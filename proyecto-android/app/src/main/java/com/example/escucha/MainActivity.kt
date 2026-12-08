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
    val busy = vm.recording || vm.processing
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
        Text("Primera vez: se descargan los modelos (Whisper ${vm.settings.whisperKey} + voces). Puede ocupar cientos de MB. Despues todo funciona sin conexion.")
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Catalog.whisper.keys.forEach { k ->
                FilterChip(selected = vm.settings.whisperKey == k, onClick = { vm.settings.whisperKey = k; vm.settings.save(); vm.refreshReady() }, label = { Text(k) })
            }
        }
        Spacer(Modifier.height(16.dp))
        if (vm.progress > 0f && vm.progress < 1f) LinearProgressIndicator(progress = { vm.progress }, modifier = Modifier.fillMaxWidth())
        Text(vm.status, Modifier.padding(8.dp))
        Button(onClick = { vm.download() }) { Text("Descargar modelos") }
    }
}

@Composable
fun Main(vm: MainVM) {
    var tab by remember { mutableIntStateOf(0) }
    val items = listOf("Grabar" to Icons.Default.Mic, "Resultado" to Icons.Default.BarChart,
        "Grabaciones" to Icons.Default.History, "Ajustes" to Icons.Default.Settings)
    Scaffold(bottomBar = {
        NavigationBar {
            items.forEachIndexed { i, pair ->
                NavigationBarItem(selected = tab == i, onClick = { tab = i },
                    icon = { Icon(pair.second, pair.first) }, label = { Text(pair.first, maxLines = 1) })
            }
        }
    }) { p ->
        Box(Modifier.padding(p).fillMaxSize()) {
            when (tab) {
                0 -> Record(vm) { tab = 1 }
                1 -> Result(vm)
                2 -> Recordings(vm) { tab = 1 }
                else -> SettingsScreen(vm)
            }
        }
    }
}

@Composable
fun Record(vm: MainVM, goResult: () -> Unit) {
    val ctx = LocalContext.current
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) vm.startRec() }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(mmss(vm.elapsed), style = MaterialTheme.typography.displayMedium)
        Spacer(Modifier.height(16.dp))
        if (vm.recording) LinearProgressIndicator(progress = { vm.level.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        if (vm.processing) {
            LinearProgressIndicator(progress = { vm.progress }, modifier = Modifier.fillMaxWidth())
            Text(vm.status, Modifier.padding(8.dp))
        } else if (vm.status.isNotEmpty()) Text(vm.status, Modifier.padding(8.dp))
        Spacer(Modifier.height(24.dp))
        LargeFloatingActionButton(onClick = {
            if (vm.processing) return@LargeFloatingActionButton
            if (vm.recording) vm.stopRec()
            else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == 0) vm.startRec()
            else perm.launch(Manifest.permission.RECORD_AUDIO)
        }) { Icon(if (vm.recording) Icons.Default.Stop else Icons.Default.Mic, null) }
        Spacer(Modifier.height(16.dp))
        Text(if (vm.recording) "Grabando... pulsa para parar" else "Pulsa para grabar la conversacion")
        Spacer(Modifier.height(16.dp))
        if (!vm.processing && vm.utterances.isNotEmpty()) Button(onClick = goResult) { Text("Ver resultado") }
    }
}

@Composable
fun Result(vm: MainVM) {
    val ctx = LocalContext.current
    val stats = vm.stats()
    var editing by remember { mutableStateOf<SpeakerStat?>(null) }
    val pad = if (vm.settings.compact) 4.dp else 10.dp
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(pad)) {
        item { Text("Estadisticas", style = MaterialTheme.typography.titleLarge) }
        if (stats.isEmpty()) item { Text("Aun no hay resultado. Graba o abre una grabacion.") }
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
        if (vm.utterances.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Conversacion", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, vm.transcript()) }
                        ctx.startActivity(Intent.createChooser(i, "Compartir"))
                    }) { Text("Exportar") }
                }
            }
        }
        items(vm.utterances) { u ->
            val c = VOICE_COLORS[u.speaker % VOICE_COLORS.size]
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.width(4.dp).height(36.dp).clip(RoundedCornerShape(2.dp)).background(c))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text((vm.names[u.speaker] ?: "Voz ${u.speaker + 1}") + "  " + mmss(u.start), color = c, style = MaterialTheme.typography.labelLarge)
                    Text(u.text)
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
fun Recordings(vm: MainVM, goResult: () -> Unit) {
    LaunchedEffect(Unit) { vm.refreshRecordings() }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Grabaciones", style = MaterialTheme.typography.titleLarge) }
        item { Text("Puedes volver a procesar una grabacion con otros ajustes (modelo, numero de voces...).") }
        items(vm.recordings) { n ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(n.removeSuffix(".wav"), style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { if (vm.open(n)) goResult() else vm.process(n) }) { Text("Abrir") }
                        TextButton(onClick = { vm.process(n) }, enabled = !vm.processing) { Text("Reprocesar") }
                        TextButton(onClick = { vm.delete(n) }) { Text("Borrar") }
                    }
                }
            }
        }
        if (vm.processing) item { LinearProgressIndicator(progress = { vm.progress }, modifier = Modifier.fillMaxWidth()); Text(vm.status) }
    }
}

@Composable
fun SettingsScreen(vm: MainVM) {
    val s = vm.settings
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Calidad y voces", style = MaterialTheme.typography.titleLarge) }
        item { Text("Modelo Whisper (si falta, se pedira descargarlo)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Catalog.whisper.keys.forEach { k ->
                    FilterChip(selected = s.whisperKey == k, onClick = { s.whisperKey = k; s.save(); vm.refreshReady() }, label = { Text(k) }) } } }
        item { OutlinedTextField(value = s.language, onValueChange = { s.language = it; s.save() }, label = { Text("Idioma (es, en, fr... vacio = automatico)") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { Text("Hilos de CPU: ${s.threads}"); Slider(value = s.threads.toFloat(), onValueChange = { s.threads = it.toInt(); s.save() }, valueRange = 2f..8f, steps = 5) }
        item { Text(if (s.numSpeakers == 0) "Numero de voces: automatico" else "Numero de voces: ${s.numSpeakers}")
            Slider(value = s.numSpeakers.toFloat(), onValueChange = { s.numSpeakers = it.toInt(); s.save() }, valueRange = 0f..8f, steps = 7) }
        item { Text("Umbral de agrupacion (modo automatico): " + "%.2f".format(s.threshold) + "  (mayor = menos voces)")
            Slider(value = s.threshold, onValueChange = { s.threshold = it; s.save() }, valueRange = 0.3f..0.9f) }
        item { Text("Duracion minima de tramo: " + "%.1f".format(s.minSeg) + " s")
            Slider(value = s.minSeg, onValueChange = { s.minSeg = it; s.save() }, valueRange = 0.2f..2f) }
        item { Text("Unir pausas de la misma voz menores de: " + "%.1f".format(s.mergeGap) + " s")
            Slider(value = s.mergeGap, onValueChange = { s.mergeGap = it; s.save() }, valueRange = 0.2f..2.5f) }
        item { SwitchRow("Procesar al parar la grabacion", s.autoProcess) { s.autoProcess = it; s.save() } }
        item { SwitchRow("Pantalla encendida al grabar/procesar", s.keepScreenOn) { s.keepScreenOn = it; s.save() } }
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
        item { Text("Modelos de voces (URL)", style = MaterialTheme.typography.titleLarge) }
        item { OutlinedTextField(value = s.segUrl, onValueChange = { s.segUrl = it; s.save(); vm.refreshReady() }, label = { Text("Segmentacion (tar.bz2)") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(value = s.embUrl, onValueChange = { s.embUrl = it; s.save(); vm.refreshReady() }, label = { Text("Huella de voz (.onnx)") }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedButton(onClick = { vm.resetModels() }) { Text("Borrar modelos y volver a descargar") } }
    }
}

@Composable
fun SwitchRow(label: String, v: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f)); Switch(checked = v, onCheckedChange = onChange)
    }
}
