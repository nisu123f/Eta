package io.github.mangi.eta.ui.screens.terminal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mangi.eta.R
import io.github.mangi.eta.data.repository.QuickCommand
import io.github.mangi.eta.data.repository.QuickCommandStore
import io.github.mangi.eta.data.repository.QuickCommandTerminal
import io.github.mangi.eta.ui.components.DialogActions
import io.github.mangi.eta.ui.components.FooterHint
import io.github.mangi.eta.ui.components.ScaffoldPage
import io.github.mangi.eta.ui.components.currentGlassOverlayBackdrop
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.DigitalStatistics
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 快捷指令管理：新增、编辑、删除、启用/禁用。 */
@Composable
internal fun QuickCommandsScreen(
    onBack: () -> Unit,
    onOpenDaemonTasks: () -> Unit,
) {
    val commands by QuickCommandStore.commands.collectAsStateWithLifecycle(initialValue = emptyList())
    var editing by remember { mutableStateOf<QuickCommand?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<QuickCommand?>(null) }

    val nameState = remember { TextFieldState() }
    val commandState = remember { TextFieldState() }
    var terminalIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(editing) {
        nameState.setTextAndPlaceCursorAtEnd(editing?.name.orEmpty())
        commandState.setTextAndPlaceCursorAtEnd(editing?.command.orEmpty())
        terminalIndex = if (editing?.terminalType == QuickCommandTerminal.ANDROID) 1 else 0
    }

    val title = stringResource(R.string.quick_commands_title)
    val addTitle = stringResource(R.string.quick_command_add)
    val editTitle = stringResource(R.string.quick_command_edit)
    val nameLabel = stringResource(R.string.quick_command_name)
    val commandLabel = stringResource(R.string.quick_command_command)
    val deleteTitle = stringResource(R.string.quick_command_delete)
    val deleteMessage = stringResource(R.string.quick_command_delete_confirm)
    val terminalTypeLabel = stringResource(R.string.quick_command_terminal_type)
    val terminalLabels = listOf(
        stringResource(R.string.quick_command_terminal_linux),
        stringResource(R.string.quick_command_terminal_android),
    )

    ScaffoldPage(
        title = title,
        onBack = onBack,
        actions = {
            IconButton(onClick = onOpenDaemonTasks) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.DigitalStatistics),
                    contentDescription = stringResource(R.string.daemon_tasks_title),
                    modifier = Modifier.size(20.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            }
            IconButton(
                onClick = {
                    editing = null
                    showEditor = true
                },
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                    contentDescription = addTitle,
                    modifier = Modifier.size(20.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            }
        },
    ) {
        item(key = "quick_commands_list") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                if (commands.isEmpty()) {
                    BasicComponent(
                        title = stringResource(R.string.quick_command_empty),
                        summary = stringResource(R.string.quick_command_empty_hint),
                    )
                } else {
                    commands.forEach { item ->
                        BasicComponent(
                            onClick = {
                                editing = item
                                showEditor = true
                            },
                            enabled = item.enabled,
                            endActions = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button) {
                                                editing = item
                                                showEditor = true
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Edit),
                                            contentDescription = editTitle,
                                            modifier = Modifier.size(18.dp),
                                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button) { pendingDelete = item },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                                            contentDescription = deleteTitle,
                                            modifier = Modifier.size(18.dp),
                                            tint = MiuixTheme.colorScheme.error,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Switch(
                                        checked = item.enabled,
                                        onCheckedChange = { enabled -> QuickCommandStore.setEnabled(item.id, enabled) },
                                        modifier = Modifier.align(Alignment.CenterVertically),
                                    )
                                }
                            },
                        ) {
                            Text(
                                text = item.name,
                                style = MiuixTheme.textStyles.headline1,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${terminalLabels[if (item.terminalType == QuickCommandTerminal.ANDROID) 1 else 0]} · ${item.command}",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            FooterHint(
                text = stringResource(
                    R.string.quick_command_footer_with_path,
                    QuickCommandStore.jsonPath(),
                ),
            )
        }
    }

    GlassDialog(
        show = showEditor,
        backdrop = currentGlassOverlayBackdrop(),
        title = if (editing == null) addTitle else editTitle,
        onDismissRequest = { showEditor = false },
    ) {
        Column {
            GlassTextField(
                state = nameState,
                lineLimits = TextFieldLineLimits.SingleLine,
                label = nameLabel,
                modifier = Modifier.fillMaxWidth(),
            )
            GlassTextField(
                state = commandState,
                lineLimits = TextFieldLineLimits.SingleLine,
                label = commandLabel,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
            GlassDropdownPreference(
                title = terminalTypeLabel,
                items = terminalLabels,
                selectedIndex = terminalIndex,
                backdrop = currentGlassOverlayBackdrop(),
                onSelectedIndexChange = { terminalIndex = it },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
            DialogActions(
                confirmText = stringResource(R.string.action_save),
                confirmEnabled = nameState.text.isNotBlank() && commandState.text.isNotBlank(),
                onCancel = { showEditor = false },
                onConfirm = {
                    val name = nameState.text.toString()
                    val command = commandState.text.toString()
                    val terminalType = if (terminalIndex == 1) {
                        QuickCommandTerminal.ANDROID
                    } else {
                        QuickCommandTerminal.LINUX
                    }
                    val current = editing
                    if (current == null) {
                        QuickCommandStore.add(name, command, terminalType)
                    } else {
                        QuickCommandStore.update(
                            current.copy(name = name, command = command, terminalType = terminalType),
                        )
                    }
                    showEditor = false
                },
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }

    GlassDialog(
        show = pendingDelete != null,
        backdrop = currentGlassOverlayBackdrop(),
        title = deleteTitle,
        summary = deleteMessage,
        onDismissRequest = { pendingDelete = null },
    ) {
        DialogActions(
            confirmText = stringResource(R.string.ui_delete_3755f5),
            destructive = true,
            onCancel = { pendingDelete = null },
            onConfirm = {
                pendingDelete?.let { QuickCommandStore.remove(it.id) }
                pendingDelete = null
            },
        )
    }
}
