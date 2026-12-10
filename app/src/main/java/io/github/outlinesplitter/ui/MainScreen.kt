package io.github.outlinesplitter.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import io.github.outlinesplitter.AppLanguage
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.outlinesplitter.BuildConfig
import io.github.outlinesplitter.DebugLog
import io.github.outlinesplitter.FileResult
import io.github.outlinesplitter.Format
import io.github.outlinesplitter.InputOrigin
import io.github.outlinesplitter.InputPdf
import io.github.outlinesplitter.MainActivity
import io.github.outlinesplitter.OutlineState
import io.github.outlinesplitter.SplitMode
import io.github.outlinesplitter.Prefs
import io.github.outlinesplitter.R
import io.github.outlinesplitter.ResultStatus
import io.github.outlinesplitter.RunProgress
import io.github.outlinesplitter.SplitController
import io.github.outlinesplitter.Storage
import io.github.outlinesplitter.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(onExit: () -> Unit, onLanguage: (String) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { Prefs(context) }
    val state by SplitController.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var defaultOut by remember { mutableStateOf(prefs.defaultOutputTree) }
    var subfolder by remember { mutableStateOf(prefs.subfolderPerInput) }
    var accessTick by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }

    var menuOpen by remember { mutableStateOf(false) }
    var showAccessDialog by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showLogList by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showLogSettings by remember { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showOptions by rememberSaveable { mutableStateOf(false) }
    var sharePages by remember { mutableStateOf(prefs.sharePages) }
    var keepNumbers by remember { mutableStateOf(prefs.keepPageNumbers) }
    var attachEvery by remember { mutableStateOf(prefs.attachmentsInEveryPart) }
    var shrink by remember { mutableStateOf(prefs.shrinkLossless) }
    // zugeklappte Gliederungspunkte je PDF (Standard: alles aufgeklappt)
    var collapsed by remember { mutableStateOf<Map<String, Set<Int>>>(emptyMap()) }
    LaunchedEffect(Unit) { SplitController.loadSettings(context) }
    var logToView by remember { mutableStateOf<File?>(null) }
    // Pfad überlebt Drehen/Neuaufbau der Activity, während der Speichern-Dialog offen ist
    var pendingExportPath by rememberSaveable { mutableStateOf<String?>(null) }
    var notifAsked by remember { mutableStateOf(false) }

    // Nach Rückkehr aus den Einstellungen Berechtigungen neu prüfen
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) accessTick++ }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    val hasFileAccess = remember(accessTick) { Storage.hasFileWriteAccess(context) }
    val needsFileAccess = defaultOut == null && state.runnable.any { it.folderTree == null }
    val activeInput = state.inputs.firstOrNull { it.key == state.activeKey } ?: state.inputs.firstOrNull()

    // Auswahlmodus: Gliederung der angezeigten PDF lesen
    LaunchedEffect(state.mode, activeInput?.key) {
        val inp = activeInput ?: return@LaunchedEffect
        if (state.mode == SplitMode.SELECTION && state.outlines[inp.key] == null) {
            withContext(Dispatchers.IO) { SplitController.loadOutline(context.applicationContext, inp) }
        }
    }

    fun addAll(loader: () -> List<InputPdf>) {
        adding = true
        scope.launch {
            val list = withContext(Dispatchers.IO) {
                runCatching(loader).onFailure { DebugLog.e("Selection could not be read", it) }.getOrDefault(emptyList())
            }
            val (added, dup) = SplitController.addInputs(list)
            adding = false
            val msg = when {
                list.isEmpty() -> context.getString(R.string.snack_no_pdfs_found)
                dup > 0 -> context.getString(R.string.snack_added_dup, added, dup)
                else -> context.getString(R.string.snack_added_total, added, SplitController.state.value.inputs.size)
            }
            snackbar.showSnackbar(msg)
        }
    }

    // ---- Auswahl-Dialoge ----
    val pickSingle = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) addAll {
            Storage.takeRead(context, uri)
            listOf(Storage.describe(context, uri, InputOrigin.SINGLE))
        }
    }
    val pickMulti = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) addAll {
            uris.map { Storage.takeRead(context, it); Storage.describe(context, it, InputOrigin.MULTI) }
        }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) addAll {
            Storage.takeReadWrite(context, tree)
            Storage.listPdfsInTree(context, tree)
        }
    }
    val pickDefaultOut = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) {
            Storage.takeReadWrite(context, tree)
            prefs.defaultOutputTree?.takeIf { it != tree && state.inputs.none { i -> i.folderTree == it } }
                ?.let { Storage.release(context, it) }
            prefs.defaultOutputTree = tree
            defaultOut = tree
            DebugLog.i("Default output folder set: ${Storage.treeLabel(context, tree)}")
        }
    }
    val exportLog = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val f = pendingExportPath?.let(::File)
        if (uri != null && f != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out) } }
                }.isSuccess
            }
            snackbar.showSnackbar(context.getString(if (ok) R.string.snack_log_saved else R.string.snack_save_failed))
        }
        pendingExportPath = null
    }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        DebugLog.i("Notifications allowed: $it")
        MainActivity.startProcessing(context)
    }
    val legacyWrite = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        DebugLog.i("Storage write permission granted: $it")
        accessTick++
    }

    fun requestFileAccess() {
        DebugLog.i("All-files access requested")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val i = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
            val ok = runCatching { context.startActivity(i) }.isSuccess ||
                runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }.isSuccess
            if (!ok) {
                DebugLog.w("Settings page for all-files access not available")
                scope.launch {
                    snackbar.showSnackbar(context.getString(R.string.snack_setting_missing))
                }
            }
        } else {
            legacyWrite.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    fun onStart() {
        if (needsFileAccess && !Storage.hasFileWriteAccess(context)) {
            showAccessDialog = true
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && !notifAsked &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifAsked = true
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        MainActivity.startProcessing(context)
    }

    val listState = rememberLazyListState()
    LaunchedEffect(state.running) { if (state.running) listState.animateScrollToItem(0) }

    // ---- Zeitanzeige ----
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.running) {
        while (state.running) {
            now = System.currentTimeMillis()
            delay(250)
        }
        now = System.currentTimeMillis()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.app_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            stringResource(R.string.app_tagline) + " · " + iso(BuildConfig.VERSION_LABEL),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.menu)) }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_log_show)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_log), null) },
                                onClick = {
                                    menuOpen = false
                                    val f = DebugLog.currentFile
                                    if (f != null && f.exists()) logToView = f
                                    else {
                                        showLogList = true
                                        scope.launch { snackbar.showSnackbar(context.getString(R.string.snack_no_log_yet)) }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_settings)) },
                                leadingIcon = { Icon(Icons.Default.Settings, null) },
                                onClick = { menuOpen = false; showSettings = true }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_log_settings)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_log), null) },
                                onClick = { menuOpen = false; showLogSettings = true }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_log_share)) },
                                leadingIcon = { Icon(Icons.Default.Share, null) },
                                onClick = { menuOpen = false; DebugLog.currentFile?.let { shareLog(context, it) } }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_log_save)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_file), null) },
                                onClick = {
                                    menuOpen = false
                                    DebugLog.currentFile?.let { pendingExportPath = it.absolutePath; exportLog.launch(it.name) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_log_all)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_files), null) },
                                onClick = { menuOpen = false; showLogList = true }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(if (hasFileAccess) R.string.menu_file_access_granted else R.string.menu_file_access_request)) },
                                leadingIcon = { Icon(Icons.Default.Lock, null) },
                                onClick = { menuOpen = false; requestFileAccess() }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_about)) },
                                leadingIcon = { Icon(Icons.Default.Info, null) },
                                onClick = { menuOpen = false; showAbout = true }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (state.running) showResetConfirm = true else SplitController.reset(context) },
                        modifier = Modifier.weight(1f),
                        enabled = state.inputs.isNotEmpty() || state.progress != null
                    ) {
                        Icon(painterResource(R.drawable.ic_reset), null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.btn_reset), maxLines = 1)
                    }
                    Button(
                        onClick = { if (state.running) showExitConfirm = true else onExit() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    ) {
                        Icon(painterResource(R.drawable.ic_power), null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.btn_exit), maxLines = 1)
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp)
        ) {
            // ---------- Fortschritt (oben, damit er während des Laufs sichtbar ist) ----------
            state.progress?.let { p ->
                item(key = "progress") { ProgressCard(p, state, now) }
                item { Gap() }
            }

            // ---------- Modus ----------
            item(key = "mode") { ModeCard(state) }
            item { Gap() }

            // ---------- Eingabe (Kopf, dann jede Datei als eigenes Listenelement) ----------
            item(key = "input-head") {
                CardPiece(top = true, bottom = state.inputs.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.input_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (adding) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else CountPill(state.inputs.size)
                    }
                    Text(
                        stringResource(R.string.input_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PickButton(stringResource(R.string.pick_file), R.drawable.ic_file, !state.running, Modifier.weight(1f)) {
                            pickSingle.launch(arrayOf("application/pdf"))
                        }
                        PickButton(stringResource(R.string.pick_multi), R.drawable.ic_files, !state.running, Modifier.weight(1f)) {
                            pickMulti.launch(arrayOf("application/pdf"))
                        }
                        PickButton(stringResource(R.string.pick_folder), R.drawable.ic_folder, !state.running, Modifier.weight(1f)) {
                            pickFolder.launch(null)
                        }
                    }
                    if (state.inputs.isEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            stringResource(R.string.input_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                        )
                    }
                }
            }
            itemsIndexed(state.inputs, key = { _, it -> "in:" + it.key }) { idx, input ->
                CardPiece(top = false, bottom = idx == state.inputs.lastIndex, vertical = 0.dp) {
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    InputRow(input, state, idx) { SplitController.removeInput(context, input.key) }
                    if (idx == state.inputs.lastIndex) Spacer(Modifier.height(8.dp))
                }
            }
            item { Gap() }

            // ---------- Gliederung (Auswahlmodus) ----------
            if (state.mode == SplitMode.SELECTION) {
                val key = activeInput?.key
                val coll = key?.let { collapsed[it] }.orEmpty()
                item(key = "outline-head") {
                    OutlineHead(state, activeInput, coll, onCollapsed = { c -> if (key != null) collapsed = collapsed + (key to c) },
                        onReload = { activeInput?.let { inp -> scope.launch(Dispatchers.IO) { SplitController.loadOutline(context.applicationContext, inp, force = true) } } })
                }
                val loaded = key?.let { state.outlines[it] } as? OutlineState.Loaded
                if (loaded != null && key != null) {
                    val vis = visibleNodes(loaded.info.nodes, coll)
                    val sel = state.selections[key].orEmpty()
                    itemsIndexed(vis, key = { _, n -> "o:$key:${n.id}" }) { idx, n ->
                        OutlineRow(
                            node = n, selected = n.id in sel, expanded = n.id !in coll, last = idx == vis.lastIndex,
                            enabled = !state.running,
                            onToggle = { SplitController.toggle(key, n.id) },
                            onExpand = { collapsed = collapsed + (key to (if (n.id in coll) coll - n.id else coll + n.id)) }
                        )
                    }
                }
                item { Gap() }
            }

            // ---------- Ausgabe ----------
            item {
                SectionCard {
                    Text(stringResource(R.string.output_title), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(R.drawable.ic_folder), null,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.default_out_label), style = MaterialTheme.typography.labelLarge)
                            Text(
                                defaultOut?.let { Storage.treeLabel(context, it) }
                                    ?: stringResource(R.string.default_out_none),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { pickDefaultOut.launch(null) }, enabled = !state.running) {
                            Text(stringResource(if (defaultOut == null) R.string.btn_set else R.string.btn_change))
                        }
                        if (defaultOut != null) {
                            TextButton(onClick = {
                                defaultOut?.takeIf { t -> state.inputs.none { it.folderTree == t } }
                                    ?.let { Storage.release(context, it) }
                                prefs.defaultOutputTree = null
                                defaultOut = null
                                DebugLog.i("Default output folder removed")
                            }, enabled = !state.running) { Text(stringResource(R.string.btn_remove)) }
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.subfolder_title), style = MaterialTheme.typography.labelLarge)
                            Text(
                                stringResource(R.string.subfolder_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = subfolder, enabled = !state.running, onCheckedChange = {
                            subfolder = it; prefs.subfolderPerInput = it
                            DebugLog.i("Subfolder per PDF: $it")
                        })
                    }
                    TextButton(onClick = { showOptions = !showOptions }, contentPadding = PaddingValues(0.dp)) {
                        Icon(if (showOptions) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                        Text(stringResource(if (showOptions) R.string.hide_options else R.string.more_options))
                    }
                    AnimatedVisibility(showOptions) {
                        Column {
                            OptionSwitch(
                                stringResource(R.string.opt_share_title),
                                stringResource(R.string.opt_share_desc),
                                sharePages, !state.running
                            ) { sharePages = it; prefs.sharePages = it; SplitController.recomputeRanges(it); DebugLog.i("Shared pages: $it") }
                            OptionSwitch(
                                stringResource(R.string.opt_keep_numbers_title),
                                stringResource(R.string.opt_keep_numbers_desc),
                                keepNumbers, !state.running
                            ) { keepNumbers = it; prefs.keepPageNumbers = it; DebugLog.i("Original page numbers: $it") }
                            OptionSwitch(
                                stringResource(R.string.opt_attach_title),
                                stringResource(R.string.opt_attach_desc),
                                attachEvery, !state.running
                            ) { attachEvery = it; prefs.attachmentsInEveryPart = it; DebugLog.i("Attachments in every part: $it") }
                            OptionSwitch(
                                stringResource(R.string.opt_shrink_title),
                                stringResource(R.string.opt_shrink_desc),
                                shrink, !state.running
                            ) { shrink = it; prefs.shrinkLossless = it; DebugLog.i("Shrink losslessly: $it") }
                        }
                    }
                    AnimatedVisibility(needsFileAccess && !hasFileAccess && !state.running) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.padding(top = 12.dp)
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(
                                    stringResource(R.string.access_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                TextButton(onClick = ::requestFileAccess) { Text(stringResource(R.string.btn_allow_access)) }
                            }
                        }
                    }
                }
            }

            item { Gap() }

            // ---------- Start / Abbruch ----------
            item {
                if (state.running) {
                    OutlinedButton(
                        onClick = { SplitController.requestCancel() },
                        enabled = !state.cancelRequested,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text(stringResource(if (state.cancelRequested) R.string.btn_cancelling else R.string.btn_cancel), fontSize = 16.sp) }
                } else {
                    Button(
                        onClick = ::onStart,
                        enabled = state.runnable.isNotEmpty() && !adding,
                        modifier = Modifier.fillMaxWidth().height(54.dp)
                    ) {
                        Icon(painterResource(R.drawable.ic_split), null, Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            when {
                                state.mode == SplitMode.SELECTION -> if (state.selectedCount == 0) stringResource(R.string.btn_tick_points)
                                    else if (state.merge) stringResource(R.string.btn_export_merged, state.selectedCount)
                                    else stringResource(R.string.btn_export_selected, state.selectedCount)
                                state.inputs.size <= 1 -> stringResource(R.string.btn_split_now)
                                else -> stringResource(R.string.btn_split_now_n, state.inputs.size)
                            },
                            fontSize = 16.sp
                        )
                    }
                }
            }

            item { Gap() }

            // ---------- Ergebnisse ----------
            val results = state.inputs.mapNotNull { state.results[it.key] }
            if (results.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.results_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(results, key = { "r:" + it.input.key }) { Column { Gap(); ResultCard(it) } }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }

    // ---------- Dialoge ----------
    if (showAccessDialog) {
        AlertDialog(
            onDismissRequest = { showAccessDialog = false },
            title = { Text(stringResource(R.string.dlg_access_title)) },
            text = {
                Text(stringResource(R.string.dlg_access_text), modifier = Modifier.verticalScroll(rememberScrollState()))
            },
            confirmButton = {
                TextButton(onClick = { showAccessDialog = false; requestFileAccess() }) { Text(stringResource(R.string.btn_allow_access)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showAccessDialog = false; pickDefaultOut.launch(null) }) { Text(stringResource(R.string.btn_set_folder)) }
                    TextButton(onClick = { showAccessDialog = false }) { Text(stringResource(R.string.btn_cancel)) }
                }
            }
        )
    }
    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { Text(stringResource(R.string.dlg_exit_title)) },
            text = { Text(stringResource(R.string.dlg_exit_text)) },
            confirmButton = { TextButton(onClick = { showExitConfirm = false; onExit() }) { Text(stringResource(R.string.btn_exit)) } },
            dismissButton = { TextButton(onClick = { showExitConfirm = false }) { Text(stringResource(R.string.btn_keep_running)) } }
        )
    }
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.dlg_reset_title)) },
            text = { Text(stringResource(R.string.dlg_reset_text)) },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    SplitController.requestCancel()
                    scope.launch {
                        while (SplitController.state.value.running) delay(100)
                        SplitController.reset(context)
                    }
                }) { Text(stringResource(R.string.btn_cancel_and_reset)) }
            },
            dismissButton = { TextButton(onClick = { showResetConfirm = false }) { Text(stringResource(R.string.btn_no)) } }
        )
    }
    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text(stringResource(R.string.app_name)) },
            text = {
                Text(
                    stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE) + "\n\n" +
                        stringResource(R.string.about_text) + "\n\n" +
                        stringResource(R.string.about_log, DebugLog.statusText()),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text(stringResource(R.string.btn_ok)) } }
        )
    }
    if (showSettings) {
        SettingsDialog(
            onDismiss = { showSettings = false },
            onLanguage = { code -> showSettings = false; onLanguage(code) },
            onLogSettings = { showSettings = false; showLogSettings = true }
        )
    }
    if (showLogSettings) {
        LogSettingsDialog(onDismiss = { showLogSettings = false }, onShowLogs = { showLogSettings = false; showLogList = true })
    }
    if (showLogList) {
        LogListDialog(
            onDismiss = { showLogList = false },
            onOpen = { showLogList = false; logToView = it }
        )
    }
    logToView?.let { f ->
        LogViewerDialog(
            file = f,
            onDismiss = { logToView = null },
            onShare = { shareLog(context, f) },
            onSave = { pendingExportPath = f.absolutePath; exportLog.launch(f.name) }
        )
    }
}

// ================= Bausteine =================

@Composable
internal fun SectionCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
internal fun Gap() = Spacer(Modifier.height(14.dp))

/** Teil einer Karte, die sich über mehrere Listenelemente erstreckt. */
@Composable
internal fun CardPiece(top: Boolean, bottom: Boolean, vertical: androidx.compose.ui.unit.Dp = 16.dp, content: @Composable () -> Unit) {
    val r = 20.dp
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(
            topStart = if (top) r else 0.dp, topEnd = if (top) r else 0.dp,
            bottomStart = if (bottom) r else 0.dp, bottomEnd = if (bottom) r else 0.dp
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = if (top) vertical else 0.dp, bottom = if (bottom) vertical else 0.dp)) {
            content()
        }
    }
}

@Composable
internal fun CountPill(n: Int) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(50)) {
        Text(
            "$n",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun PickButton(label: String, icon: Int, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 56.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(icon), null, Modifier.size(18.dp))
            Spacer(Modifier.height(2.dp))
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun InputRow(input: InputPdf, state: UiState, index: Int, onRemove: () -> Unit) {
    val result = state.results[input.key]
    val isCurrent = state.running && state.progress?.fileIndex == index && result == null
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(R.drawable.ic_file), null,
            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(iso(input.name), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val origin = when (input.origin) {
                InputOrigin.FOLDER -> stringResource(R.string.origin_folder, iso(input.folderLabel ?: ""))
                InputOrigin.MULTI -> stringResource(R.string.origin_multi)
                InputOrigin.SINGLE -> stringResource(R.string.origin_single)
            }
            Text(
                "${Format.size(input.size)} · $origin",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            when (result?.status) {
                ResultStatus.OK -> StatusText("✓ " + plural(R.plurals.parts_n, result.parts.size), MaterialTheme.colorScheme.primary)
                ResultStatus.FAILED -> StatusText("✗ " + stringResource(R.string.status_failed), MaterialTheme.colorScheme.error)
                ResultStatus.CANCELLED -> StatusText("– " + stringResource(R.string.status_cancelled), MaterialTheme.colorScheme.onSurfaceVariant)
                null -> {}
            }
        }
        when {
            isCurrent -> CircularProgressIndicator(Modifier.padding(12.dp).size(22.dp), strokeWidth = 2.5.dp)
            !state.running -> IconButton(onClick = onRemove) {
                Icon(Icons.Default.Close, stringResource(R.string.btn_remove), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Nutzerinhalt (Dateinamen, Titel, Pfade) als eigene Leserichtung einbetten – nötig in Arabisch/Urdu. */
internal fun iso(s: String) = "\u2068$s\u2069"

/** Mengenabhängiger Text (z. B. „1 Teildatei“ / „5 Teildateien“) in der Oberflächensprache. */
@Composable
internal fun plural(id: Int, n: Int): String {
    LocalConfiguration.current // bei Sprachwechsel neu lesen
    return LocalContext.current.resources.getQuantityString(id, n, n)
}

@Composable
private fun StatusText(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun ProgressCard(p: RunProgress, state: UiState, now: Long) {
    val animated by animateFloatAsState(p.fraction.coerceIn(0f, 1f), label = "progress")
    val finished = p.finishedAt != null
    SectionCard {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                stringResource(R.string.percent, (p.fraction * 100).toInt()),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                TimeLine(stringResource(R.string.elapsed), Format.duration(p.elapsedMs(now)))
                TimeLine(
                    stringResource(R.string.remaining),
                    when {
                        finished -> "–"
                        else -> p.remainingMs(now)?.let { stringResource(R.string.remaining_approx, Format.duration(it)) }
                            ?: stringResource(R.string.remaining_calc)
                    }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { animated },
            modifier = Modifier.fillMaxWidth().height(10.dp),
            strokeCap = StrokeCap.Round,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
        Spacer(Modifier.height(10.dp))
        if (finished) {
            val res = state.results.values
            val ok = res.count { it.status == ResultStatus.OK }
            val partsText = plural(R.plurals.parts_n, res.sumOf { it.parts.size })
            Text(
                if (state.lastRunCancelled) stringResource(R.string.progress_cancelled, partsText, ok)
                else stringResource(R.string.progress_done, partsText, ok, res.size),
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium
            )
        } else {
            Text(
                stringResource(R.string.progress_file, p.fileIndex + 1, p.fileCount, iso(p.fileName)),
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                p.detail, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.progress_bg_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TimeLine(label: String, value: String) {
    Row {
        Text("$label  ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ResultCard(r: FileResult) {
    val (icon, tint) = when (r.status) {
        ResultStatus.OK -> Icons.Default.CheckCircle to MaterialTheme.colorScheme.primary
        ResultStatus.FAILED -> Icons.Default.Warning to MaterialTheme.colorScheme.error
        ResultStatus.CANCELLED -> Icons.Default.Close to MaterialTheme.colorScheme.onSurfaceVariant
    }
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon as ImageVector, null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                iso(r.input.name), style = MaterialTheme.typography.titleSmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            if (r.durationMs > 0) {
                Text(
                    Format.duration(r.durationMs), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        r.location?.let {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(R.drawable.ic_folder), null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(iso(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        r.error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
        }
        if (r.outputBytes > 0 && r.inputBytes > 0) {
            Text(
                stringResource(R.string.result_sizes, Format.size(r.outputBytes), Format.size(r.inputBytes)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp)
            )
        }
        if (r.parts.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            r.parts.forEach { f ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(
                        iso(f.fileName), style = MaterialTheme.typography.bodySmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            stringResource(R.string.part_pages, f.pageCount, f.firstPage),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        f.stats?.let { st ->
                            Text(
                                Format.size(st.bytes) +
                                    (if (st.annotations > 0) " · " + stringResource(R.string.part_annots, st.annotations) else "") +
                                    (if (st.formFields > 0) " · " + stringResource(R.string.part_fields, st.formFields) else ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        r.warnings.forEach {
            Text(
                "⚠ $it", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

// ================= Protokoll =================

private fun shareLog(context: Context, f: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.share_log_subject, context.getString(R.string.app_name), f.name))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.share_log_chooser)))
}

@Composable
private fun LogViewerDialog(file: File, onDismiss: () -> Unit, onShare: () -> Unit, onSave: () -> Unit) {
    val context = LocalContext.current
    var text by remember(file) { mutableStateOf(context.getString(R.string.log_loading)) }
    LaunchedEffect(file) {
        text = withContext(Dispatchers.IO) {
            runCatching {
                val len = file.length()
                val max = 400_000L
                if (len <= max) file.readText()
                else context.getString(R.string.log_truncated) + "\n" + file.inputStream().use { it.skip(len - max); it.readBytes().decodeToString() }
            }.getOrElse { context.getString(R.string.log_unreadable, it.message ?: it.javaClass.simpleName) }
        }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(text) { scroll.scrollTo(scroll.maxValue) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(0.95f).fillMaxSize(0.88f)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.log_title), style = MaterialTheme.typography.titleLarge)
                Text(file.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    SelectionContainer {
                        Text(
                            text,
                            fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp,
                            modifier = Modifier.verticalScroll(scroll).padding(10.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onShare) { Text(stringResource(R.string.btn_share)) }
                    TextButton(onClick = onSave) { Text(stringResource(R.string.btn_save)) }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = onDismiss) { Text(stringResource(R.string.btn_close)) }
                }
            }
        }
    }
}

@Composable
private fun LogListDialog(onDismiss: () -> Unit, onOpen: (File) -> Unit) {
    val context = LocalContext.current
    var files by remember { mutableStateOf(DebugLog.allLogs(context)) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM, AppLanguage.locale) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.log_list_title)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(files, key = { it.name }) { f ->
                    TextButton(onClick = { onOpen(f) }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(
                                fmt.format(Date(f.lastModified())) + if (f == DebugLog.currentFile) "  " + stringResource(R.string.log_current) else "",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "${f.name} · ${Format.size(f.length())}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_close)) } },
        dismissButton = {
            TextButton(onClick = {
                DebugLog.clearOld(context)
                files = DebugLog.allLogs(context)
            }) { Text(stringResource(R.string.btn_delete_older)) }
        }
    )
}
