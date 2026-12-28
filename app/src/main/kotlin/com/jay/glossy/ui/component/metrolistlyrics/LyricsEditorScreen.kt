/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package com.jay.glossy.ui.component.metrolistlyrics


import com.jay.glossy.shared.ui.components.lyrics.*
import com.jay.glossy.shared.ui.components.lyrics.words.*
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jay.glossy.LocalPlayerConnection
import com.jay.glossy.R
import com.jay.glossy.shared.lyrics.LyricsEditor

@Composable
fun LyricsEditorScreen(
    songId: String,
    songTitle: String,
    rawLyrics: String,
    onSave: (String) -> Unit,
    onRevert: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val editor = remember(songId) {
        runCatching { LyricsEditor(rawLyrics) }
            .getOrElse { LyricsEditor("").apply { edit(rawLyrics, 0) } }
    }
    var revision by remember(songId) { mutableIntStateOf(0) }
    var dirty by remember(songId) { mutableStateOf(false) }
    var textValue by remember(songId) {
        mutableStateOf(
            TextFieldValue(
                text = editor.current.text,
                selection = TextRange(editor.current.selectionStart, editor.current.selectionEnd),
            ),
        )
    }

    var moreExpanded by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showRevertDialog by remember { mutableStateOf(false) }
    var importInput by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf(false) }

    fun syncFromEditor() {
        val snap = editor.current
        textValue =
            TextFieldValue(
                text = snap.text,
                selection = TextRange(
                    snap.selectionStart.coerceIn(0, snap.text.length),
                    snap.selectionEnd.coerceIn(0, snap.text.length),
                ),
            )
        revision++
    }

    fun applyAction(action: () -> Unit) {
        val before = editor.current
        action()
        if (before.text != editor.current.text || before.document != editor.current.document) {
            dirty = true
        }
        syncFromEditor()
    }

    fun saveAndClose() {
        if (dirty) {
            val snap = editor.current
            onSave(if (snap.isValid) snap.json else snap.recoveryJson)
        }
        onDismiss()
    }

    val current = remember(editor, revision) { editor.current }
    val errors = current.errors
    val errorColor = MaterialTheme.colorScheme.error
    val invalidMessage = errors.firstOrNull()?.let { "Invalid timestamp on line ${it + 1}" }

    val errorTransformation =
        remember(errors, errorColor) {
            VisualTransformation { annotated ->
                val str = annotated.text
                if (errors.isEmpty() || str.isEmpty()) {
                    TransformedText(annotated, OffsetMapping.Identity)
                } else {
                    val styled =
                        buildAnnotatedString {
                            append(str)
                            var offset = 0
                            str.split('\n').forEachIndexed { index, row ->
                                if (index in errors && row.isNotEmpty()) {
                                    addStyle(
                                        SpanStyle(
                                            color = errorColor,
                                            textDecoration = TextDecoration.Underline,
                                        ),
                                        offset,
                                        offset + row.length,
                                    )
                                }
                                offset += row.length + 1
                            }
                        }
                    TransformedText(styled, OffsetMapping.Identity)
                }
            }
        }

    Dialog(
        onDismissRequest = ::saveAndClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Scaffold(
            modifier =
                Modifier
                    .fillMaxSize()
                    .imePadding()
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown || event.key != Key.Z ||
                            !(event.isCtrlPressed || event.isMetaPressed)
                        ) {
                            false
                        } else {
                            applyAction { if (event.isShiftPressed) editor.redo() else editor.undo() }
                            true
                        }
                    },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (songTitle.isNotBlank()) "Edit · $songTitle" else "Edit lyrics",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = ::saveAndClose) {
                            Icon(
                                painter = painterResource(R.drawable.arrow_back),
                                contentDescription = "Back",
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                val snap = editor.current
                                onSave(if (snap.isValid) snap.json else snap.recoveryJson)
                                dirty = false
                                onDismiss()
                            },
                            enabled = current.isValid,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.check),
                                contentDescription = "Save",
                            )
                        }
                    },
                )
            },
            bottomBar = {
                BottomAppBar {
                    TextButton(
                        onClick = { applyAction { editor.shift(-500) } },
                        enabled = current.isValid,
                    ) { Text("-0.5s") }
                    TextButton(
                        onClick = { applyAction { editor.shift(500) } },
                        enabled = current.isValid,
                    ) { Text("+0.5s") }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { applyAction { editor.deleteLines() } }) {
                        Icon(
                            painter = painterResource(R.drawable.delete),
                            contentDescription = "Delete line",
                        )
                    }
                    IconButton(
                        onClick = { applyAction { editor.undo() } },
                        enabled = editor.canUndo,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.replay),
                            contentDescription = "Undo",
                        )
                    }
                    IconButton(
                        onClick = { applyAction { editor.redo() } },
                        enabled = editor.canRedo,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.replay),
                            contentDescription = "Redo",
                            modifier = Modifier.graphicsLayer { scaleX = -1f },
                        )
                    }
                    Box {
                        IconButton(onClick = { moreExpanded = true }) {
                            Icon(
                                painter = painterResource(R.drawable.more_vert),
                                contentDescription = "More options",
                            )
                        }
                        DropdownMenu(
                            expanded = moreExpanded,
                            onDismissRequest = { moreExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Shift all earlier (-0.5s)") },
                                enabled = current.isValid,
                                onClick = {
                                    moreExpanded = false
                                    applyAction { editor.shift(-500, all = true) }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Shift all later (+0.5s)") },
                                enabled = current.isValid,
                                onClick = {
                                    moreExpanded = false
                                    applyAction { editor.shift(500, all = true) }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Sync line to current time") },
                                onClick = {
                                    moreExpanded = false
                                    val posMs = playerConnection?.player?.currentPosition ?: 0L
                                    applyAction { editor.timestamp(posMs) }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Revert to fetched lyrics") },
                                onClick = {
                                    moreExpanded = false
                                    showRevertDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Export MLX JSON") },
                                enabled = current.isValid,
                                onClick = {
                                    moreExpanded = false
                                    showExportDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Import LRC / MLX") },
                                onClick = {
                                    moreExpanded = false
                                    importInput = ""
                                    importError = false
                                    showImportDialog = true
                                },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                if (current.exceedsLimits) {
                    Text(
                        text = "Lyrics exceed maximum size limits",
                        color = errorColor,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                if (invalidMessage != null) {
                    Text(
                        text = invalidMessage,
                        color = errorColor,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }

                val editorScroll = rememberScrollState()
                BasicTextField(
                    value = textValue,
                    onValueChange = { updated ->
                        val before = editor.current
                        textValue = updated
                        editor.edit(updated.text, updated.selection.start, updated.selection.end)
                        if (before.text != editor.current.text || before.document != editor.current.document) {
                            dirty = true
                        }
                        if (editor.current.text != updated.text) {
                            syncFromEditor()
                        } else {
                            revision++
                        }
                    },
                    textStyle =
                        MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    visualTransformation = errorTransformation,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .verticalScroll(editorScroll),
                )
            }
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import lyrics") },
            text = {
                Column {
                    OutlinedTextField(
                        value = importInput,
                        onValueChange = {
                            importInput = it
                            importError = false
                        },
                        isError = importError,
                        placeholder = { Text("Paste LRC, Enhanced LRC, TTML or MLX JSON") },
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (importError) {
                        Text(
                            text = "Could not parse imported lyrics",
                            color = errorColor,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = importInput.isNotBlank(),
                    onClick = {
                        val before = editor.current
                        if (editor.import(importInput)) {
                            if (before.text != editor.current.text || before.document != editor.current.document) {
                                dirty = true
                            }
                            syncFromEditor()
                            showImportDialog = false
                        } else {
                            importError = true
                        }
                    },
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Export MLX JSON") },
            text = {
                OutlinedTextField(
                    value = current.json,
                    onValueChange = {},
                    readOnly = true,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("MLX Lyrics", current.json))
                        Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
                        showExportDialog = false
                    },
                ) { Text(stringResource(R.string.copy)) }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    if (showRevertDialog) {
        AlertDialog(
            onDismissRequest = { showRevertDialog = false },
            title = { Text("Revert custom lyrics") },
            text = { Text("Discard your custom edits and refetch lyrics from providers?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRevertDialog = false
                        dirty = false
                        onRevert()
                    },
                ) { Text("Revert") }
            },
            dismissButton = {
                TextButton(onClick = { showRevertDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}
