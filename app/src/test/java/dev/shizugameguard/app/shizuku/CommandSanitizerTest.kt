package dev.shizugameguard.app.shizuku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandSanitizerTest {

    @Test
    fun `validates standard android package names`() {
        assertTrue(CommandSanitizer.isValidPackageName("com.dts.freefireth"))
        assertTrue(CommandSanitizer.isValidPackageName("com.dts.freefiremax"))
        assertTrue(CommandSanitizer.isValidPackageName("com.instagram.android"))
    }

    @Test
    fun `rejects shell injection or malformed package names`() {
        assertFalse(CommandSanitizer.isValidPackageName("com.test; rm -rf /"))
        assertFalse(CommandSanitizer.isValidPackageName("com.test && id"))
        assertFalse(CommandSanitizer.isValidPackageName("not_a_package"))
        assertFalse(CommandSanitizer.isValidPackageName(""))
    }

    @Test
    fun `parses appops output accurately`() {
        assertEquals("allow", CommandSanitizer.parseAppOpMode("RUN_IN_BACKGROUND: allow", "RUN_IN_BACKGROUND"))
        assertEquals("ignore", CommandSanitizer.parseAppOpMode("WAKE_LOCK: ignore; time=+1m", "WAKE_LOCK"))
        assertEquals("default", CommandSanitizer.parseAppOpMode("No operations.", "RUN_IN_BACKGROUND"))
    }

    @Test
    fun `detects uid in netpolicy blacklist output`() {
        val output = "Restrict background blacklisted UIDs: 10234 10398"
        assertTrue(CommandSanitizer.isUidInBlacklistOutput(output, 10234))
        assertTrue(CommandSanitizer.isUidInBlacklistOutput(output, 10398))
        assertFalse(CommandSanitizer.isUidInBlacklistOutput(output, 1023))
    }
}
