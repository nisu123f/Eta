package io.github.mangi.eta.ui.screens.terminal

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import io.github.mangi.eta.R
import io.github.mangi.eta.data.repository.ManualDaemonEnvironment
import io.github.mangi.eta.data.repository.ManualDaemonService
import io.github.mangi.eta.data.repository.ManualDaemonServices
import io.github.mangi.eta.data.repository.ManualDaemonUi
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
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 手动常驻后台服务管理：单例启停开关、查看日志、随应用启动与配置维护。 */
@Composable
internal fun DaemonTasksScreen(
    onBack: () -> Unit,
) {
    val items by ManualDaemonServices.items.collectAsStateWithLifecycle(initialValue = emptyList())
    val actionMessage by ManualDaemonServices.message.collectAsStateWithLifecycle(initialValue = null)
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ManualDaemonService?>(null) }
    var detailTarget by remember { mutableStateOf<ManualDaemonUi?>(null) }
    var logs by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<ManualDaemonService?>(null) }

    val nameState = remember { TextFieldState() }
    val commandState = remember { TextFieldState() }
    val cwdState = remember { TextFieldState() }
    var environmentIndex by remember { mutableIntStateOf(0) }
    var identityIndex by remember { mutableIntStateOf(0) }
    var autoStart by remember { mutableStateOf(false) }

    val environmentOptions = listOf(
        stringResource(R.string.daemon_env_android),
        stringResource(R.string.daemon_env_linux),
    )
    val identityOptions = listOf(
        stringResource(R.string.daemon_task_identity_user),
        stringResource(R.string.daemon_task_identity_root),
    )
    val environmentValues = listOf(ManualDaemonEnvironment.ANDROID, ManualDaemonEnvironment.LINUX)
    val identityValues = listOf("user", "root")

    LaunchedEffect(Unit) {
        ManualDaemonServices.refresh()
    }
    LaunchedEffect(actionMessage) {
        if (actionMessage != null) {
            delay(5_000)
            ManualDaemonServices.consumeMessage()
        }
    }

    fun openEditor(config: ManualDaemonService?) {
        editing = config
        nameState.setTextAndPlaceCursorAtEnd(config?.name.orEmpty())
        commandState.setTextAndPlaceCursorAtEnd(config?.command.orEmpty())
        cwdState.setTextAndPlaceCursorAtEnd(config?.cwd.orEmpty())
        environmentIndex = environmentValues.indexOf(config?.environment ?: ManualDaemonEnvironment.ANDROID).coerceAtLeast(0)
        identityIndex = identityValues.indexOf(config?.identity.orEmpty()).coerceAtLeast(0)
        autoStart = config?.startOnAppLaunch == true
        showEditor = true
    }

    ScaffoldPage(
        title = stringResource(R.string.daemon_tasks_title),
        onBack = onBack,
        actions = {
            IconButton(onClick = { openEditor(null) }) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                    contentDescription = stringResource(R.string.daemon_task_create),
                    modifier = Modifier.size(20.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            }
        },
    ) {
        if (actionMessage != null) {
            item(key = "daemon_action_message") {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 12.dp),
                ) {
                    BasicComponent(title = actionMessage.orEmpty())
                }
            }
        }
        item(key = "daemon_tasks") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
            ) {
                if (items.isEmpty()) {
                    BasicComponent(
                        title = stringResource(R.string.daemon_task_empty),
                        summary = stringResource(R.string.daemon_task_hint),
                    )
                } else {
                    items.forEach { item ->
                        val envLabel = environmentOptions[
                            environmentValues.indexOf(item.config.environment).coerceAtLeast(0)
                        ]
                        val autoStartSuffix = if (item.config.startOnAppLaunch) {
                            " · ${stringResource(R.string.daemon_task_autostart)}"
                        } else ""
                        BasicComponent(
                            onClick = {
                                detailTarget = item
                                logs = ""
                            },
                            endActions = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = item.running,
                                        onCheckedChange = { enabled ->
                                            ManualDaemonServices.setRunning(item.config.id, enabled)
                                        },
                                    )
                                }
                            },
                        ) {
                            Text(
                                text = item.config.name,
                                style = MiuixTheme.textStyles.headline1,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${if (item.running) "●" else "○"} $envLabel · ${item.config.command}$autoStartSuffix",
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
                    R.string.daemon_task_footer_with_path,
                    ManualDaemonServices.jsonPath(),
                ),
            )
        }
    }

    GlassDialog(
        show = showEditor,
        backdrop = currentGlassOverlayBackdrop(),
        title = if (editing == null) {
            stringResource(R.string.daemon_task_create)
        } else {
            stringResource(R.string.daemon_task_edit)
        },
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
            SwitchPreference(
                title = stringResource(R.string.daemon_task_autostart),
                summary = stringResource(R.string.daemon_task_autostart_summary),
                checked = autoStart,
                onCheckedChange = { autoStart = it },
            )
            DialogActions(
                confirmText = stringResource(if (editing == null) R.string.daemon_task_create else R.string.action_save),
                confirmEnabled = nameState.text.isNotBlank() && commandState.text.isNotBlank(),
                onCancel = { showEditor = false },
                onConfirm = {
                    val environment = environmentValues.getOrNull(environmentIndex)
                        ?: ManualDaemonEnvironment.ANDROID
                    val identity = identityValues.getOrNull(identityIndex)
                        ?: ManualDaemonServices.recommendedIdentity(environment)
                    val current = editing
                    if (current == null) {
                        ManualDaemonServices.add(
                            name = nameState.text.toString(),
                            command = commandState.text.toString(),
                            cwd = cwdState.text.toString(),
                            environment = environment,
                            identity = identity,
                            startOnAppLaunch = autoStart,
                        )
                    } else {
                        ManualDaemonServices.update(
                            current.copy(
                                name = nameState.text.toString(),
                                command = commandState.text.toString(),
                                cwd = cwdState.text.toString(),
                                environment = environment,
                                identity = identity,
                                startOnAppLaunch = autoStart,
                            ),
                        )
                    }
                    showEditor = false
                },
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }

    GlassDialog(
        show = detailTarget != null,
        backdrop = currentGlassOverlayBackdrop(),
        title = detailTarget?.config?.name.orEmpty(),
        summary = logs.ifBlank { stringResource(R.string.terminal_daemon_logs_empty) },
        onDismissRequest = { detailTarget = null },
    ) {
        detailTarget?.let { target ->
            Column {
                SwitchPreference(
                    title = stringResource(R.string.daemon_task_autostart),
                    summary = stringResource(R.string.daemon_task_autostart_summary),
                    checked = target.config.startOnAppLaunch,
                    onCheckedChange = { enabled ->
                        ManualDaemonServices.setStartOnAppLaunch(target.config.id, enabled)
                    },
                )
                DialogActions(
                    confirmText = stringResource(R.string.action_edit),
                    cancelText = stringResource(R.string.action_delete),
                    onCancel = {
                        pendingDelete = target.config
                        detailTarget = null
                    },
                    onConfirm = {
                        val config = target.config
                        detailTarget = null
                        openEditor(config)
                    },
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
        LaunchedEffect(detailTarget?.config?.id) {
            detailTarget?.let { logs = ManualDaemonServices.logs(it.config.id) }
        }
    }

    GlassDialog(
        show = pendingDelete != null,
        backdrop = currentGlassOverlayBackdrop(),
        title = stringResource(R.string.daemon_task_delete),
        summary = stringResource(R.string.daemon_task_delete_confirm),
        onDismissRequest = { pendingDelete = null },
    ) {
        DialogActions(
            confirmText = stringResource(R.string.action_delete),
            destructive = true,
            onCancel = { pendingDelete = null },
            onConfirm = {
                pendingDelete?.let { ManualDaemonServices.remove(it.id) }
                pendingDelete = null
            },
        )
    }
}
