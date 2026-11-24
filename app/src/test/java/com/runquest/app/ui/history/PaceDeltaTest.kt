package com.runquest.app.ui.history

import org.junit.Assert.assertEquals
import org.junit.Test

class PaceDeltaTest {
    @Test
    fun paceDeltaFormatsFasterSlowerAndEqual() {
        assertEquals("−0:05", paceDelta(357.0, 362.0))
        assertEquals("+1:08", paceDelta(430.0, 362.0))
        assertEquals("±0:00", paceDelta(362.2, 362.0))
        assertEquals("", paceDelta(null, 362.0))
    }
}
