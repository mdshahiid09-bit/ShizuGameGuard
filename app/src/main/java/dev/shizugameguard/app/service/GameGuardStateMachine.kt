package dev.shizugameguard.app.service

/**
 * Deterministic state machine for detecting when a watched game enters or exits
 * the foreground, with configurable exit debounce to avoid false restores during
 * quick notification/overlay glances.
 */
class GameGuardStateMachine(private val exitDebounceMs: Long = 4000L) {

    sealed interface Action {
        data object None : Action
        data class ActivateGame(val gamePackage: String) : Action
        data object RestoreNormal : Action
    }

    var activeGamePackage: String? = null
        private set

    private var exitCandidateSinceMs: Long? = null

    fun onForegroundPackageObserved(
        foregroundPackage: String?,
        watchedGames: Set<String>,
        nowMs: Long
    ): Action {
        if (foregroundPackage == null) return Action.None

        val currentActive = activeGamePackage
        if (currentActive == null) {
            exitCandidateSinceMs = null
            return if (foregroundPackage in watchedGames) {
                activeGamePackage = foregroundPackage
                Action.ActivateGame(foregroundPackage)
            } else {
                Action.None
            }
        }

        // A watched game is currently active
        if (foregroundPackage in watchedGames) {
            exitCandidateSinceMs = null
            return Action.None
        }

        val exitStart = exitCandidateSinceMs
        if (exitStart == null) {
            exitCandidateSinceMs = nowMs
            return Action.None
        }

        return if (nowMs - exitStart >= exitDebounceMs) {
            activeGamePackage = null
            exitCandidateSinceMs = null
            Action.RestoreNormal
        } else {
            Action.None
        }
    }

    fun reset() {
        activeGamePackage = null
        exitCandidateSinceMs = null
    }
}
