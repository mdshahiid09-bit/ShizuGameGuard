package dev.shizugameguard.app.shizuku

/**
 * Validates package names, AppOps names, standby buckets, and parses privileged command outputs
 * inside the Shizuku UserService process.
 */
object CommandSanitizer {

    private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
    private val RESUMED_PKG_REGEX = Regex("(?:mResumedActivity|topResumedActivity|mCurrentFocus|mFocusedApp).*?([a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z0-9_]+)+)/")

    val ALLOWED_OPS = setOf(
        "RUN_IN_BACKGROUND",
        "RUN_ANY_IN_BACKGROUND",
        "WAKE_LOCK",
        "START_FOREGROUND",
        "GET_USAGE_STATS"
    )

    val ALLOWED_MODES = setOf("allow", "ignore", "deny", "default")
    val ALLOWED_BUCKETS = setOf("active", "working_set", "frequent", "rare", "restricted")

    fun isValidPackageName(packageName: String): Boolean {
        return packageName.length in 3..256 && PACKAGE_REGEX.matches(packageName)
    }

    fun isValidOp(op: String): Boolean = op in ALLOWED_OPS

    fun isValidMode(mode: String): Boolean = mode.lowercase() in ALLOWED_MODES

    fun isValidBucket(bucket: String): Boolean = bucket.lowercase() in ALLOWED_BUCKETS

    fun isValidUid(uid: Int): Boolean = uid in 1000..999999

    /**
     * Parses `cmd appops get <pkg> <op>` output to extract the current mode.
     */
    fun parseAppOpMode(output: String, op: String): String {
        val normalized = output.trim()
        if (normalized.isEmpty() || normalized.contains("No operations", ignoreCase = true)) {
            return "default"
        }
        val line = normalized.lineSequence()
            .firstOrNull { it.contains(op, ignoreCase = true) }
            ?: return "default"
        val afterColon = line.substringAfter(':', "").trim()
        val token = afterColon.split(Regex("[;\\s]+")).firstOrNull()?.lowercase().orEmpty()
        return if (token in ALLOWED_MODES) token else "default"
    }

    /**
     * Checks whether a given UID appears in `cmd netpolicy list restrict-background-blacklist` output.
     */
    fun isUidInBlacklistOutput(output: String, uid: Int): Boolean {
        val uidText = uid.toString()
        return output.lineSequence()
            .flatMap { it.trim().split(Regex("\\s+")).asSequence() }
            .any { it == uidText }
    }

    /**
     * Extracts the foreground package name from `dumpsys activity activities` or `dumpsys window`.
     */
    fun parseForegroundPackage(dumpsysOutput: String): String? {
        for (line in dumpsysOutput.lineSequence()) {
            val match = RESUMED_PKG_REGEX.find(line)
            if (match != null) {
                val pkg = match.groupValues[1]
                if (isValidPackageName(pkg)) return pkg
            }
        }
        return null
    }

    /**
     * Parses `pm list packages -3` output into clean package names.
     */
    fun parsePackageList(output: String): List<String> {
        return output.lineSequence()
            .map { it.trim().removePrefix("package:") }
            .filter { isValidPackageName(it) }
            .toList()
    }
}
