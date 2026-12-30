package dev.cordless.loft.core.update

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class VersionsTest {
    @Test fun `the build number only shows when it is the difference`() {
        assertEquals("0.1.1", versionLabel("0.1.1 (1)", "0.1.0 (4)"))
        assertEquals("0.1.0 (2)", versionLabel("0.1.0 (2)", "0.1.0 (1)"))
        assertEquals("0.1.0", versionLabel("0.1.0 (1)", null))
        assertEquals("0.1.0", versionLabel("0.1.0", "0.1.0"))
    }

    @Test fun `sizes keep one decimal while small`() {
        assertEquals("3.4", megabytes(3_400_000, locale = Locale.US))
        assertEquals("3,4", megabytes(3_400_000, locale = Locale.GERMANY))
        assertEquals("34", megabytes(34_200_000, locale = Locale.US))
        assertEquals("0.1", megabytes(900, locale = Locale.US))
    }

    @Test fun `progress uses the decimals of the whole file`() {
        assertEquals("1", megabytes(1_200_000, 34_000_000, Locale.US))
        assertEquals("0.0", megabytes(0, 3_400_000, Locale.US))
        assertEquals("1.2", megabytes(1_200_000, 3_400_000, Locale.US))
    }
}
