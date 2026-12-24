package de.drepp.picturecleaner

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.drepp.picturecleaner.data.ReviewGroup
import de.drepp.picturecleaner.ui.MainViewModel
import de.drepp.picturecleaner.ui.PermissionScreen
import de.drepp.picturecleaner.ui.ProgressBlock
import de.drepp.picturecleaner.ui.ReviewScreen
import de.drepp.picturecleaner.ui.ScanScreen
import de.drepp.picturecleaner.ui.TrashScreen

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val hasAccess = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = de.drepp.picturecleaner.ui.appColorScheme()) {
                Surface(Modifier.fillMaxSize().safeDrawingPadding()) {
                    if (hasAccess.value) App(vm) else PermissionScreen(::openAccessSettings)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hasAccess.value = Environment.isExternalStorageManager()
        if (hasAccess.value) vm.syncQuarantine()
    }

    private fun openAccessSettings() {
        startActivity(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")),
        )
    }
}

@androidx.compose.runtime.Composable
private fun App(vm: MainViewModel) {
    val summary by vm.summary.collectAsStateWithLifecycle()
    val threshold by vm.threshold.collectAsStateWithLifecycle()
    val includeDocuments by vm.includeDocuments.collectAsStateWithLifecycle()
    val scope by vm.scope.collectAsStateWithLifecycle()
    val hasLockedChats by vm.hasLockedChats.collectAsStateWithLifecycle()
    val model by vm.modelInfo.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val busy = progress != null
    val open = { index: Int ->
        vm.clearSelection()
        tab = index
    }

    LocalView.current.keepScreenOn = busy

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.clearMessage()
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(Modifier.padding(padding)) {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                val titles = listOf(
                    stringResource(R.string.tab_search),
                    stringResource(R.string.tab_discard, groups.discard.size),
                    stringResource(R.string.tab_doubtful, groups.doubtful.size),
                    stringResource(R.string.tab_keep, groups.keep.size),
                    stringResource(R.string.tab_trash, groups.trash.size),
                )
                titles.forEachIndexed { i, title ->
                    Tab(selected = tab == i, onClick = { open(i) }, text = { Text(title) })
                }
            }
            progress?.let { ProgressBlock(it) }
            // Each list keeps its own scroll position and preview.
            key(tab) {
                when (tab) {
                    0 -> ScanScreen(
                        summary = summary,
                        groups = groups,
                        model = model,
                        threshold = threshold,
                        includeDocuments = includeDocuments,
                        scope = scope,
                        hasLockedChats = hasLockedChats,
                        busy = busy,
                        onThreshold = vm::setThreshold,
                        onIncludeDocuments = vm::setIncludeDocuments,
                        onIncludePrivate = vm::setIncludePrivate,
                        onIncludeSent = vm::setIncludeSent,
                        onScan = vm::scan,
                        onReview = { open(REVIEW_TABS.indexOf(it) + 1) },
                    )
                    TRASH_TAB -> TrashScreen(
                        items = groups.trash,
                        selected = selected,
                        busy = busy,
                        onToggle = vm::toggle,
                        onToggleAll = vm::toggleAll,
                        onRestoreSelected = vm::restoreSelected,
                        onRestoreOne = { id -> vm.selected.value = setOf(id); vm.restoreSelected() },
                        onUndoAll = vm::undoTrash,
                        onEmpty = vm::emptyTrash,
                    )
                    else -> {
                        val group = REVIEW_TABS[tab - 1]
                        ReviewScreen(
                            group = group,
                            items = when (group) {
                                ReviewGroup.DISCARD -> groups.discard
                                ReviewGroup.DOUBTFUL -> groups.doubtful
                                else -> groups.keep
                            },
                            selected = selected,
                            busy = busy,
                            onToggle = vm::toggle,
                            onToggleAll = vm::toggleAll,
                            onDecide = { ids, junk -> vm.decide(ids, junk); vm.clearSelection() },
                            onTrash = { vm.trash(it) },
                        )
                    }
                }
            }
        }
    }
}

private val REVIEW_TABS = listOf(ReviewGroup.DISCARD, ReviewGroup.DOUBTFUL, ReviewGroup.KEEP)
private const val TRASH_TAB = 4
