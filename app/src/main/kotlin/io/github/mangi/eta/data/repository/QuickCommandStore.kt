package io.github.mangi.eta.data.repository

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** 快捷指令执行所在的终端环境。 */
@Serializable
enum class QuickCommandTerminal {
    LINUX,
    ANDROID,
}

/** 用户自定义的终端快捷指令；执行时不经过大模型。 */
@Serializable
data class QuickCommand(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val command: String,
    val terminalType: QuickCommandTerminal = QuickCommandTerminal.LINUX,
    val enabled: Boolean = true,
)

/**
 * 快捷指令的本地持久化与增删改查。
 * 数据以可读 JSON 文件保存，便于手工维护或用大模型协助更新。
 */
internal object QuickCommandStore {
    private const val FILE_NAME = "quick_commands.json"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }
    private val _commands = MutableStateFlow<List<QuickCommand>>(emptyList())
    val commands: StateFlow<List<QuickCommand>> = _commands.asStateFlow()

    private var file: File? = null

    /** 返回 JSON 文件的绝对路径，便于通过 adb 拉取或让大模型修改。 */
    fun jsonPath(): String = file?.absolutePath.orEmpty()

    fun init(context: Context) {
        if (file != null) return
        val target = File(context.applicationContext.filesDir, FILE_NAME)
        file = target
        if (!target.exists()) {
            _commands.value = defaultCommands()
            persist()
            return
        }
        _commands.value = try {
            json.decodeFromString<List<QuickCommand>>(target.readText())
        } catch (_: Exception) {
            defaultCommands().also { persist() }
        }
    }

    fun add(name: String, command: String, terminalType: QuickCommandTerminal) {
        val cleanName = name.trim()
        val cleanCommand = command.trim()
        if (cleanName.isEmpty() || cleanCommand.isEmpty()) return
        _commands.value = _commands.value + QuickCommand(
            name = cleanName,
            command = cleanCommand,
            terminalType = terminalType,
        )
        persist()
    }

    fun update(item: QuickCommand) {
        val cleanName = item.name.trim()
        val cleanCommand = item.command.trim()
        if (cleanName.isEmpty() || cleanCommand.isEmpty()) return
        _commands.value = _commands.value.map { current ->
            if (current.id == item.id) {
                current.copy(
                    name = cleanName,
                    command = cleanCommand,
                    terminalType = item.terminalType,
                    enabled = item.enabled,
                )
            } else current
        }
        persist()
    }

    fun remove(id: String) {
        _commands.value = _commands.value.filterNot { it.id == id }
        persist()
    }

    fun setEnabled(id: String, enabled: Boolean) {
        _commands.value = _commands.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
        persist()
    }

    private fun persist() {
        file?.writeText(json.encodeToString(_commands.value))
    }

    private fun defaultCommands() = listOf(
        QuickCommand(name = "列出文件", command = "ls -la", terminalType = QuickCommandTerminal.LINUX),
        QuickCommand(name = "当前目录", command = "pwd", terminalType = QuickCommandTerminal.LINUX),
        QuickCommand(name = "系统信息", command = "uname -a", terminalType = QuickCommandTerminal.LINUX),
        QuickCommand(name = "安卓进程", command = "ps -A", terminalType = QuickCommandTerminal.ANDROID),
    )
}
