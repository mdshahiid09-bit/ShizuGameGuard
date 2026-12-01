package dev.shizugameguard.app.shizuku

/**
 * Validates package names, AppOps names, and modes before executing privileged shell commands
 * inside the Shizuku UserService process.
 */
object CommandSanitizer {

    private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

    val ALLOWED_OPS = setOf(
        "RUN_IN_BACKGROUND",
        "RUN_ANY_IN_BACKGROUND",
        "WAKE_LOCK",
        "START_FOREGROUND",
        "GET_USAGE_STATS"
    )

    val ALLOWED_MODES = setOf("allow", "ignore", "deny", "default")

    fun isValidPackageName(packageName: String): Boolean {
        return packageName.length in 3..256 && PACKAGE_REGEX.matches(packageName)
    }

    fun isValidOp(op: String): Boolean = op in ALLOWED_OPS

    fun isValidMode(mode: String): Boolean = mode.lowercase() in ALLOWED_MODES

    fun isValidUid(uid: Int): Boolean = uid in 1000..999999

    /**
     * Parses `cmd appops get <pkg> <op>` output to extract the current mode.
     * Example output: `RUN_IN_BACKGROUND: allow` or `No operations.`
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
}
