package dev.shizugameguard.app.shizuku

import android.os.Process
import dev.shizugameguard.app.IShizuGuardService
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.system.exitProcess

/**
 * Privileged Binder service hosted inside Shizuku's process (UID 2000 ADB shell or UID 0 root).
 */
class ShizuGuardUserService : IShizuGuardService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun getUid(): Int = Process.myUid()

    override fun getAppOpMode(packageName: String, op: String): String {
        if (!CommandSanitizer.isValidPackageName(packageName) || !CommandSanitizer.isValidOp(op)) {
            return "default"
        }
        val result = exec(listOf("cmd", "appops", "get", packageName, op))
        return CommandSanitizer.parseAppOpMode(result.stdout, op)
    }

    override fun setAppOpMode(packageName: String, op: String, mode: String): Int {
        if (!CommandSanitizer.isValidPackageName(packageName) ||
            !CommandSanitizer.isValidOp(op) ||
            !CommandSanitizer.isValidMode(mode)
        ) {
            return -1
        }
        return exec(listOf("cmd", "appops", "set", packageName, op, mode.lowercase())).exitCode
    }

    override fun isBackgroundNetRestricted(uid: Int): Boolean {
        if (!CommandSanitizer.isValidUid(uid)) return false
        val result = exec(listOf("cmd", "netpolicy", "list", "restrict-background-blacklist"))
        return CommandSanitizer.isUidInBlacklistOutput(result.stdout, uid)
    }

    override fun setBackgroundNetRestricted(uid: Int, restricted: Boolean): Int {
        if (!CommandSanitizer.isValidUid(uid)) return -1
        val subcommand = if (restricted) "add" else "remove"
        return exec(
            listOf("cmd", "netpolicy", subcommand, "restrict-background-blacklist", uid.toString())
        ).exitCode
    }

    override fun forceStopPackage(packageName: String): Int {
        if (!CommandSanitizer.isValidPackageName(packageName)) return -1
        return exec(listOf("am", "force-stop", packageName)).exitCode
    }

    override fun grantUsageStatsPermission(selfPackageName: String): Int {
        if (!CommandSanitizer.isValidPackageName(selfPackageName)) return -1
        return exec(
            listOf("cmd", "appops", "set", selfPackageName, "GET_USAGE_STATS", "allow")
        ).exitCode
    }

    override fun getForegroundPackage(): String? {
        val actRes = exec(listOf("sh", "-c", "dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -n 5"))
        val fromAct = CommandSanitizer.parseForegroundPackage(actRes.stdout)
        if (fromAct != null) return fromAct

        val winRes = exec(listOf("sh", "-c", "dumpsys window windows | grep -E 'mCurrentFocus|mFocusedApp' | head -n 5"))
        return CommandSanitizer.parseForegroundPackage(winRes.stdout)
    }

    override fun setStandbyBucket(packageName: String, bucket: String): Int {
        if (!CommandSanitizer.isValidPackageName(packageName) || !CommandSanitizer.isValidBucket(bucket)) {
            return -1
        }
        return exec(listOf("am", "set-standby-bucket", packageName, bucket.lowercase())).exitCode
    }

    override fun listUserPackages(): String {
        return exec(listOf("pm", "list", "packages", "-3")).stdout
    }

    override fun trimCaches(): Int {
        return exec(listOf("pm", "trim-caches", "512M")).exitCode
    }

    override fun compileGameSpeed(packageName: String): Int {
        if (!CommandSanitizer.isValidPackageName(packageName)) return -1
        return exec(listOf("cmd", "package", "compile", "-m", "speed-profile", packageName)).exitCode
    }

    private data class ExecResult(val exitCode: Int, val stdout: String)

    private fun exec(command: List<String>): ExecResult {
        return try {
            val process = ProcessBuilder(command)
                .redirectErrorStream(true)
                .start()
            val output = BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                reader.readText()
            }
            val code = process.waitFor()
            ExecResult(code, output)
        } catch (_: Exception) {
            ExecResult(-1, "")
        }
    }
}
