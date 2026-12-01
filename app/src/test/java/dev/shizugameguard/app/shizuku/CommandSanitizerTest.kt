package dev.shizugameguard.app.shizuku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun `parses foreground package from dumpsys activity and window`() {
        val actLine = "  topResumedActivity=ActivityRecord{1234 u0 com.dts.freefireth/.FFMainActivity t45}"
        assertEquals("com.dts.freefireth", CommandSanitizer.parseForegroundPackage(actLine))

        val winLine = "  mCurrentFocus=Window{abcd u0 com.instagram.android/com.instagram.mainactivity.LauncherActivity}"
        assertEquals("com.instagram.android", CommandSanitizer.parseForegroundPackage(winLine))

        assertNull(CommandSanitizer.parseForegroundPackage("nothing here"))
    }

    @Test
    fun `parses pm list packages output`() {
        val pmOut = "package:com.dts.freefireth\npackage:com.whatsapp\ninvalid\n"
        assertEquals(listOf("com.dts.freefireth", "com.whatsapp"), CommandSanitizer.parsePackageList(pmOut))
    }

    @Test
    fun `validates standby buckets`() {
        assertTrue(CommandSanitizer.isValidBucket("restricted"))
        assertTrue(CommandSanitizer.isValidBucket("active"))
        assertFalse(CommandSanitizer.isValidBucket("invalid_bucket"))
    }
}
