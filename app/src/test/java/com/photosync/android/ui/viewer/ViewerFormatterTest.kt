package com.photosync.android.ui.viewer

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ViewerFormatterTest {
    @Test
    fun `formatDate formats viewer top bar timestamp`() {
        val millis = LocalDate.of(2026, 12, 17).atTime(10, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        assertEquals("17 Dec 2026", ViewerFormatter.formatDate(millis, ZoneOffset.UTC))
    }
}
