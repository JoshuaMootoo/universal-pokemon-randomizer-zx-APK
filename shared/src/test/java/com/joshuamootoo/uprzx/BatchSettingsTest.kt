/*
 * Batch settings (no ROM, no phone). Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package com.joshuamootoo.uprzx

import com.dabomstew.pkrandom.BatchRandomizationSettings
import org.junit.Assert.*
import org.junit.Test

class BatchSettingsTest {
    @Test fun desktopDefaults() {
        // The desktop class reads the engine folder for its output directory.
        System.setProperty("uprzx.rootPath", System.getProperty("java.io.tmpdir"))
        val d = BatchRandomizationSettings()
        val b = BatchSettings()
        assertEquals(d.isBatchRandomizationEnabled, b.enabled)
        assertEquals(d.shouldGenerateLogFile(), b.logs)
        assertEquals(d.shouldAutoAdvanceStartingIndex(), b.advance)
        assertEquals(d.numberOfRandomizedROMs, b.count)
        assertEquals(d.startingIndex, b.start)
        assertEquals(d.fileNamePrefix, b.prefix)
    }

    @Test fun namesAndAdvancing() {
        val b = BatchSettings(start = 7, prefix = "race ")
        assertEquals("race 7", b.name(7))
        assertEquals(17, b.advanced(10).start)
        assertEquals(10, b.advanced(3).start)
        assertEquals(7, b.copy(advance = false).advanced(10).start)
        assertEquals(Int.MAX_VALUE, b.copy(start = Int.MAX_VALUE - 1).advanced(5).start)
        assertEquals("race 2147483648", b.name(Int.MAX_VALUE + 1L))
    }

    @Test fun limits() {
        assertEquals(1, BatchSettings.parseCount(" 1 "))
        for (bad in listOf("", "0", "-1", "1.5", "x", "2147483648")) assertNull(bad, BatchSettings.parseCount(bad))
        assertEquals(0, BatchSettings.parseStart("0"))
        assertNull(BatchSettings.parseStart("-1"))
        assertTrue(BatchSettings.validPrefix(""))
        for (bad in listOf("a/b", "..", "a:b", "a\nb", "x".repeat(81))) assertFalse(bad, BatchSettings.validPrefix(bad))
    }
}
