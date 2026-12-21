package com.neccit.ic705remote.data

import com.neccit.ic705remote.data.db.entity.MemoryChannel
import com.neccit.ic705remote.data.db.entity.QsoLog
import com.neccit.ic705remote.data.repository.buildAdif
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class DataTest {
    @Test
    fun `ADIF is UTC with dot decimals whatever the phone's locale`() {
        val locale = Locale.getDefault()
        val zone = TimeZone.getDefault()
        try {
            Locale.setDefault(Locale("pl", "PL"))
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/Warsaw"))
            // 2026-01-01 23:30:00 UTC is already 2 January in Warsaw
            val adif = buildAdif(
                listOf(
                    QsoLog(1, startTimeMs = 1_767_310_200_000, frequencyHz = 14_074_500, mode = "USB", callsign = "SP1ABC"),
                    QsoLog(2, startTimeMs = 0, frequencyHz = 7_000_000, mode = "CW"),
                )
            )
            assertTrue(adif, "<QSO_DATE:8>20260101 <TIME_ON:6>233000" in adif)
            assertTrue(adif, "<FREQ:9>14.074500" in adif)
            assertTrue(adif, "<MODE:3>SSB <SUBMODE:3>USB" in adif)
            assertFalse("unfinished QSO exported", "7.000000" in adif)
        } finally {
            Locale.setDefault(locale)
            TimeZone.setDefault(zone)
        }
    }

    @Test
    fun `editing a memory channel makes it unequal`() {
        val ch = MemoryChannel(id = 1, profileId = 0, channelNumber = 1, frequencyHz = 7_074_000, mode = "USB")
        assertEquals(ch, ch.copy(rawBytes = byteArrayOf()))
        assertNotEquals(ch, ch.copy(name = "FT8"))
    }
}
