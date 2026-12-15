package com.example.drakegfx

import android.content.pm.PackageManager
import com.example.drakegfx.storage.Game
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuProvider

internal data class Connection(
    val service: String = "Checking",
    val permission: String = "Unavailable",
    val requestable: Boolean = false,
    val granted: Boolean = false,
    val games: Map<Game, String> = emptyMap()
)

internal class ShizukuConnection(private val packages: PackageManager) {
    private val state = MutableStateFlow(Connection())
    val status = state.asStateFlow()
    private var denied = false
    private val received = Shizuku.OnBinderReceivedListener { refresh() }
    private val dead = Shizuku.OnBinderDeadListener { refresh() }
    private val result = Shizuku.OnRequestPermissionResultListener { code, grant ->
        if (code == REQUEST) {
            denied = grant != PackageManager.PERMISSION_GRANTED
            refresh()
        }
    }

    init {
        Shizuku.addBinderDeadListener(dead)
        Shizuku.addRequestPermissionResultListener(result)
        Shizuku.addBinderReceivedListenerSticky(received)
        refresh()
    }

    fun close() {
        Shizuku.removeBinderReceivedListener(received)
        Shizuku.removeBinderDeadListener(dead)
        Shizuku.removeRequestPermissionResultListener(result)
    }

    @Suppress("DEPRECATION")
    private fun version(name: String): String? = try {
        packages.getPackageInfo(name, 0).versionName ?: "installed"
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    fun refresh() {
        val games = Game.entries.mapNotNull { game ->
            version(game.appId)?.let { game to it }
        }.toMap()
        state.value = try {
            val installed = version(ShizukuProvider.MANAGER_APPLICATION_ID) != null
            val connection = when {
                !Shizuku.pingBinder() -> Connection(if (installed) "Installed • disconnected" else "Not installed")
                Shizuku.isPreV11() -> Connection("Connected • update required")
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> {
                    denied = false
                    Connection("Connected", "Granted", granted = true)
                }
                Shizuku.shouldShowRequestPermissionRationale() ->
                    Connection("Connected", "Denied • allow in Shizuku")
                else -> Connection("Connected", if (denied) "Denied" else "Not granted", true)
            }
            connection.copy(games = games)
        } catch (_: Exception) {
            Connection("Connection unavailable • retry", games = games)
        }
    }

    fun request() {
        refresh()
        if (!state.value.requestable) return
        try {
            Shizuku.requestPermission(REQUEST)
        } catch (_: Exception) {
            refresh()
            if (state.value.requestable) {
                state.value = state.value.copy(permission = "Request failed • retry")
            }
        }
    }

    private companion object {
        const val REQUEST = 421
    }
}
