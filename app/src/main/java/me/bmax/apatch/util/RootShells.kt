package me.bmax.apatch.util

import android.content.Context
import android.util.Log
import com.topjohnwu.superuser.NoShellException
import com.topjohnwu.superuser.Shell
import com.topjohnwu.superuser.io.SuFile
import com.topjohnwu.superuser.nio.ExtendedFile
import com.topjohnwu.superuser.nio.FileSystemManager
import me.bmax.apatch.APApplication
import me.bmax.apatch.BuildConfig
import me.bmax.apatch.apApp
import java.io.Closeable
import java.io.File
import java.io.IOException

private const val TAG = "RootShells"

class RootShellInitializer : Shell.Initializer() {
    override fun onInit(context: Context, shell: Shell): Boolean {
        shell.newJob().add("export PATH=\$PATH:/system_ext/bin:/vendor/bin").exec()
        return true
    }
}

internal object RootShells {
    private val normal = ShellCache(globalMnt = false)
    private val global = ShellCache(globalMnt = true)

    fun create(globalMnt: Boolean, requireRoot: Boolean): Shell =
        createShell(APApplication.superKey, globalMnt, requireRoot)

    fun acquire(globalMnt: Boolean, requireRoot: Boolean): Lease =
        (if (globalMnt) global else normal).acquire(requireRoot)

    fun acquireTemporary(requireRoot: Boolean): Lease {
        val shell = create(globalMnt = false, requireRoot)
        return Lease(shell) { closeShell(shell) }
    }

    fun invalidate() {
        normal.invalidate()
        global.invalidate()
    }

    class Lease(val shell: Shell, private val release: () -> Unit) : Closeable {
        private var users = 1

        @Synchronized
        fun retain(): Lease {
            check(users > 0)
            users++
            return Lease(shell, ::close)
        }

        @Synchronized
        override fun close() {
            if (--users == 0) release()
        }
    }

    private class ShellCache(private val globalMnt: Boolean) {
        private class Entry(val shell: Shell, val superKey: String) {
            var users = 0
        }

        private var cached: Entry? = null

        @Synchronized
        fun acquire(requireRoot: Boolean): Lease {
            val superKey = APApplication.superKey
            val entry = cached?.takeIf {
                it.superKey == superKey && it.shell.isAlive && (!requireRoot || it.shell.isRoot)
            } ?: run {
                // Keep the current shell available if its replacement fails to start.
                val replacement = Entry(createShell(superKey, globalMnt, requireRoot), superKey)
                val old = cached
                cached = replacement
                closeIfUnused(old)
                replacement
            }
            entry.users++
            return Lease(entry.shell) { release(entry) }
        }

        @Synchronized
        fun invalidate() {
            val old = cached
            cached = null
            closeIfUnused(old)
        }

        @Synchronized
        private fun release(entry: Entry) {
            entry.users--
            closeIfUnused(entry)
        }

        private fun closeIfUnused(entry: Entry?) {
            if (entry != null && entry !== cached && entry.users == 0) {
                closeShell(entry.shell)
            }
        }
    }
}

internal inline fun <T> withRootShell(
    globalMnt: Boolean = false,
    requireRoot: Boolean = false,
    block: Shell.() -> T
): T = RootShells.acquire(globalMnt, requireRoot).use { it.shell.block() }

internal fun Shell.suFile(path: String): SuFile = SuFile(path).also { it.shell = this }

internal fun Shell.openSuFile(path: String): ExtendedFile =
    if (isRoot) suFile(path) else FileSystemManager.getLocal().getFile(path)

private fun createShell(superKey: String, globalMnt: Boolean, requireRoot: Boolean): Shell {
    Shell.enableVerboseLogging = BuildConfig.DEBUG
    val builder = Shell.Builder.create().setInitializers(RootShellInitializer::class.java)

    if (!globalMnt) {
        builder.buildRootShell("su", "su")?.let { return it }
    }

    val apd = File(apApp.applicationInfo.nativeLibraryDir, "libapd.so").absolutePath
    val command = buildList {
        add(apd)
        // Legacy installs may still need the saved SuperKey during upgrade.
        if (superKey.isNotEmpty() && superKey != "su") {
            add("--superkey=$superKey")
        }
        add("manager-shell")
        if (globalMnt) add("--global-mnt")
    }
    builder.buildRootShell("apd", *command.toTypedArray())?.let { return it }

    if (globalMnt) throw NoShellException("Global mount namespace shell is not available")
    if (requireRoot) throw NoShellException("Root shell is not available")
    return builder.build("sh")
}

private fun Shell.Builder.buildRootShell(name: String, vararg command: String): Shell? {
    val shell = try {
        build(*command)
    } catch (_: NoShellException) {
        Log.d(TAG, "$name shell failed to start")
        return null
    }
    if (shell.isRoot && shell.isAlive) return shell
    closeShell(shell)
    Log.d(TAG, "$name shell did not provide root")
    return null
}

private fun closeShell(shell: Shell) {
    try {
        shell.close()
    } catch (error: IOException) {
        Log.w(TAG, "Failed to close shell", error)
    }
}
