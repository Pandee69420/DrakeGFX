package com.example.drakegfx

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import androidx.annotation.Keep
import com.example.drakegfx.storage.AssetDirectory
import com.example.drakegfx.storage.Game
import com.example.drakegfx.storage.GameAssets
import rikka.shizuku.Shizuku
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/** Shizuku UserService, no Android service export or general-purpose file interface. */
@Keep
class ResourceService : IResourceService.Stub() {
    override fun destroy() = exitProcess(0)

    private fun directory(appId: String): AssetDirectory {
        val game = Game.entries.single { it.appId == appId }
        return AssetDirectory(File(game.destination))
    }

    override fun inspect(appId: String, path: String, backup: ParcelFileDescriptor?): String =
        backup?.let { ParcelFileDescriptor.AutoCloseOutputStream(it) }.use {
            directory(appId).read(path, it)
        }

    override fun replace(
        appId: String, path: String, expected: String, desired: String, source: ParcelFileDescriptor?
    ) {
        source?.let { ParcelFileDescriptor.AutoCloseInputStream(it) }.use {
            directory(appId).write(path, expected, desired, it)
        }
    }
}

private class RemoteAssets(private val service: IResourceService, private val game: Game) : GameAssets {
    override fun inspect(path: String, backup: File?): String {
        val mode = ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_CREATE or
            ParcelFileDescriptor.MODE_TRUNCATE
        return backup?.let { ParcelFileDescriptor.open(it, mode) }.use {
            service.inspect(game.appId, path, it)
        }
    }

    override fun replace(path: String, expected: String, desired: String, source: File?) {
        source?.let { ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_ONLY) }.use {
            service.replace(game.appId, path, expected, desired, it)
        }
    }
}

// Called only from the serialized IO worker. Shizuku dispatches service callbacks on main.
internal fun <T> withGameAccess(context: Context, game: Game, action: (GameAssets) -> T): T {
    check(Shizuku.pingBinder() && !Shizuku.isPreV11() &&
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
        "Connect Shizuku and grant access first"
    }
    val args = Shizuku.UserServiceArgs(ComponentName(context, ResourceService::class.java))
        .daemon(false).processNameSuffix("resources").version(1)
    val ready = CountDownLatch(1)
    var binder: IBinder? = null
    val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            binder = service
            ready.countDown()
        }
        override fun onServiceDisconnected(name: ComponentName) {
            ready.countDown()
        }
    }
    Shizuku.bindUserService(args, connection)
    try {
        check(ready.await(15, TimeUnit.SECONDS) && binder?.pingBinder() == true) {
            "Shizuku file service unavailable"
        }
        return action(RemoteAssets(IResourceService.Stub.asInterface(binder), game))
    } finally {
        runCatching { Shizuku.unbindUserService(args, connection, true) }
    }
}
