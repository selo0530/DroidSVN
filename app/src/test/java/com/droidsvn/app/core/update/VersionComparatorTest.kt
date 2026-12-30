package com.droidsvn.app.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {

    @Test
    fun comparesSemanticVersionsWithPrefixAndMultiDigitSegments() {
        assertTrue(VersionComparator.compare("v1.0.1", "1.0.0") > 0)
        assertTrue(VersionComparator.compare("1.10.0", "1.2.9") > 0)
        assertEquals(0, VersionComparator.compare("v1.0.1", "1.0.1"))
        assertTrue(VersionComparator.compare("1.0.0", "1.0.1") < 0)
    }

    @Test
    fun isNewer_checksBothVersionCodeAndVersionName() {
        assertTrue(VersionComparator.isNewer("1.0.1", 2, "1.0.0", 1))
        assertTrue(VersionComparator.isNewer("1.0.1", 3, "1.0.1", 2))
        assertFalse(VersionComparator.isNewer("1.0.1", 2, "1.0.1", 2))
        assertFalse(VersionComparator.isNewer("1.0.0", 1, "1.0.1", 2))
    }
}
