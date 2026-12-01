package dev.shizugameguard.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameGuardStateMachineTest {

    private val games = setOf("com.dts.freefireth", "com.dts.freefiremax")

    @Test
    fun `activates game mode when watched game enters foreground`() {
        val machine = GameGuardStateMachine(exitDebounceMs = 4000L)

        assertEquals(
            GameGuardStateMachine.Action.None,
            machine.onForegroundPackageObserved("com.android.launcher", games, 1000L)
        )
        assertEquals(
            GameGuardStateMachine.Action.ActivateGame("com.dts.freefireth"),
            machine.onForegroundPackageObserved("com.dts.freefireth", games, 2000L)
        )
        assertEquals("com.dts.freefireth", machine.activeGamePackage)
    }

    @Test
    fun `does not restore before debounce expires and restores after debounce`() {
        val machine = GameGuardStateMachine(exitDebounceMs = 4000L)
        machine.onForegroundPackageObserved("com.dts.freefireth", games, 1000L)

        // User briefly opens launcher at 2000ms
        assertEquals(
            GameGuardStateMachine.Action.None,
            machine.onForegroundPackageObserved("com.android.launcher", games, 2000L)
        )
        // Still within 4000ms debounce at 5500ms
        assertEquals(
            GameGuardStateMachine.Action.None,
            machine.onForegroundPackageObserved("com.android.launcher", games, 5500L)
        )
        // Debounce elapsed at 6000ms -> restore normal
        assertEquals(
            GameGuardStateMachine.Action.RestoreNormal,
            machine.onForegroundPackageObserved("com.android.launcher", games, 6000L)
        )
        assertNull(machine.activeGamePackage)
    }

    @Test
    fun `cancels restore if user returns to game before debounce expires`() {
        val machine = GameGuardStateMachine(exitDebounceMs = 4000L)
        machine.onForegroundPackageObserved("com.dts.freefireth", games, 1000L)
        machine.onForegroundPackageObserved("com.whatsapp", games, 2000L)

        // User returns to game at 3500ms
        assertEquals(
            GameGuardStateMachine.Action.None,
            machine.onForegroundPackageObserved("com.dts.freefireth", games, 3500L)
        )
        assertEquals("com.dts.freefireth", machine.activeGamePackage)
    }
}
