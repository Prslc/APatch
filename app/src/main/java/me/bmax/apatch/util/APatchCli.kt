package me.bmax.apatch.util

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.OpenableColumns
import android.system.Os
import android.util.Base64
import android.util.Log
import com.topjohnwu.superuser.Shell
import me.bmax.apatch.APApplication
import me.bmax.apatch.R
import me.bmax.apatch.apApp
import java.io.File
import java.security.MessageDigest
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

/** Move a stock boot backup left by a manual-flash install to /data/adb/ap. */
fun migrateStockBootBackup() {
    val appDir = apApp.filesDir.parentFile ?: return
    val userDir = appDir.parentFile ?: return
    val current = File(appDir, "patch/ori.img")
    val legacy = File(userDir, "me.bmax.apatch/patch/ori.img")

    runCatching {
        withNewRootShell {
            val err = ArrayList<String>()
            val result = newJob().add(
                "mkdir -p /data/adb/ap; " +
                    "ok=1; " +
                    "for p in \"$legacy\" \"$current\"; do " +
                    "[ -f \"\$p\" ] || continue; " +
                    "cp -f \"\$p\" /data/adb/ap/ori.img && rm -f \"\$p\" || ok=0; " +
                    "done; " +
                    "[ \"\$ok\" = 1 ]"
            ).to(ArrayList(), err).exec()
            if (!result.isSuccess) {
                Log.w(TAG, "migrate stock boot backup failed (${result.code}): ${err.joinToString("\n")}")
            }
        }
    }.onFailure { Log.w(TAG, "migrate stock boot backup failed", it) }
}

fun reboot(mode: RebootMode = RebootMode.NORMAL) {
    if (mode == RebootMode.SOFT) {
        softReboot()
        return
    }
    withRootShell {
        val job = newJob()
        if (mode == RebootMode.RECOVERY) {
            job.add("/system/bin/input keyevent 26")
        }
        job.add("/system/bin/svc power reboot ${mode.reason} || /system/bin/reboot ${mode.reason}")
        job.exec()
    }
}

/** Soft reboot: restart the Android framework while keeping runtime-loaded modules. */
fun softReboot() {
    withRootShell { newJob().add("${APApplication.APD_PATH} soft-reboot").exec() }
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

/**
 * Detect the Kernel Module Interface (KMI) of the running kernel, e.g.
 * `android14-5.15`, from `uname -r` (same parsing as KernelSU).
 */
fun getKmi(): String? {
    val release = getKernelRelease() ?: return null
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
    val release = getKernelRelease() ?: return null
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

@Suppress("DEPRECATION")
private fun signatureFromAPI(context: Context): ByteArray? {
    return try {
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            context.packageManager.getPackageInfo(
                context.packageName, PackageManager.GET_SIGNING_CERTIFICATES
            )
        } else {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNATURES
            )
        }

        val signatures: Array<out Signature>? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.signingInfo?.apkContentsSigners
            } else {
                packageInfo.signatures
            }

        signatures?.firstOrNull()?.toByteArray()
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

private fun validateSignature(signatureBytes: ByteArray?, validSignature: String): Boolean {
    signatureBytes ?: return false
    val digest = MessageDigest.getInstance("SHA-256")
    val signatureHash = Base64.encodeToString(digest.digest(signatureBytes), Base64.NO_WRAP)
    return signatureHash == validSignature
}

fun verifyAppSignature(validSignature: String): Boolean {
    val context = apApp.applicationContext
    val apiSignature = signatureFromAPI(context)
    return validateSignature(apiSignature, validSignature)
}
