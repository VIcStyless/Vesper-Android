package dev.vesper.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import net.kdt.pojavlaunch.CustomControlsActivity
import java.util.Calendar

/**
 * Vesper for Android's launcher: home with Play, instances, mods from Modrinth and settings.
 * Game launching, sign-in and engine settings are handed to the engine (see [Engine]).
 */
class VesperActivity : ComponentActivity() {
    private val refresh = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // If Android restored this screen after killing the app, the engine isn't set up yet:
        // go through the storage check, which initializes it and comes back here.
        if (net.kdt.pojavlaunch.prefs.LauncherPreferences.DEFAULT_PREF == null) {
            startActivity(Intent(this, net.kdt.pojavlaunch.TestStorageActivity::class.java))
            finish()
            return
        }
        enableEdgeToEdge()
        Experience.load(this)
        setContent { VesperTheme { VesperApp(refresh.intValue) } }
    }

    override fun onResume() {
        super.onResume()
        refresh.intValue++ // accounts or instances may have changed in the engine's screens
    }
}

@Composable
private fun VesperApp(refresh: Int) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var version by remember { mutableIntStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    val tick = refresh + version
    val snackbar = remember { SnackbarHostState() }
    val bump: () -> Unit = { version++ }
    ExperienceFrame(tab, { tab = it }, snackbar) {
        when (tab) {
            Tab.HOME -> when (Experience.current) {
                Experience.NEXUS -> HomeScreen(tick, onOpenInstances = { tab = Tab.INSTANCES }, onOpenMods = { tab = Tab.MODS }, changed = bump)
                Experience.COMMAND -> CommandHome(tick, bump, onOpenDevice = { tab = Tab.DEVICE })
                Experience.ATELIER -> AtelierHome(tick, bump)
                Experience.VOXEL -> VoxelHome(tick, bump, onCreate = { creating = true })
            }
            Tab.INSTANCES -> InstancesScreen(tick, snackbar, bump)
            Tab.MODS -> ModsScreen(tick, snackbar)
            Tab.DEVICE -> DeviceScreen(tick, snackbar)
            Tab.SETTINGS -> SettingsScreen(tick, snackbar, bump, onOpenDevice = { tab = Tab.DEVICE })
        }
    }
    if (creating) CreateInstanceDialog(snackbar, onDone = { creating = false; bump() }, onDismiss = { creating = false })
}

// ---------------------------------------------------------------------------------------- home

private data class News(val title: String, val version: String, val type: String, val image: String?, val text: String)

@Composable
private fun HomeScreen(tick: Int, onOpenInstances: () -> Unit, onOpenMods: () -> Unit, changed: () -> Unit) {
    val library = remember(tick) { runCatching { Engine.instances() }.getOrDefault(emptyList()) }
    val ctx = LocalContext.current
    val instance = remember(tick) { runCatching { Engine.current() }.getOrNull() }
    val accounts = remember(tick) { runCatching { Engine.accounts() }.getOrDefault(emptyList()) }
    val currentAccount = remember(tick) { Engine.currentAccount(ctx) }
    val account = accounts.firstOrNull { it.file == currentAccount } ?: accounts.firstOrNull()
    var news by remember { mutableStateOf<List<News>?>(null) }
    var newsError by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching {
            val e = Net.obj("https://launchercontent.mojang.com/v2/javaPatchNotes.json").getJSONArray("entries")
            (0 until minOf(8, e.length())).map { i ->
                val o = e.getJSONObject(i)
                News(o.optString("title"), o.optString("version"), o.optString("type"),
                    o.optJSONObject("image")?.optString("url")?.takeIf { it.isNotBlank() }?.let { "https://launchercontent.mojang.com$it" },
                    o.optString("shortText"))
            }
        }.onSuccess { news = it }.onFailure { newsError = true }
    }
    val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) { in 5..11 -> "Good morning"; in 12..18 -> "Good afternoon"; else -> "Good evening" }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("$greeting${account?.let { ", ${it.username}" } ?: ""}", style = MaterialTheme.typography.headlineMedium)
                    Text(if (account == null) "Sign in to start playing" else accountKind(account), color = VesperColors.muted)
                }
                if (account == null) Button(onClick = { Engine.open(ctx, Engine.ACTION_ADD_ACCOUNT) }) { Text("Sign in") }
            }
        }
        item {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(VesperColors.hero)
                    .border(1.dp, VesperColors.border, RoundedCornerShape(22.dp)).padding(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("READY TO PLAY", color = VesperColors.accent, style = MaterialTheme.typography.labelMedium)
                    if (instance == null) {
                        Text("No instance yet", style = MaterialTheme.typography.titleLarge)
                    } else {
                        Text(instance.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill(instance.minecraft)
                            Pill(instance.loader.label, VesperColors.secondary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        PlayButton(enabled = instance != null) {
                            if (account == null) Engine.open(ctx, Engine.ACTION_ADD_ACCOUNT) else Engine.open(ctx, Engine.ACTION_PLAY)
                        }
                        OutlinedButton(onClick = onOpenInstances) { Text("Change") }
                    }
                }
            }
        }
        if (library.size > 1) item {
            Text("Your library", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(library, key = { it.key }) { inst -> Cover(inst, inst.key == instance?.key) { Engine.select(inst.key); changed() } }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickCard("Mods", "Browse Modrinth", Icons.Default.Build, Modifier.weight(1f), onOpenMods)
                QuickCard("Controls", "Edit touch layout", Icons.Default.Edit, Modifier.weight(1f)) {
                    ctx.startActivity(Intent(ctx, CustomControlsActivity::class.java))
                }
            }
        }
        item { Text("Minecraft news", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp)) }
        when {
            news != null -> items(news!!) { n -> NewsCard(n) }
            newsError -> item { Text("News couldn't be loaded. Check your connection.", color = VesperColors.muted) }
            else -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        }
    }
}

private fun accountKind(a: Engine.Account) = when {
    a.demo -> "Demo account"
    a.microsoft -> "Microsoft account"
    else -> "Offline account"
}

@Composable
private fun PlayButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(52.dp).clip(RoundedCornerShape(16.dp))
            .background(if (enabled) VesperColors.play else androidx.compose.ui.graphics.SolidColor(VesperColors.surfaceHigh))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 30.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White)
            Spacer(Modifier.width(6.dp))
            Text("Play", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Pill(text: String, color: Color = VesperColors.primary) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = color,
        modifier = Modifier.clip(CircleShape).background(color.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun QuickCard(title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = modifier, colors = CardDefaults.cardColors(containerColor = VesperColors.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, tint = VesperColors.primary)
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(sub, color = VesperColors.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun NewsCard(n: News) {
    val ctx = LocalContext.current
    Card(
        onClick = { openUrl(ctx, "https://www.minecraft.net/en-us/article/minecraft-java-edition-${n.version.replace('.', '-')}") },
        colors = CardDefaults.cardColors(containerColor = VesperColors.surface),
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (n.image != null) AsyncImage(n.image, null, Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f)) {
                Text(n.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(n.type.replaceFirstChar { it.uppercase() } + " · " + n.version, color = VesperColors.faint, style = MaterialTheme.typography.labelSmall)
                Text(n.text, color = VesperColors.muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun openUrl(ctx: android.content.Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

// ----------------------------------------------------------------------------------- instances

@Composable
private fun InstancesScreen(tick: Int, snackbar: SnackbarHostState, changed: () -> Unit) {
    val list = remember(tick) { runCatching { Engine.instances() }.getOrDefault(emptyList()) }
    val current = remember(tick) { Engine.currentKey() }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Engine.Instance?>(null) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 18.dp, 18.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("Instances", style = MaterialTheme.typography.headlineMedium)
                Text("Each instance has its own version, mods and worlds.", color = VesperColors.muted)
            }
            items(list, key = { it.key }) { inst ->
                val selected = inst.key == current || (current.isEmpty() && inst == list.first())
                Card(
                    onClick = { Engine.select(inst.key); changed() },
                    colors = CardDefaults.cardColors(containerColor = if (selected) VesperColors.surfaceHigh else VesperColors.surface),
                    modifier = if (selected) Modifier.border(2.dp, VesperColors.primary, RoundedCornerShape(12.dp)) else Modifier,
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(inst.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Pill(inst.minecraft); Pill(inst.loader.label, VesperColors.secondary) }
                        }
                        if (selected) Icon(Icons.Default.CheckCircle, "Selected", tint = VesperColors.primary)
                        IconButton(onClick = { editing = inst }) { Icon(Icons.Default.MoreVert, "Options") }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { creating = true }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("New instance") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp), containerColor = VesperColors.primary, contentColor = Color.White,
        )
    }
    if (creating) CreateInstanceDialog(snackbar, onDone = { creating = false; changed() }, onDismiss = { creating = false })
    editing?.let { inst -> EditInstanceDialog(inst, snackbar, onDone = { editing = null; changed() }) }
}

@Composable
private fun CreateInstanceDialog(snackbar: SnackbarHostState, onDone: () -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var loader by remember { mutableStateOf(Engine.Loader.FABRIC) }
    var snapshots by remember { mutableStateOf(false) }
    var versions by remember { mutableStateOf<List<Versions.Version>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching { Versions.list() }.onSuccess { versions = it; picked = it.firstOrNull { v -> v.type == "release" }?.id }.onFailure { error = it.message }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("New instance") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Name") }, placeholder = { Text("${loader.label} ${picked ?: ""}") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Engine.Loader.VANILLA, Engine.Loader.FABRIC, Engine.Loader.QUILT).forEach { l ->
                        FilterChip(selected = loader == l, onClick = { loader = l }, label = { Text(l.label) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Show snapshots", Modifier.weight(1f), color = VesperColors.muted)
                    Switch(snapshots, { snapshots = it })
                }
                when {
                    error != null -> Text("Couldn't load versions: $error", color = VesperColors.danger)
                    versions == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    else -> LazyColumn(Modifier.heightIn(max = 240.dp).fillMaxWidth()) {
                        items(versions!!.filter { it.type == "release" || (snapshots && it.type == "snapshot") }, key = { it.id }) { v ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { picked = v.id }
                                    .background(if (picked == v.id) VesperColors.primary.copy(alpha = 0.18f) else Color.Transparent).padding(10.dp),
                            ) {
                                Text(v.id, Modifier.weight(1f))
                                if (v.type == "snapshot") Text("snapshot", color = VesperColors.faint, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                Text("Forge and NeoForge: use Settings → Engine settings → Install a mod loader.", color = VesperColors.faint, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(enabled = picked != null && !busy, onClick = {
                val mc = picked ?: return@Button
                busy = true
                scope.launch {
                    runCatching {
                        val versionId = Versions.installLoader(loader, mc)
                        Engine.create(name.ifBlank { "${loader.label} $mc" }, versionId)
                    }.onSuccess {
                        snackbar.showSnackbar("Instance created. Files download when you first press Play.")
                        onDone()
                    }.onFailure { error = it.message; busy = false }
                }
            }) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Create") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun EditInstanceDialog(inst: Engine.Instance, snackbar: SnackbarHostState, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(inst.name) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleteFiles by remember { mutableStateOf(false) }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${inst.name}?") },
            text = {
                Column {
                    Text("The instance is removed from Vesper.", color = VesperColors.muted)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(deleteFiles, { deleteFiles = it })
                        Text("Also delete its worlds, mods and settings")
                    }
                }
            },
            confirmButton = {
                Button(colors = ButtonDefaults.buttonColors(containerColor = VesperColors.danger), onClick = {
                    Engine.delete(inst.key, deleteFiles)
                    scope.launch { snackbar.showSnackbar("${inst.name} deleted") }
                    onDone()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Instance options") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("Name") }, singleLine = true)
                Text("${inst.loader.label} · Minecraft ${inst.minecraft}", color = VesperColors.muted)
                Text(inst.gameDir.absolutePath, color = VesperColors.faint, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { confirmDelete = true }, colors = ButtonDefaults.textButtonColors(contentColor = VesperColors.danger)) {
                    Icon(Icons.Default.Delete, null); Spacer(Modifier.width(6.dp)); Text("Delete instance")
                }
            }
        },
        confirmButton = { Button(onClick = { if (name.isNotBlank() && name != inst.name) Engine.rename(inst.key, name.trim()); onDone() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDone) { Text("Close") } },
    )
}

// ---------------------------------------------------------------------------------------- mods

@Composable
private fun ModsScreen(tick: Int, snackbar: SnackbarHostState) {
    val instance = remember(tick) { runCatching { Engine.current() }.getOrNull() }
    var browse by rememberSaveable { mutableStateOf(true) }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(18.dp))
        Text("Mods", style = MaterialTheme.typography.headlineMedium)
        if (instance == null) { Text("Create an instance first.", color = VesperColors.muted); return }
        Text("For ${instance.name} · ${instance.loader.label} ${instance.minecraft}", color = VesperColors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (instance.loader == Engine.Loader.VANILLA) {
            Spacer(Modifier.height(16.dp))
            Card(colors = CardDefaults.cardColors(containerColor = VesperColors.surface)) {
                Text("This instance is Vanilla, so it can't load mods. Create a Fabric or Quilt instance in Instances to add mods.", Modifier.padding(16.dp), color = VesperColors.muted)
            }
            return
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(browse, { browse = true }, { Text("Browse Modrinth") })
            FilterChip(!browse, { browse = false }, { Text("Installed") })
        }
        Spacer(Modifier.height(10.dp))
        if (browse) BrowseMods(instance, snackbar) else InstalledMods(instance, snackbar)
    }
}

@Composable
private fun BrowseMods(instance: Engine.Instance, snackbar: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Modrinth.Project>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var installing by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    LaunchedEffect(query, instance.key) {
        kotlinx.coroutines.delay(350) // wait for typing to pause
        error = null
        runCatching { Modrinth.search(query, instance, if (query.isBlank()) "downloads" else "relevance") }
            .onSuccess { results = it }.onFailure { error = it.message }
    }
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), leadingIcon = { Icon(Icons.Default.Search, null) },
        placeholder = { Text("Search mods for ${instance.minecraft}") }, singleLine = true)
    if (installing != null) {
        Spacer(Modifier.height(8.dp)); Text(status, color = VesperColors.muted, style = MaterialTheme.typography.bodySmall)
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    Spacer(Modifier.height(8.dp))
    when {
        error != null -> Text("Search failed: $error", color = VesperColors.danger)
        results == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        results!!.isEmpty() -> Text("No mods found for ${instance.loader.label} ${instance.minecraft}.", color = VesperColors.muted)
        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
            items(results!!, key = { it.id }) { p ->
                val ctx = LocalContext.current
                Card(onClick = { openUrl(ctx, Modrinth.projectUrl(p)) }, colors = CardDefaults.cardColors(containerColor = VesperColors.surface)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AsyncImage(p.iconUrl, null, Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(VesperColors.surfaceHigh))
                        Column(Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(p.description, color = VesperColors.muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("by ${p.author} · ${compact(p.downloads)} downloads", color = VesperColors.faint, style = MaterialTheme.typography.labelSmall)
                        }
                        FilledTonalButton(enabled = installing == null, onClick = {
                            installing = p.id
                            scope.launch {
                                runCatching { Modrinth.install(p.id, instance) { status = it } }
                                    .onSuccess { added ->
                                        snackbar.showSnackbar(if (added.isEmpty()) "${p.title} is already installed" else "Installed ${added.size} file(s): ${added.joinToString()}")
                                    }
                                    .onFailure { snackbar.showSnackbar("Couldn't install ${p.title}: ${it.message}") }
                                installing = null
                            }
                        }) { Text(if (installing == p.id) "…" else "Install") }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledMods(instance: Engine.Instance, snackbar: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    var mods by remember { mutableStateOf<List<Modrinth.InstalledMod>?>(null) }
    var removing by remember { mutableStateOf<Modrinth.InstalledMod?>(null) }
    LaunchedEffect(instance.key, reload) { mods = Modrinth.installed(instance) }
    when {
        mods == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        mods!!.isEmpty() -> Text("No mods yet. Find some in Browse Modrinth.", color = VesperColors.muted)
        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
            item { Text("${mods!!.count { it.enabled }} of ${mods!!.size} enabled", color = VesperColors.faint, style = MaterialTheme.typography.labelMedium) }
            items(mods!!, key = { it.file.name }) { m ->
                Card(colors = CardDefaults.cardColors(containerColor = VesperColors.surface)) {
                    Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(m.displayName, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                            color = if (m.enabled) VesperColors.text else VesperColors.faint)
                        Switch(m.enabled, { on ->
                            if (!Modrinth.setEnabled(m, on)) scope.launch { snackbar.showSnackbar("Couldn't change ${m.displayName}") }
                            reload++
                        })
                        IconButton(onClick = { removing = m }) { Icon(Icons.Default.Delete, "Remove", tint = VesperColors.muted) }
                    }
                }
            }
        }
    }
    removing?.let { m ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${m.displayName}?") },
            text = { Text("The file is deleted from this instance's mods folder.", color = VesperColors.muted) },
            confirmButton = {
                Button(colors = ButtonDefaults.buttonColors(containerColor = VesperColors.danger), onClick = {
                    m.file.delete(); removing = null; reload++
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

private fun compact(n: Long): String = when {
    n >= 1_000_000 -> "%.1fM".format(n / 1_000_000.0)
    n >= 1_000 -> "%.1fk".format(n / 1_000.0)
    else -> n.toString()
}

// ------------------------------------------------------------------------------------ settings

@Composable
private fun SettingsScreen(tick: Int, snackbar: SnackbarHostState, changed: () -> Unit, onOpenDevice: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val accounts = remember(tick) { runCatching { Engine.accounts() }.getOrDefault(emptyList()) }
    val current = remember(tick) { Engine.currentAccount(ctx) }
    val total = remember { Engine.totalRamMb(ctx) }
    val maxRam = remember(total) { (total * 0.75).toInt().coerceIn(1024, 16384) }
    var ram by remember { mutableFloatStateOf(Engine.ramMb().toFloat().coerceIn(512f, maxRam.toFloat())) }
    var removing by remember { mutableStateOf<Engine.Account?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Settings", style = MaterialTheme.typography.headlineMedium) }

        item { Section("Experience") }
        item { ExperiencePicker() }

        item { Section("Accounts") }
        if (accounts.isEmpty()) item { Text("No accounts yet.", color = VesperColors.muted) }
        items(accounts, key = { it.file }) { a ->
            Card(onClick = { Engine.selectAccount(ctx, a.file); changed() }, colors = CardDefaults.cardColors(containerColor = VesperColors.surface)) {
                Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = a.file == current, onClick = { Engine.selectAccount(ctx, a.file); changed() })
                    Column(Modifier.weight(1f)) {
                        Text(a.username, style = MaterialTheme.typography.titleSmall)
                        Text(accountKind(a), color = VesperColors.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { removing = a }) { Icon(Icons.Default.Delete, "Remove", tint = VesperColors.muted) }
                }
            }
        }
        item {
            OutlinedButton(onClick = { Engine.open(ctx, Engine.ACTION_ADD_ACCOUNT) }) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Add account") }
            Text("Microsoft accounts that own Java Edition play everything; accounts without the game play the demo. Offline accounts unlock after a Microsoft account with the game signs in.",
                color = VesperColors.faint, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
        }

        item { Section("Memory") }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = VesperColors.surface)) {
                Column(Modifier.padding(16.dp)) {
                    Text("${ram.toInt()} MB for Minecraft", style = MaterialTheme.typography.titleSmall)
                    Slider(ram, { ram = (it / 256).toInt() * 256f }, valueRange = 512f..maxRam.toFloat(), onValueChangeFinished = { Engine.setRamMb(ram.toInt()) })
                    Text(ramAdvice(ram.toInt(), total), color = VesperColors.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item { Section("Game") }
        item { SettingLink("Device Lab", "Hardware, live memory, battery and thermal status, with recommendations") { onOpenDevice() } }
        item { SettingLink("Touch controls", "Edit, import and choose control layouts") { ctx.startActivity(Intent(ctx, CustomControlsActivity::class.java)) } }
        item { SettingLink("Engine settings", "Renderer, video, Java runtimes, controls and mod-loader installers") { Engine.open(ctx, Engine.ACTION_SETTINGS) } }

        item { Section("About") }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = VesperColors.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Vesper for Android", style = MaterialTheme.typography.titleMedium)
                    Text("Made by VicStyles. The game engine is Amethyst by AngelAuraMC, descended from PojavLauncher and Boardwalk — thank you to their developers.",
                        color = VesperColors.muted, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { openUrl(ctx, "https://vicstyless.github.io/Vesper/") }) { Text("Website") }
                        TextButton(onClick = { openUrl(ctx, "https://github.com/VIcStyless/Vesper-Android") }) { Text("Source") }
                        TextButton(onClick = { openUrl(ctx, "https://github.com/AngelAuraMC/Amethyst-Android") }) { Text("Amethyst") }
                    }
                    Text("Minecraft is a trademark of Mojang Studios. Not affiliated with Mojang or Microsoft.", color = VesperColors.faint, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    removing?.let { a ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${a.username}?") },
            text = { Text("You can sign in again at any time.", color = VesperColors.muted) },
            confirmButton = {
                Button(colors = ButtonDefaults.buttonColors(containerColor = VesperColors.danger), onClick = {
                    Engine.removeAccount(ctx, a.file); removing = null; changed()
                    scope.launch { snackbar.showSnackbar("${a.username} removed") }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

private fun ramAdvice(mb: Int, total: Int) = when {
    mb > total * 0.7 -> "That's most of this device's $total MB; Android may close the game. Lower it if Minecraft crashes."
    mb < 1024 -> "Fine for old versions without mods. Modern versions need at least 1.5–2 GB."
    mb < 2048 -> "Enough for modern vanilla Minecraft. Mod packs usually want more."
    else -> "Good for modern versions and mods. This device has $total MB."
}

@Composable
private fun Section(title: String) =
    Text(title.uppercase(), color = VesperColors.faint, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 10.dp))

@Composable
private fun SettingLink(title: String, sub: String, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = VesperColors.surface)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(sub, color = VesperColors.muted, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Default.KeyboardArrowRight, null, tint = VesperColors.faint)
        }
    }
}
