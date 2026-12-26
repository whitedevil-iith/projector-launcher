package dev.glasshome

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateTest {
    @Test fun comparesVersionsAsNumbers() {
        assertTrue(Update.newer("1.10.0", "1.9.9")); assertTrue(Update.newer("2.0", "1.9.9")); assertTrue(Update.newer("1.0.1", "1.0"))
        assertFalse(Update.newer("1.0.0", "1.0.0")); assertFalse(Update.newer("1.0", "1.0.0")); assertFalse(Update.newer("0.9.9", "1.0.0")); assertFalse(Update.newer("junk", "1.0.0"))
    }
}
