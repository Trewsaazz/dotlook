package com.trew.dotlook.core

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import androidx.annotation.Keep
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** The only commands DotLook may run through Shizuku. There is deliberately no way to pass free text. */
sealed class ShellOp(vararg val args: String) {
    class GetSetting(table: String, key: String) : ShellOp("settings", "get", table, key)
    class PutSetting(table: String, key: String, value: String) : ShellOp("settings", "put", table, key, value)
    class DeleteSetting(table: String, key: String) : ShellOp("settings", "delete", table, key)
    class Radio(name: String, on: Boolean) : ShellOp("svc", name, if (on) "enable" else "disable")
    class NightMode(mode: String) : ShellOp("cmd", "uimode", "night", mode)
    data object GetNightMode : ShellOp("cmd", "uimode", "night")
    data object Reboot : ShellOp("svc", "power", "reboot")
    data object PowerOff : ShellOp("svc", "power", "shutdown")
    class Grant(permission: String) : ShellOp("pm", "grant", "com.trew.dotlook", permission)
}

enum class ShellState { NOT_RUNNING, NO_PERMISSION, READY }

/** Client for Shizuku, which runs our small [ShellService] as the adb shell user. */
@Singleton
class Shell @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val _state = MutableStateFlow(ShellState.NOT_RUNNING)
    val state: StateFlow<ShellState> = _state
    private var service: IShellService? = null
    private val lock = Mutex()

    init {
        Shizuku.addBinderReceivedListenerSticky { refresh() }
        Shizuku.addBinderDeadListener { service = null; refresh() }
        Shizuku.addRequestPermissionResultListener { _, _ -> refresh() }
    }

    fun refresh() {
        _state.value = when {
            !Shizuku.pingBinder() || Shizuku.isPreV11() -> ShellState.NOT_RUNNING
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> ShellState.NO_PERMISSION
            else -> ShellState.READY
        }
    }

    fun requestPermission() {
        if (Shizuku.pingBinder()) Shizuku.requestPermission(1)
    }

    /** Runs [op] and returns its output. Throws if Shizuku is unavailable or the command fails. */
    suspend fun run(op: ShellOp): String = withContext(Dispatchers.IO) {
        refresh()
        check(_state.value == ShellState.READY) { "Shizuku is not ready" }
        connect().run(op.args)
    }

    private suspend fun connect(): IShellService = lock.withLock {
        service?.takeIf { it.asBinder().pingBinder() }?.let { return it }
        val result = CompletableDeferred<IShellService>()
        val args = Shizuku.UserServiceArgs(ComponentName(context, ShellService::class.java))
            .processNameSuffix("shell").daemon(false).version(1)
        Shizuku.bindUserService(args, object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                service = IShellService.Stub.asInterface(binder).also { result.complete(it) }
            }
            override fun onServiceDisconnected(name: ComponentName) { service = null }
        })
        withTimeout(10_000) { result.await() }
    }
}

/** Runs inside a separate process started by Shizuku with shell rights. Checks the program name once more. */
@Keep
class ShellService : IShellService.Stub() {
    override fun destroy() = System.exit(0)

    override fun run(args: Array<String>): String {
        require(args.firstOrNull() in ALLOWED) { "Command not allowed" }
        val process = ProcessBuilder(*args).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText().trim()
        if (!process.waitFor(8, TimeUnit.SECONDS)) process.destroy()
        check(process.exitValue() == 0) { output.ifEmpty { "Exit code ${process.exitValue()}" } }
        return output
    }

    private companion object { val ALLOWED = setOf("settings", "svc", "cmd", "pm") }
}
