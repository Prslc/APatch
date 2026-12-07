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
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

private const val TAG = "RootShells"
private const val GLOBAL_SHELL_READY = "APATCH_GLOBAL_SHELL_READY"
private const val GLOBAL_SHELL_COMMAND =
    "if [ /proc/\$\$/ns/mnt -ef /proc/1/ns/mnt ]; then echo $GLOBAL_SHELL_READY; " +
        "else exec /system/bin/nsenter --mount=/proc/1/ns/mnt -- /system/bin/sh -c " +
        "'[ /proc/\$\$/ns/mnt -ef /proc/1/ns/mnt ] || exit 1; " +
        "echo $GLOBAL_SHELL_READY; exec /system/bin/sh'; fi\n"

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
    val contextArgs = arrayOf("-Z", APApplication.MAGISK_SCONTEXT)
    val commands = listOf(
        "APatch" to arrayOf(APApplication.SUPERCMD, superKey, *contextArgs),
        "su" to if (globalMnt) arrayOf("su", "-mm") else arrayOf("su")
    )

    for ((name, command) in commands) {
        val shell = try {
            builder.build(*command)
        } catch (_: NoShellException) {
            Log.d(TAG, "$name shell failed to start")
            continue
        }
        var usable = false
        try {
            usable = shell.isRoot && shell.isAlive &&
                (!globalMnt || shell.enterGlobalMountNamespace())
            if (usable) return shell
        } finally {
            if (!usable) closeShell(shell)
        }
        Log.d(TAG, "$name shell did not provide the requested root shell")
    }

    if (globalMnt) throw NoShellException("Global mount namespace shell is not available")
    if (requireRoot) throw NoShellException("Root shell is not available")
    return builder.build("sh")
}

private fun Shell.enterGlobalMountNamespace(): Boolean {
    // Wait for the new shell before handing its streams back to libsu.
    val task = FutureTask {
        var entered = false
        execTask { stdin, stdout, _ ->
            stdin.write(GLOBAL_SHELL_COMMAND.toByteArray())
            stdin.flush()
            entered = stdout.bufferedReader().readLine() == GLOBAL_SHELL_READY
        }
        entered
    }
    Shell.EXECUTOR.execute(task)
    return try {
        task.get(10, TimeUnit.SECONDS)
    } catch (error: InterruptedException) {
        task.cancel(true)
        Thread.currentThread().interrupt()
        throw NoShellException("Interrupted while entering the global mount namespace", error)
    } catch (error: ExecutionException) {
        Log.d(TAG, "Could not enter the global mount namespace", error)
        false
    } catch (_: TimeoutException) {
        task.cancel(true)
        Log.d(TAG, "Timed out entering the global mount namespace")
        false
    }
}

private fun closeShell(shell: Shell) {
    try {
        shell.close()
    } catch (error: IOException) {
        Log.w(TAG, "Failed to close shell", error)
    }
}
