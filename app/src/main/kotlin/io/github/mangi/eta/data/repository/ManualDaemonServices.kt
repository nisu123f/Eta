package io.github.mangi.eta.data.repository

import android.content.Context
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.terminal.DaemonStartResult
import io.github.mangi.eta.agent.terminal.DetachedTaskStatus
import io.github.mangi.eta.agent.terminal.DetachedTaskSupervisor
import io.github.mangi.eta.agent.terminal.LinuxExecutionBackend
import io.github.mangi.eta.agent.terminal.TerminalEnvironment
import io.github.mangi.eta.agent.terminal.TerminalRuntime
import io.github.mangi.eta.agent.terminal.isLinux
import io.github.mangi.eta.agent.terminal.linux.LinuxEnvironmentPaths
import io.github.mangi.eta.agent.terminal.linux.SharedFolderMounts
import io.github.mangi.eta.agent.terminal.terminalEnvironment
import io.github.mangi.eta.core.AndroidAgentLogger
import io.github.mangi.eta.ui.components.ansiPlainText
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 手动后台服务所选终端类型；linux 会自动落到用户当前选中的 Linux 发行版。 */
@Serializable
internal enum class ManualDaemonEnvironment {
    ANDROID,
    LINUX,
}

/** 用户手动创建的常驻后台服务配置，独立于 Agent 自动生成的 daemon 任务。 */
@Serializable
internal data class ManualDaemonService(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val command: String,
    val cwd: String = "",
    val environment: ManualDaemonEnvironment = ManualDaemonEnvironment.ANDROID,
    val identity: String = "user",
    val startOnAppLaunch: Boolean = false,
)

internal data class ManualDaemonUi(
    val config: ManualDaemonService,
    val running: Boolean,
    val taskId: String? = null,
    val startedAt: Long? = null,
)

/**
 * 手动常驻服务的配置与单例运行管理。
 * 每个服务对应一个稳定的 [ManualDaemonService.id]，底层 daemon 记录携带同一 manual_id，
 * 因此开关启停不会重复拉起进程，也不会把 Agent 生成的任务混进列表。
 */
internal object ManualDaemonServices {
    private const val FILE_NAME = "manual_daemon_services.json"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val operationLocks = ConcurrentHashMap<String, Any>()

    private val _services = MutableStateFlow<List<ManualDaemonService>>(emptyList())
    val services: StateFlow<List<ManualDaemonService>> = _services.asStateFlow()

    private val _items = MutableStateFlow<List<ManualDaemonUi>>(emptyList())
    val items: StateFlow<List<ManualDaemonUi>> = _items.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var appContext: Context? = null
    private var file: File? = null
    private var supervisor: DetachedTaskSupervisor? = null

    fun jsonPath(): String = file?.absolutePath.orEmpty()

    fun init(context: Context) {
        if (file != null) return
        val ctx = context.applicationContext
        appContext = ctx
        val target = File(ctx.filesDir, FILE_NAME)
        file = target
        supervisor = DetachedTaskSupervisor(
            logger = AndroidAgentLogger,
            recordsFile = DetachedTaskSupervisor.defaultRecordsFile(ctx),
            linuxRootfsPathProvider = { environment ->
                environment.linuxDistribution?.let { distribution ->
                    LinuxEnvironmentPaths.rootfsDir(ctx, distribution).absolutePath
                }
            },
            linuxSharedMountsProvider = { SharedFolderMounts.current() },
        )
        _services.value = try {
            if (target.exists()) json.decodeFromString<List<ManualDaemonService>>(target.readText())
            else emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        refresh()
    }

    fun consumeMessage() {
        _message.value = null
    }

    /** 随 App 启动那些被标记为自动启动的服务；已在运行的会跳过，保证单例。 */
    fun startOnAppLaunch() {
        val ctx = appContext ?: return
        init(ctx)
        _services.value.filter { it.startOnAppLaunch }.forEach { start(it.id) }
    }

    fun add(
        name: String,
        command: String,
        cwd: String,
        environment: ManualDaemonEnvironment,
        identity: String,
        startOnAppLaunch: Boolean,
    ) {
        val cleanName = name.trim()
        val cleanCommand = command.trim()
        if (cleanName.isEmpty() || cleanCommand.isEmpty()) return
        val config = ManualDaemonService(
            name = cleanName,
            command = cleanCommand,
            cwd = cwd.trim(),
            environment = environment,
            identity = identity.ifBlank { recommendedIdentity(environment) },
            startOnAppLaunch = startOnAppLaunch,
        )
        _services.value = _services.value + config
        persist()
        refresh()
        start(config.id)
    }

    fun update(updated: ManualDaemonService) {
        val cleanName = updated.name.trim()
        val cleanCommand = updated.command.trim()
        if (cleanName.isEmpty() || cleanCommand.isEmpty()) return
        val current = _services.value.firstOrNull { it.id == updated.id } ?: return
        val config = current.copy(
            name = cleanName,
            command = cleanCommand,
            cwd = updated.cwd.trim(),
            environment = updated.environment,
            identity = updated.identity.ifBlank { recommendedIdentity(updated.environment) },
            startOnAppLaunch = updated.startOnAppLaunch,
        )
        _services.value = _services.value.map { if (it.id == config.id) config else it }
        persist()
        val wasRunning = _items.value.firstOrNull { it.config.id == config.id }?.running == true
        if (wasRunning) {
            scope.launch {
                withContext(Dispatchers.IO) {
                    synchronized(lockFor(config.id)) {
                        stopAllTasksLocked(config.id)
                        startLocked(config)
                    }
                }
                refresh()
            }
        } else {
            refresh()
        }
    }

    fun setStartOnAppLaunch(id: String, enabled: Boolean) {
        _services.value = _services.value.map {
            if (it.id == id) it.copy(startOnAppLaunch = enabled) else it
        }
        persist()
        refresh()
    }

    fun remove(id: String) {
        scope.launch {
            withContext(Dispatchers.IO) {
                synchronized(lockFor(id)) { stopAllTasksLocked(id) }
            }
            _services.value = _services.value.filterNot { it.id == id }
            persist()
            refresh()
        }
    }

    fun setRunning(id: String, running: Boolean) {
        if (running) start(id) else stop(id)
    }

    /** 启动服务；如果已有同 ID 的运行实例则直接复用，不重复拉起进程。 */
    fun start(id: String) {
        val config = _services.value.firstOrNull { it.id == id } ?: return
        scope.launch {
            val message = withContext(Dispatchers.IO) {
                synchronized(lockFor(id)) { startLocked(config) }
            }
            if (message != null) _message.value = message
            refresh()
        }
    }

    fun stop(id: String) {
        scope.launch {
            withContext(Dispatchers.IO) {
                synchronized(lockFor(id)) { stopAllTasksLocked(id) }
            }
            refresh()
        }
    }

    fun refresh() {
        scope.launch {
            val statuses = withContext(Dispatchers.IO) {
                supervisor?.list().orEmpty()
            }
            val byManualId = statuses.groupBy { it.task.manualId }
            _items.value = _services.value.map { config ->
                val matching = byManualId[config.id].orEmpty()
                val runningStatus = matching.firstOrNull { it.running }
                ManualDaemonUi(
                    config = config,
                    running = runningStatus != null,
                    taskId = runningStatus?.task?.id ?: matching.firstOrNull()?.task?.id,
                    startedAt = runningStatus?.task?.startedAt,
                )
            }
        }
    }

    suspend fun logs(id: String): String = withContext(Dispatchers.IO) {
        val sup = supervisor ?: return@withContext ""
        val taskId = sup.list().firstOrNull { it.task.manualId == id }?.task?.id
            ?: return@withContext appContext?.getString(R.string.terminal_daemon_logs_empty).orEmpty()
        val result = sup.readLogs(taskId)
        when {
            result.ok && result.text.isBlank() ->
                appContext?.getString(R.string.terminal_daemon_logs_empty).orEmpty()
            result.ok -> ansiPlainText(result.text.trimEnd())
            else -> result.message.ifBlank {
                appContext?.getString(R.string.terminal_daemon_logs_empty).orEmpty()
            }
        }
    }

    /** 返回创建服务时的推荐身份，避免选到与 Linux 后端冲突的组合。 */
    fun recommendedIdentity(environment: ManualDaemonEnvironment): String {
        val ctx = appContext ?: return "user"
        val resolved = resolvedEnvironment(environment)
        return if (resolved.isLinux) {
            val rootfs = resolved.linuxDistribution?.let {
                LinuxEnvironmentPaths.rootfsDir(ctx, it).absolutePath
            }
            if (LinuxEnvironmentPaths.backendOf(rootfs) == LinuxExecutionBackend.PROOT) "user" else "root"
        } else if (TerminalRuntime.rootAvailable) {
            "root"
        } else {
            "user"
        }
    }

    private fun resolvedEnvironment(environment: ManualDaemonEnvironment): TerminalEnvironment =
        if (environment == ManualDaemonEnvironment.LINUX) {
            LinuxEnvironmentSettingsRepository.current(appContext ?: return TerminalEnvironment.DEBIAN)
                .terminalEnvironment
        } else {
            TerminalEnvironment.ANDROID
        }

    private fun resolvedCwd(config: ManualDaemonService): String {
        val requested = config.cwd.trim()
        if (requested.isNotEmpty()) return requested
        val env = resolvedEnvironment(config.environment)
        val identity = config.identity.ifBlank { recommendedIdentity(config.environment) }
        return when {
            env.isLinux -> TerminalRuntime.LINUX_WORKSPACE_PATH
            identity == "root" -> TerminalRuntime.ROOT_WORKSPACE_PATH
            else -> TerminalRuntime.userWorkspacePath
        }
    }

    private fun startLocked(config: ManualDaemonService): String? {
        val sup = supervisor ?: return "后台任务宿主不可用"
        val existing = sup.list().filter { it.task.manualId == config.id }
        if (existing.any { it.running }) return null
        existing.forEach { sup.stop(it.task.id) }
        val result = sup.start(
            command = config.command,
            cwd = resolvedCwd(config),
            identity = config.identity.ifBlank { recommendedIdentity(config.environment) },
            environment = resolvedEnvironment(config.environment),
            description = config.name,
            manualId = config.id,
        )
        return when (result) {
            is DaemonStartResult.Started -> null
            is DaemonStartResult.Failed -> result.message
        }
    }

    private fun stopAllTasksLocked(id: String) {
        val sup = supervisor ?: return
        sup.list().filter { it.task.manualId == id }.forEach { status: DetachedTaskStatus ->
            sup.stop(status.task.id)
        }
    }

    private fun lockFor(id: String): Any = operationLocks.computeIfAbsent(id) { Any() }

    private fun persist() {
        file?.writeText(json.encodeToString(_services.value))
    }
}
