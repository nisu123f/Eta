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
import androidx.compose.foundation.text.input.clearText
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
import io.github.mangi.eta.agent.terminal.TerminalEnvironment
import io.github.mangi.eta.agent.terminal.TerminalRuntime
import io.github.mangi.eta.ui.components.DialogActions
import io.github.mangi.eta.ui.components.FooterHint
import io.github.mangi.eta.ui.components.ScaffoldPage
import io.github.mangi.eta.ui.components.currentGlassOverlayBackdrop
import io.github.mangi.eta.ui.state.DaemonTaskUi
import io.github.mangi.eta.ui.state.UserTerminalStore
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 常驻后台任务管理：手动创建、查看日志、停止与重启。 */
@Composable
internal fun DaemonTasksScreen(
    store: UserTerminalStore,
    onBack: () -> Unit,
) {
    val state by store.uiState.collectAsStateWithLifecycle()
    var showEditor by remember { mutableStateOf(false) }
    var logTarget by remember { mutableStateOf<DaemonTaskUi?>(null) }
    var logs by remember { mutableStateOf("") }

    val nameState = remember { TextFieldState() }
    val commandState = remember { TextFieldState() }
    val cwdState = remember { TextFieldState() }
    var environmentIndex by remember { mutableIntStateOf(0) }
    var identityIndex by remember { mutableIntStateOf(0) }

    val environmentOptions = listOf(
        stringResource(R.string.daemon_env_android),
        stringResource(R.string.daemon_env_linux),
    )
    val identityOptions = listOf(
        stringResource(R.string.daemon_task_identity_user),
        stringResource(R.string.daemon_task_identity_root),
    )
    val environmentValues = listOf(TerminalEnvironment.ANDROID, state.linuxEnvironment)
    val identityValues = listOf("user", "root")

    LaunchedEffect(Unit) {
        store.refreshDaemonTasks()
    }
    LaunchedEffect(state.daemonActionMessage) {
        state.daemonActionMessage?.let { store.consumeDaemonActionMessage() }
    }

    ScaffoldPage(
        title = stringResource(R.string.daemon_tasks_title),
        onBack = onBack,
        actions = {
            IconButton(onClick = {
                nameState.clearText()
                commandState.clearText()
                cwdState.clearText()
                environmentIndex = 0
                identityIndex = 0
                showEditor = true
            }) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                    contentDescription = stringResource(R.string.daemon_task_create),
                    modifier = Modifier.size(20.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            }
        },
    ) {
        item(key = "daemon_tasks") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                if (state.daemonTasks.isEmpty()) {
                    BasicComponent(
                        title = stringResource(R.string.daemon_task_empty),
                        summary = stringResource(R.string.daemon_task_hint),
                    )
                } else {
                    state.daemonTasks.forEach { task ->
                        BasicComponent(
                            onClick = {
                                logTarget = task
                                logs = ""
                            },
                            endActions = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button) { store.restartDaemonTask(task) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                                            contentDescription = stringResource(R.string.daemon_task_restart),
                                            modifier = Modifier.size(18.dp),
                                            tint = MiuixTheme.colorScheme.primary,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button) { store.stopDaemonTask(task.id) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                                            contentDescription = stringResource(R.string.daemon_task_stop),
                                            modifier = Modifier.size(18.dp),
                                            tint = MiuixTheme.colorScheme.error,
                                        )
                                    }
                                }
                            },
                        ) {
                            Text(
                                text = task.description.ifBlank { task.command },
                                style = MiuixTheme.textStyles.headline1,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${if (task.running) "●" else "○"} ${task.environment.wireName} · ${task.id} · ${task.command}",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            FooterHint(text = stringResource(R.string.daemon_task_hint))
        }
    }

    GlassDialog(
        show = showEditor,
        backdrop = currentGlassOverlayBackdrop(),
        title = stringResource(R.string.daemon_task_create),
        onDismissRequest = { showEditor = false },
    ) {
        Column {
            GlassTextField(
                state = nameState,
                lineLimits = TextFieldLineLimits.SingleLine,
                label = stringResource(R.string.daemon_task_name),
                modifier = Modifier.fillMaxWidth(),
            )
            GlassTextField(
                state = commandState,
                lineLimits = TextFieldLineLimits.SingleLine,
                label = stringResource(R.string.daemon_task_command),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
            GlassTextField(
                state = cwdState,
                lineLimits = TextFieldLineLimits.SingleLine,
                label = stringResource(R.string.daemon_task_cwd),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
            GlassDropdownPreference(
                title = stringResource(R.string.daemon_task_environment),
                items = environmentOptions,
                selectedIndex = environmentIndex,
                backdrop = currentGlassOverlayBackdrop(),
                onSelectedIndexChange = { environmentIndex = it },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
            GlassDropdownPreference(
                title = stringResource(R.string.daemon_task_identity),
                items = identityOptions,
                selectedIndex = identityIndex,
                backdrop = currentGlassOverlayBackdrop(),
                onSelectedIndexChange = { identityIndex = it },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
            DialogActions(
                confirmText = stringResource(R.string.daemon_task_create),
                confirmEnabled = commandState.text.isNotBlank(),
                onCancel = { showEditor = false },
                onConfirm = {
                    val environment = environmentValues.getOrNull(environmentIndex) ?: TerminalEnvironment.ANDROID
                    val defaultCwd = if (environment == TerminalEnvironment.ANDROID) {
                        TerminalRuntime.userWorkspacePath
                    } else {
                        "/workspace"
                    }
                    store.startDaemonTask(
                        command = commandState.text.toString(),
                        cwd = cwdState.text.toString().ifBlank { defaultCwd },
                        identity = identityValues.getOrNull(identityIndex) ?: "user",
                        environment = environment,
                        description = nameState.text.toString(),
                    )
                    showEditor = false
                },
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }

    GlassDialog(
        show = logTarget != null,
        backdrop = currentGlassOverlayBackdrop(),
        title = stringResource(R.string.daemon_task_logs),
        summary = logs.ifBlank { stringResource(R.string.terminal_daemon_logs_empty) },
        onDismissRequest = { logTarget = null },
    ) {
        LaunchedEffect(logTarget?.id) {
            logTarget?.let { logs = store.daemonLogs(it.id) }
        }
        DialogActions(
            confirmText = stringResource(R.string.daemon_task_restart),
            onCancel = { logTarget = null },
            onConfirm = {
                logTarget?.let { store.restartDaemonTask(it) }
                logTarget = null
            },
        )
    }
}
