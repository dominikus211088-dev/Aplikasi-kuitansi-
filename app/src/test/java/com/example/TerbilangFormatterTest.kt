package com.example

import com.example.util.TerbilangFormatter
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Test

class TerbilangFormatterTest {

    @Test
    fun `converts common Rupiah amounts to accurate Indonesian terbilang`() {
        assertEquals("Satu Rupiah", TerbilangFormatter.toTerbilang(1L))
        assertEquals("Sebelas Rupiah", TerbilangFormatter.toTerbilang(11L))
        assertEquals("Seratus Rupiah", TerbilangFormatter.toTerbilang(100L))
        assertEquals("Seribu Rupiah", TerbilangFormatter.toTerbilang(1_000L))
        assertEquals("Dua Ribu Lima Ratus Rupiah", TerbilangFormatter.toTerbilang(2_500L))
        assertEquals("Satu Juta Lima Ratus Ribu Rupiah", TerbilangFormatter.toTerbilang(1_500_000L))
        assertEquals(
            "Dua Puluh Lima Juta Tiga Ratus Empat Puluh Ribu Rupiah",
            TerbilangFormatter.toTerbilang(25_340_000L)
        )
        assertEquals("Satu Miliar Rupiah", TerbilangFormatter.toTerbilang(1_000_000_000L))
        assertEquals("", TerbilangFormatter.toTerbilang(0L))
    }

    @Test
    fun `formats Rupiah and automatic receipt numbers properly`() {
        assertEquals("Rp 1.500.000,-", TerbilangFormatter.formatRupiah(1_500_000L))
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 17, 10, 0, 0)
        }
        assertEquals("17 Desember 2026", TerbilangFormatter.formatIndonesianDate(cal.timeInMillis))
        assertEquals(
            "005/KWT/XII/2026",
            TerbilangFormatter.generateReceiptNumber(5L, "kwt", cal.timeInMillis)
        )
    }
}
