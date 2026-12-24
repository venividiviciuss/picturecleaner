package de.drepp.picturecleaner.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import de.drepp.picturecleaner.R
import de.drepp.picturecleaner.files.SourceScope
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.widget.VideoView
import androidx.annotation.StringRes
import coil.compose.AsyncImage
import de.drepp.picturecleaner.files.Sources
import de.drepp.picturecleaner.data.ImageRow
import de.drepp.picturecleaner.data.ReviewGroup
import de.drepp.picturecleaner.data.ReviewGroups
import java.io.File

@Composable
fun ProgressBlock(progress: Progress) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(if (progress.total > 0) stringResource(R.string.progress_of, stringResource(progress.label), progress.done, progress.total) else stringResource(R.string.progress_preparing))
        if (progress.total > 0) {
            LinearProgressIndicator(
                progress = { progress.done.toFloat() / progress.total },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
        }
    }
}

@Composable
fun ScanScreen(
    summary: ScanSummary,
    groups: ReviewGroups,
    model: ModelInfo,
    threshold: Float,
    includeDocuments: Boolean,
    scope: SourceScope,
    hasLockedChats: Boolean,
    busy: Boolean,
    onThreshold: (Float) -> Unit,
    onIncludeDocuments: (Boolean) -> Unit,
    onIncludePrivate: (Boolean) -> Unit,
    onIncludeSent: (Boolean) -> Unit,
    onScan: () -> Unit,
    onReview: (ReviewGroup) -> Unit,
) {
    var confirmDocuments by remember { mutableStateOf(false) }
    var confirmPrivate by remember { mutableStateOf(false) }

    Column(
        Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.scan_folders), style = MaterialTheme.typography.bodySmall)
        Button(onClick = onScan, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.scan_button))
        }
        if (summary.pendingEmbeddings > 0) {
            Text(
                stringResource(R.string.scan_missing_embeddings, summary.pendingEmbeddings),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (summary.failedEmbeddings > 0) {
            Text(
                stringResource(R.string.scan_failed_embeddings, summary.failedEmbeddings),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (summary.scored + summary.kept > 0 || groups.discard.isNotEmpty()) {
            Text(stringResource(R.string.scan_result), style = MaterialTheme.typography.titleMedium)
            GroupButton(R.string.scan_group_discard, groups.discard) { onReview(ReviewGroup.DISCARD) }
            GroupButton(R.string.scan_group_doubtful, groups.doubtful) { onReview(ReviewGroup.DOUBTFUL) }
            GroupButton(R.string.scan_group_keep, groups.keep) { onReview(ReviewGroup.KEEP) }
            Text(stringResource(R.string.scan_review_hint), style = MaterialTheme.typography.bodySmall)
        }
        Text(stringResource(R.string.scan_threshold, threshold))
        Slider(value = threshold, onValueChange = onThreshold, valueRange = 0.5f..0.99f, enabled = !busy)
        SwitchRow(R.string.scan_documents_switch, includeDocuments, !busy) {
            if (it) confirmDocuments = true else onIncludeDocuments(false)
        }
        if (hasLockedChats || scope.includePrivate) {
            SwitchRow(R.string.scan_private_switch, scope.includePrivate, !busy) {
                if (it) confirmPrivate = true else onIncludePrivate(false)
            }
        }
        SwitchRow(R.string.scan_sent_switch, scope.includeSent, !busy, onIncludeSent)
        Text(
            if (model.junk + model.keep == 0) stringResource(R.string.model_untrained)
            else stringResource(R.string.model_stats, model.junk, model.keep, model.reference, (model.personalWeight * 100).toInt()) +
                if (model.personalWeight == 0f) " " + stringResource(R.string.model_needs_more) else "",
            style = MaterialTheme.typography.bodySmall,
        )
    }

    if (confirmDocuments) {
        ConfirmDialog(
            title = stringResource(R.string.documents_title),
            text = stringResource(R.string.documents_text),
            confirm = stringResource(R.string.enable),
            onConfirm = { onIncludeDocuments(true) },
            onDismiss = { confirmDocuments = false },
        )
    }
    if (confirmPrivate) {
        ConfirmDialog(
            title = stringResource(R.string.private_title),
            text = stringResource(R.string.private_text),
            confirm = stringResource(R.string.enable),
            onConfirm = { onIncludePrivate(true) },
            onDismiss = { confirmPrivate = false },
        )
    }
}

@Composable
private fun GroupButton(@StringRes label: Int, items: List<ImageRow>, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = items.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(label, items.size, formatBytes(LocalContext.current, items.sumOf { it.sizeBytes })))
    }
}

@Composable
private fun SwitchRow(@StringRes label: Int, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** One of the three review lists: to discard, doubtful, to keep. */
@Composable
fun ReviewScreen(
    group: ReviewGroup,
    items: List<ImageRow>,
    selected: Set<Long>,
    busy: Boolean,
    onToggle: (Long) -> Unit,
    onToggleAll: (Set<Long>) -> Unit,
    onDecide: (Set<Long>, Boolean) -> Unit,
    onTrash: (Set<Long>) -> Unit,
) {
    // Only what is on screen may be acted upon: the list can change under an old selection.
    val chosen = remember(items, selected) { items.mapNotNullTo(HashSet()) { row -> row.id.takeIf { it in selected } } }
    var confirmTrash by remember { mutableStateOf(false) }
    val bytes = remember(items) { items.sumOf { it.sizeBytes } }
    val hint = when (group) {
        ReviewGroup.DISCARD -> R.string.review_discard_hint
        ReviewGroup.DOUBTFUL -> R.string.review_doubtful_hint
        else -> R.string.review_keep_hint
    }

    Column(Modifier.fillMaxSize()) {
        ListHeader(items, bytes, hint, chosen.size, busy, onToggleAll)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        ) {
            if (group != ReviewGroup.DISCARD) {
                OutlinedButton(onClick = { onDecide(chosen, true) }, enabled = !busy && chosen.isNotEmpty(), modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.review_to_discard, chosen.size))
                }
            }
            if (group != ReviewGroup.KEEP) {
                OutlinedButton(onClick = { onDecide(chosen, false) }, enabled = !busy && chosen.isNotEmpty(), modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.review_to_keep, chosen.size))
                }
            }
            if (group == ReviewGroup.DISCARD) {
                Button(
                    onClick = { confirmTrash = true },
                    enabled = !busy && items.isNotEmpty() && chosen.isEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.review_trash_all, items.size))
                }
            }
        }
        MediaGrid(items, chosen, onToggle) { row, close, next ->
            if (group != ReviewGroup.DISCARD) {
                Button(onClick = { next(); onDecide(setOf(row.id), true) }, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.preview_discard))
                }
            }
            if (group != ReviewGroup.KEEP) {
                Button(onClick = { next(); onDecide(setOf(row.id), false) }, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.preview_keep))
                }
            }
            OutlinedButton(onClick = close, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.preview_close), color = Color.White)
            }
        }
    }

    if (confirmTrash) {
        ConfirmDialog(
            title = stringResource(R.string.trash_title, items.size),
            text = stringResource(R.string.trash_text),
            confirm = stringResource(R.string.trash_confirm),
            onConfirm = { onTrash(items.mapTo(HashSet()) { it.id }) },
            onDismiss = { confirmTrash = false },
        )
    }
}

@Composable
fun TrashScreen(
    items: List<ImageRow>,
    selected: Set<Long>,
    busy: Boolean,
    onToggle: (Long) -> Unit,
    onToggleAll: (Set<Long>) -> Unit,
    onRestoreSelected: () -> Unit,
    onRestoreOne: (Long) -> Unit,
    onUndoAll: () -> Unit,
    onEmpty: () -> Unit,
) {
    val chosen = remember(items, selected) { items.mapNotNullTo(HashSet()) { row -> row.id.takeIf { it in selected } } }
    var confirmUndo by remember { mutableStateOf(false) }
    var confirmEmpty by remember { mutableStateOf(false) }
    val bytes = remember(items) { items.sumOf { it.sizeBytes } }

    Column(Modifier.fillMaxSize()) {
        ListHeader(items, bytes, R.string.trash_hint, chosen.size, busy, onToggleAll)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        ) {
            if (chosen.isEmpty()) {
                OutlinedButton(onClick = { confirmUndo = true }, enabled = !busy && items.isNotEmpty(), modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.trash_restore_all))
                }
            } else {
                OutlinedButton(onClick = onRestoreSelected, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.trash_restore, chosen.size))
                }
            }
            Button(
                onClick = { confirmEmpty = true },
                enabled = !busy && items.isNotEmpty() && chosen.isEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.trash_empty))
            }
        }
        MediaGrid(items, chosen, onToggle) { row, close, next ->
            Button(onClick = { next(); onRestoreOne(row.id) }, enabled = !busy, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.preview_restore))
            }
            OutlinedButton(onClick = close, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.preview_close), color = Color.White)
            }
        }
    }

    if (confirmUndo) {
        ConfirmDialog(
            title = stringResource(R.string.trash_undo_title, items.size),
            text = stringResource(R.string.trash_undo_text),
            confirm = stringResource(R.string.trash_restore_all),
            onConfirm = onUndoAll,
            onDismiss = { confirmUndo = false },
        )
    }
    if (confirmEmpty) {
        ConfirmDialog(
            title = stringResource(R.string.delete_title, items.size),
            text = stringResource(R.string.delete_text, formatBytes(LocalContext.current, bytes)),
            confirm = stringResource(R.string.delete_confirm),
            onConfirm = onEmpty,
            onDismiss = { confirmEmpty = false },
        )
    }
}

@Composable
private fun ListHeader(
    items: List<ImageRow>,
    bytes: Long,
    @StringRes hint: Int,
    chosen: Int,
    busy: Boolean,
    onToggleAll: (Set<Long>) -> Unit,
) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.list_header, items.size, formatBytes(LocalContext.current, bytes)),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onToggleAll(items.mapTo(HashSet()) { it.id }) }, enabled = !busy && items.isNotEmpty()) {
                val all = items.isNotEmpty() && chosen == items.size
                Text(stringResource(if (all) R.string.select_none else R.string.select_all))
            }
        }
        Text(stringResource(hint), style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * Tap selects, long press opens the full-screen preview. In the preview [actions]
 * receives the current file, a function that closes it and one that shows the next file.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaGrid(
    items: List<ImageRow>,
    selected: Set<Long>,
    onToggle: (Long) -> Unit,
    actions: @Composable RowScope.(row: ImageRow, close: () -> Unit, next: () -> Unit) -> Unit,
) {
    var previewId by remember { mutableStateOf<Long?>(null) }

    LazyVerticalGrid(columns = GridCells.Adaptive(110.dp), modifier = Modifier.fillMaxSize()) {
        items(items, key = { it.id }) { row ->
            val isSelected = row.id in selected
            Box(
                Modifier
                    .padding(2.dp)
                    .aspectRatio(1f)
                    .then(if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary) else Modifier)
                    .combinedClickable(onClick = { onToggle(row.id) }, onLongClick = { previewId = row.id }),
            ) {
                AsyncImage(
                    model = File(row.currentPath),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (Sources.isVideo(row.currentPath)) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.align(Alignment.Center).background(Color(0x88000000), MaterialTheme.shapes.extraLarge),
                    )
                }
                if (isSelected) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).background(Color.White, MaterialTheme.shapes.extraLarge),
                    )
                }
            }
        }
    }

    val index = items.indexOfFirst { it.id == previewId }
    val row = items.getOrNull(index) ?: return
    val close = { previewId = null }
    val previous = { previewId = items.getOrNull(index - 1)?.id ?: previewId }
    // After a decision the file leaves the list, so the last one closes the preview.
    val nextOrClose = { previewId = items.getOrNull(index + 1)?.id }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            key(row.id) {
                if (Sources.isVideo(row.currentPath)) {
                    AndroidView(
                        factory = { context ->
                            VideoView(context).apply {
                                setVideoPath(row.currentPath)
                                setOnPreparedListener { it.isLooping = true; start() }
                            }
                        },
                        onRelease = { it.stopPlayback() },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                } else {
                    AsyncImage(
                        model = File(row.currentPath),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = previous, enabled = index > 0) { Text(stringResource(R.string.preview_previous)) }
                Text(
                    stringResource(R.string.preview_position, index + 1, items.size),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = nextOrClose, enabled = index < items.lastIndex) { Text(stringResource(R.string.preview_next)) }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                actions(row, close, nextOrClose)
            }
        }
    }
}

@Composable
fun PermissionScreen(onGrant: () -> Unit) {
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.permission_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.permission_text),
        )
        Button(onClick = onGrant) { Text(stringResource(R.string.permission_button)) }
    }
}
