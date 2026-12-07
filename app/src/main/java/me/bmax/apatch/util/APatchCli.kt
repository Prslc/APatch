package me.bmax.apatch.util

import android.content.ContentResolver
import android.content.Context
import android.os.Environment
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.provider.OpenableColumns
import android.system.Os
import android.util.Log
import com.topjohnwu.superuser.CallbackList
import com.topjohnwu.superuser.Shell
import com.topjohnwu.superuser.ShellUtils
import me.bmax.apatch.APApplication
import me.bmax.apatch.R
import me.bmax.apatch.apApp
import me.bmax.apatch.ui.navigation.MODULE_TYPE
import java.io.File
import java.util.Properties

private const val TAG = "APatchCli"

/** Reboot destinations offered by the reboot menus. */
enum class RebootMode(val labelRes: Int, val reason: String) {
    NORMAL(R.string.reboot, ""),
    SOFT(R.string.reboot_soft, "soft_reboot"),
    RECOVERY(R.string.reboot_recovery, "recovery"),
    BOOTLOADER(R.string.reboot_bootloader, "bootloader"),
    DOWNLOAD(R.string.reboot_download, "download"),
    EDL(R.string.reboot_edl, "edl"),
}

val dataDir: String
    get() = Environment.getDataDirectory().absolutePath

@JvmOverloads
fun createRootShell(globalMnt: Boolean = false, requireRoot: Boolean = false): Shell =
    RootShells.create(globalMnt, requireRoot)

inline fun <T> withNewRootShell(
    globalMnt: Boolean = false,
    block: Shell.() -> T
): T = createRootShell(globalMnt).use(block)

fun rootAvailable(): Boolean = withRootShell { isRoot }

fun shellForResult(shell: Shell, vararg cmds: String): Shell.Result {
    val out = ArrayList<String>()
    val err = ArrayList<String>()
    return shell.newJob().add(*cmds).to(out, err).exec()
}

fun rootShellForResult(vararg cmds: String): Shell.Result {
    val out = ArrayList<String>()
    val err = ArrayList<String>()
    return withRootShell { newJob().add(*cmds).to(out, err).exec() }
}

fun execApd(args: String, newShell: Boolean = false): Boolean {
    return if (newShell) {
        withNewRootShell {
            ShellUtils.fastCmdResult(this, "${APApplication.APD_PATH} $args")
        }
    } else {
        withRootShell { ShellUtils.fastCmdResult(this, "${APApplication.APD_PATH} $args") }
    }
}

fun listModules(): String = withRootShell {
    val out = newJob().add("${APApplication.APD_PATH} module list").to(ArrayList(), null).exec().out
    out.joinToString("\n").ifBlank { "[]" }
}

// Devices patched via PATCH_ONLY and flashed manually (e.g. fastboot) never go
// through the patch-completion handoff, so their stock boot backup is still in
// the app-private patch dir. Move it next to apd once root is available;
// idempotent and a no-op when nothing is pending.
fun migrateStockBootBackup() {
    withNewRootShell {
        newJob().add(
            "mkdir -p /data/adb/ap && cp /data/user/*/me.bmax.apatch/patch/ori.img /data/adb/ap/ 2>/dev/null && rm -f /data/user/*/me.bmax.apatch/patch/ori.img; true"
        ).exec()
    }
}

fun hasMetaModule(): Boolean {
    return getMetaModuleImplement() != "None"
}

fun getMetaModuleImplement(): String {
    val name = runCatching {
        withRootShell {
            val metaModuleProp = openSuFile("/data/adb/metamodule/module.prop")
            if (!metaModuleProp.isFile) return@withRootShell "None"

            val prop = Properties()
            metaModuleProp.newInputStream().use { prop.load(it) }
            prop.getProperty("name") ?: "None"
        }
    }.getOrDefault("None")
    Log.i(TAG, "Meta module implement: $name")
    return name
}

fun toggleModule(id: String, enable: Boolean): Boolean {
    val cmd = if (enable) {
        "module enable $id"
    } else {
        "module disable $id"
    }
    val result = execApd(cmd,true)
    Log.i(TAG, "$cmd result: $result")
    return result
}

fun uninstallModule(id: String): Boolean {
    val cmd = "module uninstall $id"
    val result = execApd(cmd,true)
    Log.i(TAG, "uninstall module $id result: $result")
    return result
}

fun undoRemoveModule(id: String): Boolean {
    val cmd = "module undo-uninstall $id"
    val result = execApd(cmd,true)
    Log.i(TAG, "undo-uninstall module $id result: $result")
    return result
}

fun installModule(
    uri: Uri, type: MODULE_TYPE, onFinish: (Boolean) -> Unit, onStdout: (String) -> Unit, onStderr: (String) -> Unit
): Boolean {
    val resolver = apApp.contentResolver
    val file = File(apApp.cacheDir, "module_$type.zip")
    resolver.openInputStream(uri)?.use { input ->
        file.outputStream().use { output ->
            input.copyTo(output)
        }
    } ?: run {
        onFinish(false)
        return false
    }

    val stdoutCallback: CallbackList<String?> = object : CallbackList<String?>() {
        override fun onAddElement(s: String?) {
            onStdout(s ?: "")
        }
    }

    val stderrCallback: CallbackList<String?> = object : CallbackList<String?>() {
        override fun onAddElement(s: String?) {
            onStderr(s ?: "")
        }
    }

    var result = false
    if(type == MODULE_TYPE.APM) {
        val cmd = "${APApplication.APD_PATH} module install ${file.absolutePath}"
        result = withRootShell {
            newJob().add(cmd).to(stdoutCallback, stderrCallback).exec().isSuccess
        }
    } else {
//            ZipUtils.
    }

    Log.i(TAG, "install $type module $uri result: $result")

    file.delete()

    onFinish(result)
    return result
}

fun runAPModuleAction(
    moduleId: String, onStdout: (String) -> Unit, onStderr: (String) -> Unit
): Boolean {
    val stdoutCallback: CallbackList<String?> = object : CallbackList<String?>() {
        override fun onAddElement(s: String?) {
            onStdout(s ?: "")
        }
    }

    val stderrCallback: CallbackList<String?> = object : CallbackList<String?>() {
        override fun onAddElement(s: String?) {
            onStderr(s ?: "")
        }
    }

    val result = withNewRootShell{ 
        newJob().add("${APApplication.APD_PATH} module action $moduleId")
        .to(stdoutCallback, stderrCallback).exec()
    }
    Log.i(TAG, "APModule runAction result: $result")

    return result.isSuccess
}

fun reboot(reason: String = "") {
    if (reason == "soft_reboot") {
        softReboot()
        return
    }
    withRootShell {
        if (reason == "recovery") {
            // KEYCODE_POWER = 26, hide incorrect "Factory data reset" message
            newJob().add("/system/bin/input keyevent 26").exec()
        }
        newJob().add("/system/bin/svc power reboot $reason || /system/bin/reboot $reason").exec()
    }
}

/** Soft reboot: restart the Android framework while keeping runtime-loaded modules. */
fun softReboot() {
    withRootShell { newJob().add("${APApplication.APD_PATH} soft-reboot").exec() }
}

/**
 * Detect the Kernel Module Interface (KMI) of the running kernel, e.g.
 * `android14-5.15`, from `uname -r` (same parsing as KernelSU).
 */
fun getKmi(): String? {
    val release = runCatching { Os.uname().release }.getOrNull() ?: return null
    val m = Regex("(.* )?(\\d+\\.\\d+)(\\S+)?(android\\d+)(.*)").find(release) ?: return null
    return "${m.groupValues[4]}-${m.groupValues[2]}"
}

/** Asset name of the KernelPatch ko matching this device's kernel (KMI). */
fun jailbreakAssetName(): String? {
    val kmi = getKmi() ?: return null
    return "${kmi}_kernelpatch.ko"
}

/**
 * Running kernel version as a comparable integer, e.g. `4.19` -> 419,
 * `5.10` -> 510, `6.1` -> 601. Returns null if it can't be parsed.
 */
fun getKernelVersionCode(): Int? {
    val release = runCatching { Os.uname().release }.getOrNull() ?: return null
    val m = Regex("^(\\d+)\\.(\\d+)").find(release) ?: return null
    val major = m.groupValues[1].toIntOrNull() ?: return null
    val minor = m.groupValues[2].toIntOrNull() ?: return null
    return major * 100 + minor
}

/** Whether the running kernel is a GKI kernel (i.e. exposes `android<N>` in uname). */
fun isGkiKernel(): Boolean = getKmi() != null

/** Extract the bundled kernelpatch.ko for this device's kernel to the app files dir. */
fun extractJailbreakKo(): File? {
    val name = jailbreakAssetName() ?: return null
    val file = File(apApp.filesDir, "kernelpatch.ko")
    return runCatching {
        apApp.assets.open(name).use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        file
    }.getOrNull()
}

/**
 * Install jailbreak mode: extract the bundled kernelpatch.ko for this kernel to
 * the app files dir (no root needed), then trigger the magica chain via the
 * isolated app-zygote service. The apd then escalates to full root through adb
 * and runs `late-load` (loads the module, applies Magisk policy, marks jailbreak).
 */
fun installJailbreak(): Boolean {
    val ko = extractJailbreakKo() ?: return false
    if (!ko.exists() || ko.length() == 0L) {
        Log.e(TAG, "extracted jailbreak ko is missing or empty")
        return false
    }
    return try {
        val intent = Intent(apApp, me.bmax.apatch.magica.MagicaService::class.java)
        apApp.startService(intent)
        Log.i(TAG, "MagicaService started for jailbreak")
        true
    } catch (e: Throwable) {
        Log.e(TAG, "start MagicaService failed: $e")
        false
    }
}

/** Whether the SELinux mode is permissive (getenforce), the prerequisite for jailbreak. */
fun isSELinuxPermissive(): Boolean {
    Shell.Builder.create().build("sh").use { shell ->
        val out = ArrayList<String>()
        val result = shell.newJob().add("getenforce").to(out, ArrayList()).exec()
        return result.isSuccess &&
            out.firstOrNull()?.trim()?.equals("Permissive", ignoreCase = true) == true
    }
}

/** Whether jailbreak mode is active (the ko has been loaded and a marker written). */
fun isJailbreakMode(): Boolean = runCatching {
    withRootShell { suFile(APApplication.JAILBREAK_FILE).exists() }
}.getOrDefault(false)

fun hasMagisk(): Boolean = withRootShell {
    val result = newJob().add("nsenter --mount=/proc/1/ns/mnt which magisk").exec()
    Log.i(TAG, "has magisk: ${result.isSuccess}")
    result.isSuccess
}

fun getFileNameFromUri(context: Context, uri: Uri): String? {
    var fileName: String? = null
    val contentResolver: ContentResolver = context.contentResolver
    val cursor: Cursor? = contentResolver.query(uri, null, null, null, null)
    cursor?.use {
        if (it.moveToFirst()) {
            fileName = it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
        }
    }
    return fileName
}


/**
 * Lists installed system modules as JSON. Throws when the command fails so callers can
 * distinguish "no modules" from "could not load"; a failed shell must not look like an
 * empty list, otherwise the UI silently stops retrying.
 */
fun listModuleJson(): String = withRootShell {
    val out = ArrayList<String>()
    val err = ArrayList<String>()
    val result = newJob()
        .add("${APApplication.APD_PATH} module list")
        .to(out, err)
        .exec()
    check(result.isSuccess) {
        "apd module list failed (${result.code}): ${err.joinToString("\n").ifBlank { "no output" }}"
    }
    out.joinToString("\n").ifBlank { "[]" }
}

/**
 * Reboot that respects jailbreak mode: in jailbreak mode a full reboot would
 * unload the runtime-loaded module, so fall back to a soft reboot instead.
 */
fun rebootJailbreakAware() {
    if (isJailbreakMode()) {
        softReboot()
    } else {
        reboot()
    }
}

/** Raw `uname -r` of the running kernel, or null when it cannot be read. */
fun getKernelRelease(): String? = runCatching { Os.uname().release }.getOrNull()

fun reboot(mode: RebootMode) {
    if (mode == RebootMode.SOFT) softReboot() else reboot(mode.reason)
}
