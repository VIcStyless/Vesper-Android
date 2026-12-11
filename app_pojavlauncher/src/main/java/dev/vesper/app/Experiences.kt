package dev.vesper.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** The app's destinations; every experience offers all of them, arranged its own way. */
enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home),
    INSTANCES("Instances", Icons.Default.Star),
    MODS("Mods", Icons.Default.Build),
    DEVICE("Device", Icons.Default.Info),
    SETTINGS("Settings", Icons.Default.Settings),
}

// ------------------------------------------------------------------ navigation frames

/** Wraps [content] in the active experience's navigation, adapting to the window width. */
@Composable
fun ExperienceFrame(tab: Tab, onTab: (Tab) -> Unit, snackbar: SnackbarHostState, content: @Composable () -> Unit) {
    val e = Experience.current
    BoxWithConstraints(Modifier.fillMaxSize().background(VesperColors.bg)) {
        // Tablets, foldables and landscape get a side rail instead of a bottom bar.
        val wide = maxWidth >= 600.dp
        val style = when {
            e.nav == NavStyle.BOTTOM_BAR && wide -> NavStyle.RAIL
            else -> e.nav
        }
        Scaffold(
            containerColor = VesperColors.bg,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = { if (style == NavStyle.TOP_TABS) TopTabs(tab, onTab) },
            bottomBar = {
                when (style) {
                    NavStyle.BOTTOM_BAR -> BottomBar(tab, onTab)
                    NavStyle.HOTBAR -> Hotbar(tab, onTab)
                    else -> {}
                }
            },
        ) { pad ->
            Row(Modifier.padding(pad).fillMaxSize()) {
                if (style == NavStyle.RAIL) Rail(tab, onTab)
                Box(Modifier.weight(1f).fillMaxHeight()) { content() }
            }
        }
    }
}

@Composable
private fun BottomBar(tab: Tab, onTab: (Tab) -> Unit) {
    NavigationBar(containerColor = VesperColors.surface) {
        Tab.entries.forEach { t ->
            NavigationBarItem(selected = tab == t, onClick = { onTab(t) }, icon = { Icon(t.icon, null) }, label = { Text(t.label) })
        }
    }
}

@Composable
private fun Rail(tab: Tab, onTab: (Tab) -> Unit) {
    NavigationRail(containerColor = VesperColors.surface, header = {
        Text("V", color = VesperColors.primary, fontWeight = FontWeight.Black, fontSize = 22.sp, modifier = Modifier.padding(vertical = 10.dp))
    }) {
        Tab.entries.forEach { t ->
            NavigationRailItem(selected = tab == t, onClick = { onTab(t) }, icon = { Icon(t.icon, t.label) },
                label = { if (Experience.current != Experience.COMMAND) Text(t.label) })
        }
    }
}

@Composable
private fun TopTabs(tab: Tab, onTab: (Tab) -> Unit) {
    Column(Modifier.background(VesperColors.bg).statusBarsPadding()) {
        Text("Vesper", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp))
        ScrollableTabRow(selectedTabIndex = tab.ordinal, containerColor = VesperColors.bg, edgePadding = 12.dp, divider = { HorizontalDivider(color = VesperColors.border) }) {
            Tab.entries.forEach { t ->
                androidx.compose.material3.Tab(selected = tab == t, onClick = { onTab(t) }, text = { Text(t.label) },
                    selectedContentColor = VesperColors.text, unselectedContentColor = VesperColors.faint)
            }
        }
    }
}

/** Voxel's hotbar: square slots like the game's, the selected one outlined in white. */
@Composable
private fun Hotbar(tab: Tab, onTab: (Tab) -> Unit) {
    Row(Modifier.fillMaxWidth().background(VesperColors.bg).navigationBarsPadding().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
        Tab.entries.forEach { t ->
            val sel = tab == t
            Box(
                Modifier.size(58.dp).background(if (sel) VesperColors.primary.copy(alpha = 0.35f) else Color(0xFF3A3A3A))
                    .border(if (sel) 3.dp else 2.dp, if (sel) Color.White else Color.Black).clickable { onTab(t) },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(t.icon, t.label, tint = Color.White)
                    Text(t.label, fontSize = 9.sp, color = Color(0xFFDDDDDD), maxLines = 1)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ homes

/** Shared home data: instances, the selected one, the account. */
@Composable
private fun rememberHome(tick: Int): Triple<List<Engine.Instance>, Engine.Instance?, Engine.Account?> {
    val ctx = LocalContext.current
    val list = remember(tick) { runCatching { Engine.instances() }.getOrDefault(emptyList()) }
    val current = remember(tick) { runCatching { Engine.current() }.getOrNull() }
    val account = remember(tick) {
        val accounts = runCatching { Engine.accounts() }.getOrDefault(emptyList())
        accounts.firstOrNull { it.file == Engine.currentAccount(ctx) } ?: accounts.firstOrNull()
    }
    return Triple(list, current, account)
}

private fun play(ctx: android.content.Context, account: Engine.Account?) =
    Engine.open(ctx, if (account == null) Engine.ACTION_ADD_ACCOUNT else Engine.ACTION_PLAY)

/** A poster-like card for an instance (Nexus library shelf). */
@Composable
fun Cover(inst: Engine.Instance, selected: Boolean, onClick: () -> Unit) {
    val tint = when (inst.loader) { Engine.Loader.FABRIC -> Color(0xFFDBB86B); Engine.Loader.QUILT -> Color(0xFFB66BDB); Engine.Loader.FORGE -> Color(0xFF6B8EDB); Engine.Loader.NEOFORGE -> Color(0xFFDB8A6B); else -> Color(0xFF6BDB8E) }
    Box(
        Modifier.size(140.dp, 186.dp).clip(experienceShape())
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(tint.copy(alpha = 0.55f), VesperColors.surface)))
            .then(if (selected) Modifier.border(2.dp, VesperColors.primary, experienceShape()) else Modifier)
            .clickable(onClick = onClick).padding(12.dp),
    ) {
        Text(inst.minecraft.take(6), style = MaterialTheme.typography.headlineMedium, color = Color.White.copy(alpha = 0.9f), modifier = Modifier.align(Alignment.Center))
        Column(Modifier.align(Alignment.BottomStart)) {
            Text(inst.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Color.White)
            Text(inst.loader.label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
        }
        if (selected) Icon(Icons.Default.CheckCircle, "Selected", tint = VesperColors.primary, modifier = Modifier.align(Alignment.TopEnd))
    }
}

/** Command: live device panel, then a dense instance table. */
@Composable
fun CommandHome(tick: Int, changed: () -> Unit, onOpenDevice: () -> Unit) {
    val ctx = LocalContext.current
    val (list, current, account) = rememberHome(tick)
    var report by remember { mutableStateOf<DeviceLab.Report?>(null) }
    LaunchedEffect(tick) {
        while (true) { report = runCatching { DeviceLab.read(ctx) }.getOrNull(); kotlinx.coroutines.delay(5000) }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("CONTROL CENTER", style = MaterialTheme.typography.titleMedium, letterSpacing = 3.sp) }
        item {
            Panel("DEVICE", action = { TextButton(onClick = onOpenDevice) { Text("Details") } }) {
                report?.let { r ->
                    Meter("RAM", 1f - r.availRamMb.toFloat() / r.totalRamMb, "${r.totalRamMb - r.availRamMb} / ${r.totalRamMb} MB")
                    if (r.storageFreeMb != null && r.storageTotalMb != null) Meter("STORAGE", 1f - r.storageFreeMb.toFloat() / r.storageTotalMb, "${r.storageFreeMb / 1024} GB free")
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Stat("BATTERY", r.batteryPercent?.let { "$it%${if (r.charging == true) " ⚡" else ""}" } ?: "—")
                        Stat("TEMP", r.batteryTempC?.let { "%.0f°C".format(it) } ?: "—")
                        Stat("THERMAL", r.thermal ?: "—")
                    }
                } ?: LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        item {
            Panel("LAUNCH") {
                Text(current?.let { "${it.name} · ${it.minecraft} · ${it.loader.label}" } ?: "No instance", style = MaterialTheme.typography.bodyMedium)
                Text("Account: ${account?.username ?: "not signed in"}", color = VesperColors.muted, style = MaterialTheme.typography.bodySmall)
                BigPlay(current != null) { play(ctx, account) }
            }
        }
        item {
            Panel("INSTANCES ${list.size}") {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text("NAME", Modifier.weight(1f), color = VesperColors.faint, style = MaterialTheme.typography.labelSmall)
                    Text("VERSION", Modifier.width(70.dp), color = VesperColors.faint, style = MaterialTheme.typography.labelSmall)
                    Text("LOADER", Modifier.width(72.dp), color = VesperColors.faint, style = MaterialTheme.typography.labelSmall)
                }
                HorizontalDivider(color = VesperColors.border)
                list.forEach { i ->
                    Row(
                        Modifier.fillMaxWidth().clickable { Engine.select(i.key); changed() }
                            .background(if (i.key == current?.key) VesperColors.primary.copy(alpha = 0.12f) else Color.Transparent).padding(vertical = 8.dp),
                    ) {
                        Text((if (i.key == current?.key) "▶ " else "") + i.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        Text(i.minecraft, Modifier.width(70.dp), style = MaterialTheme.typography.bodySmall, color = VesperColors.muted)
                        Text(i.loader.label, Modifier.width(72.dp), style = MaterialTheme.typography.bodySmall, color = VesperColors.muted)
                    }
                    HorizontalDivider(color = VesperColors.border)
                }
            }
        }
    }
}

@Composable
private fun Panel(title: String, action: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(experienceShape()).background(VesperColors.surface).border(1.dp, VesperColors.border, experienceShape()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 3.dp, height = 14.dp).background(VesperColors.primary))
            Spacer(Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.labelMedium, letterSpacing = 2.sp, modifier = Modifier.weight(1f))
            action()
        }
        content()
    }
}

@Composable
private fun Meter(label: String, value: Float, text: String) {
    Column {
        Row { Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = VesperColors.muted); Text(text, style = MaterialTheme.typography.labelSmall) }
        LinearProgressIndicator(progress = { value.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), color = VesperColors.primary, trackColor = VesperColors.surfaceHigh)
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column { Text(label, style = MaterialTheme.typography.labelSmall, color = VesperColors.faint); Text(value, style = MaterialTheme.typography.titleSmall) }
}

/** Atelier: an editorial page. */
@Composable
fun AtelierHome(tick: Int, changed: () -> Unit) {
    val ctx = LocalContext.current
    val (list, current, account) = rememberHome(tick)
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 28.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(26.dp)) {
        item {
            Text(java.text.DateFormat.getDateInstance(java.text.DateFormat.FULL).format(java.util.Date()).uppercase(), color = VesperColors.faint, style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp)
            Text((if (hour < 12) "Good morning" else if (hour < 19) "Good afternoon" else "Good evening") + (account?.let { ",\n${it.username}" } ?: "."),
                style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 6.dp))
        }
        if (current != null) item {
            Text("${current.name} is ready — Minecraft ${current.minecraft} with ${current.loader.label}.", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal, lineHeight = 30.sp))
            Spacer(Modifier.height(14.dp))
            Button(onClick = { play(ctx, account) }, shape = RoundedCornerShape(50)) { Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Play") }
        }
        item {
            Text("YOUR LIBRARY", color = VesperColors.faint, style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp)
            HorizontalDivider(color = VesperColors.border, modifier = Modifier.padding(top = 8.dp))
            list.forEachIndexed { n, i ->
                Row(Modifier.fillMaxWidth().clickable { Engine.select(i.key); changed() }.padding(vertical = 14.dp), verticalAlignment = Alignment.Top) {
                    Text("%02d".format(n + 1), color = VesperColors.faint, modifier = Modifier.width(36.dp))
                    Column(Modifier.weight(1f)) {
                        Text(i.name, style = MaterialTheme.typography.titleLarge.copy(fontWeight = if (i.key == current?.key) FontWeight.SemiBold else FontWeight.Normal))
                        Text("${i.minecraft} · ${i.loader.label}", color = VesperColors.muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                HorizontalDivider(color = VesperColors.border)
            }
        }
    }
}

/** Voxel: the selected instance on a block panel and an inventory of the rest. */
@Composable
fun VoxelHome(tick: Int, changed: () -> Unit, onCreate: () -> Unit) {
    val ctx = LocalContext.current
    val (list, current, account) = rememberHome(tick)
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("VESPER", style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black, letterSpacing = 6.sp), color = Color(0xFFDCDCDC),
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Column(Modifier.fillMaxWidth().background(VesperColors.surface).border(2.dp, Color.Black).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("SELECTED", style = MaterialTheme.typography.labelSmall, color = VesperColors.faint)
            Text(current?.name ?: "No instance", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black))
            if (current != null) Text("${current.minecraft} · ${current.loader.label}", color = VesperColors.muted)
            BigPlay(current != null) { play(ctx, account) }
        }
        Text("INVENTORY", style = MaterialTheme.typography.labelSmall, color = VesperColors.faint)
        LazyVerticalGrid(GridCells.Adaptive(64.dp), Modifier.fillMaxWidth().weight(1f).background(Color(0xFFC6C6C6)).border(2.dp, Color.Black).padding(6.dp)) {
            items(list, key = { it.key }) { i ->
                Box(
                    Modifier.aspectRatio(1f).padding(2.dp).background(if (i.key == current?.key) Color(0xFFB6C9A0) else Color(0xFF8B8B8B))
                        .border(2.dp, Color(0xFF373737)).clickable { Engine.select(i.key); changed() }.padding(4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(i.minecraft, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                        Text(i.name, color = Color(0xFFEEEEEE), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            item {
                Box(Modifier.aspectRatio(1f).padding(2.dp).background(Color(0xFF8B8B8B)).border(2.dp, Color(0xFF373737)).clickable(onClick = onCreate), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Add, "New instance", tint = Color.White)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ shared pieces

@Composable
fun BigPlay(enabled: Boolean, onClick: () -> Unit) {
    val voxel = Experience.current == Experience.VOXEL
    Box(
        Modifier.height(52.dp).clip(experienceShape()).background(if (enabled) VesperColors.play else androidx.compose.ui.graphics.SolidColor(VesperColors.surfaceHigh))
            .then(if (voxel) Modifier.border(2.dp, Color.Black) else Modifier)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 30.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.PlayArrow, null, tint = Experience.current.palette.onPrimary)
            Spacer(Modifier.width(6.dp))
            Text("Play", color = Experience.current.palette.onPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Settings → Experience: pick how the whole app looks and is organized. */
@Composable
fun ExperiencePicker() {
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Experience.entries.forEach { e ->
            val sel = Experience.current == e
            Row(
                Modifier.fillMaxWidth().clip(experienceShape()).background(VesperColors.surface)
                    .border(if (sel) 2.dp else 1.dp, if (sel) VesperColors.primary else VesperColors.border, experienceShape())
                    .clickable { Experience.select(ctx, e) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // A swatch of the experience's own colors and corner style.
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(e.corner.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(e.palette.bg, e.palette.primary))))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.label, style = MaterialTheme.typography.titleSmall)
                    Text(e.tagline, color = VesperColors.muted, style = MaterialTheme.typography.bodySmall)
                }
                if (sel) Icon(Icons.Default.CheckCircle, "Active", tint = VesperColors.primary)
            }
        }
    }
}

/** Device Lab screen. */
@Composable
fun DeviceScreen(tick: Int, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<DeviceLab.Report?>(null) }
    var ram by remember { mutableIntStateOf(Engine.ramMb()) }
    LaunchedEffect(tick) { while (true) { report = runCatching { DeviceLab.read(ctx) }.getOrNull(); kotlinx.coroutines.delay(5000) } }
    val r = report
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Device Lab", style = MaterialTheme.typography.headlineMedium)
            Text("What this device offers Minecraft, read live from Android.", color = VesperColors.muted)
        }
        if (r == null) { item { LinearProgressIndicator(Modifier.fillMaxWidth()) }; return@LazyColumn }
        item {
            Panel("HARDWARE") {
                Info("Device", r.model); Info("System", r.android); Info("CPU", "${r.cores} cores · ${r.abi}")
                Info("Screen", r.screen + (r.refreshHz?.let { " · $it Hz" } ?: ""))
            }
        }
        item {
            Panel("LIVE") {
                Meter("RAM", 1f - r.availRamMb.toFloat() / r.totalRamMb, "${r.availRamMb} MB free of ${r.totalRamMb} MB")
                if (r.storageFreeMb != null && r.storageTotalMb != null) Meter("STORAGE", 1f - r.storageFreeMb.toFloat() / r.storageTotalMb, "${r.storageFreeMb / 1024} GB free of ${r.storageTotalMb / 1024} GB")
                Info("Battery", r.batteryPercent?.let { "$it%" + if (r.charging == true) " · charging" else "" } ?: "not reported")
                Info("Battery temperature", r.batteryTempC?.let { "%.1f °C".format(it) } ?: "not reported")
                Info("Thermal status", r.thermal ?: "not reported by this Android version")
                Info("Battery saver", if (r.powerSave) "on" else "off")
            }
        }
        item {
            Panel("RECOMMENDATIONS") {
                DeviceLab.advice(r, ram).forEach { a ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text((if (a.warning) "⚠ " else "✓ ") + a.title, style = MaterialTheme.typography.titleSmall, color = if (a.warning) VesperColors.accent else VesperColors.text)
                        Text(a.body, color = VesperColors.muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                val rec = DeviceLab.recommendedRamMb(r)
                if (rec != ram) Button(onClick = {
                    Engine.setRamMb(rec); ram = rec
                    scope.launch { snackbar.showSnackbar("Minecraft will use $rec MB") }
                }) { Text("Use $rec MB for Minecraft") }
            }
        }
    }
}

@Composable
private fun Info(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(0.42f), color = VesperColors.muted, style = MaterialTheme.typography.bodySmall)
        Text(value, Modifier.weight(0.58f), style = MaterialTheme.typography.bodySmall)
    }
}
